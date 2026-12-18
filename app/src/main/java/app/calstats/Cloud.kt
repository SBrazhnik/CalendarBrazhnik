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
    internal val json = Json { ignoreUnknownKeys = true }

    /** Токен хранится отдельно и не попадает в резервные копии. */
    private fun sp(ctx: Context) = ctx.getSharedPreferences("cloud", Context.MODE_PRIVATE)
    fun token(ctx: Context): String? {
        val raw = sp(ctx).getString("token", null) ?: return null
        if (!SecretBox.isEncrypted(raw)) {
            // старый токен — сразу сохраняем зашифрованным
            runCatching { sp(ctx).edit().putString("token", SecretBox.encrypt(raw)).apply() }
            return raw
        }
        return SecretBox.decrypt(raw)
    }
    fun email(ctx: Context): String = sp(ctx).getString("email", "").orEmpty()
    fun name(ctx: Context): String = sp(ctx).getString("name", "").orEmpty()
    fun phone(ctx: Context): String = sp(ctx).getString("phone", "").orEmpty()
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
            // Если сервер вдруг добавил перед JSON предупреждение PHP — берём JSON с первой «{»
            val o = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
                ?: runCatching { json.parseToJsonElement(text.substring(text.indexOf('{'))).jsonObject }.getOrNull()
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
            body("email" to email.trim(), "password" to password, "name" to (name ?: ""), "device" to device, "storage" to storage, "twofa" to "1"))
        if (o.str("token") == null) o.str("ticket")?.let { throw NeedCode(it, o.str("email") ?: email, if (register) "reg" else "login") }
        return finishLogin(ctx, o, email, name)
    }

    /** Нужен код из письма (вход, подтверждение регистрации или сброс пароля). */
    class NeedCode(val ticket: String, val email: String, val mode: String) : Exception("Введите код из письма")

    /** Второй шаг: код из письма → вход. Для сброса пароля передаётся новый пароль. */
    fun verify(ctx: Context, ticket: String, code: String, newPassword: String? = null): Int {
        val o = request(ctx, "verify", buildJsonObject {
            put("ticket", ticket); put("code", code.filter(Char::isDigit)); put("device", device)
            if (newPassword != null) put("password", newPassword)
        }.toString())
        return finishLogin(ctx, o, o["user"]?.jsonObject?.str("email").orEmpty(), null)
    }

    fun resend(ctx: Context, ticket: String) { request(ctx, "resend", body("ticket" to ticket)) }

    /** Забыли пароль: письмо с кодом. */
    fun reset(ctx: Context, email: String): NeedCode {
        val o = request(ctx, "reset", body("email" to email.trim(), "device" to device))
        return NeedCode(o.str("ticket") ?: throw ApiError(500, "Сервер не выдал код"), o.str("email") ?: email, "reset")
    }

    private fun finishLogin(ctx: Context, o: JsonObject, email: String, name: String?): Int {
        if (o.str("token") == null) throw ApiError(500, "Сервер не выдал вход")
        val t = o.str("token")
        val u = o["user"]?.jsonObject
        val incomingEmail = u?.str("email") ?: email
        if (PrivateCloud.owner(ctx).isNotBlank() && !PrivateCloud.owner(ctx).equals(incomingEmail, true)) PrivateCloud.forget(ctx)
        CloudFiles.reset(ctx); baseFile(ctx).delete()
        val e = sp(ctx).edit().putString("email", u?.str("email") ?: email)
            .putString("name", u?.str("name") ?: name.orEmpty()).putString("phone", u?.str("phone") ?: "")
            .putInt("version", 0).putBoolean("dirty", true)
        if (t != null) e.putString("token", SecretBox.encrypt(t)) else e.remove("token")
        e.apply()
        setError(ctx, null)
        // Где хранить — как выбрано при регистрации (или ранее на сервере)
        runCatching {
            val me = request(ctx, "me")["user"]?.jsonObject
            me?.str("storage")?.let { saveStorage(ctx, it) }
            me?.str("phone")?.let { sp(ctx).edit().putString("phone", it).apply() }
        }
        return (o["data"] as? JsonObject)?.int("version") ?: 0
    }

    /** Сохранить телефон в аккаунте (для поиска и приглашений в совместные проекты). */
    fun setPhone(ctx: Context, phone: String): String {
        val o = request(ctx, "phone_set", buildJsonObject { put("phone", phone) }.toString())
        val p = o.str("phone") ?: ""
        sp(ctx).edit().putString("phone", p).apply()
        return p
    }

    /** Сменить место хранения. «Только на телефоне» удаляет копию на сервере. */
    fun setStorage(ctx: Context, mode: String) {
        val o = request(ctx, "storage", body("mode" to mode))
        saveStorage(ctx, o.str("storage") ?: mode)
        if (mode == "cloud") sp(ctx).edit().putInt("version", 0).putBoolean("dirty", true).apply()
        CloudFiles.reset(ctx); baseFile(ctx).delete()
    }

    fun logout(ctx: Context) {
        runCatching { request(ctx, "logout", "{}") }
        sp(ctx).edit().remove("token").putInt("version", 0).apply()
        PrivateCloud.forget(ctx)
        CloudFiles.reset(ctx); baseFile(ctx).delete()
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
    fun sync(ctx: Context, w: Workspace, extras: () -> JsonObject, force: Force = Force.NONE, forceFileUpload: Boolean = false, allowPrivateOff: Boolean = false): Result {
        val me = request(ctx, "me")
        (me["user"] as? JsonObject)?.str("storage")?.let { saveStorage(ctx, it) }
        // Только на телефоне — ничего не отправляем и не забираем
        if (!isCloud(ctx)) { clearDirty(ctx); setError(ctx, null); return Result.Same }
        val remotePrivate = (me["user"] as? JsonObject)?.int("e2ee") == 1
        if (remotePrivate && !PrivateCloud.isOn(ctx) && !allowPrivateOff) throw PrivateCloud.Locked()
        (me["user"] as? JsonObject)?.let { u -> sp(ctx).edit().putLong("used", u.long("used") ?: 0).putLong("quota", u.long("quota") ?: -1).apply() }
        var server = (me["data"] as? JsonObject)?.int("version") ?: 0
        val local = version(ctx)
        val changed = dirty(ctx)
        val base = loadBase(ctx)
        var result: Result = Result.Same
        when {
            force == Force.PULL || (server > local && !changed && server > 0) -> result = pull(ctx)?.let { Result.Pulled(it) } ?: Result.Same
            // И на телефоне, и на сайте есть изменения: сливаем по записям (нужна точка отсчёта — прошлая синхронизация)
            server > local && changed && force != Force.PUSH && base != null -> {
                val mine = WorkStore.json.encodeToJsonElement(Workspace.serializer(), w)
                for (attempt in 1..3) {
                    val remote = pullRaw(ctx) ?: break
                    val merged = JsonMerge.merge(base, mine, remote.second) ?: remote.second
                    val mw = WorkStore.json.decodeFromJsonElement(Workspace.serializer(), merged)
                    val v = runCatching { push(ctx, mw, extras(), remote.first) }
                    if (v.isSuccess) { result = Result.Pulled(mw); break }
                    val e = v.exceptionOrNull()
                    if (e !is ApiError || e.code != 409 || attempt == 3) throw e!!
                }
            }
            server > local && changed && force != Force.PUSH ->
                // первый вход на этом телефоне, а на сервере уже есть данные — спросить, что оставить
                result = Result.Conflict((me["data"] as JsonObject).str("device").orEmpty(), (me["data"] as JsonObject).long("updated") ?: 0)
            changed || force == Force.PUSH -> {
                val v = runCatching { push(ctx, w, extras(), if (force == Force.PUSH) server else local, force == Force.PUSH) }
                val e = v.exceptionOrNull()
                // На сервере успели поменять — в следующий раз сольём
                if (e is ApiError && e.code == 409) return sync(ctx, w, extras, force, forceFileUpload, allowPrivateOff)
                if (e != null) throw e
                result = Result.Pushed(v.getOrThrow())
            }
        }
        sp(ctx).edit().putLong("last", System.currentTimeMillis()).apply()
        setError(ctx, null)
        // Фото и файлы — после данных
        runCatching { CloudFiles.sync(ctx, forceUploadAll = forceFileUpload) }.onFailure { setError(ctx, it.message) }
        return result
    }

    /** Флаг приватного облака по данным аккаунта (без скачивания самих данных). */
    fun remotePrivate(ctx: Context): Boolean {
        val me = request(ctx, "me")
        return (me["user"] as? JsonObject)?.int("e2ee") == 1
    }

    /** Проверить пароль приватного облака на текущей серверной версии. */
    fun verifyPrivate(ctx: Context, password: String): Boolean = runCatching {
        val o = request(ctx, "pull")
        val data = o["data"] as? JsonObject ?: return@runCatching false
        PrivateCloud.openWithPassword(data, password) != null
    }.getOrDefault(false)

    fun used(ctx: Context) = sp(ctx).getLong("used", 0)
    /** -1 — без лимита. */
    fun quota(ctx: Context) = sp(ctx).getLong("quota", -1)

    /** Точка отсчёта для слияния — данные на момент прошлой синхронизации. Не уходит в резервные копии. */
    private fun baseFile(ctx: Context) = java.io.File(ctx.filesDir, "cloud_base.json")
    private fun loadBase(ctx: Context): JsonElement? = runCatching {
        val raw = baseFile(ctx).readText()
        val text = if (SecretBox.isEncrypted(raw)) SecretBox.decrypt(raw) ?: return@runCatching null else raw
        if (!SecretBox.isEncrypted(raw)) runCatching { baseFile(ctx).writeText(SecretBox.encrypt(raw)) }
        json.parseToJsonElement(text)
    }.getOrNull()
    private fun saveBase(ctx: Context, w: Workspace) = runCatching {
        baseFile(ctx).writeText(SecretBox.encrypt(WorkStore.json.encodeToString(Workspace.serializer(), w)))
    }

    enum class Force { NONE, PUSH, PULL }

    private fun push(ctx: Context, w: Workspace, extras: JsonObject, base: Int, force: Boolean = false): Int {
        val ws = WorkStore.json.encodeToString(Workspace.serializer(), w)
        val data = buildString {
            append("{\"workspace\":").append(ws)
            extras.forEach { (k, v) -> append(",\"").append(k).append("\":").append(v.toString()) }
            append('}')
        }
        val dataForSend = if (PrivateCloud.isOn(ctx)) PrivateCloud.sealData(ctx, data).toString() else data
        val body = "{\"base\":$base,\"force\":$force,\"device\":" + JsonPrimitive(device) + ",\"data\":" + dataForSend + "}"
        val o = request(ctx, "push", body, gzip = true)
        if (o["conflict"] != null) throw ApiError(409, "На сервере есть новые изменения")
        val v = o.int("version") ?: base
        sp(ctx).edit().putInt("version", v).putBoolean("dirty", false).apply()
        saveBase(ctx, w)
        return v
    }

    /** Версия и данные с сервера без применения. */
    private fun pullRaw(ctx: Context): Pair<Int, JsonElement>? {
        val o = request(ctx, "pull")
        val data = (o["data"] as? JsonObject)?.let { PrivateCloud.openData(ctx, it) } ?: return null
        return (o.int("version") ?: 0) to (data["workspace"] ?: return null)
    }

    private fun pull(ctx: Context): Workspace? {
        val o = request(ctx, "pull")
        val v = o.int("version") ?: 0
        val raw = o["data"] as? JsonObject ?: return null
        val data = PrivateCloud.openData(ctx, raw)
        val ws = data["workspace"] ?: return null
        val w = WorkStore.json.decodeFromJsonElement(Workspace.serializer(), ws)
        // Посылки живут отдельно
        (data["parcels"] as? JsonArray)?.let { arr ->
            runCatching { Parcels.save(ctx, WorkStore.json.decodeFromJsonElement(kotlinx.serialization.builtins.ListSerializer(Parcel.serializer()), arr)) }
        }
        sp(ctx).edit().putInt("version", v).putBoolean("dirty", false).apply()
        saveBase(ctx, w)
        return w
    }

    /** Устройство, где выполнен вход в аккаунт. */
    data class Session(val id: String, val device: String, val created: Long, val used: Long, val current: Boolean)

    fun sessions(ctx: Context): List<Session> {
        val o = request(ctx, "sessions")
        return (o["items"] as? JsonArray).orEmpty().mapNotNull { e ->
            val i = e as? JsonObject ?: return@mapNotNull null
            Session(
                id = i.str("id").orEmpty(),
                device = i.str("device").orEmpty(),
                created = i.long("created") ?: 0L,
                used = i.long("used") ?: 0L,
                current = (i["current"] as? JsonPrimitive)?.booleanOrNull == true,
            )
        }
    }

    /** Отозвать устройство. Если это текущее — вход на телефоне тоже сбрасывается. */
    fun revokeSession(ctx: Context, id: String): Boolean {
        val o = request(ctx, "session_revoke", body("id" to id))
        val cur = (o["current"] as? JsonPrimitive)?.booleanOrNull == true
        if (cur) sp(ctx).edit().remove("token").putInt("version", 0).apply()
        return cur
    }

    fun revokeOtherSessions(ctx: Context) { request(ctx, "sessions_revoke_others", "{}") }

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
