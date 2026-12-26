package app.calstats

import android.content.Context
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Отдельный пароль/отпечаток для раздела: «Финансы» и «Документы».
 * Пароль не хранится — только соль и PBKDF2-хеш; после 5 ошибок — растущая пауза.
 */
object ModuleLock {
    enum class Mod(val key: String, val title: String) {
        FINANCE("finance", "Финансы"),
        DOCS("docs", "Документы"),
        NOTES("notes", "Заметки"),
        MESSAGES("messages", "Чат"),
    }

    private fun sp(ctx: Context, m: Mod) = ctx.getSharedPreferences("module_lock_" + m.key, Context.MODE_PRIVATE)

    fun has(ctx: Context, m: Mod) = sp(ctx, m).getString("pin_hash", null) != null
    fun bio(ctx: Context, m: Mod) = sp(ctx, m).getBoolean("pin_bio", true)
    fun setBio(ctx: Context, m: Mod, on: Boolean) = sp(ctx, m).edit().putBoolean("pin_bio", on).apply()
    fun length(ctx: Context, m: Mod) = sp(ctx, m).getInt("pin_len", 4)

    private fun hash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)
        val k = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        spec.clearPassword()
        return k.joinToString("") { "%02x".format(it) }
    }

    fun set(ctx: Context, m: Mod, pin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        sp(ctx, m).edit()
            .putString("pin_salt", salt.joinToString("") { "%02x".format(it) })
            .putString("pin_hash", hash(pin, salt))
            .putInt("pin_len", pin.length)
            .putInt("pin_fails", 0).putLong("pin_until", 0)
            .apply()
    }

    fun waitSeconds(ctx: Context, m: Mod): Long = ((sp(ctx, m).getLong("pin_until", 0) - System.currentTimeMillis()) / 1000).coerceAtLeast(0)

    fun check(ctx: Context, m: Mod, pin: String): Boolean {
        if (waitSeconds(ctx, m) > 0) return false
        val p = sp(ctx, m)
        val salt = p.getString("pin_salt", null)?.chunked(2)?.map { it.toInt(16).toByte() }?.toByteArray() ?: return false
        val a = hash(pin, salt)
        val b = p.getString("pin_hash", "")!!
        var r = a.length xor b.length
        for (i in 0 until minOf(a.length, b.length)) r = r or (a[i].code xor b[i].code)
        if (r == 0) {
            p.edit().putInt("pin_fails", 0).putLong("pin_until", 0).apply()
            return true
        }
        val fails = p.getInt("pin_fails", 0) + 1
        val e = p.edit().putInt("pin_fails", fails)
        if (fails >= 5) e.putLong("pin_until", System.currentTimeMillis() + 30_000L * (1L shl (fails - 5).coerceAtMost(6)))
        e.apply()
        return false
    }

    fun reset(ctx: Context, m: Mod) = sp(ctx, m).edit().clear().apply()
}
