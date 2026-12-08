package app.calstats

import android.content.Context
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Связь с разработчиком через zritm.ru: окно «приложение бесплатное» с благодарностью,
 * сообщения администратора всем пользователям и чат обратной связи.
 * Все вызовы — сетевые, только из фонового потока.
 */
object Account {
    data class Info(val phone: String, val text: String)
    data class News(val id: Int, val title: String, val body: String, val at: Long, val read: Boolean, val kind: String = "news")
    data class Msg(val id: Int, val fromDev: Boolean, val text: String, val at: Long)
    data class Inbox(val news: Int, val chat: Int, val adminChat: Int, val thanks: Int)

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull ?: false
    private fun JsonObject.items() = (this["items"] as? JsonArray).orEmpty().map { it.jsonObject }

    private fun sp(ctx: Context) = ctx.getSharedPreferences("account", Context.MODE_PRIVATE)

    fun info(ctx: Context): Info = Cloud.request(ctx, "info").let { Info(it.s("phone"), it.s("text")) }.also {
        sp(ctx).edit().putString("phone", it.phone).putString("text", it.text).apply()
    }
    fun cachedInfo(ctx: Context): Info? = sp(ctx).getString("text", null)?.let { Info(sp(ctx).getString("phone", "").orEmpty(), it) }

    fun thanks(ctx: Context, amount: Int?, note: String) {
        Cloud.request(ctx, "thanks", buildJsonObject { amount?.let { put("amount", it) }; put("note", note) }.toString())
        sp(ctx).edit().putLong("thanked", System.currentTimeMillis()).apply()
    }
    fun thanked(ctx: Context) = sp(ctx).getLong("thanked", 0L)

    /** Окно «приложение бесплатное» показываем один раз после регистрации. */
    fun infoShown(ctx: Context) = sp(ctx).getBoolean("info_shown", false)
    fun setInfoShown(ctx: Context) = sp(ctx).edit().putBoolean("info_shown", true).apply()

    fun news(ctx: Context): List<News> = Cloud.request(ctx, "news").items().map { News(it.i("id"), it.s("title"), it.s("body"), it.l("at"), it.b("read"), it.s("kind").ifBlank { "news" }) }
    fun markRead(ctx: Context, ids: List<Int>) {
        if (ids.isEmpty()) return
        Cloud.request(ctx, "news", buildJsonObject { put("read", buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } }) }.toString())
    }

    fun chat(ctx: Context): List<Msg> = parseChat(Cloud.request(ctx, "chat"))
    fun send(ctx: Context, text: String): List<Msg> = parseChat(Cloud.request(ctx, "chat", buildJsonObject { put("text", text) }.toString()))
    private fun parseChat(o: JsonObject) = o.items().map { Msg(it.i("id"), it.b("admin"), it.s("text"), it.l("at")) }

    fun inbox(ctx: Context): Inbox = Cloud.request(ctx, "inbox").let {
        (it["storage"] as? JsonPrimitive)?.contentOrNull?.let { m -> Cloud.saveStorage(ctx, m) }
        Inbox(it.i("news"), it.i("chat"), it.i("adminChat"), it.i("thanks"))
    }
}
