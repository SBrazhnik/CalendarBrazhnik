@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Tab
import app.calstats.work.HabitKind
import app.calstats.work.HabitMath
import app.calstats.work.HealthMath
import app.calstats.work.HealthOps
import app.calstats.work.ME
import app.calstats.work.Status
import java.time.Instant

private data class RhythmStat(val label: String, val value: String, val fraction: Float, val color: Color, val onClick: () -> Unit)

/** «Ритм дня» на Главной: 24-часовое кольцо с событиями и быстрые показатели дня. */
@Composable
fun DayRhythmCard(vm: MainViewModel) {
    val w = vm.work
    val today = vm.today
    val byDay = remember(vm.instances, vm.calendars) { vm.eventsByDay() }
    val events = byDay[today].orEmpty().filter { !it.allDay }
    val dayStart = today.atStartOfDay(vm.zone).toInstant().toEpochMilli()
    val dayEnd = today.plusDays(1).atStartOfDay(vm.zone).toInstant().toEpochMilli()
    val dayMs = (dayEnd - dayStart).coerceAtLeast(1L)
    val nowFrac = ((vm.now - dayStart).toFloat() / dayMs).coerceIn(0f, 1f)
    val p = w.healthProfile
    val water = HealthOps.water(w, today)
    val waterGoal = p?.let { HealthMath.norms(it, today).waterMl } ?: 2000
    val h = vm.health
    val idx = h?.days?.indexOf(today) ?: -1
    val steps = if (idx >= 0) h?.steps?.getOrNull(idx) ?: 0 else 0
    val stepGoal = p?.stepsGoal ?: 8000
    val dueToday = w.issues.filter {
        it.assigneeId == ME && it.dueDate?.isAfter(today) == false
    }
    val doneToday = dueToday.count { it.status == Status.DONE }
    val habits = w.habits.filter { !it.archived && it.kind == HabitKind.DO && it.scheduled(today) }
    val habitsDone = habits.count { HabitMath.done(it, HabitMath.values(w.habitLogs, it.id), today) }
    val stats = buildList {

        if (vm.isEnabled(Tab.HEALTH)) {
            add(RhythmStat("Вода", "$water мл", water.toFloat() / waterGoal.coerceAtLeast(1), MaterialTheme.colorScheme.primary) {
                vm.updateWork { HealthOps.addWater(it, today, 250) }
                vm.message = "💧 Вода +250 мл"
            })
            add(RhythmStat("Шаги", "$steps", steps.toFloat() / stepGoal.coerceAtLeast(1), MaterialTheme.colorScheme.tertiary) {
                vm.tab = Tab.HEALTH
            })
        }
        if (vm.isEnabled(Tab.TASKS) && dueToday.isNotEmpty()) add(RhythmStat("Задачи", "$doneToday/${dueToday.size}", doneToday.toFloat() / dueToday.size, MaterialTheme.colorScheme.secondary) {
            vm.tab = Tab.TASKS
        })
        if (vm.isEnabled(Tab.HABITS) && habits.isNotEmpty()) add(RhythmStat("Привычки", "$habitsDone/${habits.size}", habitsDone.toFloat() / habits.size, MaterialTheme.colorScheme.primary) {
            vm.tab = Tab.HABITS
        })
    }
    val trackColor = MaterialTheme.colorScheme.surfaceVariant
    val markerColor = MaterialTheme.colorScheme.onSurface
    val surfaceColor = MaterialTheme.colorScheme.surface
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Ритм дня", style = MaterialTheme.typography.titleMedium)
                    Text("Нажмите на кольцо — откроется календарь", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(Fmt.time(Instant.ofEpochMilli(vm.now).atZone(vm.zone).toLocalTime()), style = MaterialTheme.typography.titleMedium)
            }
            Box(Modifier.fillMaxWidth().height(196.dp), contentAlignment = Alignment.Center) {
                Canvas(
                    Modifier.size(190.dp).clickable { vm.tab = Tab.CALENDAR },
                ) {
                    val stroke = 15.dp.toPx()
                    val radius = size.minDimension * 0.38f
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val arcSize = Size(radius * 2f, radius * 2f)
                    val topLeft = Offset(center.x - radius, center.y - radius)
                    drawArc(trackColor, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
                    events.forEach { e ->
                        val a = ((e.begin - dayStart).toFloat() / dayMs).coerceIn(0f, 1f)
                        val b = ((e.end - dayStart).toFloat() / dayMs).coerceIn(a, 1f)
                        if (b > a) drawArc(Color(e.color), -90f + 360f * a, 360f * (b - a), false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Butt))
                    }
                    val a = Math.toRadians((-90f + 360f * nowFrac).toDouble())
                    val pos = Offset(center.x + radius * kotlin.math.cos(a).toFloat(), center.y + radius * kotlin.math.sin(a).toFloat())
                    drawCircle(markerColor, 7.dp.toPx(), pos)
                    drawCircle(surfaceColor, 3.dp.toPx(), pos)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("сегодня", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("${events.size}", style = MaterialTheme.typography.headlineSmall)
                    Text(if (events.size == 1) "событие" else if (events.size in 2..4) "события" else "событий", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (stats.isNotEmpty()) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    stats.forEach { s ->
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = s.onClick).background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(s.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(s.value, style = MaterialTheme.typography.titleSmall)
                            LinearProgressIndicator(
                                progress = { s.fraction.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)),
                                color = s.color, trackColor = s.color.copy(alpha = 0.16f),
                            )
                        }
                    }
                }
            }
        }
    }
}
