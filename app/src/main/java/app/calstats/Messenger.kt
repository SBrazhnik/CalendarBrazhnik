package app.calstats

import android.content.Context
import android.util.Base64
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Личные сообщения пользователям zritm.ru со сквозным шифрованием.
 * Ключи ECDH P-256 создаются на телефоне и не уходят в облако и резервные копии;
 * на сервере хранятся только шифртекст AES-256-GCM, публичные ключи и метаданные.
 */
object Messenger {
    data class Peer(val id: Int, val name: String, val email: String, val pub: String)
    data class Msg(
        val id: Long, val from: Int, val to: Int, val body: String, val sent: Long, val readAt: Long?,
        val fromPub: String, val toPub: String, val peer: Peer,
    )
    data class Inbox(val meId: Int, val meName: String, val meEmail: String, val myPub: String, val items: List<Msg>)
    /** Вложение: файл лежит на сервере зашифрованным, метаданные — в зашифрованном сообщении. */
    data class Attachment(val fileId: Long, val name: String, val mime: String, val size: Long, val caption: String)

    private fun sp(ctx: Context) = ctx.getSharedPreferences("messenger", Context.MODE_PRIVATE)
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun ub64(s: String) = Base64.decode(s, Base64.NO_WRAP)

    private fun privOf(ctx: Context, uid: Int): String? {
        val raw = sp(ctx).getString("priv_$uid", null) ?: return null
        if (!SecretBox.isEncrypted(raw)) {
            runCatching { sp(ctx).edit().putString("priv_$uid", SecretBox.encrypt(raw)).apply() }
            return raw
        }
        return SecretBox.decrypt(raw)
    }

    /** Своя пара ключей для аккаунта (создаётся один раз на этом телефоне). */
    private fun keyPair(ctx: Context, uid: Int): Pair<String, String> {
        val p = sp(ctx)
        val pub = p.getString("pub_$uid", null)
        val priv = privOf(ctx, uid)
        if (pub != null && priv != null) return pub to priv
        val gen = KeyPairGenerator.getInstance("EC")
        gen.initialize(ECGenParameterSpec("secp256r1"))
        val kp = gen.generateKeyPair()
        val np = b64(kp.public.encoded)
        val ns = b64(kp.private.encoded)
        p.edit().putString("pub_$uid", np).putString("priv_$uid", SecretBox.encrypt(ns)).apply()
        return np to ns
    }

    /** После восстановления резервной копии на новом телефоне ключ нужно заново отдать серверу. */
    fun clearUploadedFlags(ctx: Context) {
        val e = sp(ctx).edit()
        sp(ctx).all.keys.filter { it.startsWith("uploaded_") }.forEach { e.remove(it) }
        e.apply()
    }

    private fun upload(ctx: Context, uid: Int, pub: String) {
        val p = sp(ctx)
        if (p.getString("uploaded_$uid", "") == pub) return
        val o = Cloud.request(ctx, "msg_key", buildJsonObject { put("pub", pub) }.toString())
        if (o["ok"]?.jsonPrimitive?.booleanOrNull == true) p.edit().putString("uploaded_$uid", pub).apply()
    }

    private fun aes(priv: String, pub: String): SecretKeySpec {
        val kf = KeyFactory.getInstance("EC")
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(kf.generatePrivate(PKCS8EncodedKeySpec(ub64(priv))))
        ka.doPhase(kf.generatePublic(X509EncodedKeySpec(ub64(pub))), true)
        val md = MessageDigest.getInstance("SHA-256")
        md.update("zritm-chat-v1".toByteArray(Charsets.UTF_8))
        md.update(ka.generateSecret())
        return SecretKeySpec(md.digest(), "AES")
    }

    private fun parseMsg(o: JsonObject): Msg? {
        val peer = o["peer"]?.jsonObject ?: return null
        return Msg(
            id = o["id"]?.jsonPrimitive?.longOrNull ?: return null,
            from = o["from"]?.jsonPrimitive?.intOrNull ?: 0,
            to = o["to"]?.jsonPrimitive?.intOrNull ?: 0,
            body = o["body"]?.jsonPrimitive?.contentOrNull ?: "",
            sent = o["sent"]?.jsonPrimitive?.longOrNull ?: 0L,
            readAt = o["read"]?.jsonPrimitive?.longOrNull,
            fromPub = o["from_pub"]?.jsonPrimitive?.contentOrNull ?: "",
            toPub = o["to_pub"]?.jsonPrimitive?.contentOrNull ?: "",
            peer = Peer(
                peer["id"]?.jsonPrimitive?.intOrNull ?: 0,
                peer["name"]?.jsonPrimitive?.contentOrNull ?: "",
                peer["email"]?.jsonPrimitive?.contentOrNull ?: "",
                peer["pub"]?.jsonPrimitive?.contentOrNull ?: "",
            ),
        )
    }

