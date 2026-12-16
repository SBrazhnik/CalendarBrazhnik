package app.calstats

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Банковские карты для автозаполнения в браузере и платёжных формах.
 * Хранятся только на телефоне (SharedPreferences «bank_cards»), не попадают в облако и резервные копии.
 */
object BankCards {
    data class Card(
        val id: String, val bank: String = "", val label: String = "", val number: String = "",
        val holder: String = "", val expiry: String = "", val cvv: String = "",
    ) {
        val digits get() = digitsOf(number)
        val last4 get() = digits.takeLast(4)
        val title get() = listOf(bank, label).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Карта" }
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("bank_cards", Context.MODE_PRIVATE)

    fun digitsOf(s: String): String = s.filter { it.isDigit() }

    fun pretty(number: String): String = digitsOf(number).chunked(4).joinToString(" ")

    /** Срок «MM/YY» из «MMYY» / «MM/YYYY» / «MM.YY». */
    fun expiryParts(expiry: String): Pair<String, String> {
        val d = digitsOf(expiry)
        return when {
            d.length >= 6 -> d.take(2) to d.substring(2, 4)
            d.length >= 4 -> d.take(2) to d.drop(2)
            else -> d to ""
        }
    }

    fun all(ctx: Context): List<Card> = runCatching {
        val arr = JSONArray(sp(ctx).getString("cards", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Card(
                o.optString("id"), o.optString("bank"), o.optString("label"), o.optString("number"),
                o.optString("holder"), o.optString("expiry"), o.optString("cvv"),
            )
        }
    }.getOrDefault(emptyList())

    fun save(ctx: Context, list: List<Card>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().put("id", c.id).put("bank", c.bank).put("label", c.label).put("number", c.number)
                    .put("holder", c.holder).put("expiry", c.expiry).put("cvv", c.cvv),
            )
        }
        sp(ctx).edit().putString("cards", arr.toString()).apply()
    }

    fun upsert(ctx: Context, card: Card) { save(ctx, all(ctx).filter { it.id != card.id } + card) }

    fun remove(ctx: Context, id: String) { save(ctx, all(ctx).filter { it.id != id }) }

    /** Включён ли наш сервис автозаполнения в системных настройках. */
    fun autofillEnabled(ctx: Context): Boolean {
        val current = runCatching { android.provider.Settings.Secure.getString(ctx.contentResolver, "autofill_service") }.getOrNull()
        return current != null && current.contains("CardsAutofillService")
    }
}
