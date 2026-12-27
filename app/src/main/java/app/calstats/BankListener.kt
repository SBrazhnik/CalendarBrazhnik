package app.calstats

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.calstats.work.BankNotify
import app.calstats.work.PendingTx
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId

/**
 * Читает уведомления банковских приложений и складывает найденные операции в очередь —
 * в «Финансах» их можно подтвердить одной кнопкой. Другие уведомления не читаются и не сохраняются.
 */
class BankListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val pkg = sbn.packageName
        val ex = sbn.notification.extras
        val title = ex.getCharSequence(Notification.EXTRA_TITLE)?.toString()
        // Посылки: «заказ ждёт в пункте выдачи» от Ozon, WB, СДЭК, Почты…
        runCatching {
            val t = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()
            Parcels.onNotification(this, pkg, title, t)
        }
        // Источник выключен пользователем (например, Mir Pay, если банк присылает то же списание)
        if (pkg in BankQueue.ignoredSources(this)) return
        // Источник: банковское приложение, SMS от банка или приложение со словом «банк» в названии
        val bank = BankNotify.BANKS[pkg]
            ?: (if (pkg in BankNotify.MESSAGING) BankNotify.smsBank(title) else null)
            ?: runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
                ?.takeIf { pkg !in BankNotify.MESSAGING && Regex("(?iu)банк|bank|альфа|alfa|сбер|sber|тинькофф|tinkoff|т-банк|втб|vtb|газпром|райф|совком|халва|открытие|ozon|озон|мтс.?деньги|юmoney|yoomoney|псб|почта|росбанк|уралсиб|мкб|россельхоз|кошел[её]к|wallet|сбп|mir.?pay|pay$").containsMatchIn(it) }
            ?: return
        val text = (ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString()
        val date = Instant.ofEpochMilli(sbn.postTime).atZone(ZoneId.systemDefault()).toLocalDate().toString()
        val raw = listOfNotNull(title, text).joinToString(" ")
        val tx = BankNotify.parse(pkg, if (pkg in BankNotify.MESSAGING) null else title, text, date, "$pkg:${sbn.postTime}:${text.hashCode()}", bank)
            ?.takeIf { !BankQueue.ignored(this, raw) }
        runCatching { BankBalances.check(this, bank, tx?.card ?: BankNotify.CARD.find(raw)?.groupValues?.get(1).orEmpty(), raw) }
        BankQueue.log(this, bank, listOfNotNull(title, text).joinToString(" · "), tx)
        if (tx != null) BankQueue.add(this, tx)
    }
}

object BankQueue {
    private val json = Json { ignoreUnknownKeys = true }
    private fun p(ctx: Context) = ctx.getSharedPreferences("bank_queue", Context.MODE_PRIVATE)

    fun enabled(ctx: Context): Boolean {
        val flat = Settings.Secure.getString(ctx.contentResolver, "enabled_notification_listeners") ?: return false
        return flat.contains(ComponentName(ctx, BankListener::class.java).flattenToString())
    }

    @Synchronized
    fun list(ctx: Context): List<PendingTx> = runCatching { json.decodeFromString<List<PendingTx>>(p(ctx).getString("q", "[]")!!) }.getOrDefault(emptyList())

