package app.calstats.ui

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.BookStatus
import app.calstats.work.Status
import app.calstats.work.TxType
import java.time.LocalDate

/** «Мой год»: итоги года по данным приложения — время, дела, деньги, здоровье. */
@Composable
fun YearReportDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val w = vm.work
    val year = vm.today.year
    val yearStart = LocalDate.of(year, 1, 1)
    val yearEnd = LocalDate.of(year, 12, 31)

    val report: YearReport = remember(vm.instances, vm.data, w, year) {
        val zone = vm.zone
        val a = yearStart.atStartOfDay(zone).toInstant().toEpochMilli()
        val b = yearEnd.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val evs = vm.instances.filter { !it.allDay && it.end > a && it.begin < b }
        val mins = evs.groupBy { it.color }.mapValues { (_, list) ->
            list.sumOf { maxOf(0L, (minOf(it.end, b) - maxOf(it.begin, a)) / 60_000) }
        }
        val dirs = mins.filter { vm.data.directions[it.key]?.hidden != true }
            .map { (c, m) -> Triple(vm.directionName(c) ?: "Без названия", m / 60, vm.directionDisplay(c)) }
            .sortedByDescending { it.second }
            .take(7)
        val done = w.issues.count { it.assigneeId == app.calstats.work.ME && it.status == Status.DONE && (it.resolvedAt ?: 0) in a until b }
        val prevDone = w.issues.count {
            val y = it.resolvedAt ?: 0
            it.assigneeId == app.calstats.work.ME && it.status == Status.DONE && y >= yearStart.minusYears(1).atStartOfDay(zone).toInstant().toEpochMilli() && y < a
        }
        fun spentIn(from: LocalDate, to: LocalDate) = w.transactions
            .filter { it.type == TxType.EXPENSE && !it.localDate.isBefore(from) && !it.localDate.isAfter(to) }
            .sumOf { it.amount }
        fun incomeIn(from: LocalDate, to: LocalDate) = w.transactions
            .filter { it.type == TxType.INCOME && !it.localDate.isBefore(from) && !it.localDate.isAfter(to) }
            .sumOf { it.amount }
        YearReport(
            year = year,
            dirs = dirs,
            hours = dirs.sumOf { it.second },
            tasks = done,
            tasksPrev = prevDone,
            workouts = w.workouts.count { it.date.startsWith(year.toString()) },
            trips = w.trips.count { it.start.startsWith(year.toString()) },
            books = w.readBooks.count { it.status == BookStatus.DONE && (it.finished ?: "").startsWith(year.toString()) },
            spent = spentIn(yearStart, yearEnd),
            spentPrev = spentIn(yearStart.minusYears(1), yearEnd.minusYears(1)),
            income = incomeIn(yearStart, yearEnd),
            goalsDone = w.lifeGoals.count { it.year == year && it.steps.isNotEmpty() && it.steps.all { s -> s.done } },
            goalsTotal = w.lifeGoals.count { it.year == year },
            habitsDone = w.habitLogs.count { it.date.startsWith(year.toString()) },
        )
    }

    fun share() {
        val text = buildString {
            appendLine("Мой $year год в «Зелёном ритме»")
            if (report.dirs.isNotEmpty()) {
                appendLine()
                appendLine("Время по направлениям:")
                report.dirs.forEach { appendLine("• ${it.first} — ${it.second} ч") }
            }
            appendLine()
            appendLine("• Задач выполнено: ${report.tasks}")
            if (report.workouts > 0) appendLine("• Тренировок: ${report.workouts}")
            if (report.trips > 0) appendLine("• Поездок: ${report.trips}")
            if (report.books > 0) appendLine("• Книг прочитано: ${report.books}")
            if (report.goalsTotal > 0) appendLine("• Целей года достигнуто: ${report.goalsDone} из ${report.goalsTotal}")
        }
        runCatching {
            ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Поделиться итогами").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Мой год · $year", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (report.dirs.isEmpty()) {
                    Text("Пока не данных за этот год: события календаря, задачи и финансы появятся здесь по мере использования.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Время по направлениям · всего ${report.hours} ч", style = MaterialTheme.typography.titleSmall)
                    report.dirs.forEach { (name, hours, color) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Spacer(Modifier.size(10.dp).clip(CircleShape).background(Color(color)))
                            Spacer(Modifier.width(8.dp))
                            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                            Text("$hours ч", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                androidx.compose.material3.HorizontalDivider()
                Stat("✅ Задач выполнено", report.tasks.toString(), report.tasksPrev.takeIf { it > 0 }?.let { "было $it в прошлом году" })
                if (report.workouts > 0) Stat("🏋 Тренировок", report.workouts.toString())
                if (report.trips > 0) Stat("✈ Поездок", report.trips.toString())
                if (report.books > 0) Stat("📚 Книг прочитано", report.books.toString())
                if (report.goalsTotal > 0) Stat("🎯 Целей года", "${report.goalsDone} из ${report.goalsTotal}")
                if (report.spent > 0) Stat("💸 Потрачено", app.calstats.work.SplitMath.money(report.spent), report.spentPrev.takeIf { it > 0 }?.let { "год назад ${app.calstats.work.SplitMath.money(it)}" })
                if (report.income > 0) Stat("💰 Доходы", app.calstats.work.SplitMath.money(report.income))
                if (report.habitsDone > 0) Stat("🔁 Отметок привычек", report.habitsDone.toString())
            }
        },
        confirmButton = { TextButton(onClick = { share() }) { Text("Поделиться") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

private data class YearReport(
    val year: Int,
    /** Название, часы и цвет направления. */
    val dirs: List<Triple<String, Long, Int>>,
    val hours: Long,
    val tasks: Int,
    val tasksPrev: Int,
    val workouts: Int,
    val trips: Int,
    val books: Int,
    val spent: Long,
    val spentPrev: Long,
    val income: Long,
    val goalsDone: Int,
    val goalsTotal: Int,
    val habitsDone: Int,
)

@Composable
private fun Stat(title: String, value: String, note: String? = null) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(value, style = MaterialTheme.typography.titleSmall)
        }
        note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}
