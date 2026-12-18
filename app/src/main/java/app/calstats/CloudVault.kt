package app.calstats

import android.content.Context
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.json.JSONObject
import java.security.MessageDigest

/**
 * Зашифрованная копия всех данных в аккаунте zritm.ru.
 * На сервер уходит только AES-GCM-шифртекст; пароль копии сервер не видит.
 * Восстановление возможно на новом телефоне после входа в аккаунт и ввода пароля копии.
 */
object CloudVault {
    class EmptyVault : Exception("В облаке ещё нет сохранённой копии")
    class BadPassword : Exception("Неверный пароль копии")

    private fun sp(ctx: Context) = ctx.getSharedPreferences("backup", Context.MODE_PRIVATE)

    fun auto(ctx: Context): Boolean = sp(ctx).getBoolean("vault_auto", false)
    fun owner(ctx: Context): String = sp(ctx).getString("vault_owner", "").orEmpty()
    fun lastUpload(ctx: Context): Long = sp(ctx).getLong("vault_at", 0L)

    /** Автообновление включено именно для этого аккаунта. */
    fun autoFor(ctx: Context, email: String): Boolean = auto(ctx) && owner(ctx).equals(email.trim(), true)

    fun setAuto(ctx: Context, on: Boolean, email: String) {
        sp(ctx).edit().putBoolean("vault_auto", on).putString("vault_owner", if (on) email.trim().lowercase() else "").apply()
    }

    private fun signature(json: JSONObject): String {
        val copy = JSONObject(json.toString())
        copy.remove("made")
        return MessageDigest.getInstance("SHA-256").digest(copy.toString().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    /**
     * @param force загрузить, даже если содержимое не менялось (например, после смены пароля копии).
     * @return false — в облаке уже лежит та же версия.
     */
    fun upload(ctx: Context, json: JSONObject, password: String, force: Boolean = false): Boolean {
        val sig = signature(json)
        val sameOwner = sp(ctx).getString("vault_owner", "").equals(Cloud.email(ctx), true)
        if (!force && sameOwner && sp(ctx).getString("vault_sig", null) == sig) return false
        val sealed = PortableCrypto.seal(json.toString(), password)
        Cloud.request(ctx, "vault_put", JSONObject().put("data", sealed).toString())
        sp(ctx).edit().putString("vault_sig", sig).putLong("vault_at", System.currentTimeMillis())
            .putString("vault_owner", Cloud.email(ctx).trim().lowercase()).apply()
        return true
    }

    fun download(ctx: Context, password: String): JSONObject {
        val o = Cloud.request(ctx, "vault_get")
        val data = (o["data"] as? JsonPrimitive)?.contentOrNull
            ?: throw EmptyVault()
        val plain = PortableCrypto.open(data, password) ?: throw BadPassword()
        return JSONObject(plain)
    }
}
