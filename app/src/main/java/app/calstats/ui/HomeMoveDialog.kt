package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import app.calstats.MainViewModel
import app.calstats.work.Workspace

private data class MoveEntry(val key: String, val title: String, val kind: String)

private fun moveEntries(w: Workspace, sourceId: String): List<MoveEntry> = buildList {
    w.meters.filter { it.homeId == sourceId }.forEach { add(MoveEntry("meter:${it.id}", it.name, "Счётчик")) }
    w.property.filter { it.homeId == sourceId }.forEach { add(MoveEntry("property:${it.id}", it.name, "Имущество")) }
    w.services.filter { it.homeId == sourceId }.forEach { add(MoveEntry("service:${it.id}", it.title, "Обслуживание")) }
    w.chores.filter { it.homeId == sourceId }.forEach { add(MoveEntry("chore:${it.id}", it.title, "Дело по дому")) }
    w.plants.filter { it.homeId == sourceId }.forEach { add(MoveEntry("plant:${it.id}", it.name, "Растение")) }
    w.pets.filter { it.homeId == sourceId }.forEach { add(MoveEntry("pet:${it.id}", it.name, "Питомец")) }
    w.stock.filter { it.homeId == sourceId }.forEach { add(MoveEntry("stock:${it.id}", it.name, "Запас")) }
    w.shopLists.filter { it.homeId == sourceId }.forEach { add(MoveEntry("shop:${it.id}", it.name, "Список покупок")) }
}

private fun applyMove(ws: Workspace, sourceId: String, targetId: String, keys: Set<String>): Workspace = ws.copy(
    meters = ws.meters.map { if (it.homeId == sourceId && "meter:${it.id}" in keys) it.copy(homeId = targetId) else it },
    property = ws.property.map { if (it.homeId == sourceId && "property:${it.id}" in keys) it.copy(homeId = targetId) else it },
    services = ws.services.map { if (it.homeId == sourceId && "service:${it.id}" in keys) it.copy(homeId = targetId) else it },
    chores = ws.chores.map { if (it.homeId == sourceId && "chore:${it.id}" in keys) it.copy(homeId = targetId) else it },
    plants = ws.plants.map { if (it.homeId == sourceId && "plant:${it.id}" in keys) it.copy(homeId = targetId) else it },
    pets = ws.pets.map { if (it.homeId == sourceId && "pet:${it.id}" in keys) it.copy(homeId = targetId) else it },
    stock = ws.stock.map { if (it.homeId == sourceId && "stock:${it.id}" in keys) it.copy(homeId = targetId) else it },
    shopLists = ws.shopLists.map { if (it.homeId == sourceId && "shop:${it.id}" in keys) it.copy(homeId = targetId) else it },
)

@Composable
fun HomeMoveDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val w = vm.work
    var sourceId by remember { mutableStateOf(w.homes.firstOrNull()?.id.orEmpty()) }
    var targetId by remember { mutableStateOf(w.homes.firstOrNull { it.id != sourceId }?.id.orEmpty()) }
    var selected by remember { mutableStateOf<Set<String>>(emptySet()) }
    val rows = moveEntries(w, sourceId)
    val source = w.homes.firstOrNull { it.id == sourceId }
    val target = w.homes.firstOrNull { it.id == targetId }?.takeIf { it.id != sourceId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Перенести записи между объектами") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Откуда", style = MaterialTheme.typography.labelLarge)
                DropdownTabs(w.homes.map { it.id to it.name }, sourceId) { id ->
                    sourceId = id
                    targetId = w.homes.firstOrNull { it.id != id }?.id.orEmpty()
                    selected = emptySet()
                }
                Text("Куда", style = MaterialTheme.typography.labelLarge)
                DropdownTabs(w.homes.filter { it.id != sourceId }.map { it.id to it.name }, targetId) { targetId = it }
                if (source == null || target == null) {
                    Text("Нужны два разных объекта.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text("Отметьте записи из «${source.name}» для переноса в «${target.name}».", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (rows.isEmpty()) Text("В этом объекте нет записей для переноса.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    rows.forEach { row ->
                        val checked = row.key in selected
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                selected = if (checked) selected - row.key else selected + row.key
                            }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = checked, onCheckedChange = { on ->
                                selected = if (on) selected + row.key else selected - row.key
                            })
                            Column(Modifier.weight(1f)) {
                                Text(row.title, style = MaterialTheme.typography.bodyMedium)
                                Text(row.kind, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty() && target != null, onClick = {
                if (target != null) {
                    vm.updateWork { ws -> applyMove(ws, sourceId, target.id, selected) }
                    vm.message = "Перенесено записей: ${selected.size} → ${target.name}"
                }
                onDismiss()
            }) { Text("Перенести (${selected.size})") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
