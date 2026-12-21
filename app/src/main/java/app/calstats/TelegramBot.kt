package app.calstats

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Telegram-бот. Два режима:
 *  • общий бот (по умолчанию): один бот администратора на zritm.ru, пользователь только нажимает «Подключить» —
 *    сообщения идут через сервер, токен бота на телефоны не попадает;
 *  • свой бот (для опытных): личный токен от @BotFather, связь напрямую с Telegram.
 * Личный Telegram-бот. Пользователь создаёт бота у @BotFather, вставляет токен и нажимает «Старт» в боте.
 * Дальше приложение само шлёт в бот напоминания и сводку, а сообщения боту превращает в заметки, задачи и траты.
 * Токен хранится только на телефоне; сервер не нужен.
 */
class TelegramBot(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("telegram", Context.MODE_PRIVATE)

    data class State(
        val token: String,
        val botName: String,
        val chatId: Long,
        val daily: Boolean,
        val reminders: Boolean,
        val updates: Boolean,
        val inbox: Boolean,
        val shared: Boolean = false,
        val dedupDaily: Boolean = true,
    ) {
        val hasToken get() = token.isNotBlank() || shared
        val connected get() = hasToken && chatId != 0L
    }

    fun state() = State(
        run {
            val raw = prefs.getString("token", "").orEmpty()
            if (raw.isNotEmpty() && !SecretBox.isEncrypted(raw)) {
                runCatching { prefs.edit().putString("token", SecretBox.encrypt(raw)).apply() }
            }
            SecretBox.read(raw) ?: ""
        },
        prefs.getString("bot", "").orEmpty(),
        prefs.getLong("chat", 0),
        prefs.getBoolean("daily", true),
        prefs.getBoolean("reminders", true),
        prefs.getBoolean("updates", true),
        prefs.getBoolean("inbox", true),
        prefs.getBoolean("shared", false),
        prefs.getBoolean("dedup_daily", true),
    )
    private val app = ctx.applicationContext
    private val shared get() = prefs.getBoolean("shared", false)

    // ---------- общий бот через zritm.ru ----------
    /** Имя общего бота на сервере (пусто — не настроен). */
    suspend fun sharedBot(): String = withContext(Dispatchers.IO) {
        runCatching { (Cloud.request(app, "info")["tg_bot"] as? JsonPrimitive)?.content.orEmpty() }.getOrDefault("")
    }

    /** Ссылка «Старт» с одноразовым кодом: открыть в Telegram — и чат привяжется к аккаунту. */
    /** Запасной путь: 8-значный код, который пользователь сам отправляет боту. Возвращает (бот, код). */
    suspend fun sharedPin(): Pair<String, String> = withContext(Dispatchers.IO) {
        val o = Cloud.request(app, "tg_link")
        val bot = (o["bot"] as? JsonPrimitive)?.content.orEmpty()
        prefs.edit().putString("bot", bot).apply()
        bot to ((o["pin"] as? JsonPrimitive)?.content ?: throw IllegalStateException("Сервер не выдал код — обновите сайт"))
    }

    suspend fun sharedLink(): String = withContext(Dispatchers.IO) {
        val o = Cloud.request(app, "tg_link")
        prefs.edit().putString("bot", (o["bot"] as? JsonPrimitive)?.content.orEmpty()).apply()
        (o["url"] as JsonPrimitive).content
    }

    /** Проверить, нажал ли пользователь «Старт»; если да — включить общий режим и прислать меню. */
    suspend fun sharedCheck(): Boolean = withContext(Dispatchers.IO) {
        val o = runCatching { Cloud.request(app, "tg_status") }.getOrNull() ?: return@withContext false
        if ((o["linked"] as? JsonPrimitive)?.content != "true") return@withContext false
        val wasLinked = shared && prefs.getLong("chat", 0) != 0L
        prefs.edit().putBoolean("shared", true).remove("token").putString("bot", (o["bot"] as? JsonPrimitive)?.content.orEmpty())
            .putLong("chat", (o["chat"] as? JsonPrimitive)?.longOrNull ?: 1L).remove("offset").apply()
        if (!wasLinked) send("✅ Готово! Меню — кнопки внизу и «/» слева.\n\n" + BotBrain.HELP, keyboard = true)
        true
    }

    /** Администратор: сделать свой бот общим для всех (токен уходит только на сервер). */
    suspend fun shareOwnBot(): String = withContext(Dispatchers.IO) {
        val st = state()
        val cmds = BotBrain.COMMANDS.joinToString(",", "[", "]") { (c, d) -> """{"command":"$c","description":"$d"}""" }
        val o = Cloud.request(app, "tg_setup", kotlinx.serialization.json.buildJsonObject {
            put("token", JsonPrimitive(st.token)); put("chat", JsonPrimitive(st.chatId)); put("commands", JsonPrimitive(cmds))
        }.toString())
        val bot = (o["bot"] as? JsonPrimitive)?.content.orEmpty()
        // Сам администратор тоже переходит на общий режим: тот же бот, тот же чат
        prefs.edit().putBoolean("shared", true).remove("token").putString("bot", bot).remove("offset").apply()
        bot
    }

    fun setFlag(key: String, on: Boolean) = prefs.edit().putBoolean(key, on).apply()

    fun disconnect() {
        if (shared) runCatching { Thread { runCatching { Cloud.request(app, "tg_unlink", "{}") } }.start() }
        prefs.edit().remove("token").remove("bot").remove("chat").remove("offset").remove("shared").apply()
    }

    /** Проверить токен; вернёт имя бота (@username). */
    suspend fun connect(token: String): String = withContext(Dispatchers.IO) {
        val t = token.trim()
        val me = call(t, "getMe")
        val r = me["result"] as? JsonObject ?: error("Неверный токен")
        val name = (r["username"] as? JsonPrimitive)?.content ?: error("Неверный токен")
        prefs.edit().putString("token", SecretBox.encrypt(t)).putString("bot", name).remove("chat").remove("offset").apply()
        name
    }

    /** Найти чат: пользователь должен нажать «Старт» (или написать боту что угодно). */
    suspend fun findChat(): Boolean = withContext(Dispatchers.IO) {
        val st = state()
        val ups = updates(st.token, prefs.getLong("offset", 0))
        val chat = ups.lastOrNull { it.chatId != 0L }?.chatId ?: return@withContext false
        prefs.edit().putLong("chat", chat).putLong("offset", ups.last().id + 1).apply()
        setupMenu()
        send("✅ «Зелёный ритм» подключён. Сюда будут приходить напоминания и сводка.\n\n" + BotBrain.HELP, keyboard = true)
        true
    }

    /** Диагностика: последняя ошибка и время последнего ответа. */
    fun lastError(): String? = prefs.getString("err", null)
    fun lastOk(): Long = prefs.getLong("ok_at", 0)
    private fun err(e: Throwable?) { if (e == null) prefs.edit().remove("err").putLong("ok_at", System.currentTimeMillis()).apply() else prefs.edit().putString("err", e.message ?: e.javaClass.simpleName).apply() }

    /** Меню команд у кнопки «Меню» в Telegram. Заодно снимаем вебхук: с ним Telegram не отдаёт сообщения приложению. */
    suspend fun setupMenu() = withContext(Dispatchers.IO) {
        val st = state()
        if (!st.hasToken || st.shared) return@withContext
        runCatching { post(st.token, "deleteWebhook", "drop_pending_updates=false") }.onFailure { err(it) }
        val cmds = BotBrain.COMMANDS.joinToString(",", "[", "]") { (c, d) -> """{"command":"$c","description":"$d"}""" }
        runCatching { post(st.token, "setMyCommands", "commands=" + URLEncoder.encode(cmds, "UTF-8")) }
    }

    /** Долгое ожидание сообщений (до timeout секунд): ответ приходит сразу, как пользователь написал. */
    suspend fun poll(timeout: Int): List<String> = withContext(Dispatchers.IO) {
        val st = state()
        if (!st.connected) return@withContext emptyList()
        if (st.shared) return@withContext sharedPoll(minOf(timeout, 20))
        val ups = try { updates(st.token, prefs.getLong("offset", 0), timeout).also { err(null) } } catch (e: Exception) {
            err(e)
            // 409: включён вебхук или бот опрашивает другое устройство/программа
            if (e.message?.contains("409") == true) runCatching { post(st.token, "deleteWebhook", "drop_pending_updates=false") }
            throw e
        }
        if (ups.isEmpty()) return@withContext emptyList()
        prefs.edit().putLong("offset", ups.last().id + 1).apply()
        ups.filter { it.chatId == st.chatId && it.text.isNotBlank() }.map { it.text }
    }

    /** Новые сообщения из чата пользователя. */
    suspend fun pull(): List<String> = withContext(Dispatchers.IO) {
        val st = state()
        if (!st.connected) return@withContext emptyList()
        if (st.shared) return@withContext sharedPoll(0)
        val ups = updates(st.token, prefs.getLong("offset", 0))
        if (ups.isEmpty()) return@withContext emptyList()
        prefs.edit().putLong("offset", ups.last().id + 1).apply()
        ups.filter { it.chatId == st.chatId && it.text.isNotBlank() }.map { it.text }
    }

    suspend fun send(text: String, keyboard: Boolean = false): Boolean = withContext(Dispatchers.IO) {
        val st = state()
        if (!st.connected) return@withContext false
        if (st.shared) return@withContext runCatching {
            Cloud.request(app, "tg_send", kotlinx.serialization.json.buildJsonObject {
                put("text", JsonPrimitive(text.take(4000))); if (keyboard) put("keyboard", JsonPrimitive(BotBrain.KEYBOARD))
            }.toString())
            err(null); true
        }.onFailure { err(it) }.getOrDefault(false)
        runCatching {
            val body = "chat_id=${st.chatId}&text=" + URLEncoder.encode(text.take(4000), "UTF-8") + "&disable_web_page_preview=true"
            try {
                post(st.token, "sendMessage", if (keyboard) body + "&reply_markup=" + URLEncoder.encode(BotBrain.KEYBOARD, "UTF-8") else body)
            } catch (e: Exception) {
                err(e)
                if (keyboard) post(st.token, "sendMessage", body) else throw e // без кнопок, но ответ дойдёт
            }
            err(null)
            true
        }.onFailure { err(it) }.getOrDefault(false)
    }

    /** «Печатает…» — пока бот готовит ответ. */
    suspend fun typing() = withContext(Dispatchers.IO) {
        val st = state()
        if (st.connected && st.shared) runCatching { Cloud.request(app, "tg_send", "{\"action\":\"typing\"}") }
        else if (st.connected) runCatching { post(st.token, "sendChatAction", "chat_id=${st.chatId}&action=typing") }
    }

    /** Сообщения из общего бота: сервер ждёт до timeout секунд. Если чат отвязали — выключаем общий режим. */
    private fun sharedPoll(timeout: Int): List<String> {
        val o = try { Cloud.request(app, "tg_poll&timeout=$timeout").also { err(null) } } catch (e: Exception) { err(e); throw e }
        if ((o["linked"] as? JsonPrimitive)?.content == "false") { prefs.edit().remove("chat").apply(); return emptyList() }
        return (o["items"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.content }.filter { it.isNotBlank() }
    }

    private data class Update(val id: Long, val chatId: Long, val text: String)

    private fun updates(token: String, offset: Long, timeout: Int = 0): List<Update> {
        val o = call(token, "getUpdates", "offset=$offset&timeout=$timeout&allowed_updates=%5B%22message%22%5D", readTimeout = (timeout + 15) * 1000)
        return (o["result"] as? JsonArray).orEmpty().mapNotNull { e ->
            val u = e.jsonObject
            val id = (u["update_id"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null
            val m = u["message"] as? JsonObject ?: return@mapNotNull Update(id, 0, "")
            val chat = ((m["chat"] as? JsonObject)?.get("id") as? JsonPrimitive)?.longOrNull ?: 0
            Update(id, chat, (m["text"] as? JsonPrimitive)?.content.orEmpty())
        }
    }

    private fun post(token: String, method: String, body: String): JsonObject {
        val c = URL("https://api.telegram.org/bot$token/$method").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000; c.readTimeout = 15_000
        c.requestMethod = "POST"; c.doOutput = true
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=utf-8")
        try {
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val ok = c.responseCode in 200..299
            val txt = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (!ok) error("Telegram ${c.responseCode}: " + Regex("\"description\":\"([^\"]*)").find(txt)?.groupValues?.get(1).orEmpty())
            return Json.parseToJsonElement(txt).jsonObject
        } finally { c.disconnect() }
    }

    private fun call(token: String, method: String, query: String = "", readTimeout: Int = 15_000): JsonObject {
        val c = URL("https://api.telegram.org/bot$token/$method" + if (query.isEmpty()) "" else "?$query").openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = readTimeout
        try {
            val ok = c.responseCode in 200..299
            val body = (if (ok) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (!ok) error(if (c.responseCode == 401 || c.responseCode == 404) "Неверный токен" else "Telegram ${c.responseCode}: " + Regex("\"description\":\"([^\"]*)").find(body)?.groupValues?.get(1).orEmpty())
            return Json.parseToJsonElement(body).jsonObject
        } finally {
            c.disconnect()
        }
    }

    enum class Kind { NOTE, TASK, EXPENSE }
    data class Command(val kind: Kind, val text: String, val amount: Long = 0)

    companion object {
        val HELP get() = BotBrain.HELP
        const val HELP_OLD = "Что можно прислать:\n" +
            "• задача Позвонить в банк — новая задача\n" +
            "• трата 350 кофе — расход в Финансы\n" +
            "• выпил 2 стакана воды, вес 82,5, настроение 4\n" +
            "• купить молоко, хлеб — в список покупок\n" +
            "• сделал зарядку — отметить привычку\n" +
            "• любой другой текст или ссылка — заметка"

        /** Разбор сообщения: «задача …», «трата 350 кофе», «/task …», иначе — заметка. */
        fun parseCommand(msg: String): Command {
            val t = msg.trim()
            val lower = t.lowercase()
            fun rest(prefix: String) = t.substring(prefix.length).trim().trimStart(':', '-', ' ').trim()
            listOf("/task", "задача", "задачу").firstOrNull { lower.startsWith(it) }?.let { p ->
                return Command(Kind.TASK, rest(p).ifBlank { t })
            }
            listOf("/note", "заметка").firstOrNull { lower.startsWith(it) }?.let { p ->
                return Command(Kind.NOTE, rest(p).ifBlank { t })
            }
            listOf("/spent", "трата", "расход", "потратил", "потратила").firstOrNull { lower.startsWith(it) }?.let { p ->
                val r = rest(p)
                val m = Regex("""^(\d+(?:[.,]\d{1,2})?)\s*(?:₽|р\.?|руб\.?)?\s*(.*)$""").find(r)
                if (m != null) {
                    val kop = (m.groupValues[1].replace(',', '.').toDouble() * 100).toLong()
                    return Command(Kind.EXPENSE, m.groupValues[2].trim(), kop)
                }
            }
            return Command(Kind.NOTE, t)
        }
    }
}
