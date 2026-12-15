package app.calstats

import android.content.Intent
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

/**
 * Мост с часами Wear OS: часы спрашивают сводку («sync») и присылают быстрые действия
 * (вода, привычка, задача). Данные лежат в том же work.json, что и у телефона.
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
                        w.habits.firstOrNull { it.id == id }?.let { h -> store.save(app.calstats.work.HabitOps.tap(w, h, today)) }
                    }
                    data.startsWith("task:") -> {
                        val id = data.removePrefix("task:")
                        store.save(w.copy(issues = w.issues.map {
                            if (it.id == id) it.copy(status = app.calstats.work.Status.DONE) else it
                        }))
                    }
                }
                // Просим открытое приложение перечитать данные, чтобы не затереть правку с часов
                sendBroadcast(Intent("app.calstats.WORK_CHANGED").setPackage(packageName))
            }
            "/zritm/sync" -> {
                val w = store.load()
                val habits = JSONArray()
                w.habits.filter { !it.archived }.forEach { h ->
                    val v = app.calstats.work.HabitMath.values(w.habitLogs, h.id)[today] ?: 0
                    habits.put(JSONObject().put("id", h.id).put("name", h.name).put("v", v).put("target", h.target))
                }
                val tasks = JSONArray()
                w.issues.filter { it.status != app.calstats.work.Status.DONE }.take(5).forEach {
                    tasks.put(JSONObject().put("id", it.id).put("title", it.title))
                }
                val water = w.waterLog.filter { it.date == today.toString() }.sumOf { it.ml }
                val json = JSONObject().put("habits", habits).put("tasks", tasks).put("water", water).toString()
                com.google.android.gms.wearable.Wearable.getMessageClient(this)
                    .sendMessage(event.sourceNodeId, "/zritm/state", json.toByteArray(Charsets.UTF_8))
            }
        }
    }
}
