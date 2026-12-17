package app.calstats

import android.content.Context
import app.calstats.work.Issue
import app.calstats.work.Project
import app.calstats.work.ProjectMember
import app.calstats.work.Sprint
import app.calstats.work.Status
import app.calstats.work.WorkStore
import app.calstats.work.Workspace
import app.calstats.work.newId
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.security.MessageDigest

@Serializable
data class SharedMember(val id: Int, val name: String, val email: String = "")

/** Общий проект на сервере: метаданные + полный снимок проекта, спринтов и задач. */
@Serializable
data class SharedProjectInfo(
    val id: Int,
    val name: String = "",
    val color: Int = 0,
    val owner: Int = 0,
    val ownerName: String = "",
    val version: Int = 1,
    val updated: Long = 0,
    val created: Long = 0,
    val members: List<SharedMember> = emptyList(),
    val myId: Int = 0,
    val data: JsonObject = JsonObject(emptyMap()),
)

/** Полный снимок общего проекта для облака — тот же проект, что и у обычных проектов. */
@Serializable
data class SharedProjectBundle(
    val project: Project,
    val sprints: List<Sprint> = emptyList(),
    val issues: List<Issue> = emptyList(),
)

/** Облачные общие проекты и поиск пользователей по номеру телефона. */
object SharedProjects {
    private fun req(ctx: Context, route: String, body: JsonObject? = null): JsonObject =
        Cloud.request(ctx, route, body?.toString(), gzip = body != null)

    fun list(ctx: Context): List<SharedProjectInfo> {
        val o = req(ctx, "shared_projects")
        return o["items"]?.jsonArray?.mapNotNull { e ->
            runCatching { Cloud.json.decodeFromJsonElement(SharedProjectInfo.serializer(), e) }.getOrNull()
        } ?: emptyList()
    }

    fun create(ctx: Context, name: String, color: Int, data: JsonObject): Int {
        val o = req(ctx, "shared_create", buildJsonObject {
            put("name", name); put("color", color); put("data", data)
        })
        return o["id"]?.jsonPrimitive?.intOrNull ?: 0
    }

    fun save(ctx: Context, id: Int, base: Int, name: String, color: Int, data: JsonObject): Int {
        val o = req(ctx, "shared_save", buildJsonObject {
            put("id", id); put("base", base); put("name", name); put("color", color); put("data", data)
        })
        return o["version"]?.jsonPrimitive?.intOrNull ?: (base + 1)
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

/** Сборка снимка проекта, хеши и применение снимков к локальному Workspace. */
object SharedProjectSyncUtil {
    fun sanitize(p: Project): Project = p.copy(
        sharedId = null, sharedVersion = 0, sharedOwner = false,
        sharedMembers = emptyList(), sharedOwnerName = "", sharedHash = "",
    )

    fun bundle(w: Workspace, p: Project): SharedProjectBundle = SharedProjectBundle(
        project = sanitize(p),
        sprints = w.sprints.filter { it.projectId == p.id },
        issues = w.issues.filter { it.projectId == p.id },
    )

    fun json(b: SharedProjectBundle): JsonObject =
        WorkStore.json.encodeToJsonElement(SharedProjectBundle.serializer(), b).jsonObject

    fun fromJson(o: JsonObject): SharedProjectBundle? =
        runCatching { WorkStore.json.decodeFromJsonElement(SharedProjectBundle.serializer(), o) }.getOrNull()

    fun hash(b: SharedProjectBundle): String {
        val d = MessageDigest.getInstance("SHA-256").digest(json(b).toString().toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }

    fun owner(w: Workspace, info: SharedProjectInfo): Boolean = info.owner == info.myId

    fun members(info: SharedProjectInfo): List<ProjectMember> =
        info.members.map { ProjectMember(it.id, it.name, it.email) }

    /** Применить удалённый снимок к локальному проекту (с тем же id). */
    fun applyRemote(w: Workspace, info: SharedProjectInfo, b: SharedProjectBundle, version: Int, hash: String): Workspace {
        val project = b.project.copy(
            sharedId = info.id, sharedVersion = version, sharedOwner = owner(w, info),
            sharedMembers = members(info), sharedOwnerName = info.ownerName, sharedHash = hash,
        )
        val exists = w.projects.any { it.id == project.id }
        return w.copy(
            projects = if (exists) w.projects.map { if (it.id == project.id) project else it } else w.projects + project,
            sprints = w.sprints.filter { it.projectId != project.id } + b.sprints.map { it.copy(projectId = project.id) },
            issues = w.issues.filter { it.projectId != project.id } + b.issues.map { it.copy(projectId = project.id) },
        )
    }

    /** Обновить только участников/версию/владельца, не трогая задачи. */
    fun updateMeta(w: Workspace, projectId: String, info: SharedProjectInfo, version: Int, hash: String): Workspace =
        w.copy(projects = w.projects.map { p ->
            if (p.id != projectId) p else p.copy(
                sharedId = info.id, sharedVersion = version, sharedOwner = owner(w, info),
                sharedMembers = members(info), sharedOwnerName = info.ownerName, sharedHash = hash,
            )
        })

    /** Старый формат общего проекта (простой список задач) → полноценный локальный проект. */
    fun legacy(w: Workspace, info: SharedProjectInfo): SharedProjectBundle? {
        val tasks = info.data["tasks"]?.jsonArray ?: return null
        val pid = "shr_${info.id}"
        val project = Project(
            id = pid, key = app.calstats.work.WorkOps.suggestKey(info.name.ifBlank { "Общий проект" }),
            name = info.name.ifBlank { "Общий проект" }, color = info.color,
            description = info.data["notes"]?.jsonPrimitive?.contentOrNull.orEmpty(),
        )
        val issues = tasks.mapIndexed { idx, el ->
            val o = el.jsonObject
            val who = o["who"]?.jsonPrimitive?.contentOrNull.orEmpty()
            Issue(
                id = o["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: newId(),
                projectId = pid, number = idx + 1,
                title = o["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: "Задача",
                description = o["note"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                status = if (o["done"]?.jsonPrimitive?.booleanOrNull == true) Status.DONE else Status.TODO,
                due = o["due"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() },
                assigneeId = when {
                    who.isBlank() -> null
                    who == w.meName -> app.calstats.work.ME
                    else -> w.people.firstOrNull { it.name == who }?.id
                },
            )
        }
        return SharedProjectBundle(project, emptyList(), issues)
    }
}
