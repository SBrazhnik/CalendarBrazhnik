package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.Chores
import app.calstats.work.SplitMath

/** Обзор всех домов и объектов: графики, имущество и общие дела. */
@Composable
fun HomeOverview(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    val today = vm.today
    val counts = w.homes.map { h ->
        val n = w.meters.count { it.homeId == h.id } + w.property.count { it.homeId == h.id } +
            w.plants.count { it.homeId == h.id } + w.chores.count { it.homeId == h.id } +
            w.pets.count { it.homeId == h.id } + w.stock.count { it.homeId == h.id } + w.shopLists.count { it.homeId == h.id }
        h to n
    }
    val maxN = counts.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
    val chores = w.chores.filter { it.inSeason(today) }.sortedBy { it.daysLeft(today) }
    var moveOpen by remember { mutableStateOf(false) }
    ModuleScaffold("Обзор", snackbar) {
        item {
            Text("Общая картина по всем домам, квартирам и дачам. Выберите объект сверху, чтобы перейти к его коммуналке и другим разделам.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            TextButton(enabled = w.homes.size > 1, onClick = { moveOpen = true }) {
                Text(if (w.homes.size > 1) "Перенести записи в другой объект" else "Для переноса добавьте ещё один объект")
            }
        }
        item(key = "ai_home") { AiAdviceCard(vm, "home", "Спросить ИИ о доме и объектах") }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Записей по объектам", style = MaterialTheme.typography.titleMedium)
                    if (counts.isEmpty()) Text("Добавьте первый объект кнопкой «Добавить» сверху.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (counts.isNotEmpty()) {
                        Row(
                            Modifier.fillMaxWidth().height(108.dp).padding(top = 4.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            counts.forEach { (h, n) ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Text(n.toString(), style = MaterialTheme.typography.labelSmall)
                                    Box(Modifier.width(26.dp).height((14 + 52 * n / maxN).dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
                                    Text(h.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                        counts.forEach { (h, n) ->
                            Text("${h.kind} «${h.name}»${if (h.address.isNotBlank()) " · ${h.address}" else ""} — $n записей", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val stats = listOf(
                        "Счётчики" to w.meters.size, "Имущество" to w.property.size, "Растения" to w.plants.size,
                        "Дела" to w.chores.size, "Питомцы" to w.pets.size, "Запасы" to w.stock.size, "Покупки" to w.shopLists.size,
                    )
                    Text(stats.joinToString(" · ") { "${it.first}: ${it.second}" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("Имущество по всем объектам", style = MaterialTheme.typography.titleMedium)
                    Text(SplitMath.money(w.property.sumOf { it.price }), style = MaterialTheme.typography.headlineSmall)
                    Text("Вещей: ${w.property.size}" + (if (w.services.any { it.cost > 0 }) " · обслуживание: ${SplitMath.money(w.services.sumOf { it.cost })}" else ""), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    w.homes.forEach { h ->
                        val items = w.property.filter { it.homeId == h.id }
                        Text("${h.kind} «${h.name}»: ${SplitMath.money(items.sumOf { it.price })} · ${items.size} шт.", style = MaterialTheme.typography.bodySmall)
                    }
                    val orphans = w.property.filter { h -> w.homes.none { it.id == h.homeId } || h.homeId.isBlank() }
                    if (orphans.isNotEmpty()) Text("Без объекта: ${SplitMath.money(orphans.sumOf { it.price })} · ${orphans.size} шт.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Text("Общие дела по дому", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
        }
        if (chores.isEmpty()) item {
            Text("Дел по дому пока нет — добавьте их в разделе «Дела по дому» после выбора объекта.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(chores, key = { "overview_chore_${it.id}" }) { c ->
            val days = c.daysLeft(today)
            val homeName = w.homes.firstOrNull { it.id == c.homeId }?.name ?: "Без объекта"
            Column(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                Text(c.title, style = MaterialTheme.typography.titleSmall)
                Text(
                    "$homeName · ${Fmt.date(c.due(today))} · " + when { days < 0 -> "просрочено на ${-days} дн."; days == 0L -> "сегодня"; else -> "через $days дн." },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (days < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    if (moveOpen) HomeMoveDialog(vm) { moveOpen = false }
}