    /** Входящие и свой id; при необходимости создаёт ключ и отправляет публичную часть на сервер. */
    fun inbox(ctx: Context): Inbox {
        val o = Cloud.request(ctx, "msg_list")
        val me = o["me"]?.jsonObject ?: throw IllegalStateException("Нет данных аккаунта — войдите снова")
        val uid = me["id"]?.jsonPrimitive?.intOrNull ?: throw IllegalStateException("Нет id аккаунта")
        val (pub, _) = keyPair(ctx, uid)
        upload(ctx, uid, pub)
        val items = o["items"]?.jsonArray?.mapNotNull { e -> parseMsg(e.jsonObject) } ?: emptyList()
        return Inbox(
            uid, me["name"]?.jsonPrimitive?.contentOrNull ?: "", me["email"]?.jsonPrimitive?.contentOrNull ?: "", pub, items,
        )
    }

    /** Найти пользователя по почте или телефону (по телефону — если номер указан в его аккаунте). */
    fun find(ctx: Context, query: String): Peer {
        val o = Cloud.request(ctx, "msg_find", buildJsonObject { put("q", query.trim()) }.toString())
        val u = o["user"]?.jsonObject ?: throw IllegalStateException("Пользователь не найден")
        return Peer(
            u["id"]?.jsonPrimitive?.intOrNull ?: 0,
            u["name"]?.jsonPrimitive?.contentOrNull ?: "",
            u["email"]?.jsonPrimitive?.contentOrNull ?: "",
            u["pub"]?.jsonPrimitive?.contentOrNull ?: "",
        )
    }

