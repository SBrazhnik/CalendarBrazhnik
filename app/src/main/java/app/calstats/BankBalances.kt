package app.calstats

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.calstats.work.BankImport
import app.calstats.work.BankNotify
import app.calstats.work.FinanceMath
import app.calstats.work.SplitMath
import app.calstats.work.WorkStore
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs

/** Сверка «Остатка» из уведомления банка с остатком счёта в приложении. */
object BankBalances {
    private val BALANCE = Regex("(?iu)(?:баланс|остаток|доступн[а-яё]*\\s+(?:остаток|средств[а-яё]*)?|доступно|на\\s+сч[её]те)[^\\d\\n]{0,24}([+−-]?\\s?(?:\\d{1,3}(?:[\\s\\u00A0\\u202F]\\d{3})+|\\d+)(?:[.,]\\d{1,2})?)\\s?(?:₽|р\\b|руб|RUB|RUR)")

    fun parse(text: String): Long? {
        val m = BALANCE.find(text) ?: return null
        return BankImport.parseAmount(m.groupValues[1].replace("−", "-"))?.takeIf { it > 0 }
    }

    private fun p(ctx: Context) = ctx.getSharedPreferences("bank_balance_alerts", Context.MODE_PRIVATE)

    fun list(ctx: Context): List<JSONObject> = runCatching {
        val arr = JSONArray(p(ctx).getString("a", "[]") ?: "[]")
        (0 until arr.length()).map { arr.getJSONObject(it) }
    }.getOrDefault(emptyList())

    @Synchronized
    fun dismiss(ctx: Context, id: String) {
        val keep = list(ctx).filter { it.optString("id") != id }
        val arr = JSONArray(); keep.forEach { arr.put(it) }
        p(ctx).edit().putString("a", arr.toString()).apply()
    }

    /** Вызывается из BankListener для каждого уведомления банка. */
    @Synchronized
    fun check(ctx: Context, bank: String, card: String, text: String) {
        val bankBalance = parse(text) ?: return
        val w = WorkStore(ctx).load()
        val prefs = ctx.getSharedPreferences("bank_map", Context.MODE_PRIVATE)
        val active = w.accounts.filter { !it.archived }
        val mappedId = (if (card.isNotBlank()) prefs.getString("card:$card", null) else null)
            ?: prefs.getString("bank:$bank", null)
        val acc = active.firstOrNull { it.id == mappedId }
            ?: active.firstOrNull { FinanceMath.sameBank(it.bank, bank) }
            ?: return
        val appBalance = FinanceMath.balance(acc, w.transactions)
        val diff = bankBalance - appBalance
        if (abs(diff) < 100) return
        val now = System.currentTimeMillis()
        val id = "$bank:$card:$bankBalance:$appBalance"
        val old = list(ctx)
        if (old.any { it.optString("id") == id && now - it.optLong("at") < 6 * 3600_000L }) return
        val item = JSONObject().put("id", id).put("at", now).put("bank", bank).put("card", card)
            .put("account", acc.name).put("bankBalance", bankBalance).put("appBalance", appBalance)
        val arr = JSONArray(); arr.put(item); old.take(19).forEach { arr.put(it) }
        p(ctx).edit().putString("a", arr.toString()).apply()
        notifyMismatch(ctx, bank, acc.name, bankBalance, appBalance, diff)
    }

    private fun notifyMismatch(ctx: Context, bank: String, account: String, bankBalance: Long, appBalance: Long, diff: Long) {
        runCatching {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            val ch = "bank_balance"
            if (android.os.Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(ch) == null) {
                nm.createNotificationChannel(NotificationChannel(ch, "Остаток по карте", NotificationManager.IMPORTANCE_HIGH))
            }
            val text = "В приложении ${SplitMath.money(appBalance)} · расхождение ${if (diff > 0) "+" else "−"}${SplitMath.money(abs(diff))}"
            val n = NotificationCompat.Builder(ctx, ch).setSmallIcon(R.drawable.ic_m_finance)
                .setContentTitle("$bank · остаток не совпадает").setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentText(text).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
            NotificationManagerCompat.from(ctx).notify(("bal:" + bank + account).hashCode(), n)
        }
    }
}
