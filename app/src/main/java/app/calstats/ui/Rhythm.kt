package app.calstats.ui

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.Screen
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.cos
import kotlin.math.sin

/**
 * «Ритм недели»: куда ушло время (по направлениям календаря — с этого начиналось приложение),
 * деньги и силы — и как это соотносится с целями. Колесо баланса и подсказки, которые можно сразу запланировать.
 */
object Rhythm {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("rhythm", Context.MODE_PRIVATE)
    /** Цель часов в неделю для направления (по цвету события). */
    fun target(ctx: Context, color: Int): Int = sp(ctx).getInt("t_$color", 0)
    fun setTarget(ctx: Context, color: Int, h: Int) = sp(ctx).edit().putInt("t_$color", h).apply()

    data class Dir(val color: Int, val name: String, val display: Int, val minutes: Long, val target: Int) {
        val hours get() = minutes / 60.0
        val share get() = if (target > 0) (hours / target).coerceAtMost(1.0) else null
    }

    data class Spoke(val title: String, val value: Float)

    fun dirs(ctx: Context, vm: MainViewModel, from: LocalDate, to: LocalDate): List<Dir> {
        val z = vm.zone
        val a = from.atStartOfDay(z).toInstant().toEpochMilli()
        val b = to.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()
        val ids = vm.includedCalendarIds()
        val mins = HashMap<Int, Long>()
        vm.instances.filter { it.calendarId in ids && !it.allDay && it.end > a && it.begin < b }.forEach { e ->
            val m = (minOf(e.end, b) - maxOf(e.begin, a)) / 60_000
            if (m > 0) mins[e.color] = (mins[e.color] ?: 0) + m
        }
        return mins.filter { vm.data.directions[it.key]?.hidden != true }.map { (c, m) ->
            Dir(c, vm.directionName(c) ?: "Без названия", vm.directionDisplay(c), m, target(ctx, c))
        }.sortedByDescending { it.minutes }
    }
}

