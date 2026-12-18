package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.Tab
import app.calstats.work.Chore
import app.calstats.work.Meter
import app.calstats.work.Plant
import app.calstats.work.PropertyItem
import app.calstats.work.StockItem

private data class ZoneData(
    val chores: List<Chore>,
    val plants: List<Plant>,
    val property: List<PropertyItem>,
    val stock: List<StockItem>,
    val meters: List<Meter>,
) {
    val empty get() = chores.isEmpty() && plants.isEmpty() && property.isEmpty() && stock.isEmpty() && meters.isEmpty()
}

private fun zoneEmoji(name: String): String {
    val n = name.lowercase()
    return when {
        "кух" in n || "клад" in n -> "🍳"
        "ван" in n || "санузел" in n || "туалет" in n -> "🛁"
        "спал" in n || "комнат" in n || "гостин" in n -> "🛋"
        "прихож" in n || "коридор" in n -> "🚪"
        "балкон" in n || "лоджи" in n -> "🪴"
        "дет" in n -> "🧸"
        "гараж" in n || "двор" in n || "дача" in n -> "🚗"
        else -> "🏠"
    }
}

/** «План дома»: комнаты из дел, растений и имущества; нажмите на комнату — покажу содержимое. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomePlanCard(vm: MainViewModel) {
    val w = vm.work
    val names = LinkedHashMap<String, String>()
    fun add(raw: String) {
        val v = raw.trim()
        if (v.isNotEmpty() && names.keys.none { it.equals(v, true) }) names[v] = v
    }
    w.chores.forEach { add(it.room) }
    w.plants.forEach { add(it.place) }
    w.property.forEach { add(it.place) }
    if (names.isEmpty()) listOf("Кухня", "Комната", "Ванная", "Прихожая", "Балкон").forEach(::add)
    if (w.stock.isNotEmpty() && names.keys.none { it.contains("кух", true) || it.contains("клад", true) }) add("Кухня")
    val rooms = names.values.toList()
    var selected by remember { mutableStateOf<String?>(null) }
    val current = rooms.firstOrNull { it.equals(selected, true) } ?: rooms.firstOrNull()

    fun dataFor(room: String): ZoneData {
        val n = room.lowercase()
        val stock = if ("кух" in n || "клад" in n) w.stock else emptyList()
        val meters = if ("ван" in n || "санузел" in n) w.meters else emptyList()
        return ZoneData(
            chores = w.chores.filter { it.room.equals(room, true) },
            plants = w.plants.filter { it.place.equals(room, true) },
            property = w.property.filter { it.place.equals(room, true) },
            stock = stock,
            meters = meters,
        )
    }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("План дома", style = MaterialTheme.typography.titleMedium)
            Text(
                if (rooms.isEmpty()) "Добавьте комнату в дела, растения или имущество — она появится здесь."
                else "Нажмите на комнату, чтобы увидеть, что в ней. Комнаты берутся из дел, растений и имущества.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rooms.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { room ->
                        val d = dataFor(room)
                        val active = current?.equals(room, true) == true
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                .background(if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                .border(1.dp, if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                                .clickable { selected = room }.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(zoneEmoji(room), style = MaterialTheme.typography.titleMedium)
                                Text(room, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                            }
                            val counts = listOfNotNull(
                                d.chores.takeIf { it.isNotEmpty() }?.let { "дел ${it.size}" },
                                d.plants.takeIf { it.isNotEmpty() }?.let { "растений ${it.size}" },
                                d.property.takeIf { it.isNotEmpty() }?.let { "вещей ${it.size}" },
                                d.stock.takeIf { it.isNotEmpty() }?.let { "запасов ${it.size}" },
                                d.meters.takeIf { it.isNotEmpty() }?.let { "счётчиков ${it.size}" },
                            )
                            Text(if (counts.isEmpty()) "пусто" else counts.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            if (current != null) {
                HorizontalDivider()
                val d = dataFor(current)
                Text(current, style = MaterialTheme.typography.titleMedium)
                if (d.empty) Text("В этой комнате пока нет записей. Укажите комнату в делах, растениях или имуществе.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (d.chores.isNotEmpty()) ZoneRow("🧹 Дела", d.chores.joinToString { it.title }, Tab.CHORES, vm)
                if (d.plants.isNotEmpty()) ZoneRow("🪴 Растения", d.plants.joinToString { it.name }, Tab.PLANTS, vm)
                if (d.property.isNotEmpty()) ZoneRow("📦 Имущество", d.property.joinToString { it.name }, Tab.PROPERTY, vm)
                if (d.stock.isNotEmpty()) ZoneRow("🥫 Запасы", "${d.stock.size} шт.", Tab.PANTRY, vm)
                if (d.meters.isNotEmpty()) Text("Счётчики: ${d.meters.joinToString { it.name }}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ZoneRow(label: String, text: String, tab: Tab, vm: MainViewModel) {
    if (!vm.isEnabled(tab)) return
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { vm.tab = tab }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        Text("›", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
    }
}
