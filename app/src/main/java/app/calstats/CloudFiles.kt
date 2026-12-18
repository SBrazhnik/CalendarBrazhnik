package app.calstats

import android.content.Context
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Фото и файлы в облаке: документы, вложения заметок и записи совещаний, дневник, карты, чеки, аватар.
 * Сравнивает телефон, сервер и прошлую синхронизацию: новое — загружает/скачивает, удалённое — удаляет с другой стороны.
 * Книги не синхронизируются (большие).
 */
object CloudFiles {
    private val DIRS = listOf("docs", "cards", "notes", "receipts", "journal")
    private const val AVATAR = "avatar.jpg"
    private fun sp(ctx: Context) = ctx.getSharedPreferences("cloud_files", Context.MODE_PRIVATE)

    private fun localFiles(ctx: Context): Map<String, File> {
        val out = LinkedHashMap<String, File>()
        DIRS.forEach { d ->
            File(ctx.filesDir, d).walkTopDown().filter { it.isFile && it.length() > 0 && !it.name.startsWith(".") }.forEach { f ->
                out[f.relativeTo(ctx.filesDir).path.replace('\\', '/')] = f
            }
        }
        File(ctx.filesDir, AVATAR).takeIf { it.isFile }?.let { out[AVATAR] = it }
        return out
    }

    /** sha1 с кешем по размеру и времени изменения — чтобы не перечитывать все фото каждый раз. */
    private fun sha(ctx: Context, name: String, f: File): String {
        val key = "h:$name"
        val stamp = "${f.length()}:${f.lastModified()}:"
        sp(ctx).getString(key, null)?.takeIf { it.startsWith(stamp) }?.let { return it.removePrefix(stamp) }
        val plain = AtRestFiles.materialize(ctx, f)
        val h = try {
            if (PrivateCloud.isOn(ctx)) {
                PrivateCloud.fileDigest(ctx, plain)
            } else {
                val md = MessageDigest.getInstance("SHA-1")
                plain.inputStream().use { i -> val buf = ByteArray(64 * 1024); while (true) { val n = i.read(buf); if (n < 0) break; md.update(buf, 0, n) } }
                md.digest().joinToString("") { "%02x".format(it) }
            }
        } finally { if (plain != f) plain.delete() }
        sp(ctx).edit().putString(key, stamp + h).apply()
        return h
    }

    private fun manifest(ctx: Context): Map<String, String> = runCatching {
        Cloud.json.parseToJsonElement(sp(ctx).getString("m", "{}")!!).jsonObject.mapValues { (it.value as JsonPrimitive).content }
    }.getOrDefault(emptyMap())

    private fun saveManifest(ctx: Context, m: Map<String, String>) =
        sp(ctx).edit().putString("m", buildJsonObject { m.forEach { (k, v) -> put(k, v) } }.toString()).apply()

    private fun mime(n: String) = when (n.substringAfterLast('.').lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"; "png" -> "image/png"; "webp" -> "image/webp"; "pdf" -> "application/pdf"
        "m4a", "mp4" -> "audio/mp4"; "3gp" -> "audio/3gpp"; "txt" -> "text/plain"; else -> "application/octet-stream"
    }

    private fun url(route: String, name: String, extra: String = "") =
        URL(Cloud.SITE + "/api/index.php?r=$route&name=" + URLEncoder.encode(name, "UTF-8") + extra)

    private fun open(ctx: Context, u: URL): HttpURLConnection = (u.openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 120_000
        setRequestProperty("User-Agent", Net.UA)
        Cloud.token(ctx)?.let { setRequestProperty("Authorization", "Bearer $it"); setRequestProperty("X-Auth-Token", it) }
    }

