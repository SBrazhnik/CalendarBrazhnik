package app.calstats

/** Календарь на телефоне (Google или локальный). */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val accountType: String,
    val color: Int,
    val writable: Boolean,
    val visible: Boolean,
    val primary: Boolean,
) {
    /** Ключ, одинаковый на любом телефоне с тем же аккаунтом (в отличие от id). */
    val key: String get() = "$accountName|$accountType|$name"
}

/** Одно конкретное проведение события (повторяющиеся события дают несколько). */
data class EventInstance(
    val eventId: Long,
    val title: String,
    val begin: Long,
    val end: Long,
    val allDay: Boolean,
    val color: Int,
    val calendarId: Long,
)

/**
 * Одно и то же событие из разных календарей (например, «Дни рождения» двух аккаунтов Google) — показываем один раз.
 */
fun List<EventInstance>.distinctEvents(): List<EventInstance> =
    distinctBy { listOf(it.title.trim().lowercase(), it.begin, it.end, it.allDay) }

/** Цвет события, доступный для аккаунта (у Google их 11). */
data class EventColorOption(val key: String, val color: Int)

/** Полные данные события для редактирования. */
data class EventDetails(
    val id: Long,
    val calendarId: Long,
    val title: String,
    val description: String,
    val dtStart: Long,
    val dtEnd: Long?,
    val allDay: Boolean,
    val colorKey: String?,
    val recurring: Boolean,
    val rrule: String? = null,
    val durationMs: Long? = null,
    val reminders: List<Int> = emptyList(),
    val location: String = "",
)

/** Название направления, назначенное цвету. */
data class DirectionSetting(
    val color: Int,
    val name: String,
    val hidden: Boolean = false,
    /** Свой цвет для показа в приложении (любой из палитры). */
    val display: Int? = null,
)

/**
 * Своё направление: любое название и любой цвет. События попадают в него по цвету Google
 * ([eventColor] — один из цветов календаря) и/или по словам в названии ([keywords]).
 */
data class CustomDirection(
    val id: String,
    val name: String,
    val display: Int,
    val eventColor: Int? = null,
    val keywords: List<String> = emptyList(),
    val hidden: Boolean = false,
) {
    fun matches(title: String, color: Int): Boolean =
        keywords.any { it.isNotBlank() && title.contains(it.trim(), ignoreCase = true) } || (eventColor != null && eventColor == color)
}

/** Всё, что приложение хранит само (события хранятся в Google Календаре). */
data class AppData(
    val directions: Map<Int, DirectionSetting> = emptyMap(),
    val excludedCalendars: Set<String> = emptySet(),
    val includeFuture: Boolean = false,
    val lastCalendarKey: String? = null,
    val custom: List<CustomDirection> = emptyList(),
)

/** Задача. Хранится в приложении и входит в резервную копию. */
data class TaskItem(
    val id: Long,
    val title: String,
    val notes: String = "",
    val due: java.time.LocalDate? = null,
    val color: Int? = null,
    val done: Boolean = false,
    val doneAt: Long? = null,
    val created: Long = System.currentTimeMillis(),
)
