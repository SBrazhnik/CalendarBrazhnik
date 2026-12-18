package app.calstats

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import org.json.JSONArray
import org.json.JSONObject
import net.lingala.zip4j.io.outputstream.ZipOutputStream as EncZipOutputStream
import net.lingala.zip4j.model.ZipParameters
import net.lingala.zip4j.model.enums.AesKeyStrength
import net.lingala.zip4j.model.enums.CompressionMethod
import net.lingala.zip4j.model.enums.EncryptionMethod
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Полная резервная копия в одном .zip (всегда зашифрована паролем AES-256):
 *  backup.json — направления, все модули (work), алкоголь, настройки (кроме секретов), аккаунт (почта/имя/телефон);
 *  files/docs/…, files/cards/…, files/notes/…, files/receipts/…, files/journal/…, files/books/…, avatar — все файлы.
 * Не попадают в копию: токены Telegram, GitHub, облачной сессии и пароли/ключи доступа.
 */
object Backup {
    private val PREFS = listOf("calstats_ui", "notify", "cal_export", "usage", "breath", "parcels")
    private val DIRS = listOf("docs", "cards", "notes", "receipts", "journal", "books")
    private val FILES = listOf("avatar.jpg", "avatar_src.jpg")
    /** Секреты и привязанные к устройству данные не кладём в пользовательскую копию. */
    private val SKIP_PREFS = setOf(
        "cloud", "cloud_files", "backup", "install", "devreq", "telegram",
        "cal_export_map", "updater", "bank_map", "bank_queue", "bank_log",
    )
    const val KEEP = 7

    fun fileName() = "zelenyi-ritm-${LocalDate.now()}.zip"

    private fun prefNames(ctx: Context): List<String> {
        val dir = File(ctx.applicationInfo.dataDir, "shared_prefs")
        val names = runCatching {
            dir.listFiles()?.filter { it.isFile && it.name.endsWith(".xml") }?.map { it.name.removeSuffix(".xml") }
        }.getOrNull()
        return if (names.isNullOrEmpty()) PREFS else names.filter { it !in SKIP_PREFS }.sorted()
    }