    /** Банки и карты, от которых уже приходили операции: «Сбер|1234». */
    fun seen(ctx: Context): Set<String> = ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE).getStringSet("seen", emptySet()) ?: emptySet()

    @Synchronized
    fun add(ctx: Context, t: PendingTx) {
        val m = ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE)
        m.edit().putStringSet("seen", seen(ctx) + "${t.bank}|${t.card}").apply()
        val cur = list(ctx)
        // одна и та же операция часто приходит дважды: обновление уведомления, пуш + SMS, пуш от двух приложений банка
        val now = t.at.takeIf { it > 0 } ?: System.currentTimeMillis()
        fun twin(a: Long, amount: Long, income: Boolean, bank: String, window: Long) =
            amount == t.amount && income == t.income && bank == t.bank && kotlin.math.abs(a - now) < window
        fun isMir(s: String) = app.calstats.work.FinanceOps.isPaymentSource(s)
        fun sameCore(a: PendingTx) = a.amount == t.amount && a.income == t.income && a.date == t.date
        if (cur.any { it.id == t.id ||
                (it.amount == t.amount && it.merchant == t.merchant && it.date == t.date && it.income == t.income &&
                    kotlin.math.abs((it.at.takeIf { a -> a > 0 } ?: now) - now) < SAME_TWIN_MS) ||
                (it.at > 0 && twin(it.at, it.amount, it.income, it.bank, SAME_TWIN_MS)) }) return
        // Банк и Mir Pay об одном платеже: оставляем одну запись, приоритет — банковской
        val mirTwin = cur.firstOrNull { sameCore(it) && isMir(it.bank) != isMir(t.bank) && kotlin.math.abs((it.at.takeIf { a -> a > 0 } ?: now) - now) < TWIN_MS }
        if (mirTwin != null) {
            if (isMir(mirTwin.bank) && !isMir(t.bank)) {
                p(ctx).edit().putString("q", json.encodeToString((cur.filter { it.id != mirTwin.id } + t.copy(at = now)).takeLast(100))).apply()
            }
            return
        }
        // уже принятые в «Финансы» за последние минуты
        if (recent(ctx).any { r -> twin(r.at, r.amount, r.income, r.bank, SAME_TWIN_MS) ||
                (r.amount == t.amount && r.income == t.income && kotlin.math.abs(r.at - now) < TWIN_MS && isMir(r.bank) != isMir(t.bank)) }) return
        p(ctx).edit().putString("q", json.encodeToString((cur + t.copy(at = now)).takeLast(100))).apply()
    }

    private const val TWIN_MS = 15 * 60_000L
    /** Уведомления от одного банка об одной операции (пуш + SMS) приходят почти одновременно; 3 минут достаточно. */
    private const val SAME_TWIN_MS = 3 * 60_000L

    /** Недавно принятые операции — защита от дублей, когда SMS приходит уже после автодобавления пуша. */
    @kotlinx.serialization.Serializable
    data class Seen(val amount: Long, val income: Boolean, val bank: String, val at: Long)
    fun recent(ctx: Context): List<Seen> = runCatching { json.decodeFromString<List<Seen>>(p(ctx).getString("recent", "[]")!!) }.getOrDefault(emptyList())
    @Synchronized
    fun remember(ctx: Context, txs: List<PendingTx>) {
        val cut = System.currentTimeMillis() - 24 * 3600_000L
        val add = txs.map { Seen(it.amount, it.income, it.bank, it.at.takeIf { a -> a > 0 } ?: System.currentTimeMillis()) }
        p(ctx).edit().putString("recent", json.encodeToString((recent(ctx).filter { it.at > cut } + add).takeLast(200))).apply()
    }

    // ---------- какие приложения-источники не читать ----------
    fun ignoredSources(ctx: Context): Set<String> =
        ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE).getStringSet("ignore_pkg", emptySet()) ?: emptySet()
    fun ignoreSource(ctx: Context, pkg: String) {
        ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE).edit()
            .putStringSet("ignore_pkg", ignoredSources(ctx) + pkg).apply()
    }
    fun unignoreSource(ctx: Context, pkg: String) {
        ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE).edit()
            .putStringSet("ignore_pkg", ignoredSources(ctx) - pkg).apply()
    }

    // ---------- «Это реклама»: похожие уведомления больше не попадают ----------
    private fun key(raw: String) = raw.lowercase().replace(Regex("[\\d\\s.,₽+−\\-*•:]+"), " ").trim().take(40)
    fun ignoreList(ctx: Context): Set<String> = ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE).getStringSet("ignore", emptySet()) ?: emptySet()
    fun ignore(ctx: Context, raw: String) {
        val k = key(raw).takeIf { it.length >= 8 } ?: return
        ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE).edit().putStringSet("ignore", ignoreList(ctx) + k).apply()
    }
    fun unignore(ctx: Context, k: String) = ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE).edit().putStringSet("ignore", ignoreList(ctx) - k).apply()
    fun ignored(ctx: Context, raw: String): Boolean { val k = key(raw); return ignoreList(ctx).any { k.startsWith(it) || it.startsWith(k.take(20)) } }

    /** Журнал последних уведомлений банков (с результатом разбора) — чтобы понять, почему операция не попала. */
    @Synchronized
    fun log(ctx: Context, bank: String, text: String, tx: PendingTx?) {
        val p = ctx.getSharedPreferences("bank_log", Context.MODE_PRIVATE)
        val arr = runCatching { org.json.JSONArray(p.getString("l", "[]")) }.getOrDefault(org.json.JSONArray())
        val o = org.json.JSONObject().put("t", System.currentTimeMillis()).put("bank", bank).put("text", text.take(300))
            .put("res", tx?.let { (if (it.isBill) "счёт к оплате " else if (it.income) "доход +" else "расход −") + it.amount / 100 + " ₽" } ?: "не распознано")
        val out = org.json.JSONArray().put(o)
        for (i in 0 until minOf(arr.length(), 29)) out.put(arr.get(i))
        p.edit().putString("l", out.toString()).apply()
    }
    fun logList(ctx: Context): List<Triple<Long, String, Pair<String, String>>> = runCatching {
        val a = org.json.JSONArray(ctx.getSharedPreferences("bank_log", Context.MODE_PRIVATE).getString("l", "[]"))
        (0 until a.length()).map { a.getJSONObject(it).let { o -> Triple(o.getLong("t"), o.getString("bank"), o.getString("text") to o.getString("res")) } }
    }.getOrDefault(emptyList())

    @Synchronized
    fun remove(ctx: Context, ids: Set<String>) {
        p(ctx).edit().putString("q", json.encodeToString(list(ctx).filter { it.id !in ids })).apply()
    }
}
