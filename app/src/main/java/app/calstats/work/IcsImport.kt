package app.calstats.work

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Простой импорт событий из файла .ics (Google, Apple, Samsung и др.). Повторы переносятся как первое событие. */
object IcsImport {
    data class Ev(
        val title: String, val begin: LocalDateTime, val end: LocalDateTime,
        val allDay: Boolean, val location: String = "", val description: String = "",
    )

    fun parse(text: String): List<Ev> {
        if (text.isBlank()) return emptyList()
        // Склеиваем перенесённые строки: продолжение начинается с пробела или табуляции
        val unfolded = text.replace("\r\n", "\n").replace("\r", "\n")
            .replace(Regex("\\n[ \\t]"), "")
        val out = ArrayList<Ev>()
        var block: MutableList<String>? = null
        for (line in unfolded.split('\n')) {
            val l = line.trim()
            when {
                l.equals("BEGIN:VEVENT", ignoreCase = true) -> block = ArrayList()
                l.equals("END:VEVENT", ignoreCase = true) -> {
                    block?.let { b -> parseBlock(b)?.let { out += it } }
                    block = null
                }
                block != null && l.isNotEmpty() -> block.add(line)
            }
        }
        return out.distinctBy { it.title + "|" + it.begin + "|" + it.allDay }.sortedBy { it.begin }
    }

    private fun unescape(s: String): String = s
        .replace("\\n", "\n").replace("\\N", "\n")
        .replace("\\,", ",").replace("\\;", ";").replace("\\\\", "\\")

    private fun parseBlock(lines: List<String>): Ev? {
        val props = HashMap<String, Pair<String, String>>() // имя → (параметры, значение)
        for (raw in lines) {
            val idx = raw.indexOf(':')
            if (idx <= 0) continue
            val left = raw.substring(0, idx)
            val value = raw.substring(idx + 1)
            val name = left.substringBefore(';').uppercase()
            val params = left.substringAfter(';', "")
            if (name !in props) props[name] = params to value
        }
        val title = props["SUMMARY"]?.second?.let(::unescape)?.trim().orEmpty()
            .ifBlank { "Событие из календаря" }
        val (startParams, startVal) = props["DTSTART"] ?: return null
        val zone = ZoneId.systemDefault()
        fun mkdt(params: String, value: String): Pair<LocalDateTime, Boolean>? {
            val v = value.trim()
            // VALUE=DATE или просто 8 цифр без времени → событие на весь день
            val dateOnly = Regex("""^\d{8}$""").matches(v) || Regex("(?i)VALUE=DATE").containsMatchIn(params)
            if (dateOnly) {
                val d = runCatching { LocalDate.of(v.take(4).toInt(), v.substring(4, 6).toInt(), v.substring(6, 8).toInt()) }.getOrNull() ?: return null
                return d.atTime(LocalTime.MIDNIGHT) to true
            }
            val m = Regex("""^(\d{4})(\d{2})(\d{2})T(\d{2})(\d{2})(\d{2})?(Z)?$""").find(v) ?: return null
            val local = runCatching {
                LocalDateTime.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt(),
                    m.groupValues[4].toInt(), m.groupValues[5].toInt(), m.groupValues[6].toIntOrNull() ?: 0)
            }.getOrNull() ?: return null
            if (m.groupValues[7] == "Z") {
                return local.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDateTime() to false
            }
            val tzid = Regex("(?i)TZID=([^;]+)").find(params)?.groupValues?.get(1)?.trim()
            if (!tzid.isNullOrBlank()) {
                val z = runCatching { ZoneId.of(tzid) }.getOrNull()
                if (z != null) return local.atZone(z).withZoneSameInstant(zone).toLocalDateTime() to false
            }
            return local to false
        }
        val (begin, allDay) = mkdt(startParams, startVal) ?: return null
        val end: LocalDateTime = props["DTEND"]?.let { (p, v) -> mkdt(p, v)?.first } ?: if (allDay) {
            begin.plusDays(1)
        } else begin.plusHours(1)
        return Ev(
            title = title,
            begin = begin,
            end = if (end.isAfter(begin)) end else begin.plusHours(1),
            allDay = allDay,
            location = props["LOCATION"]?.second?.let(::unescape)?.trim().orEmpty(),
            description = props["DESCRIPTION"]?.second?.let(::unescape)?.trim().orEmpty(),
        )
    }
}
