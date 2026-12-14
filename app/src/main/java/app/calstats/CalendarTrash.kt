package app.calstats

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

/** Удалённое событие календаря — хранится, чтобы его можно было восстановить. */
@Serializable
data class CalTrashEvent(
    val id: String = UUID.randomUUID().toString(),
    val calendarKey: String = "",
    val calendarId: Long = 0,
    val title: String = "",
    val description: String = "",
    val dtStart: Long = 0,
    val dtEnd: Long? = null,
    val allDay: Boolean = false,
    val colorKey: String? = null,
    val rrule: String? = null,
    val reminders: List<Int> = emptyList(),
    val deletedAt: Long = System.currentTimeMillis(),
)

/** Временная корзина событий календаря: удалил — можно вернуть (по умолчанию 30 дней). */
object CalendarTrash {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private fun p(ctx: Context) = ctx.getSharedPreferences("cal_trash", Context.MODE_PRIVATE)

    fun retentionDays(ctx: Context): Int = p(ctx).getInt("days", 30).coerceIn(1, 365)
    fun setRetentionDays(ctx: Context, days: Int) = p(ctx).edit().putInt("days", days.coerceIn(1, 365)).apply()

    fun list(ctx: Context): List<CalTrashEvent> =
        runCatching { json.decodeFromString<List<CalTrashEvent>>(p(ctx).getString("items", "[]")!!) }.getOrDefault(emptyList())
            .sortedByDescending { it.deletedAt }

    private fun save(ctx: Context, items: List<CalTrashEvent>) {
        p(ctx).edit().putString("items", json.encodeToString(items)).apply()
    }

    @Synchronized
    fun add(ctx: Context, e: CalTrashEvent) {
        prune(ctx)
        save(ctx, list(ctx).filter { it.id != e.id } + e)
    }

    fun remove(ctx: Context, id: String) = save(ctx, list(ctx).filter { it.id != id })

    /** Убрать то, что хранится дольше срока. */
    @Synchronized
    fun prune(ctx: Context) {
        val cut = System.currentTimeMillis() - retentionDays(ctx) * 86_400_000L
        val cur = list(ctx)
        val keep = cur.filter { it.deletedAt >= cut }
        if (keep.size != cur.size) save(ctx, keep)
    }
}
