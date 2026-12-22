package app.calstats.work

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.LocalTime

/** Событие общего календаря приложения (без привязки к системному Google-календарю). */
@Serializable
data class SharedCalEvent(
    val id: String,
    val title: String,
    val date: String,
    val time: String = "",
    val minutes: Int = 60,
    val note: String = "",
)

@Serializable
data class SharedCalendarData(val events: List<SharedCalEvent> = emptyList())

object SharedCalendarTime {
    fun start(e: SharedCalEvent): Long? = runCatching {
        LocalDate.parse(e.date).atTime(if (e.time.isBlank()) LocalTime.of(9, 0) else LocalTime.parse(e.time))
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    }.getOrNull()

    fun end(e: SharedCalEvent): Long? = start(e)?.plus(e.minutes.coerceAtLeast(1) * 60_000L)

    fun overlaps(a: SharedCalEvent, b: SharedCalEvent): Boolean {
        val asl = start(a) ?: return false
        val bsl = start(b) ?: return false
        val ae = end(a) ?: return false
        val be = end(b) ?: return false
        return asl < be && bsl < ae
    }
}
