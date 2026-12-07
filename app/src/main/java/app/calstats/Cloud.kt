package app.calstats

import android.content.Context
import android.os.Build
import app.calstats.work.WorkStore
import app.calstats.work.Workspace
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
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
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.GZIPOutputStream

/**
 * Аккаунт на zritm.ru: вход, регистрация и синхронизация данных с сервером
 * (оттуда же их видно в веб-кабинете zritm.ru/app).
 */
object Cloud {
    const val SITE = "https://zritm.ru"
    private const val API = "$SITE/api/index.php?r="
    private val json = Json { ignoreUnknownKeys = true }

    /** Токен хранится отдельно и не попадает в резервные копии. */
    private fun sp(ctx: Context) = ctx.getSharedPreferences("cloud", Context.MODE_PRIVATE)
    fun token(ctx: Context): String? = sp(ctx).getString("token", null)
    fun email(ctx: Context): String = sp(ctx).getString("email", "").orEmpty()
    fun name(ctx: Context): String = sp(ctx).getString("name", "").orEmpty()
    fun loggedIn(ctx: Context) = token(ctx) != null
    fun version(ctx: Context) = sp(ctx).getInt("version", 0)
    fun lastSync(ctx: Context) = sp(ctx).getLong("last", 0)
    fun dirty(ctx: Context) = sp(ctx).getBoolean("dirty", true)
    fun clearDirty(ctx: Context) = sp(ctx).edit().putBoolean("dirty", false).apply()
    fun markDirty(ctx: Context) { if (loggedIn(ctx) && isCloud(ctx)) sp(ctx).edit().putBoolean("dirty", true).apply() }
    fun auto(ctx: Context) = sp(ctx).getBoolean("auto", true)
    fun setAuto(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("auto", v).apply()
    fun lastError(ctx: Context): String? = sp(ctx).getString("err", null)
    /** Где хранятся данные: local — только на телефоне (по умолчанию), cloud — ещё и на сервере. */
    fun storage(ctx: Context): String = sp(ctx).getString("storage", "local") ?: "local"
    fun isCloud(ctx: Context) = storage(ctx) == "cloud"
    internal fun saveStorage(ctx: Context, mode: String) = sp(ctx).edit().putString("storage", if (mode == "cloud") "cloud" else "local").apply()
    private fun setError(ctx: Context, e: String?) = sp(ctx).edit().putString("err", e).apply()

    class ApiError(val code: Int, msg: String) : Exception(msg)

    private val device: String get() = (Build.MANUFACTURER.replaceFirstChar { it.uppercase() } + " " + Build.MODEL).trim()

    internal fun request(ctx: Context, route: String, body: String? = null, gzip: Boolean = false): JsonObject {
        val c = URL(API + route).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 60_000
            c.setRequestProperty("User-Agent", Net.UA)
            c.setRequestProperty("Accept", "application/json")
            token(ctx)?.let { c.setRequestProperty("Authorization", "Bearer $it"); c.setRequestProperty("X-Auth-Token", it) }
            if (body != null) {
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                val bytes = body.toByteArray(Charsets.UTF_8).let { b ->
                    if (!gzip) b else ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
                }
                if (gzip) c.setRequestProperty("Content-Encoding", "gzip")
                c.setFixedLengthStreamingMode(bytes.size)
                c.outputStream.use { it.write(bytes) }
            }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: throw ApiError(code, if (code == 404) "Сервер ещё не готов (сайт не выложен)" else "Сервер ответил неожиданно ($code)")
            if (code == 401 && route != "login") sp(ctx).edit().remove("token").apply()
            if (code !in 200..299 && code != 409) throw ApiError(code, o.str("error") ?: "Ошибка $code")
            return o
        } finally { c.disconnect() }
    }

