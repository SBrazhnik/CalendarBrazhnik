package app.calstats

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/** Редактирование фото через OpenAI Images API (/images/edits). Ключ берётся из настроек помощника. */
object AiImage {
    suspend fun edit(
        endpoint: String,
        key: String,
        prompt: String,
        image: ByteArray,
        size: String,
        filename: String = "photo.png",
        mime: String = "image/png",
        ctx: android.content.Context? = null,
        model: String = "gpt-image-2",
    ): ByteArray = withContext(Dispatchers.IO) {
        // Если своего OpenAI-ключа нет — идём через общий серверный прокси zritm.ru (нужен вход).
        val isOpenAi = endpoint.contains("api.openai.com", ignoreCase = true)
        if (ctx != null && Cloud.loggedIn(ctx) && (key.isBlank() || !isOpenAi)) {
            val obj = Cloud.request(ctx, "ai_image", buildJsonObject {
                put("image", android.util.Base64.encodeToString(image, android.util.Base64.NO_WRAP))
                put("mime", mime)
                put("prompt", prompt)
                put("size", size)
            }.toString(), gzip = true)
            val b64 = obj["b64_json"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (b64.isBlank()) throw IllegalStateException("Сервер не вернул изображение")
            return@withContext android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        }
        if (key.isBlank()) throw IllegalStateException("Нужен ключ OpenAI API в настройках помощника или вход в zritm.ru")
        var base = endpoint.trim().trimEnd('/')
        if (base.endsWith("/chat/completions")) base = base.removeSuffix("/chat/completions")
        if (base.isBlank()) base = "https://api.openai.com/v1"
        val boundary = "----ZritmImage" + System.nanoTime()
        val out = ByteArrayOutputStream()
        fun field(name: String, value: String) {
            out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"$name\"\r\n\r\n$value\r\n").toByteArray(Charsets.UTF_8))
        }
        field("model", model.ifBlank { "gpt-image-2" })
        field("prompt", prompt)
        field("size", size)
        out.write(("--$boundary\r\nContent-Disposition: form-data; name=\"image\"; filename=\"$filename\"\r\nContent-Type: $mime\r\n\r\n").toByteArray(Charsets.UTF_8))
        out.write(image)
        out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        val conn = URL("$base/images/edits").openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = 30_000
        conn.readTimeout = 180_000
        conn.doOutput = true
        conn.setRequestProperty("Authorization", "Bearer $key")
        conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
        conn.setRequestProperty("User-Agent", "Zritm/Android")
        try {
            conn.outputStream.use { it.write(out.toByteArray()) }
            val code = conn.responseCode
            val bytes = (if (code in 200..299) conn.inputStream else conn.errorStream)?.use { it.readBytes() } ?: ByteArray(0)
            val text = String(bytes, Charsets.UTF_8)
            if (code !in 200..299) {
                val msg = runCatching { JSONObject(text).optJSONObject("error")?.optString("message") }.getOrNull()
                throw IllegalStateException(msg?.takeIf { it.isNotBlank() } ?: "Ошибка image API: HTTP $code")
            }
            val b64 = JSONObject(text).optJSONArray("data")?.optJSONObject(0)?.optString("b64_json").orEmpty()
            if (b64.isBlank()) throw IllegalStateException("Image API не вернул изображение")
            android.util.Base64.decode(b64, android.util.Base64.DEFAULT)
        } finally {
            conn.disconnect()
        }
    }
}