    private fun upload(ctx: Context, name: String, f: File) {
        val plain = AtRestFiles.materialize(ctx, f)
        var c: HttpURLConnection? = null
        try {
            val private = PrivateCloud.isOn(ctx)
            if (private && plain.length() > 25L * 1024 * 1024 - 4096) {
                throw Cloud.ApiError(413, "Файл больше 25 МБ для приватного облака")
            }
            val bytes = if (private) plain.readBytes() else null
            val encrypted = bytes?.let { PrivateCloud.sealFile(ctx, it) }
            val digest = bytes?.let { PrivateCloud.digestBytes(ctx, it) }
            val extra = "&mime=" + URLEncoder.encode(mime(name), "UTF-8") + "&updated=" + f.lastModified() +
                (if (private && digest != null) "&plain_sha=$digest" else "")
            val conn = open(ctx, url("file", name, extra))
            c = conn
            conn.requestMethod = "POST"; conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/octet-stream")
            if (encrypted != null) {
                conn.setFixedLengthStreamingMode(encrypted.size)
                conn.outputStream.use { it.write(encrypted) }
            } else {
                conn.setFixedLengthStreamingMode(plain.length())
                conn.outputStream.use { o -> plain.inputStream().use { it.copyTo(o) } }
            }
            if (conn.responseCode !in 200..299) {
                val err = conn.errorStream?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
                val msg = runCatching { (Cloud.json.parseToJsonElement(err).jsonObject["error"] as JsonPrimitive).content }.getOrNull()
                throw Cloud.ApiError(conn.responseCode, msg ?: "Файл не загрузился (${conn.responseCode})")
            }
        } finally {
            c?.disconnect()
            if (plain != f) plain.delete()
        }
    }

    private fun download(ctx: Context, name: String, updated: Long) {
        val c = open(ctx, url("file", name))
        try {
            if (c.responseCode != 200) throw Cloud.ApiError(c.responseCode, "Файл не скачался (${c.responseCode})")
            val f = File(ctx.filesDir, name)
            f.parentFile?.mkdirs()
            if (PrivateCloud.isOn(ctx)) {
                val enc = c.inputStream.use { it.readBytes() }
                // файл мог быть загружен до включения приватного режима — тогда он открытый
                val plain = if (PrivateCloud.isFileEnvelope(enc)) {
                    PrivateCloud.openFile(ctx, enc) ?: throw Cloud.ApiError(500, "Файл не расшифровался приватным ключом")
                } else enc
                AtRestFiles.writeFromStream(ctx, f, plain.inputStream())
            } else {
                c.inputStream.use { i -> AtRestFiles.writeFromStream(ctx, f, i) }
            }
            if (updated > 0) f.setLastModified(updated)
        } finally { c.disconnect() }
    }

    /** Забыть прошлую синхронизацию файлов (смена аккаунта или места хранения). */
    fun reset(ctx: Context) = sp(ctx).edit().clear().apply()

    fun sync(ctx: Context, forceUploadAll: Boolean = false) {
        if (!Cloud.loggedIn(ctx) || !Cloud.isCloud(ctx)) return
        val o = Cloud.request(ctx, "files")
        val remote = (o["items"] as? JsonArray).orEmpty().map { it.jsonObject }.associate {
            (it["name"] as JsonPrimitive).content to (((it["sha"] as? JsonPrimitive)?.contentOrNull.orEmpty()) to ((it["updated"] as? JsonPrimitive)?.longOrNull ?: 0L))
        }
        val local = localFiles(ctx)
        // На сервере пусто (например, хранение переключали «только на телефоне») — ничего у себя не удаляем, просто загружаем
        val was = if (remote.isEmpty()) emptyMap() else manifest(ctx)
        val now = HashMap<String, String>()
        val delRemote = ArrayList<String>()
        var quotaError: String? = null
        (local.keys + remote.keys).toSortedSet().forEach { n ->
            val lf = local[n]; val r = remote[n]; val m = was[n]
            try {
                when {
                    lf != null && r == null -> if (m != null) lf.delete() else if (quotaError == null) { upload(ctx, n, lf); now[n] = sha(ctx, n, lf) }
                    lf == null && r != null -> if (m != null) delRemote += n else { download(ctx, n, r.second); now[n] = r.first }
                    lf != null && r != null -> {
                        val ls = sha(ctx, n, lf)
                        when {
                            ls == r.first -> now[n] = ls
                            m == ls || (!forceUploadAll && m != r.first && r.second > lf.lastModified()) -> { download(ctx, n, r.second); now[n] = r.first }
                            quotaError == null -> { upload(ctx, n, lf); now[n] = ls }
                            else -> now[n] = m ?: ls
                        }
                    }
                }
            } catch (e: Cloud.ApiError) {
                if (e.code == 413) quotaError = e.message else if (e.code != 400) throw e
            }
        }
        if (delRemote.isNotEmpty()) Cloud.request(ctx, "file_del", buildJsonObject { put("names", buildJsonArray { delRemote.forEach { add(JsonPrimitive(it)) } }) }.toString())
        saveManifest(ctx, now)
        quotaError?.let { throw Cloud.ApiError(413, it) }
    }
}
