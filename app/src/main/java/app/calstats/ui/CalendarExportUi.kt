package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
fun CalendarExportCard(vm: MainViewModel, src: CalendarExport.Source, modifier: Modifier = Modifier, startOpen: Boolean = false) {
    val ctx = LocalContext.current
    val es = remember { CalendarExport.Settings(ctx) }
    var ver by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(startOpen) }
    val on = remember(ver) { es.on(src) }
    val target = remember(ver, vm.calendars) { CalendarExport.target(ctx, es, src) }
    val own = remember(ver) { es.ownCalendarKey(src) }
    val colorKey = remember(ver) { es.colorKey(src) }
    val colors = remember(target) {
        target?.let { runCatching { CalendarRepository(ctx).eventColors(it.accountName, it.accountType) }.getOrNull() }.orEmpty()
    }
    val count = remember(ver, vm.work) { CalendarExport.count(vm.work, vm.today, es, src) }
    val colorName = colors.firstOrNull { it.key == colorKey }?.let { vm.directionName(it.color) ?: "свой цвет" }
    fun changed(now: Boolean = false) { ver++; vm.exportDates(now = now) }

    Card(modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { open = !open }) {
                Column(Modifier.weight(1f)) {
                    Text("📅 В календарь: ${src.hint}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (!on) "выключено"
                        else (target?.let { "${it.name} · ${it.accountName}" } ?: "нет календаря для записи") +
                            (colorName?.let { " · $it" } ?: "") + " · событий: $count" + if (open) "" else "  ▾",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                }
                Switch(checked = on, onCheckedChange = { es.setOn(src, it); changed(now = it) })
            }
            if (open && on) {
                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                var menu by remember { mutableStateOf(false) }
                val writable = vm.calendars.filter { it.writable }
                Text("Календарь", style = MaterialTheme.typography.labelMedium)
                Box {
                    OutlinedButton(onClick = { menu = true }, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            (target?.let { it.name + " · " + it.accountName } ?: "нет доступного") + if (own == null) " (общий)" else "",
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    DropdownMenu(menu, { menu = false }) {
                        DropdownMenuItem(text = { Text("Как у всех модулей (общий)") }, onClick = { es.setCalendarKey(src, null); menu = false; changed(true) })
                        writable.forEach { c ->
                            DropdownMenuItem(text = { Text(c.name + " · " + c.accountName) }, onClick = { es.setCalendarKey(src, c.key); menu = false; changed(true) })
                        }
                    }
                }
                if (colors.isNotEmpty()) {
                    Text("Направление", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = colorName == null, onClick = { es.setColorKey(src, null); changed() }, label = { Text("цвет календаря") })
                        colors.forEach { o ->
                            FilterChip(
                                selected = colorKey == o.key,
                                onClick = { es.setColorKey(src, o.key); changed() },
                                leadingIcon = { ColorDot(vm.directionDisplay(o.color), 14.dp) },
                                label = { Text(vm.directionName(o.color) ?: "без названия", maxLines = 1) },
                            )
                        }
                    }
                }
                CalendarExport.lastError?.takeIf { CalendarExport.lastFailed > 0 }?.let {
                    Text("⚠️ Не записалось событий: ${CalendarExport.lastFailed} ($it)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                OutlinedButton(onClick = { changed(true) }, modifier = Modifier.padding(top = 4.dp)) { Text("Обновить сейчас") }
            }
        }
    }
}
