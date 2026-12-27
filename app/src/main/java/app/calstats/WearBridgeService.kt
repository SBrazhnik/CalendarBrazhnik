package app.calstats

import android.content.Intent
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth
import app.calstats.work.docKindTitle

/**
 * Мост с часами Wear OS: часы спрашивают сводку («sync») и присылают быстрые действия
 * (вода, привычка, задача, алкоголь, оплата регулярного платежа). Данные те же, что на телефоне.
 */
class WearBridgeService : WearableListenerService() {
    override fun onMessageReceived(event: MessageEvent) {
        val data = String(event.data, Charsets.UTF_8)
        val store = app.calstats.work.WorkStore(this)
        val today = LocalDate.now()
        when (event.path) {
            "/zritm/action" -> {
                var w = store.load()
                when {
                    data == "water" -> {
                        w = w.copy(waterLog = w.waterLog + app.calstats.work.WaterEntry(today.toString(), 250))
                        store.save(w)
                    }
                    data.startsWith("habit:") -> {
                        val id = data.removePrefix("habit:")
                        w.habits.firstOrNull { it.id == id }?.let { h -> w = app.calstats.work.HabitOps.tap(w, h, today); store.save(w) }
                    }
                    data.startsWith("task:") -> {
                        val id = data.removePrefix("task:")
                        w = w.copy(issues = w.issues.map {
                            if (it.id == id) it.copy(status = app.calstats.work.Status.DONE) else it
                        })
                        store.save(w)
                    }
                    data.startsWith("pay:") -> {
                        val id = data.removePrefix("pay:")
                        w = app.calstats.work.FinanceOps.payRecurring(w, id, today)
                        store.save(w)
                    }
                    data.startsWith("drink:") -> {
                        val d = when (data.removePrefix("drink:")) { "yes" -> true; "no" -> false; else -> null }
                        SobrietyStore(this).set(today, d)
                    }
                }
                // Просим открытое приложение перечитать данные, чтобы не затереть правку с часов
                sendBroadcast(Intent("app.calstats.WORK_CHANGED").setPackage(packageName))
                sendState(event.sourceNodeId, w, today)
            }
            "/zritm/sync" -> sendState(event.sourceNodeId, store.load(), today)
        }
    }

    private fun sendState(nodeId: String, w: app.calstats.work.Workspace, today: LocalDate) {
        val habits = JSONArray()
        w.habits.filter { !it.archived }.forEach { h ->
            val v = app.calstats.work.HabitMath.values(w.habitLogs, h.id)[today] ?: 0
            habits.put(JSONObject().put("id", h.id).put("name", h.name).put("v", v).put("target", h.target))
        }
        val tasks = JSONArray()
        w.issues.filter { it.status != app.calstats.work.Status.DONE }.take(5).forEach {
            tasks.put(JSONObject().put("id", it.id).put("title", it.title))
        }
        val finance = JSONArray()
        w.recurrings.filter { it.active && !it.next.isAfter(today.plusDays(7)) }.sortedBy { it.nextDate }.take(5).forEach { r ->
            finance.put(
                JSONObject().put("id", r.id).put("name", r.name)
                    .put("amount", app.calstats.work.SplitMath.money(r.amount))
                    .put("date", r.nextDate).put("overdue", r.next.isBefore(today)),
            )
        }
        val days = SobrietyStore(this).load()
        val drank = when (days[today]) { true -> 1; false -> 0; null -> -1 }
        val streak = Sobriety.summary(days, today).streak ?: -1
        val water = w.waterLog.filter { it.date == today.toString() }.sumOf { it.ml }
        val month = YearMonth.from(today)
        val exp = w.transactions.filter { it.type == app.calstats.work.TxType.EXPENSE }
        val operations = JSONArray()
        w.transactions.sortedWith(compareByDescending<app.calstats.work.Transaction> { it.date }.thenByDescending { it.created })
            .take(3).forEach { t ->
                val sign = when (t.type) {
                    app.calstats.work.TxType.EXPENSE -> "−"
                    app.calstats.work.TxType.INCOME -> "+"
                    app.calstats.work.TxType.TRANSFER -> "↔"
                }
                operations.put(
                    JSONObject().put("id", t.id)
                        .put("title", w.category(t.categoryId)?.name?.takeIf { it.isNotBlank() } ?: t.note.ifBlank { t.type.title })
                        .put("amount", sign + app.calstats.work.SplitMath.money(t.amount)),
                )
            }
        val docsLocked = ModuleLock.has(this, ModuleLock.Mod.DOCS)
        val docs = JSONArray()
        if (!docsLocked) {
            w.documents.filter { !it.archived }.sortedWith(compareBy({ it.expires ?: "9999-12-31" }, { it.name })).take(8).forEach { d ->
                val left = app.calstats.work.DocsMath.daysLeft(d, today)
                docs.put(
                    JSONObject().put("id", d.id).put("name", d.name).put("kind", w.docKindTitle(d.kind))
                        .put("until", d.expires.orEmpty()).put("days", left ?: Long.MIN_VALUE),
                )
            }
        }
        val json = JSONObject()
            .put("habits", habits).put("tasks", tasks).put("water", water)
            .put("finance", finance).put("drank", drank).put("drinkStreak", streak)
            .put("balance", app.calstats.work.SplitMath.money(app.calstats.work.FinanceMath.total(w)))
            .put("todaySpend", app.calstats.work.SplitMath.money(exp.filter { it.localDate == today }.sumOf { it.amount }))
            .put("monthSpend", app.calstats.work.SplitMath.money(exp.filter { YearMonth.from(it.localDate) == month }.sumOf { it.amount }))
            .put("operations", operations).put("docs", docs).put("docsLocked", docsLocked)
            .toString()
        com.google.android.gms.wearable.Wearable.getMessageClient(this)
            .sendMessage(nodeId, "/zritm/state", json.toByteArray(Charsets.UTF_8))
    }
}
