package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.Tab
import app.calstats.work.ME
import app.calstats.work.Status
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * «Сейчас»: одна строка-ответ на вопрос «что дальше».
 * В отличие от «Моего дня» (список дел на сегодня) показывает только ближайшее:
 * следующее событие, просроченные задачи и ближайшее списание.
 */
@Composable
fun NowCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val w = vm.work
    val today = vm.today
    val now = System.currentTimeMillis()
    val byDay = remember(vm.instances, vm.calendars) { vm.eventsByDay() }

    val next = if (vm.isEnabled(Tab.CALENDAR)) {
        byDay[today].orEmpty().filter { !it.allDay && it.begin > now }.minByOrNull { it.begin }
    } else null

    val overdue = if (vm.isEnabled(Tab.TASKS)) w.issues.count {
        it.assigneeId == ME && it.status != Status.DONE && it.dueDate?.isBefore(today) == true
    } else 0

    val pay = if (vm.isEnabled(Tab.FINANCE)) {
        w.recurrings.filter { r ->
            r.active && runCatching { LocalDate.parse(r.nextDate) }.getOrNull()
                ?.let { d -> !d.isAfter(today.plusDays(1)) } == true
        }.minByOrNull { it.nextDate }
    } else null

    // Сколько можно тратить в день до зарплаты (дни зарплаты — из настроек Финансов)
    val forecast = if (vm.isEnabled(Tab.FINANCE) && w.accounts.any { !it.archived }) {
        val paydays = remember {
            ctx.getSharedPreferences("finance", android.content.Context.MODE_PRIVATE)
                .getString("paydays", "5,20")!!.split(',').mapNotNull { it.trim().toIntOrNull() }
        }
        remember(vm.work, paydays, today) { app.calstats.work.Forecast.compute(w, today, paydays) }
    } else null

    if (next == null && overdue == 0 && pay == null && forecast == null) return

    Card(onClick = { vm.tab = Tab.CALENDAR }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            next?.let { e ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.tab = Tab.CALENDAR },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_x_clock), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Сейчас",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            soon(e.begin, now, vm) + " — " + e.title,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (overdue > 0) Row(
                Modifier.fillMaxWidth().clickable { vm.tab = Tab.TASKS },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_x_alert), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(10.dp))
                Text("Просрочено задач: $overdue", style = MaterialTheme.typography.bodyMedium)
            }
            forecast?.let { f ->
                Row(
                    Modifier.fillMaxWidth().clickable { vm.tab = Tab.FINANCE },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_x_money), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            money(f.perDay) + " в день",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (f.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            "До зарплаты ${f.days} дн. · ${Fmt.dateNoYear(f.payday)}" +
                                if (f.left < 0) " · при обычных тратах не хватит" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (f.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            pay?.let { r ->
                val d = runCatching { LocalDate.parse(r.nextDate) }.getOrNull()
                val whenText = if (d == null) "" else when (val n = ChronoUnit.DAYS.between(today, d)) {
                    0L -> "сегодня"
                    1L -> "завтра"
                    else -> "через $n дн."
                }
                Row(
                    Modifier.fillMaxWidth().clickable { vm.tab = Tab.FINANCE },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(painterResource(R.drawable.ic_x_money), null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            r.name,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            money(r.amount) + if (whenText.isNotEmpty()) " · $whenText" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** «через 25 мин» или «в 14:30», если событие дальше часа. */
private fun soon(begin: Long, now: Long, vm: MainViewModel): String {
    val minutes = ((begin - now) / 60000).toInt()
    if (minutes in 1..59) return "через $minutes мин"
    val time = Instant.ofEpochMilli(begin).atZone(vm.zone).toLocalTime()
    return "в " + Fmt.time(time)
}

private fun money(kopecks: Long): String =
    String.format(Locale("ru"), "%,d", kopecks / 100).replace('\u00A0', ' ') + " ₽"
