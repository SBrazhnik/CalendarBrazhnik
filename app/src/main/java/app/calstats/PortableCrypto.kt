package app.calstats

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * Шифрование, которое можно перенести на другой телефон: ключ выводится из пароля
 * копии (PBKDF2-HMAC-SHA256), поэтому Android Keystore для расшифровки не нужен.
 * Сервер получает только соль, IV и шифртекст.
 */
object PortableCrypto {
    private const val ITERATIONS = 200_000
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val KEY_BITS = 256

    class BadPassword : Exception("Неверный пароль")

    fun seal(plain: String, password: String): String {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val key = SecretKeySpec(derive(password, salt, ITERATIONS), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return buildJsonObject {
            put("v", 1)
            put("kdf", "PBKDF2-HMAC-SHA256")
            put("iter", ITERATIONS)
            put("salt", Base64.getEncoder().encodeToString(salt))
            put("iv", Base64.getEncoder().encodeToString(cipher.iv))
            put("ct", Base64.getEncoder().encodeToString(ct))
        }.toString()
    }

    /** null — неверный пароль или повреждённая посылка. */
    fun open(envelope: String, password: String): String? = runCatching {
        val o = Json.parseToJsonElement(envelope).jsonObject
        val salt = Base64.getDecoder().decode(o.getValue("salt").jsonPrimitive.content)
        val iv = Base64.getDecoder().decode(o.getValue("iv").jsonPrimitive.content)
        val ct = Base64.getDecoder().decode(o.getValue("ct").jsonPrimitive.content)
        if (salt.isEmpty() || iv.size != IV_BYTES || ct.isEmpty()) return@runCatching null
        val iter = (o["iter"] as? JsonPrimitive)?.contentOrNull?.toIntOrNull()?.coerceIn(10_000, 1_000_000) ?: ITERATIONS
        val key = SecretKeySpec(derive(password, salt, iter), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        String(cipher.doFinal(ct), Charsets.UTF_8)
    }.getOrNull()

    private fun derive(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }
}
