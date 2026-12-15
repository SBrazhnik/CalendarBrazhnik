package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.TxType
import java.time.Instant
import java.time.LocalDate

/** Одна запись ленты дня. `time` — null для записей без времени (траты, заметки). */
data class FeedItem(val at: Long, val time: String?, val emoji: String, val title: String, val subtitle: String = "")

object DayFeed {
    fun build(vm: MainViewModel, date: LocalDate): List<FeedItem> {
        val w = vm.work
        val zone = vm.zone
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEnd = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val out = ArrayList<FeedItem>()
        fun timeOf(ms: Long) = Instant.ofEpochMilli(ms).atZone(zone).toLocalTime().let(Fmt::time)

        // События календаря
        vm.instances.filter { !it.allDay && it.begin >= dayStart && it.begin < dayEnd }.forEach { e ->
            out += FeedItem(e.begin, timeOf(e.begin), "📅", e.title, "событие")
        }
        vm.instances.filter { it.allDay && it.begin >= dayStart && it.begin < dayEnd }.forEach { e ->
            out += FeedItem(dayStart, null, "📅", e.title, "весь день")
        }
        // Траты и доходы
        w.transactions.filter { it.localDate == date }.forEach { t ->
            val timeMs = if (t.created >= dayStart && t.created < dayEnd) t.created else null
            val timeStr = timeMs?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalTime().let(Fmt::time) }
            val cat = w.category(t.categoryId)?.name
            val sum = (if (t.type == TxType.INCOME) "+" else if (t.type == TxType.EXPENSE) "−" else "") + app.calstats.work.SplitMath.money(t.amount)
            out += FeedItem(
                timeMs ?: (dayStart + 10), timeStr,
                if (t.type == TxType.INCOME) "💰" else if (t.type == TxType.EXPENSE) "💸" else "↔",
                sum + if (t.note.isNotBlank()) " · " + t.note else "",
                cat.orEmpty(),
            )
        }
        // Задачи: к сроку или закрытые в этот день
        w.issues.forEach { i ->
            val dueToday = i.due?.let { d -> runCatching { LocalDate.parse(d) == date }.getOrDefault(false) } == true
            val doneToday = (i.resolvedAt ?: 0) >= dayStart && (i.resolvedAt ?: 0) < dayEnd
            if (dueToday || doneToday) {
                val sub = when {
                    doneToday -> "задача выполнена"
                    i.status == app.calstats.work.Status.DONE -> "выполнена"
                    else -> "к сроку"
                }
                out += FeedItem(
                    if (doneToday && !dueToday) (i.resolvedAt ?: (dayStart + 11)) else (dayStart + 11), null,
                    "✅", i.title, sub,
                )
            }
        }
        // Привычки
        w.habitLogs.filter { it.date == date.toString() && it.value > 0 }.forEach { log ->
            val name = w.habits.firstOrNull { it.id == log.habitId }?.name ?: "привычка"
            out += FeedItem(dayStart + 12, null, "🔁", name, "отметка: ${log.value}")
        }
        // Дневник
        w.journal.filter { it.date == date.toString() }.forEach { j ->
            val text = j.best.ifBlank { j.text }.trim()
            if (text.isNotBlank()) out += FeedItem(dayStart + 13, null, "📔", text.take(80), "дневник")
        }
        // Настроение
        w.moods.filter { it.date == date.toString() }.forEach { m ->
            out += FeedItem(dayStart + 14, null, "🙂", "Настроение: ${m.mood}/5", m.note.take(60))
        }
        // Общий календарь и бюджет семьи
        vm.family?.let { f ->
            f.boardItems.filter { it.day == date.toString() }.forEach { i ->
                when (i.kind) {
                    "calevent" -> {
                        val at = i.time.takeIf { it.isNotBlank() }?.let { tm ->
                            runCatching { java.time.LocalTime.parse(tm.padStart(5, '0')) }.getOrNull()
                        }?.let { t -> date.atTime(t).atZone(zone).toInstant().toEpochMilli() } ?: (dayStart + 16)
                        out += FeedItem(at, i.time.takeIf { it.isNotBlank() }, "👨‍👩‍👧", i.text, "семья" + if (i.by.isNotBlank()) " · ${i.by}" else "")
                    }
                    "fbudget" -> out += FeedItem(
                        dayStart + 17, null, "💸", i.text + " — " + app.calstats.work.SplitMath.money(i.amount),
                        "семейный бюджет" + if (i.by.isNotBlank()) " · ${i.by}" else "",
                    )
                }
            }
        }
        return out.sortedWith(compareBy<FeedItem> { it.time == null }.thenBy { it.at })
    }
}

/** Окно «Лента дня»: всё за день одной колонкой, с переходами по дням. */
@Composable
fun DayFeedDialog(vm: MainViewModel, initial: LocalDate, onDismiss: () -> Unit) {
    var date by remember { mutableStateOf(initial) }
    val items = remember(vm.instances, vm.work, date) { DayFeed.build(vm, date) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { date = date.minusDays(1) }) { Text("‹") }
                Text(
                    when (date) {
                        vm.today -> "Сегодня"
                        vm.today.minusDays(1) -> "Вчера"
                        else -> Fmt.dayTitle(date, vm.today)
                    },
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { date = date.plusDays(1) }) { Text("›") }
            }
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (items.isEmpty()) Text("В этот день записей нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                items.forEach { it ->
                    Row(verticalAlignment = Alignment.Top) {
                        Text(it.time ?: "—", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                        Text(if (it.time != null) "  " else "")
                        Text("${it.emoji} ${it.title}", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    if (it.subtitle.isNotBlank()) Text("      ${it.subtitle}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}
