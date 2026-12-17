package app.calstats

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Шифрование секретов и файлов на устройстве ключом Android Keystore (AES-256-GCM).
 * Ключ не покидает телефон и не попадает в резервные копии; старые незашифрованные
 * значения читаются как есть, чтобы можно было плавно перейти.
 */
object SecretBox {
    private const val PREFIX = "enc1:"
    private const val ALIAS = "zritm_app_secret_v1"
    private const val KEYSTORE = "AndroidKeyStore"

    fun isEncrypted(s: String): Boolean = s.startsWith(PREFIX)

    @Synchronized
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        if (ks.containsAlias(ALIAS)) runCatching { ks.deleteEntry(ALIAS) }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setUserAuthenticationRequired(false)
                .build(),
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val iv = cipher.iv
        val ct = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return PREFIX + Base64.encodeToString(iv + ct, Base64.NO_WRAP)
    }

    /** null — если значение не зашифровано этим ключом (например, после переноса данных на другой телефон). */
    fun decrypt(stored: String): String? {
        if (!isEncrypted(stored)) return null
        return runCatching {
            val raw = Base64.decode(stored.removePrefix(PREFIX), Base64.NO_WRAP)
            if (raw.size < 13) return@runCatching null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, raw, 0, 12))
            String(cipher.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
        }.getOrNull()
    }

    /** Прочитать значение: расшифровать новое, вернуть старое как есть. */
    fun read(stored: String?): String? = when {
        stored == null -> null
        isEncrypted(stored) -> decrypt(stored)
        else -> stored
    }
}