@Composable
fun RhythmCard(vm: MainViewModel, onOpen: (() -> Unit)? = null) {
    val ctx = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    val (from, to) = remember(vm.today) { app.calstats.WeekReport.weekOf(vm.today) }
    val dirs = remember(vm.instances, vm.data, ver, from) { Rhythm.dirs(ctx, vm, from, to) }
    val prevDirs = remember(vm.instances, vm.data, ver, from) { Rhythm.dirs(ctx, vm, from.minusDays(7), to.minusDays(7)) }
    val prevHours = remember(prevDirs) { prevDirs.associate { it.color to it.hours } }
    val r = remember(vm.work, vm.instances, vm.today) { app.calstats.WeekReport.build(null, vm.work, vm.today, vm.instances) }
    var editDir by remember { mutableStateOf<Rhythm.Dir?>(null) }
    val w = vm.work

    // Колесо баланса: каждая сфера 0..1
    val spokes = remember(dirs, r, w) {
        buildList {
            dirs.mapNotNull { it.share }.takeIf { it.isNotEmpty() }?.let { add(Rhythm.Spoke("Время по целям", it.average().toFloat())) }
            r.habitsPct?.let { add(Rhythm.Spoke("Привычки", it / 100f)) }
            if (r.spentPrev > 0) add(Rhythm.Spoke("Деньги", (1f - (r.spent - r.spentPrev).toFloat() / r.spentPrev).coerceIn(0f, 1f)))
            if (w.friends.isNotEmpty()) add(Rhythm.Spoke("Близкие", 1f - app.calstats.work.Friends.due(w.friends, vm.today).size.toFloat() / w.friends.size))
            add(Rhythm.Spoke("Питание", r.foodDays / 7f))
            r.waterAvg?.let { add(Rhythm.Spoke("Вода", (it / 2000f).coerceAtMost(1f))) }
            val br = Breath.days(ctx).count { runCatching { LocalDate.parse(it) in from..to }.getOrDefault(false) }
            add(Rhythm.Spoke("Дыхание", (br / 5f).coerceAtMost(1f)))
        }
    }
    // Подсказки: направления с целью, где сделано меньше половины
    val tips = dirs.filter { it.target > 0 && it.hours < it.target * 0.5 }.take(2) +
        // направления с целью, по которым вообще не было времени
        emptyList()

    Card(
        modifier = if (onOpen != null) Modifier.clickable { onOpen() } else Modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ритм недели", style = MaterialTheme.typography.titleMedium)
            Text("${app.calstats.Fmt.dateNoYear(from)} — ${app.calstats.Fmt.dateNoYear(to)} · нажмите на направление, чтобы задать цель часов",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            // Время по направлениям
            val maxH = (dirs.maxOfOrNull { maxOf(it.hours, it.target.toDouble()) } ?: 1.0).coerceAtLeast(1.0)
            dirs.take(6).forEach { d ->
                Column(Modifier.fillMaxWidth().clickable { editDir = d }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(d.display)))
                        Spacer(Modifier.width(8.dp))
                        Text(d.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        Text("%.1f ч".format(d.hours) + if (d.target > 0) " из ${d.target}" else "", style = MaterialTheme.typography.labelLarge,
                            color = if (d.target > 0 && d.hours < d.target * 0.5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        val prev = prevHours[d.color]
                        if (prev != null && kotlin.math.abs(prev - d.hours) >= 0.1) {
                            Text(
                                (if (d.hours >= prev) " ▲" else " ▼") + "%.1f".format(kotlin.math.abs(prev - d.hours)),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (d.hours >= prev) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(d.display).copy(alpha = 0.15f))) {
                        Box(Modifier.fillMaxWidth((d.hours / maxH).toFloat().coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(Color(d.display)))
                        if (d.target > 0) Box(Modifier.fillMaxWidth((d.target / maxH).toFloat().coerceIn(0f, 1f)).fillMaxHeight()) {
                            Box(Modifier.align(Alignment.CenterEnd).width(2.dp).fillMaxHeight().background(MaterialTheme.colorScheme.onSurface))
                        }
                    }
                }
            }
            if (dirs.isEmpty()) Text("На этой неделе в календаре пока нет событий со временем.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            // Деньги и силы — коротко
            r.lines().drop(1).forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            if (w.friends.isNotEmpty()) {
                val met = w.friends.sumOf { app.calstats.work.Friends.meetings(it, vm.instances.filter { e -> e.begin >= from.atStartOfDay(vm.zone).toInstant().toEpochMilli() }.map { e -> e.title }) }
                if (met > 0) Text("👥 Встреч с близкими: $met", style = MaterialTheme.typography.bodySmall)
            }

            // Колесо баланса
            if (spokes.size >= 3) BalanceWheel(spokes)

            // Наблюдения недели: выводы из своих данных, без нейросети
            val observations = remember(vm.instances, vm.work, vm.today) { WeekInsights.of(vm) }
            if (observations.isNotEmpty()) {
                Text("Наблюдения недели", style = MaterialTheme.typography.titleSmall)
                observations.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall) }
            }

            // Подсказки → событие
            tips.forEach { d ->
                val day = (1..7).map { vm.today.plusDays(it.toLong()) }.firstOrNull { it.dayOfWeek.value <= 5 } ?: vm.today.plusDays(1)
                val need = (d.target - d.hours).coerceAtLeast(1.0)
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.12f))) {
                    Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("💡 На «${d.name}» %.1f ч из ${d.target}. Запланировать час на ${app.calstats.Fmt.dateNoYear(day)}?".format(d.hours),
                            Modifier.weight(1f).padding(vertical = 10.dp), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = {
                            vm.push(Screen.Edit(presetDate = day, presetStart = day.atTime(19, 0), presetEnd = day.atTime(19, 0).plusMinutes((minOf(need, 2.0) * 60).toLong()),
                                presetColor = d.color, presetTitle = d.name))
                        }) { Text("В календарь") }
                    }
                }
            }
            // Три вопроса недели → в дневник
            var q1 by remember { mutableStateOf("") }
            var q2 by remember { mutableStateOf("") }
            var q3 by remember { mutableStateOf("") }
            var saved by remember { mutableStateOf(false) }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.12f))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Итог недели: три вопроса", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Ответы сохранятся в дневник — в запись сегодняшнего дня. Можно ответить на один или на все.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(q1, { q1 = it; saved = false }, label = { Text("Что получилось?") }, modifier = Modifier.fillMaxWidth(), minLines = 1)
                    OutlinedTextField(q2, { q2 = it; saved = false }, label = { Text("Что забрать в следующую неделю?") }, modifier = Modifier.fillMaxWidth(), minLines = 1)
                    OutlinedTextField(q3, { q3 = it; saved = false }, label = { Text("За что себе спасибо?") }, modifier = Modifier.fillMaxWidth(), minLines = 1)
                    TextButton(
                        enabled = !saved && (q1.isNotBlank() || q2.isNotBlank() || q3.isNotBlank()),
                        onClick = {
                            vm.updateWork { w ->
                                val date = vm.today.toString()
                                val cur = w.journal.firstOrNull { it.date == date } ?: app.calstats.work.JournalEntry(date)
                                val block = buildString {
                                    append("Итог недели ${app.calstats.Fmt.dateNoYear(from)} — ${app.calstats.Fmt.dateNoYear(to)}")
                                    if (q1.isNotBlank()) append("\n• Получилось: ${q1.trim()}")
                                    if (q2.isNotBlank()) append("\n• В следующую: ${q2.trim()}")
                                    if (q3.isNotBlank()) append("\n• Спасибо себе: ${q3.trim()}")
                                }
                                val e = cur.copy(text = listOf(cur.text, block).filter { it.isNotBlank() }.joinToString("\n\n"), updated = System.currentTimeMillis())
                                w.copy(journal = w.journal.filter { it.date != date } + e)
                            }
                            saved = true
                            vm.message = "Итог недели сохранён в дневник"
                        },
                    ) { Text(if (saved) "Сохранено" else "Сохранить в дневник") }
                }
            }
        }
    }
    editDir?.let { d ->
        var v by remember(d) { mutableStateOf(if (d.target > 0) d.target.toString() else "") }
        AlertDialog(
            onDismissRequest = { editDir = null },
            title = { Text("Цель на неделю: ${d.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Сколько часов в неделю хотите уделять этому направлению? 0 — без цели.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(v, { v = it.filter(Char::isDigit).take(3) }, label = { Text("Часов в неделю") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
                }
            },
            confirmButton = { TextButton(onClick = { Rhythm.setTarget(ctx, d.color, v.toIntOrNull() ?: 0); ver++; editDir = null }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { editDir = null }) { Text("Отмена") } },
        )
    }
}

