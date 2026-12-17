package app.calstats

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/** Задача совместного проекта (хранится в облаке zritm.ru). */
@Serializable
data class SharedTask(
    val id: String = "",
    val title: String = "",
    val done: Boolean = false,
    val who: String = "",
    val due: String = "",
    val note: String = "",
)

@Serializable
data class SharedProjectData(val tasks: List<SharedTask> = emptyList(), val notes: String = "")

@Serializable
data class SharedMember(val id: Int, val name: String, val email: String = "")

@Serializable
data class SharedProject(
    val id: Int,
    val name: String = "",
    val color: Int = 0,
    val owner: Int = 0,
    val ownerName: String = "",
    val version: Int = 1,
    val updated: Long = 0,
    val created: Long = 0,
    val members: List<SharedMember> = emptyList(),
    val data: SharedProjectData = SharedProjectData(),
    val myId: Int = 0,
)

private fun SharedProjectData.toJson(): JsonObject = buildJsonObject {
    put("notes", notes)
    put("tasks", buildJsonArray {
        tasks.forEach { t ->
            add(buildJsonObject {
                put("id", t.id); put("title", t.title); put("done", t.done)
                put("who", t.who); put("due", t.due); put("note", t.note)
            })
        }
    })
}

/** Облачные совместные проекты и поиск пользователей по номеру телефона. */
object SharedProjects {
    private fun req(ctx: Context, route: String, body: JsonObject? = null): JsonObject =
        Cloud.request(ctx, route, body?.toString(), gzip = body != null)

    fun list(ctx: Context): List<SharedProject> {
        val o = req(ctx, "shared_projects")
        return o["items"]?.jsonArray?.mapNotNull { e ->
            runCatching { Cloud.json.decodeFromJsonElement(SharedProject.serializer(), e) }.getOrNull()
        } ?: emptyList()
    }

    fun create(ctx: Context, name: String, color: Int, data: SharedProjectData = SharedProjectData()): Int {
        val o = req(ctx, "shared_create", buildJsonObject {
            put("name", name); put("color", color); put("data", data.toJson())
        })
        return o["id"]?.jsonPrimitive?.intOrNull ?: 0
    }

    fun save(ctx: Context, p: SharedProject, name: String, color: Int, data: SharedProjectData): Int {
        val o = req(ctx, "shared_save", buildJsonObject {
            put("id", p.id); put("base", p.version); put("name", name); put("color", color); put("data", data.toJson())
        })
        return o["version"]?.jsonPrimitive?.intOrNull ?: (p.version + 1)
    }

    /** Проверить, есть ли пользователь приложения с таким номером. Возвращает имя или null. */
    fun findPhone(ctx: Context, phone: String): String? {
        val o = req(ctx, "phone_find", buildJsonObject { put("phone", phone) })
        if (o["found"]?.jsonPrimitive?.booleanOrNull != true) return null
        return o["user"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Пользователь найден"
    }

    fun invite(ctx: Context, id: Int, phone: String): String {
        val o = req(ctx, "shared_invite", buildJsonObject { put("id", id); put("phone", phone) })
        return o["user"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    fun delete(ctx: Context, id: Int) { req(ctx, "shared_delete", buildJsonObject { put("id", id) }) }

    fun leave(ctx: Context, id: Int) { req(ctx, "shared_leave", buildJsonObject { put("id", id) }) }
}