    private fun JsonObject.str(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.long(k: String) = (this[k] as? JsonPrimitive)?.longOrNull

    private fun body(vararg p: Pair<String, String>) = buildJsonObject { p.forEach { (k, v) -> put(k, v) } }.toString()

    /** Вход или регистрация. Возвращает версию данных на сервере (0 — данных нет). */
    fun login(ctx: Context, email: String, password: String, name: String?, register: Boolean, storage: String = "local"): Int {
        val o = request(ctx, if (register) "register" else "login",
            body("email" to email.trim(), "password" to password, "name" to (name ?: ""), "device" to device, "storage" to storage))
        val u = o["user"]?.jsonObject
        sp(ctx).edit().putString("token", o.str("token")).putString("email", u?.str("email") ?: email)
            .putString("name", u?.str("name") ?: name.orEmpty()).putInt("version", 0).putBoolean("dirty", true).apply()
        setError(ctx, null)
        // Где хранить — как выбрано при регистрации (или ранее на сервере)
        runCatching { request(ctx, "me")["user"]?.jsonObject?.str("storage")?.let { saveStorage(ctx, it) } }
        return (o["data"] as? JsonObject)?.int("version") ?: 0
    }

    /** Сменить место хранения. «Только на телефоне» удаляет копию на сервере. */
    fun setStorage(ctx: Context, mode: String) {
        val o = request(ctx, "storage", body("mode" to mode))
        saveStorage(ctx, o.str("storage") ?: mode)
        if (mode == "cloud") sp(ctx).edit().putInt("version", 0).putBoolean("dirty", true).apply()
    }

    fun logout(ctx: Context) {
        runCatching { request(ctx, "logout", "{}") }
        sp(ctx).edit().remove("token").putInt("version", 0).apply()
    }

    sealed interface Result {
        data class Pushed(val version: Int) : Result
        data class Pulled(val w: Workspace) : Result
        object Same : Result
        /** И на телефоне, и на сервере есть новые изменения — спросить, что оставить. */
        data class Conflict(val serverDevice: String, val serverUpdated: Long) : Result
    }

    /**
     * Синхронизация: если на сервере новее, а на телефоне ничего не менялось — забираем с сервера;
     * если менялось только на телефоне — отправляем; если и там и там — конфликт.
     */
    fun sync(ctx: Context, w: Workspace, extras: () -> JsonObject, force: Force = Force.NONE): Result {
        val me = request(ctx, "me")
        (me["user"] as? JsonObject)?.str("storage")?.let { saveStorage(ctx, it) }
        // Только на телефоне — ничего не отправляем и не забираем
        if (!isCloud(ctx)) { clearDirty(ctx); setError(ctx, null); return Result.Same }
        val server = (me["data"] as? JsonObject)?.int("version") ?: 0
        val local = version(ctx)
        val changed = dirty(ctx)
        val r = when {
            force == Force.PULL || (server > local && !changed && server > 0) -> pull(ctx)?.let { Result.Pulled(it) } ?: Result.Same
            server > local && changed && force != Force.PUSH && local > 0 ->
                Result.Conflict((me["data"] as JsonObject).str("device").orEmpty(), (me["data"] as JsonObject).long("updated") ?: 0)
            server > local && changed && force != Force.PUSH && local == 0 && server > 0 ->
                // первый вход на этом телефоне, а на сервере уже есть данные
                Result.Conflict((me["data"] as JsonObject).str("device").orEmpty(), (me["data"] as JsonObject).long("updated") ?: 0)
            changed || force == Force.PUSH -> Result.Pushed(push(ctx, w, extras(), server))
            else -> Result.Same
        }
        sp(ctx).edit().putLong("last", System.currentTimeMillis()).apply()
        setError(ctx, null)
        return r
    }

    enum class Force { NONE, PUSH, PULL }

    private fun push(ctx: Context, w: Workspace, extras: JsonObject, base: Int): Int {
        val ws = WorkStore.json.encodeToString(Workspace.serializer(), w)
        val data = buildString {
            append("{\"workspace\":").append(ws)
            extras.forEach { (k, v) -> append(",\"").append(k).append("\":").append(v.toString()) }
            append('}')
        }
        val body = "{\"base\":$base,\"force\":true,\"device\":" + JsonPrimitive(device) + ",\"data\":" + data + "}"
        val o = request(ctx, "push", body, gzip = true)
        val v = o.int("version") ?: base
        sp(ctx).edit().putInt("version", v).putBoolean("dirty", false).apply()
        return v
    }

    private fun pull(ctx: Context): Workspace? {
        val o = request(ctx, "pull")
        val v = o.int("version") ?: 0
        val data = o["data"] as? JsonObject ?: return null
        val ws = data["workspace"] ?: return null
        val w = WorkStore.json.decodeFromJsonElement(Workspace.serializer(), ws)
        // Посылки живут отдельно
        (data["parcels"] as? JsonArray)?.let { arr ->
            runCatching { Parcels.save(ctx, WorkStore.json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(Parcel.serializer()), arr)) }
        }
        sp(ctx).edit().putInt("version", v).putBoolean("dirty", false).apply()
        return w
    }

    fun fail(ctx: Context, e: Throwable) = setError(ctx, e.message ?: e.javaClass.simpleName)

    /** Дополнительно для веб-кабинета: события календаря, названия направлений, посылки, дни рождения. */
    fun extras(ctx: Context, events: List<EventInstance>, calendars: List<CalendarInfo>, dirName: (Int) -> String?, birthdays: List<Birthday>, ui: JsonObject? = null): JsonObject {
        val cal = calendars.associateBy { it.id }
        return buildJsonObject {
            ui?.let { put("ui", it) }
            put("app", buildJsonObject { put("build", runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode }.getOrDefault(0L)); put("at", System.currentTimeMillis()) })
            put("events", buildJsonArray {
                events.forEach { e ->
                    add(buildJsonObject {
                        put("t", e.title); put("b", e.begin); put("e", e.end); put("a", e.allDay); put("c", e.color)
                        put("cal", cal[e.calendarId]?.name ?: "")
                    })
                }
            })
            put("directions", buildJsonObject { events.map { it.color }.distinct().forEach { c -> dirName(c)?.let { put(c.toString(), it) } } })
            put("parcels", WorkStore.json.encodeToJsonElement(kotlinx.serialization.builtins.ListSerializer(Parcel.serializer()), Parcels.list(ctx)))
            put("birthdays", buildJsonArray {
                birthdays.forEach { b -> add(buildJsonObject { put("name", b.name); put("md", "%02d-%02d".format(b.day.monthValue, b.day.dayOfMonth)); b.year?.let { put("year", it) } }) }
            })
        }
    }
}
