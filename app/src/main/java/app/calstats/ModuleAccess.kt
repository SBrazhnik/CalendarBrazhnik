package app.calstats

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class ModuleAccessGrant(
    val ownerId: Int = 0, val userId: Int = 0, val module: String = "", val role: String = "view",
    val created: Long = 0, val updated: Long = 0, val ownerName: String = "", val userName: String = "",
)

data class ModuleAccessList(val myId: Int, val items: List<ModuleAccessGrant>)

/** Права на уровне разделов: кто и с какой ролью открыл модуль владельцу/участнику. */
object ModuleAccess {
    private fun req(ctx: Context, route: String, body: JsonObject? = null): JsonObject =
        Cloud.request(ctx, route, body?.toString(), gzip = body != null)

    fun list(ctx: Context): ModuleAccessList {
        val o = req(ctx, "module_access_list")
        val items = o["items"]?.jsonArray?.mapNotNull { e -> runCatching { Cloud.json.decodeFromJsonElement(ModuleAccessGrant.serializer(), e) }.getOrNull() } ?: emptyList()
        return ModuleAccessList(o["myId"]?.jsonPrimitive?.intOrNull ?: 0, items)
    }

    fun invite(ctx: Context, module: String, phone: String, role: String): ModuleAccessGrant? {
        val o = req(ctx, "module_access_invite", buildJsonObject { put("module", module); put("phone", phone); put("role", role) })
        val u = o["user"]?.jsonObject ?: return null
        return runCatching {
            ModuleAccessGrant(userId = u["id"]!!.jsonPrimitive.intOrNull ?: 0, userName = u["name"]?.jsonPrimitive?.contentOrNull.orEmpty(), role = u["role"]?.jsonPrimitive?.contentOrNull ?: "view", module = module)
        }.getOrNull()
    }

    fun revoke(ctx: Context, module: String, userId: Int) {
        req(ctx, "module_access_revoke", buildJsonObject { put("module", module); put("user", userId) })
    }
}
