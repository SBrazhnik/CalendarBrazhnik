package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.CalendarExport
import app.calstats.CalendarRepository
import app.calstats.MainViewModel

/**
 * Настройка «даты этого модуля → календарь» прямо внутри модуля:
 * включить, выбрать календарь (свой или общий) и направление (цвет).
 */
@Composable
fun CalendarExportCard(vm: MainViewModel, src: CalendarExport.Source, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val es = remember { CalendarExport.Settings(ctx) }
    var ver by remember { mutableIntStateOf(0) }
    val on = remember(ver) { es.on(src) }
    val target = remember(ver, vm.calendars) { CalendarExport.target(ctx, es, src) }
    val own = remember(ver) { es.ownCalendarKeys(src) }
    val targets = remember(ver, vm.calendars) { CalendarExport.targets(ctx, es, src) }
    val colorKey = remember(ver) { es.colorKey(src) }
    val colors = remember(target) {
        target?.let { runCatching { CalendarRepository(ctx).eventColors(it.accountName, it.accountType) }.getOrNull() }.orEmpty()
    }
    val count = remember(ver, vm.work) { CalendarExport.count(vm.work, vm.today, es, src) }
    val color = colors.firstOrNull { it.key == colorKey }
    fun changed(now: Boolean = false) { ver++; vm.exportDates(now = now) }

    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(start = 12.dp, end = 8.dp, top = 4.dp, bottom = 6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "📅 ${src.title} в календаре" + if (on) " · $count" else "",
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Switch(checked = on, onCheckedChange = { es.setOn(src, it); changed(now = it) })
            }
            if (on) Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Календари модуля: общие или свои (можно несколько — например, разные почты)
                var calMenu by remember { mutableStateOf(false) }
                Box(Modifier.weight(1f)) {
                    AssistChip(
                        onClick = { calMenu = true },
                        label = {
                            Text(
                                (if (targets.isEmpty()) "нет календаря" else targets.joinToString(", ") { it.name }) + if (own.isEmpty()) " · общие" else "",
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingIcon = { Text("▾") },
                    )
                    DropdownMenu(calMenu, { calMenu = false }) {
                        DropdownMenuItem(text = { Text("Общие (из Настроек)") }, onClick = { es.setOwnCalendarKeys(src, emptyList()); calMenu = false; changed(true) },
                            leadingIcon = { RadioButton(selected = own.isEmpty(), onClick = null) })
                        HorizontalDivider()
                        vm.calendars.filter { it.writable }.forEach { c ->
                            DropdownMenuItem(
                                text = { Column { Text(c.name); Text(c.accountName, style = MaterialTheme.typography.bodySmall) } },
                                onClick = {
                                    val cur = es.ownCalendarKeys(src)
                                    es.setOwnCalendarKeys(src, if (c.key in cur) cur - c.key else cur + c.key)
                                    changed(true)
                                },
                                leadingIcon = { Checkbox(checked = c.key in own, onCheckedChange = null) },
                            )
                        }
                    }
                }
                // Направление (цвет)
                if (colors.isNotEmpty()) Box {
                    var colMenu by remember { mutableStateOf(false) }
                    AssistChip(
                        onClick = { colMenu = true },
                        leadingIcon = if (color != null) { { ColorDot(vm.directionDisplay(color.color), 12.dp) } } else null,
                        label = { Text(color?.let { vm.directionName(it.color) ?: "цвет" } ?: "направление", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = { Text("▾") },
                    )
                    DropdownMenu(colMenu, { colMenu = false }) {
                        DropdownMenuItem(text = { Text("Цвет календаря") }, onClick = { es.setColorKey(src, null); colMenu = false; changed() })
                        colors.forEach { o ->
                            DropdownMenuItem(
                                text = { Text(vm.directionName(o.color) ?: "без названия") },
                                leadingIcon = { ColorDot(vm.directionDisplay(o.color), 14.dp, selected = o.key == colorKey) },
                                onClick = { es.setColorKey(src, o.key); colMenu = false; changed() },
                            )
                        }
                    }
                }
            }
            if (on && CalendarExport.lastFailed > 0) CalendarExport.lastError?.let {
                Text("⚠️ Не записалось: ${CalendarExport.lastFailed} ($it)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

/** Где сейчас лежат события приложения — чтобы сразу видеть лишний календарь и убрать его. */
@Composable
fun CalendarExportWhere(vm: MainViewModel) {
    val ctx = LocalContext.current
    var ver by remember { mutableIntStateOf(0) }
    var list by remember { mutableStateOf<List<Pair<app.calstats.CalendarInfo, Int>>>(emptyList()) }
    androidx.compose.runtime.LaunchedEffect(ver, vm.work) {
        kotlinx.coroutines.delay(if (ver == 0) 0 else 3500)
        list = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { CalendarExport.where(ctx) }
    }
    if (list.isEmpty()) return
    val es = remember { CalendarExport.Settings(ctx) }
    Text("Сейчас события лежат в:", style = MaterialTheme.typography.labelMedium)
    list.forEach { (c, n) ->
        val used = CalendarExport.Source.entries.any { src -> es.on(src) && CalendarExport.targets(ctx, es, src).any { it.id == c.id } }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${c.name} — $n", style = MaterialTheme.typography.bodyMedium)
                Text(c.accountName + if (used) "" else " · не используется", style = MaterialTheme.typography.bodySmall,
                    color = if (used) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error)
            }
            if (!used) androidx.compose.material3.TextButton(onClick = {
                vm.exportDates(now = true); ver++
            }) { Text("Убрать") }
        }
    }
}

/** Общие календари: список с удалением и кнопка «Добавить календарь». */
@Composable
fun CommonCalendars(vm: MainViewModel, onChange: () -> Unit) {
    val ctx = LocalContext.current
    val es = remember { CalendarExport.Settings(ctx) }
    var ver by remember { mutableIntStateOf(0) }
    val commons = remember(ver, vm.calendars) { CalendarExport.commons(ctx, es) }
    val explicit = remember(ver) { es.calendarKeys }
    fun save(keys: List<String>) { es.calendarKeys = keys; ver++; onChange(); vm.exportDates(now = true) }
    Text("Общие календари", style = MaterialTheme.typography.labelMedium)
    commons.forEach { c ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(c.name, style = MaterialTheme.typography.bodyMedium)
                Text(c.accountName + if (explicit.isEmpty()) " · выбран автоматически" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (commons.size > 1) androidx.compose.material3.TextButton(onClick = { save(commons.map { it.key } - c.key) }) { Text("✕") }
        }
    }
    val others = vm.calendars.filter { it.writable && commons.none { c -> c.id == it.id } }
    if (others.isNotEmpty()) Box {
        var menu by remember { mutableStateOf(false) }
        androidx.compose.material3.OutlinedButton(onClick = { menu = true }) { Text("+ Добавить календарь") }
        DropdownMenu(menu, { menu = false }) {
            others.forEach { c ->
                DropdownMenuItem(text = { Column { Text(c.name); Text(c.accountName, style = MaterialTheme.typography.bodySmall) } },
                    onClick = { menu = false; save(commons.map { it.key } + c.key) })
            }
        }
    }
}