/** Колесо баланса: лепестковая диаграмма сфер жизни (0..1). */
@Composable
private fun BalanceWheel(spokes: List<Rhythm.Spoke>) {
    val accent = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant.toArgb()
    Canvas(Modifier.fillMaxWidth().height(230.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = minOf(size.width, size.height) / 2 * 0.62f
        val n = spokes.size
        fun pt(i: Int, k: Float): Offset {
            val a = -Math.PI / 2 + 2 * Math.PI * i / n
            return Offset(c.x + (r * k * cos(a)).toFloat(), c.y + (r * k * sin(a)).toFloat())
        }
        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { k ->
            val p = Path().apply { (0 until n).forEach { i -> val q = pt(i, k); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
            drawPath(p, grid, style = Stroke(1.dp.toPx()))
        }
        (0 until n).forEach { i -> drawLine(grid, c, pt(i, 1f), 1.dp.toPx()) }
        val shape = Path().apply { spokes.forEachIndexed { i, s -> val q = pt(i, s.value.coerceIn(0.05f, 1f)); if (i == 0) moveTo(q.x, q.y) else lineTo(q.x, q.y) }; close() }
        drawPath(shape, accent.copy(alpha = 0.25f))
        drawPath(shape, accent, style = Stroke(2.dp.toPx()))
        val tp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = label; textSize = 11.dp.toPx(); textAlign = android.graphics.Paint.Align.CENTER }
        spokes.forEachIndexed { i, s ->
            val q = pt(i, 1.28f)
            drawContext.canvas.nativeCanvas.drawText("${s.title} ${(s.value * 100).toInt()}%", q.x, q.y + 4.dp.toPx(), tp)
        }
    }
}
