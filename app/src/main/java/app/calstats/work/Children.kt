package app.calstats.work

import app.calstats.Fmt
import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

@Serializable
data class Child(
    val id: String,
    val name: String,
    val emoji: String = "🧒",
    val birthDate: String? = null,
    val school: String = "",
    val notes: String = "",
    val stars: Int = 0,
    val archived: Boolean = false,
)

@Serializable
data class GrowthRecord(
    val id: String,
    val childId: String,
    val date: String,
    val heightCm: Double? = null,
    val weightKg: Double? = null,
    val note: String = "",
)

@Serializable
data class Vaccination(
    val id: String,
    val childId: String,
    val name: String,
    val due: String,
    val done: Boolean = false,
    val doneDate: String? = null,
    val note: String = "",
)

@Serializable
data class ChildChore(
    val id: String,
    val childId: String,
    val title: String,
    val reward: Int = 1,
    val lastDone: String? = null,
    val times: Int = 0,
)

/** «Дети»: возраст, прививки, рост и поручения. */
object Children {
    fun age(birthDate: String?, today: LocalDate = LocalDate.now()): String {
        val d = birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return ""
        if (d.isAfter(today)) return ""
        val p = Period.between(d, today)
        return when {
            p.years >= 1 ->
                p.years.toString() + " " + Fmt.plural(p.years.toLong(), "год", "года", "лет") +
                    if (p.months > 0 && p.years < 4) " " + p.months + " мес." else ""
            else -> p.months.toString() + " " + Fmt.plural(p.months.toLong(), "месяц", "месяца", "месяцев")
        }
    }

    fun vaccinationStatus(v: Vaccination, today: LocalDate): String {
        if (v.done) return "сделано" + (v.doneDate?.let { d -> " " + Fmt.dateNoYear(LocalDate.parse(d)) } ?: "")
        val d = runCatching { LocalDate.parse(v.due) }.getOrNull() ?: return v.due
        val left = ChronoUnit.DAYS.between(today, d)
        return when {
            left < 0 -> "просрочено на ${-left} дн."
            left == 0L -> "сегодня"
            left <= 14 -> "через $left дн. · " + Fmt.dateNoYear(d)
            else -> Fmt.date(d)
        }
    }

    /** Напоминания для утренней сводки: прививки и осмотры — просроченные и ближайшие 7 дней. */
    fun vaccinationAlerts(w: Workspace, today: LocalDate): List<String> {
        val names = w.children.associate { it.id to it.name }
        return w.vaccinations.filter { !it.done }.sortedBy { it.due }.mapNotNull { v ->
            val d = runCatching { LocalDate.parse(v.due) }.getOrNull() ?: return@mapNotNull null
            val left = ChronoUnit.DAYS.between(today, d)
            val who = names[v.childId]?.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()
            when {
                left < 0L -> "💉 Просрочено: ${v.name}$who — ${-left} дн."
                left == 0L -> "💉 Сегодня: ${v.name}$who"
                left in 1..7 -> "💉 Через $left дн.: ${v.name}$who"
                else -> null
            }
        }.take(5)
    }
}
