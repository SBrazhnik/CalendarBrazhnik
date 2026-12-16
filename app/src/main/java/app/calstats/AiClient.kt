package app.calstats

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL

/** Запрос к OpenAI-совместимому чату: свой ключ и адрес из настроек или общий ключ сервера zritm.ru. */
object AiClient {
    private val json = Json { ignoreUnknownKeys = true }

    fun ask(
        endpoint: String, key: String, model: String, system: String,
        history: List<MainViewModel.AiMsg>, ctx: android.content.Context? = null,
    ): String {
        val messages = buildJsonArray {
            addJsonObject { put("role", "system"); put("content", system) }
            history.takeLast(12).forEach { m ->
                addJsonObject { put("role", if (m.fromUser) "user" else "assistant"); put("content", m.text) }
            }
        }
        // Своего ключа нет — используем общий ключ на сервере (нужен вход в аккаунт zritm.ru)
        if (key.isBlank()) {
            if (ctx == null || !Cloud.loggedIn(ctx)) {
                throw IllegalStateException("Нужен ключ API или вход в аккаунт zritm.ru — откройте настройки помощника")
            }
            val obj = Cloud.request(ctx, "ai", buildJsonObject { put("messages", messages) }.toString(), gzip = true)
            val content = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            return content?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Пустой ответ модели")
        }
        if (endpoint.isBlank()) throw IllegalStateException("Не указан адрес сервера")
        val url = URL(endpoint.trim().trimEnd('/') + "/chat/completions")
        val body = buildJsonObject {
            put("model", model.ifBlank { "gpt-4o-mini" })
            put("temperature", 0.3)
            put("messages", messages)
        }.toString()
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 90_000
            c.requestMethod = "POST"
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "Zritm/Android")
            c.setRequestProperty("Authorization", "Bearer $key")
            c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = c.responseCode
            val resp = (if (code in 200..299) c.inputStream else c.errorStream)
                ?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) throw IllegalStateException("HTTP $code: " + resp.take(300))
            val obj = json.parseToJsonElement(resp).jsonObject
            val content = obj["choices"]?.jsonArray?.firstOrNull()?.jsonObject
                ?.get("message")?.jsonObject?.get("content")?.jsonPrimitive?.contentOrNull
            return content?.takeIf { it.isNotBlank() } ?: throw IllegalStateException("Пустой ответ модели")
        } finally {
            c.disconnect()
        }
    }
}
