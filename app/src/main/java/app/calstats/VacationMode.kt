package app.calstats

import android.content.Context
import java.time.LocalDate

/** Режим отпуска или болезни: на выбранные даты привычки и напоминания на паузе. */
object VacationMode {
    private fun p(ctx: Context) = ctx.getSharedPreferences("vacation", Context.MODE_PRIVATE)

    data class Info(val mode: String, val from: LocalDate, val until: LocalDate) {
        val title: String get() = if (mode == "sick") "Режим болезни" else "Режим отпуска"
        val emoji: String get() = if (mode == "sick") "🤒" else "🏖"
    }

    /** Действует ли режим сегодня. */
    fun info(ctx: Context, today: LocalDate = LocalDate.now()): Info? {
        val prefs = p(ctx)
        val from = prefs.getString("from", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val until = prefs.getString("until", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        if (today.isBefore(from) || today.isAfter(until)) return null
        return Info(prefs.getString("mode", "vacation") ?: "vacation", from, until)
    }

    fun set(ctx: Context, mode: String, from: LocalDate, until: LocalDate) {
        p(ctx).edit().putString("mode", mode).putString("from", from.toString()).putString("until", until.toString()).apply()
    }

    fun clear(ctx: Context) {
        p(ctx).edit().remove("from").remove("until").apply()
    }

    fun active(ctx: Context, today: LocalDate = LocalDate.now()): Boolean = info(ctx, today) != null
}
