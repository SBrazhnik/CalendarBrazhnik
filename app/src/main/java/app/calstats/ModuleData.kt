package app.calstats

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class ModuleDataInfo(
    val ownerId: Int = 0, val ownerName: String = "", val module: String = "",
    val version: Int = 1, val updated: Long = 0, val role: String = "", val shared: Boolean = false,
    val data: JsonObject = JsonObject(emptyMap()),
)

data class ModuleDataList(val myId: Int, val items: List<ModuleDataInfo>)

/** Синхронизация снимков разделов по правам ModuleAccess. */
object ModuleData {
    private fun req(ctx: Context, route: String, body: JsonObject? = null): JsonObject =
        Cloud.request(ctx, route, body?.toString(), gzip = body != null)

    fun list(ctx: Context): ModuleDataList {
        val o = req(ctx, "module_data_list")
        val items = o["items"]?.jsonArray?.mapNotNull { e -> runCatching { Cloud.json.decodeFromJsonElement(ModuleDataInfo.serializer(), e) }.getOrNull() } ?: emptyList()
        return ModuleDataList(o["myId"]?.jsonPrimitive?.intOrNull ?: 0, items)
    }

    fun save(ctx: Context, module: String, owner: Int, base: Int, data: JsonObject): Int {
        val o = req(ctx, "module_data_save", buildJsonObject { put("module", module); put("owner", owner); put("base", base); put("data", data) })
        return o["version"]?.jsonPrimitive?.intOrNull ?: (base + 1)
    }
}
