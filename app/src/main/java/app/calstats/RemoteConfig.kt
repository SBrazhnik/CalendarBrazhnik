package app.calstats

import android.content.Context
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject

/** Настройки, приходящие с zritm.ru (маршрут config). Меняются без пересборки APK. */
object RemoteConfig {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("remote_config", Context.MODE_PRIVATE)

    fun imageModel(ctx: Context): String = sp(ctx).getString("image_ai_model", null)?.takeIf { it.isNotBlank() } ?: "gpt-image-2"
    fun imagePrompt(ctx: Context): String = sp(ctx).getString("image_ai_prompt", "") ?: ""
    fun modulePrompt(ctx: Context, module: String): String = sp(ctx).getString("ai_prompt_$module", "") ?: ""
    fun categoryStyles(ctx: Context): JsonObject? = runCatching {
        Json.parseToJsonElement(sp(ctx).getString("category_styles", "") ?: "").jsonObject
    }.getOrNull()
    fun appliedCategoryStyleVersion(ctx: Context): String = sp(ctx).getString("category_styles_applied", "") ?: ""
    fun markCategoryStyleApplied(ctx: Context, version: String) { sp(ctx).edit().putString("category_styles_applied", version).apply() }

    /** Обновить кэш с сервера. Возвращает true, если что-то прочитано. */
    suspend fun refresh(ctx: Context): Boolean {
        if (!Cloud.loggedIn(ctx)) return false
        return runCatching {
            val obj = Cloud.request(ctx, "config")
            val cfg = obj["config"]?.jsonObject ?: return@runCatching false
            val ed = sp(ctx).edit()
            (cfg["image_ai_model"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }?.let { ed.putString("image_ai_model", it) }
            (cfg["image_ai_prompt"] as? JsonPrimitive)?.contentOrNull?.let { ed.putString("image_ai_prompt", it) }
            cfg["ai_prompts"]?.jsonObject?.forEach { (module, v) ->
                (v as? JsonPrimitive)?.contentOrNull?.let { ed.putString("ai_prompt_$module", it) }
            }
            cfg["category_styles"]?.jsonObject?.let { ed.putString("category_styles", it.toString()) }
            ed.apply()
            true
        }.getOrDefault(false)
    }
}
