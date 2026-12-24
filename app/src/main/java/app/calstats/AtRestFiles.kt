package app.calstats

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Фото и документы на устройстве: AES-256-GCM ключом Android Keystore, по кускам.
 * Формат файла: "ZRF1" + 8 байт nonce + 4 байта число кусков, затем куски
 * [4 байта длина шифртекста с тегом][шифртекст + тег GCM].
 * Ключ не покидает телефон; старые незашифрованные файлы читаются как есть,
 * а [migrate] при первом запуске зашифровывает их. Сервер и облако видят
 * открытые байты: они получают/отдают их через [materialize] и [writeFromStream].
 */
object AtRestFiles {
    private const val ALIAS = "zritm_files_v1"
    private const val KEYSTORE = "AndroidKeyStore"
    private val ROOTS = setOf("docs", "receipts", "notes", "journal", "cards", "inbox", "wardrobe", "cars")
    private val FILES = setOf("avatar.jpg", "avatar_src.jpg")
    private val lock = Any()

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                // nonce задаём сами (8 байт + номер куска), поэтому запрет на свой IV снимаем
                .setRandomizedEncryptionRequired(false)
                .build(),
        )
        return gen.generateKey()
    }

    fun isProtected(ctx: Context, file: File): Boolean = runCatching {
        val base = ctx.filesDir.canonicalFile
        val rel = file.canonicalFile.relativeToOrNull(base)?.invariantSeparatorsPath ?: return@runCatching false
        rel in FILES || rel.substringBefore('/') in ROOTS
    }.getOrDefault(false)

    fun isEncryptedFile(file: File): Boolean = FileChunkCrypto.isSealed(file)

    private fun encryptStream(input: InputStream, dst: File) {
        FileChunkCrypto.seal(input, dst, key())
    }

    private fun decryptStream(input: InputStream, out: java.io.OutputStream) {
        FileChunkCrypto.open(input, out, key())
    }

    private fun replace(tmp: File, file: File) {
        if (tmp.renameTo(file)) return
        val old = File(file.parentFile, ".${file.name}.old")
        old.delete()
        if (file.exists() && !file.renameTo(old)) throw IOException("Не удалось заменить файл")
        if (!tmp.renameTo(file)) {
            if (old.exists()) old.renameTo(file)
            throw IOException("Не удалось заменить файл")
        }
        old.delete()
    }

    private fun sha1(s: String): String = MessageDigest.getInstance("SHA-1")
        .digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }

    private fun cachePrefix(ctx: Context, file: File): String {
        val rel = runCatching { file.canonicalFile.relativeTo(ctx.filesDir.canonicalFile).invariantSeparatorsPath }.getOrNull() ?: file.name
        return sha1(rel)
    }

    /**
     * Отдаёт открытый файл для чтения/отправки. Для зашифрованного файла это
     * временная копия в cache/secure; её можно удалить после использования.
     */
    fun materialize(ctx: Context, file: File): File {
        synchronized(lock) {
            if (!file.isFile || !isProtected(ctx, file) || !isEncryptedFile(file)) return file
            val dir = File(ctx.cacheDir, "secure").apply { mkdirs() }
            val ext = file.name.substringAfterLast('.', "").takeIf { it.isNotBlank() }?.let { ".$it" }.orEmpty()
            val out = File(dir, cachePrefix(ctx, file) + "_" + file.length() + "_" + file.lastModified() + ext)
            if (!out.isFile || out.length() == 0L) {
                out.delete()
                val tmp = File(dir, out.name + ".part")
                file.inputStream().use { i -> BufferedOutputStream(tmp.outputStream()).use { o -> decryptStream(i, o) } }
                replace(tmp, out)
                out.setLastModified(file.lastModified())
            }
            return out
        }
    }

    private fun openPlainInput(ctx: Context, file: File): InputStream {
        if (isProtected(ctx, file) && isEncryptedFile(file)) {
            val plain = materialize(ctx, file)
            return plain.inputStream()
        }
        return file.inputStream()
    }

    fun readBytes(ctx: Context, file: File): ByteArray {
        synchronized(lock) {
            if (!file.isFile) return ByteArray(0)
            if (!isProtected(ctx, file) || !isEncryptedFile(file)) return file.readBytes()
            val out = ByteArrayOutputStream()
            file.inputStream().use { decryptStream(it, out) }
            return out.toByteArray()
        }
    }

    fun writeBytes(ctx: Context, file: File, bytes: ByteArray) {
        synchronized(lock) {
            file.parentFile?.mkdirs()
            if (!isProtected(ctx, file)) { file.writeBytes(bytes); return }
            val tmp = File(file.parentFile, ".${file.name}.zrf.tmp")
            tmp.delete()
            try {
                encryptStream(ByteArrayInputStream(bytes), tmp)
                replace(tmp, file)
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
        }
    }

    /** Пишет поток в файл (при необходимости шифрует) и возвращает длину открытых данных. */
    fun writeFromStream(ctx: Context, file: File, input: InputStream, maxBytes: Long = Long.MAX_VALUE): Long {
        synchronized(lock) {
            file.parentFile?.mkdirs()
            if (!isProtected(ctx, file)) {
                var total = 0L
                file.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) throw IOException("Файл больше допустимого размера")
                        o.write(buf, 0, n)
                    }
                }
                return total
            }
            val tmp = File(file.parentFile, ".${file.name}.zrf.tmp")
            tmp.delete()
            var total = 0L
            val limited = object : InputStream() {
                override fun read(): Int {
                    if (total >= maxBytes) {
                        val probe = input.read()
                        if (probe < 0) return -1
                        throw IOException("Файл больше допустимого размера")
                    }
                    val v = input.read()
                    if (v >= 0) total++
                    return v
                }
                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    if (len == 0) return 0
                    val remaining = maxBytes - total
                    if (remaining <= 0) {
                        val probe = input.read()
                        if (probe < 0) return -1
                        throw IOException("Файл больше допустимого размера")
                    }
                    val n = input.read(b, off, minOf(len.toLong(), remaining).toInt())
                    if (n > 0) total += n
                    return n
                }
            }
            try {
                encryptStream(limited, tmp)
                replace(tmp, file)
            } catch (e: Exception) {
                tmp.delete()
                throw e
            }
            return total
        }
    }

    fun importUri(ctx: Context, uri: Uri, target: File, maxBytes: Long = Long.MAX_VALUE): Long? {
        val input = ctx.contentResolver.openInputStream(uri) ?: return null
        return try {
            input.use { writeFromStream(ctx, target, it, maxBytes) }
        } catch (e: Exception) {
            target.delete()
            null
        }
    }

    /** Копирует открытое содержимое src в target (target при необходимости шифруется). */
    fun copyFile(ctx: Context, src: File, target: File, maxBytes: Long = Long.MAX_VALUE): Long? {
        if (!src.isFile) return null
        return try {
            openPlainInput(ctx, src).use { writeFromStream(ctx, target, it, maxBytes) }
        } catch (e: Exception) {
            null
        }
    }

    /** Зашифровать временный открытый файл в целевой. */
    fun encryptPlainInto(ctx: Context, plain: File, target: File): Boolean = runCatching {
        if (!plain.isFile) return false
        plain.inputStream().use { input ->
            if (isProtected(ctx, target)) {
                val tmp = File(target.parentFile, ".${target.name}.zrf.tmp")
                tmp.delete()
                try { encryptStream(input, tmp); replace(tmp, target); target.setLastModified(plain.lastModified()) } catch (e: Exception) { tmp.delete(); throw e }
            } else {
                target.parentFile?.mkdirs()
                target.outputStream().use { input.copyTo(it) }
            }
        }
        true
    }.getOrDefault(false)

    fun delete(ctx: Context, file: File) {
        synchronized(lock) {
            file.delete()
            if (isProtected(ctx, file)) {
                val prefix = cachePrefix(ctx, file)
                File(ctx.cacheDir, "secure").listFiles()?.filter { it.name.startsWith(prefix) }?.forEach { it.delete() }
            }
        }
    }

    /** Удаляет старые временные открытые копии из cache/secure. */
    fun cleanup(ctx: Context) {
        val now = System.currentTimeMillis()
        File(ctx.cacheDir, "secure").listFiles()?.forEach { if (now - it.lastModified() > 6 * 3600_000L) it.delete() }
        File(ctx.cacheDir, "camera").listFiles()?.forEach { if (now - it.lastModified() > 24 * 3600_000L) it.delete() }
    }

    /**
     * Один раз при запуске шифрует уже существующие открытые файлы в защищённых папках.
     * Уже зашифрованные и пустые файлы пропускает.
     */
    fun migrate(ctx: Context) {
        synchronized(lock) {
            val base = ctx.filesDir
            val targets = ArrayList<File>()
            ROOTS.forEach { root ->
                File(base, root).walkTopDown().filter { it.isFile && it.length() > 0 && !it.name.startsWith(".") }.forEach { targets += it }
            }
            FILES.forEach { n -> File(base, n).takeIf { it.isFile && it.length() > 0 }?.let { targets += it } }
            for (f in targets) {
                if (isEncryptedFile(f)) continue
                val tmp = File(f.parentFile, ".${f.name}.zrf.migrate")
                tmp.delete()
                try {
                    val mtime = f.lastModified()
                    f.inputStream().use { encryptStream(it, tmp) }
                    replace(tmp, f)
                    f.setLastModified(mtime)
                } catch (e: Exception) {
                    tmp.delete()
                    // не мешаем приложению работать: файл останется открытым до следующей попытки
                }
            }
            cleanup(ctx)
        }
    }
}
