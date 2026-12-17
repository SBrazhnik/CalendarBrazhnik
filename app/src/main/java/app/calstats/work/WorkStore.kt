package app.calstats.work

import android.content.Context
import app.calstats.SecretBox
import app.calstats.TaskStore
import kotlinx.serialization.json.Json
import java.io.File

/** Хранение рабочего пространства в work.json; содержимое зашифровано ключом Android Keystore. */
class WorkStore(private val context: Context) {
    private val file: File get() = File(context.filesDir, "work.json")

    private val bak: File get() = File(context.filesDir, "work.json.bak")

    private fun readText(f: File): String? {
        val raw = runCatching { f.readText() }.getOrNull() ?: return null
        return if (SecretBox.isEncrypted(raw)) SecretBox.decrypt(raw) else raw
    }

    private fun decode(f: File): Workspace? = runCatching {
        val text = readText(f) ?: return null
        json.decodeFromString(Workspace.serializer(), text)
    }.getOrNull()

    /** Время последней записи файла — чтобы не перечитывать его без нужды. */
    fun stamp(): Long = file.lastModified()

    private fun encoded(w: Workspace) = SecretBox.encrypt(json.encodeToString(Workspace.serializer(), w))

    private fun write(w: Workspace, keepBackup: Boolean) {
        val text = encoded(w)
        val tmp = File(context.filesDir, "work.json.tmp")
        tmp.writeText(text)
        if (keepBackup) runCatching { if (file.exists() && file.length() > 0) file.copyTo(bak, overwrite = true) }
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }

    fun load(): Workspace {
        val f = file
        if (f.exists()) {
            val raw = runCatching { f.readText() }.getOrNull()
            val plainOld = raw != null && raw.isNotEmpty() && !SecretBox.isEncrypted(raw)
            decode(f)?.let { w ->
                if (plainOld) {
                    // Переводим старый открытый work.json в зашифрованный и убираем открытую .bak
                    runCatching { write(w, keepBackup = false); bak.delete() }
                }
                return w
            }
            // Файл повреждён: сохраняем его копию для разбора и берём предыдущую версию, а не пустые данные.
            runCatching { f.copyTo(File(context.filesDir, "work.broken-${System.currentTimeMillis()}.json"), overwrite = true) }
            bak.takeIf { it.exists() }?.let(::decode)?.let { return it }
            return Workspace()
        }
        val migrated = migrateOldTasks()
        save(migrated)
        return migrated
    }

    @Synchronized
    fun save(w: Workspace) {
        write(w, keepBackup = true)
    }

    /** Простые задачи из прошлых версий → проект «Личное». */
    private fun migrateOldTasks(): Workspace {
        val old = TaskStore(context).load()
        val project = Project(id = newId(), key = "ЛИЧ", name = "Личное", color = PALETTE[0])
        var n = 1
        val issues = old.map { t ->
            Issue(
                id = newId(),
                projectId = project.id,
                number = n++,
                title = t.title,
                description = t.notes,
                status = if (t.done) Status.DONE else Status.TODO,
                assigneeId = ME,
                due = t.due?.toString(),
                color = t.color,
                created = t.created,
                updated = t.doneAt ?: t.created,
                resolvedAt = t.doneAt,
                order = n.toDouble(),
            )
        }
        return Workspace(projects = listOf(project.copy(nextNumber = n)), issues = issues)
    }

    companion object {
        val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
            coerceInputValues = true
        }
    }
}