    fun prefsJson(ctx: Context): JSONObject {
        val out = JSONObject()
        for (name in prefNames(ctx)) {
            val o = JSONObject()
            ctx.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                val t = when (v) {
                    is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"
                    is String -> "s"; is Set<*> -> "S"; else -> null
                } ?: return@forEach
                val x = JSONObject().put("t", t)
                if (v is String && SecretBox.isEncrypted(v)) {
                    val plain = SecretBox.decrypt(v)
                    if (plain != null) { x.put("v", plain); x.put("enc", true) } else x.put("v", v)
                } else {
                    x.put("v", if (v is Set<*>) JSONArray(v.toList()) else v)
                }
                o.put(k, x)
            }
            out.put(name, o)
        }
        return out
    }

    fun restorePrefs(ctx: Context, json: JSONObject) {
        val names = json.keys()
        while (names.hasNext()) {
            val name = names.next()
            val o = json.optJSONObject(name) ?: continue
            val e = ctx.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
            o.keys().forEach { k ->
                val x = o.getJSONObject(k)
                when (x.getString("t")) {
                    "b" -> e.putBoolean(k, x.getBoolean("v"))
                    "i" -> e.putInt(k, x.getInt("v"))
                    "l" -> e.putLong(k, x.getLong("v"))
                    "f" -> e.putFloat(k, x.getDouble("v").toFloat())
                    "s" -> {
                        val raw = x.getString("v")
                        e.putString(k, if (x.optBoolean("enc")) runCatching { SecretBox.encrypt(raw) }.getOrDefault(raw) else raw)
                    }
                    "S" -> { val a = x.getJSONArray("v"); e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
                }
            }
            e.apply()
        }
    }

    /** Пароль резервной копии: без него копии не создаются, все архивы шифруются AES-256. */
    fun backupPass(ctx: Context): CharArray? =
        SecretBox.read(sp(ctx).getString("pass", null))?.takeIf { it.isNotEmpty() }?.toCharArray()

    fun hasPass(ctx: Context): Boolean = backupPass(ctx) != null

    fun setBackupPass(ctx: Context, pass: String?) {
        if (pass.isNullOrEmpty()) sp(ctx).edit().remove("pass").apply()
        else sp(ctx).edit().putString("pass", SecretBox.encrypt(pass)).apply()
    }

    /** Копия защищена паролем, а пароль не передан. */
    class PasswordRequired : Exception("Копия защищена паролем")

    /** Пароль не подошёл. */
    class WrongPassword : Exception("Неверный пароль — попробуйте ещё раз")

    private fun files(ctx: Context): List<File> {
        val base = ctx.filesDir
        return DIRS.flatMap { d -> File(base, d).walkTopDown().filter { it.isFile && !it.name.startsWith(".") }.toList() } +
            FILES.map { File(base, it) }.filter { it.isFile }
    }

    /** Пишет zip. Возвращает число вложенных файлов. С паролем — AES-256 внутри обычного zip. */
    fun writeZip(ctx: Context, json: JSONObject, out: OutputStream, password: CharArray? = null): Int {
        if (password == null || password.isEmpty()) throw PasswordRequired()
        val base = ctx.filesDir
        val list = files(ctx)
        val data = json.toString(2).toByteArray(Charsets.UTF_8)
        if (password == null || password.isEmpty()) {
            ZipOutputStream(out.buffered()).use { z ->
                z.putNextEntry(ZipEntry("backup.json"))
                z.write(data)
                z.closeEntry()
                for (f in list) {
                    z.putNextEntry(ZipEntry("files/" + f.relativeTo(base).invariantSeparatorsPath))
                    val plain = AtRestFiles.materialize(ctx, f)
                    try { plain.inputStream().use { it.copyTo(z) } } finally { if (plain != f) plain.delete() }
                    z.closeEntry()
                }
            }
            return list.size
        }
        EncZipOutputStream(out.buffered(), password).use { z ->
            val base0 = ZipParameters().apply {
                isEncryptFiles = true
                encryptionMethod = EncryptionMethod.AES
                aesKeyStrength = AesKeyStrength.KEY_STRENGTH_256
                compressionMethod = CompressionMethod.DEFLATE
            }
            fun add(name: String, bytes: ByteArray) {
                val p = ZipParameters(base0)
                p.fileNameInZip = name
                z.putNextEntry(p)
                z.write(bytes)
                z.closeEntry()
            }
            add("backup.json", data)
            for (f in list) add("files/" + f.relativeTo(base).invariantSeparatorsPath, AtRestFiles.readBytes(ctx, f))
        }
        return list.size
    }

    /** Читает zip (обычный или с паролем) или старый .json. Файлы раскладывает по местам. */
    fun read(ctx: Context, input: InputStream, password: CharArray? = null): JSONObject {
        val bytes = input.readBytes()
        if (bytes.size > 1 && bytes[0] == '{'.code.toByte()) return JSONObject(bytes.toString(Charsets.UTF_8))
        if (!(bytes.size > 3 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())) error("неизвестный формат файла")
        var json: JSONObject? = null
        val base = ctx.filesDir.canonicalFile
        val staged = mutableListOf<Pair<File, ByteArray>>()
        for ((name, data) in entries(ctx, bytes, password)) {
            when {
                name == "backup.json" -> json = JSONObject(data.toString(Charsets.UTF_8))
                name.startsWith("files/") -> {
                    val f = File(base, name.removePrefix("files/")).canonicalFile
                    // защита от путей вида ../../
                    if (f.path.startsWith(base.path + File.separator)) staged += f to data
                }
            }
        }
        val j = json ?: error("в архиве нет backup.json")
        if (j.optString("app") != DataStore.APP_MARK) error("это не копия этого приложения")
        // Заменяем папки целиком, только когда архив прочитан полностью
        DIRS.forEach { File(base, it).deleteRecursively() }
        for ((f, data) in staged) { f.parentFile?.mkdirs(); AtRestFiles.writeBytes(ctx, f, data) }
        return j
    }

    /** Записи архива: обычный zip читаем потоком, защищённый — через zip4j с паролем. */
    private fun entries(ctx: Context, bytes: ByteArray, password: CharArray?): List<Pair<String, ByteArray>> {
        val tmp = File(ctx.cacheDir, "zritm-import.zip")
        tmp.writeBytes(bytes)
        try {
            val zf = net.lingala.zip4j.ZipFile(tmp)
            if (zf.isEncrypted) {
                if (password == null || password.isEmpty()) throw PasswordRequired()
                zf.setPassword(password)
                return try {
                    zf.fileHeaders.filter { !it.isDirectory }.map { h ->
                        h.fileName to zf.getInputStream(h).use { it.readBytes() }
                    }
                } catch (e: net.lingala.zip4j.exception.ZipException) {
                    if ((e.message ?: "").contains("password", ignoreCase = true)) throw WrongPassword() else throw e
                }
            }
            val out = mutableListOf<Pair<String, ByteArray>>()
            ZipInputStream(bytes.inputStream()).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (e.isDirectory) continue
                    out += e.name to z.readBytes()
                }
            }
            return out
        } finally {
            tmp.delete()
        }
    }

    // ---------- автокопия в выбранную папку (Яндекс Диск, SD, «Файлы») ----------

    private fun sp(ctx: Context) = ctx.getSharedPreferences("backup", Context.MODE_PRIVATE)
    fun folder(ctx: Context): Uri? = sp(ctx).getString("tree", null)?.let(Uri::parse)
    fun folderName(ctx: Context): String? = sp(ctx).getString("tree_name", null)
    fun lastAuto(ctx: Context): Long = sp(ctx).getLong("last", 0)
    fun lastError(ctx: Context): String? = sp(ctx).getString("err", null)

    fun setFolder(ctx: Context, tree: Uri?) {
        val old = folder(ctx)
        if (old != null && old != tree) runCatching {
            ctx.contentResolver.releasePersistableUriPermission(old, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        if (tree == null) { sp(ctx).edit().remove("tree").remove("tree_name").apply(); return }
        ctx.contentResolver.takePersistableUriPermission(tree, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        val name = runCatching {
            val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            ctx.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
        sp(ctx).edit().putString("tree", tree.toString()).putString("tree_name", name ?: "выбранная папка").apply()
    }

    fun autoDue(ctx: Context): Boolean = folder(ctx) != null &&
        System.currentTimeMillis() - lastAuto(ctx) > 20 * 3600_000L

    /** Создаёт файл в папке, удаляет старые копии сверх KEEP. */
    fun writeToFolder(ctx: Context, json: JSONObject): String {
        val tree = folder(ctx) ?: error("папка не выбрана")
        val r = ctx.contentResolver
        try {
            val pw = backupPass(ctx) ?: throw PasswordRequired()
            val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            val name = fileName()
            // та же дата — перезаписываем
            val existing = list(ctx, tree)
            existing.filter { it.second == name }.forEach { DocumentsContract.deleteDocument(r, it.first) }
            val doc = DocumentsContract.createDocument(r, parent, "application/zip", name) ?: error("папка не даёт создать файл")
            r.openOutputStream(doc)?.use { writeZip(ctx, json, it, pw) } ?: error("файл недоступен")
            list(ctx, tree).filter { it.second.startsWith("zelenyi-ritm-") && it.second.endsWith(".zip") }
                .sortedByDescending { it.second }.drop(KEEP)
                .forEach { runCatching { DocumentsContract.deleteDocument(r, it.first) } }
            sp(ctx).edit().putLong("last", System.currentTimeMillis()).remove("err").apply()
            return name
        } catch (e: Exception) {
            sp(ctx).edit().putString("err", e.message ?: e.javaClass.simpleName).apply()
            throw e
        }
    }

    private fun list(ctx: Context, tree: Uri): List<Pair<Uri, String>> {
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val out = mutableListOf<Pair<Uri, String>>()
        ctx.contentResolver.query(kids, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            while (c.moveToNext()) out += DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0)) to (c.getString(1) ?: "")
        }
        return out
    }
}
