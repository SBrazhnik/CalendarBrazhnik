package app.calstats

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

@Serializable
data class SharedObjectMember(val id: Int, val name: String, val email: String = "", val role: String = "view")

@Serializable
data class SharedObjectInfo(
    val id: Int, val kind: String, val title: String = "", val owner: Int = 0, val ownerName: String = "",
    val version: Int = 1, val updated: Long = 0, val created: Long = 0, val role: String = "view",
    val members: List<SharedObjectMember> = emptyList(), val data: JsonObject = JsonObject(emptyMap()), val myId: Int = 0,
)

/** Серверный слой универсального совместного доступа: заметки, документы, проекты. */
object SharedObjects {
    private fun req(ctx: Context, route: String, body: JsonObject? = null): JsonObject =
        Cloud.request(ctx, route, body?.toString(), gzip = body != null)

    fun list(ctx: Context): List<SharedObjectInfo> {
        val o = req(ctx, "share_list")
        return o["items"]?.jsonArray?.mapNotNull { e -> runCatching { Cloud.json.decodeFromJsonElement(SharedObjectInfo.serializer(), e) }.getOrNull() } ?: emptyList()
    }

    fun create(ctx: Context, kind: String, title: String, data: JsonObject): Int {
        val o = req(ctx, "share_create", buildJsonObject { put("kind", kind); put("title", title); put("data", data) })
        return o["id"]?.jsonPrimitive?.intOrNull ?: 0
    }

    fun save(ctx: Context, id: Int, base: Int, title: String, data: JsonObject): Int {
        val o = req(ctx, "share_save", buildJsonObject { put("id", id); put("base", base); put("title", title); put("data", data) })
        return o["version"]?.jsonPrimitive?.intOrNull ?: (base + 1)
    }

    fun invite(ctx: Context, id: Int, phone: String, role: String): SharedObjectMember? {
        val o = req(ctx, "share_invite", buildJsonObject { put("id", id); put("phone", phone); put("role", role) })
        return runCatching { Cloud.json.decodeFromJsonElement(SharedObjectMember.serializer(), o["user"]!!.jsonObject) }.getOrNull()
    }

    fun revoke(ctx: Context, id: Int, userId: Int) { req(ctx, "share_revoke", buildJsonObject { put("id", id); put("user", userId) }) }
    fun delete(ctx: Context, id: Int) { req(ctx, "share_delete", buildJsonObject { put("id", id) }) }
}
