package app.calstats

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Банковские карты для автозаполнения в браузере и платёжных формах.
 * Хранятся только на телефоне в зашифрованном виде (Android Keystore), не попадают в облако.
 */
object BankCards {
    data class Card(
        val id: String, val bank: String = "", val label: String = "", val number: String = "",
        val holder: String = "", val expiry: String = "",
    ) {
        val digits get() = digitsOf(number)
        val last4 get() = digits.takeLast(4)
        val title get() = listOf(bank, label).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { "Карта" }
    }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("bank_cards", Context.MODE_PRIVATE)

    fun digitsOf(s: String): String = s.filter { it.isDigit() }

    fun pretty(number: String): String = digitsOf(number).chunked(4).joinToString(" ")

    /** Срок прямо при вводе: «1135» → «11/35», «1» → «1», «112» → «11/2». */
    fun formatExpiryWhileTyping(input: String): String {
        val d = digitsOf(input).take(4)
        return if (d.length <= 2) d else d.take(2) + "/" + d.drop(2)
    }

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
        val raw = sp(ctx).getString("cards", "[]").orEmpty()
        val text = if (SecretBox.isEncrypted(raw)) SecretBox.decrypt(raw) ?: "[]" else raw
        if (raw.isNotEmpty() && !SecretBox.isEncrypted(raw)) {
            // старые карты — сразу шифруем
            runCatching { sp(ctx).edit().putString("cards", SecretBox.encrypt(text)).apply() }
        }
        val arr = JSONArray(text)
        val result = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Card(
                o.optString("id"), o.optString("bank"), o.optString("label"), o.optString("number"),
                o.optString("holder"), o.optString("expiry"),
            )
        }
        if ((0 until arr.length()).any { arr.getJSONObject(it).optString("cvv").isNotBlank() }) save(ctx, result)
        result
    }.getOrDefault(emptyList())

    fun save(ctx: Context, list: List<Card>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(
                JSONObject().put("id", c.id).put("bank", c.bank).put("label", c.label).put("number", c.number)
                    .put("holder", c.holder).put("expiry", c.expiry),
            )
        }
        sp(ctx).edit().putString("cards", SecretBox.encrypt(arr.toString())).apply()
    }

    fun upsert(ctx: Context, card: Card) { save(ctx, all(ctx).filter { it.id != card.id } + card) }

    fun remove(ctx: Context, id: String) { save(ctx, all(ctx).filter { it.id != id }) }

    /** JSON для резервной копии: без CVV/CVC, шифруется паролем копии на устройстве. */
    fun exportJson(ctx: Context): JSONArray = JSONArray().apply {
        all(ctx).forEach { c ->
            put(JSONObject().put("id", c.id).put("bank", c.bank).put("label", c.label).put("number", c.number)
                .put("holder", c.holder).put("expiry", c.expiry))
        }
    }

    fun restoreJson(ctx: Context, arr: JSONArray) {
        val list = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Card(o.optString("id"), o.optString("bank"), o.optString("label"), o.optString("number"),
                o.optString("holder"), o.optString("expiry"))
        }
        save(ctx, list)
    }

    /** Включён ли наш сервис автозаполнения в системных настройках. */
    fun autofillEnabled(ctx: Context): Boolean {
        val current = runCatching { android.provider.Settings.Secure.getString(ctx.contentResolver, "autofill_service") }.getOrNull()
        return current != null && current.contains("CardsAutofillService")
    }
}