    /** Зашифровать и отправить сообщение. Возвращает сообщение (с id сервера) — им сразу можно показать своё. */
    fun send(ctx: Context, uid: Int, peer: Peer, text: String): Msg {
        if (peer.pub.isBlank()) throw IllegalStateException("У собеседника ещё нет ключа — попросите его открыть «Чат»")
        val (pub, priv) = keyPair(ctx, uid)
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aes(priv, peer.pub), GCMParameterSpec(128, iv))
        val enc = b64(iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8)))
        val o = Cloud.request(
            ctx, "msg_send",
            buildJsonObject {
                put("to", peer.id); put("body", enc); put("from_pub", pub); put("to_pub", peer.pub)
            }.toString(),
            gzip = true,
        )
        val id = o["id"]?.jsonPrimitive?.longOrNull ?: 0L
        val sent = o["sent"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
        return Msg(id, uid, peer.id, enc, sent, null, pub, peer.pub, peer)
    }

    /** Разбор сообщения-вложения (метаданные внутри расшифрованного текста). */
    fun parseAttachment(payload: String): Attachment? = runCatching {
        val o = Cloud.json.parseToJsonElement(payload).jsonObject
        if (o["kind"]?.jsonPrimitive?.contentOrNull != "file") return@runCatching null
        val id = o["file"]?.jsonPrimitive?.longOrNull ?: return@runCatching null
        Attachment(
            id,
            o["name"]?.jsonPrimitive?.contentOrNull ?: "файл",
            o["mime"]?.jsonPrimitive?.contentOrNull ?: "application/octet-stream",
            o["size"]?.jsonPrimitive?.longOrNull ?: 0L,
            o["text"]?.jsonPrimitive?.contentOrNull ?: "",
        )
    }.getOrNull()

    /** Зашифровать файл, загрузить на сервер и отправить сообщение-вложение. */
    fun sendAttachment(ctx: Context, uid: Int, peer: Peer, bytes: ByteArray, name: String, mime: String, caption: String): Msg {
        if (peer.pub.isBlank()) throw IllegalStateException("У собеседника ещё нет ключа — попросите его открыть «Чат»")
        if (bytes.isEmpty()) throw IllegalStateException("Пустой файл")
        val (pub, priv) = keyPair(ctx, uid)
        val iv = ByteArray(12).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aes(priv, peer.pub), GCMParameterSpec(128, iv))
        val enc = iv + cipher.doFinal(bytes)
        val fileId = uploadFile(ctx, peer.id, enc)
        val payload = buildJsonObject {
            put("kind", "file")
            put("name", name.take(120))
            put("mime", mime.take(100))
            put("size", bytes.size.toLong())
            put("file", fileId)
            if (caption.isNotBlank()) put("text", caption.take(4000))
        }.toString()
        return send(ctx, uid, peer, payload)
    }

    /** Скачать зашифрованный файл и расшифровать ключом этой переписки. */
    fun downloadAttachment(ctx: Context, uid: Int, m: Msg, att: Attachment): ByteArray? {
        val raw = downloadFile(ctx, att.fileId) ?: return null
        val counterpartPub = if (m.from == uid) m.toPub else m.fromPub
        if (counterpartPub.isBlank()) return null
        val priv = privOf(ctx, uid) ?: return null
        return runCatching {
            if (raw.size < 13) return@runCatching null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, aes(priv, counterpartPub), GCMParameterSpec(128, raw, 0, 12))
            cipher.doFinal(raw, 12, raw.size - 12)
        }.getOrNull()
    }

    private fun uploadFile(ctx: Context, peerId: Int, data: ByteArray): Long {
        val c = URL(Cloud.SITE + "/api/index.php?r=msg_file&to=" + peerId).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 120_000
            c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("User-Agent", Net.UA)
            c.setRequestProperty("Content-Type", "application/octet-stream")
            Cloud.token(ctx)?.let { c.setRequestProperty("Authorization", "Bearer $it"); c.setRequestProperty("X-Auth-Token", it) }
            c.setFixedLengthStreamingMode(data.size)
            c.outputStream.use { it.write(data) }
            val code = c.responseCode
            val text = (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) {
                val msg = runCatching { Cloud.json.parseToJsonElement(text).jsonObject["error"]?.jsonPrimitive?.contentOrNull }.getOrNull()
                throw IllegalStateException(msg ?: "Файл не загрузился ($code)")
            }
            return Cloud.json.parseToJsonElement(text).jsonObject["id"]?.jsonPrimitive?.longOrNull
                ?: throw IllegalStateException("Сервер не вернул id файла")
        } finally { c.disconnect() }
    }

    private fun downloadFile(ctx: Context, fileId: Long): ByteArray? {
        val c = URL(Cloud.SITE + "/api/index.php?r=msg_file&id=" + fileId).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000; c.readTimeout = 120_000
            c.requestMethod = "GET"
            c.setRequestProperty("User-Agent", Net.UA)
            Cloud.token(ctx)?.let { c.setRequestProperty("Authorization", "Bearer $it"); c.setRequestProperty("X-Auth-Token", it) }
            if (c.responseCode != 200) return null
            return c.inputStream.use { it.readBytes() }
        } finally { c.disconnect() }
    }

    fun markRead(ctx: Context, peerId: Int) {
        Cloud.request(ctx, "msg_read", buildJsonObject { put("peer", peerId) }.toString())
    }

    /** Расшифровать сообщение. null — ключа нет или сообщение зашифровано старым ключом этого телефона. */
    fun decrypt(ctx: Context, uid: Int, m: Msg): String? {
        val counterpartPub = if (m.from == uid) m.toPub else m.fromPub
        if (counterpartPub.isBlank()) return null
        val priv = privOf(ctx, uid) ?: return null
        return runCatching {
            val raw = ub64(m.body)
            if (raw.size < 13) return@runCatching null
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, aes(priv, counterpartPub), GCMParameterSpec(128, raw, 0, 12))
            String(cipher.doFinal(raw, 12, raw.size - 12), Charsets.UTF_8)
        }.getOrNull()
    }

    /** Короткий отпечаток ключа (для сверки при желании). */
    fun fingerprint(pub: String): String = runCatching {
        val d = MessageDigest.getInstance("SHA-256").digest(pub.toByteArray(Charsets.UTF_8))
        d.take(6).joinToString("") { "%02X".format(it) }.chunked(4).joinToString("-")
    }.getOrDefault("")
}
