package app.calstats

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Необязательное «Приватное облако»: рабочие данные и файлы шифруются на телефоне
 * до отправки на zritm.ru. Пароль задаёт владелец, сервер получает только шифртекст.
 * Формат рабочего JSON — PortableCrypto (PBKDF2 + AES-GCM) с маркером e2ee=1.
 * Файлы — бинарный конверт ZRP1 (IV + AES-GCM) с ключом, выведенным из того же пароля.
 */
object PrivateCloud {
    class Locked : Exception("Данные в облаке зашифрованы — введите пароль приватного облака")
    class BadPassword : Exception("Неверный пароль приватного облака")

    private const val FILE_MAGIC = "ZRP1"
    private const val FILE_SALT = "zritm-private-files-v1"
    private const val MAC_SALT = "zritm-private-hmac-v1"
    private const val ITERATIONS = 200_000
    private const val KEY_BITS = 256
    private val json = Json { ignoreUnknownKeys = true }
    private val random = SecureRandom()
    private val lock = Any()

    private class Keys(val file: SecretKey, val mac: SecretKey)
    private var cache: Pair<String, Keys>? = null

    private fun sp(ctx: Context) = ctx.getSharedPreferences("cloud", Context.MODE_PRIVATE)

    fun password(ctx: Context): String? {
        val owner = sp(ctx).getString("private_owner", "").orEmpty()
        if (owner.isNotEmpty() && !owner.equals(Cloud.email(ctx), true)) return null
        val raw = sp(ctx).getString("private_key", null) ?: return null
        val plain = if (SecretBox.isEncrypted(raw)) SecretBox.decrypt(raw) else raw
        return plain?.takeIf { it.isNotBlank() }
    }

    fun isOn(ctx: Context): Boolean = password(ctx) != null

    fun set(ctx: Context, pass: String) {
        sp(ctx).edit()
            .putString("private_key", SecretBox.encrypt(pass))
            .putString("private_owner", Cloud.email(ctx).trim().lowercase())
            .apply()
        synchronized(lock) { cache = null }
        CloudFiles.reset(ctx)
    }

    fun owner(ctx: Context): String = sp(ctx).getString("private_owner", "").orEmpty()

    /** Забыть пароль на этом устройстве, не трогая файловую синхронизацию. */
    fun forget(ctx: Context) {
        sp(ctx).edit().remove("private_key").remove("private_owner").apply()
        synchronized(lock) { cache = null }
    }

    fun clear(ctx: Context) {
        forget(ctx)
        CloudFiles.reset(ctx)
    }

    private fun derive(pass: String, salt: String): ByteArray {
        val spec = PBEKeySpec(pass.toCharArray(), salt.toByteArray(Charsets.UTF_8), ITERATIONS, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun keys(ctx: Context): Keys {
        val pass = password(ctx) ?: throw Locked()
        synchronized(lock) {
            cache?.let { if (it.first == pass) return it.second }
            val k = Keys(
                SecretKeySpec(derive(pass, FILE_SALT), "AES"),
                SecretKeySpec(derive(pass, MAC_SALT), "HmacSHA1"),
            )
            cache = pass to k
            return k
        }
    }

    fun isEnvelope(data: JsonObject): Boolean = (data["e2ee"] as? JsonPrimitive)?.intOrNull == 1

    /** Шифрует весь рабочий JSON (workspace + extras) для отправки на сервер. */
    fun sealData(ctx: Context, dataJson: String): JsonObject {
        val pass = password(ctx) ?: throw Locked()
        val env = json.parseToJsonElement(PortableCrypto.seal(dataJson, pass)).jsonObject
        return JsonObject(env + ("e2ee" to JsonPrimitive(1)))
    }

    /** Открывает data с сервера; обычные (не приватные) данные возвращает как есть. */
    fun openData(ctx: Context, data: JsonObject): JsonObject {
        if (!isEnvelope(data)) return data
        val pass = password(ctx) ?: throw Locked()
        val plain = PortableCrypto.open(data.toString(), pass) ?: throw BadPassword()
        return json.parseToJsonElement(plain).jsonObject
    }

    /** Проверка пароля без сохранения: null — не подошёл или это не приватные данные. */
    fun openWithPassword(data: JsonObject, pass: String): JsonObject? {
        if (!isEnvelope(data)) return null
        val plain = PortableCrypto.open(data.toString(), pass) ?: return null
        return runCatching { json.parseToJsonElement(plain).jsonObject }.getOrNull()
    }

    fun fileDigest(ctx: Context, file: File): String {
        val mac = Mac.getInstance("HmacSHA1").apply { init(keys(ctx).mac) }
        file.inputStream().use { i ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = i.read(buf)
                if (n < 0) break
                mac.update(buf, 0, n)
            }
        }
        return mac.doFinal().joinToString("") { "%02x".format(it) }
    }

    fun digestBytes(ctx: Context, data: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA1").apply { init(keys(ctx).mac) }
        return mac.doFinal(data).joinToString("") { "%02x".format(it) }
    }

    fun sealFile(ctx: Context, plain: ByteArray): ByteArray = sealFileWithKey(keys(ctx).file, plain)

    internal fun sealFileWithKey(key: SecretKey, plain: ByteArray): ByteArray {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        val ct = c.doFinal(plain)
        return FILE_MAGIC.toByteArray(Charsets.US_ASCII) + c.iv + ct
    }

    fun openFile(ctx: Context, data: ByteArray): ByteArray? = openFileWithKey(keys(ctx).file, data)

    internal fun openFileWithKey(key: SecretKey, data: ByteArray): ByteArray? {
        if (data.size < 4 + 12 + 16) return null
        if (String(data, 0, 4, Charsets.US_ASCII) != FILE_MAGIC) return null
        val iv = data.copyOfRange(4, 16)
        return runCatching {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            c.doFinal(data, 16, data.size - 16)
        }.getOrNull()
    }

    /** Проверка, что файл уже является приватным конвертом (для отладки/тестов). */
    fun isFileEnvelope(data: ByteArray): Boolean = data.size >= 32 && String(data, 0, 4, Charsets.US_ASCII) == FILE_MAGIC
}
