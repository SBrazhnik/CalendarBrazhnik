package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import app.calstats.work.CAR_EVENT_DEFAULT_ICONS
import app.calstats.work.CarCustomType
import app.calstats.work.CarEventType
import app.calstats.work.carEventIcon
import app.calstats.work.carEventTitle
import app.calstats.work.newId

@Composable
fun CarEventNamesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val current = vm.work
    var names by remember { mutableStateOf(CarEventType.entries.associate { it.name to carEventTitle(current, it) }) }
    var icons by remember { mutableStateOf(CarEventType.entries.associate { it.name to carEventIcon(current, it) }) }
    var customNames by remember { mutableStateOf(current.carCustomTypes.associate { it.id to it.name }) }
    var customIcons by remember { mutableStateOf(current.carCustomTypes.associate { it.id to it.icon }) }
    var newName by remember { mutableStateOf("") }
    var newIcon by remember { mutableStateOf("") }
    var pickKey by remember { mutableStateOf<String?>(null) }
    val customs = current.carCustomTypes
    val allUsed = (icons.values + customs.map { customIcons[it.id] ?: it.icon } + newIcon)
        .filter { vectorCatRes(it) != null }.toSet()
    val firstFree = VECTOR_CAT_ICONS.firstOrNull { it.key !in allUsed }?.key ?: "x_tag"
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Категории Авто") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val picking = pickKey
                if (picking != null) {
                    val editingIcon = when {
                        picking == "new" -> newIcon.ifBlank { firstFree }
                        picking.startsWith("b:") -> icons[picking.removePrefix("b:")].orEmpty()
                        else -> customIcons[picking.removePrefix("c:")] ?: customs.firstOrNull { it.id == picking.removePrefix("c:") }?.icon.orEmpty()
                    }
                    val caption = when {
                        picking == "new" -> newName.ifBlank { "новая категория" }
                        picking.startsWith("b:") -> names[picking.removePrefix("b:")].orEmpty()
                        else -> customNames[picking.removePrefix("c:")].orEmpty()
                    }
                    Text("Иконка: $caption", style = MaterialTheme.typography.titleSmall)
                    CatIconPicker(vm, editingIcon, allUsed - editingIcon) { key ->
                        when {
                            picking == "new" -> newIcon = key
                            picking.startsWith("b:") -> icons = icons + (picking.removePrefix("b:") to key)
                            else -> customIcons = customIcons + (picking.removePrefix("c:") to key)
                        }
                        pickKey = null
                    }
                    TextButton(onClick = { pickKey = null }) { Text("← Назад к категориям") }
                } else {
                    Text("Встроенные и свои категории авто. Нажмите на иконку, чтобы выбрать её из общей палитры; свои категории можно добавить или удалить.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("Встроенные категории", style = MaterialTheme.typography.titleSmall)
                    CarEventType.entries.forEach { t ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { pickKey = "b:${t.name}" }, modifier = Modifier.width(62.dp)) {
                                CatGlyph(icons[t.name].orEmpty(), t.emoji)
                            }
                            OutlinedTextField(names[t.name].orEmpty(), { v -> names = names + (t.name to v) }, Modifier.weight(1f), label = { Text(t.title) }, singleLine = true)
                        }
                    }
                    Text("Свои категории", style = MaterialTheme.typography.titleSmall)
                    if (customs.isEmpty()) Text("Пока нет своих категорий.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    customs.forEach { ct ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(onClick = { pickKey = "c:${ct.id}" }, modifier = Modifier.width(58.dp)) {
                                CatGlyph(customIcons[ct.id] ?: ct.icon, "x_tag")
                            }
                            OutlinedTextField(customNames[ct.id].orEmpty(), { v -> customNames = customNames + (ct.id to v) }, Modifier.weight(1f), label = { Text("Название") }, singleLine = true)
                            TextButton(onClick = {
                                vm.updateWork { ws -> ws.copy(carCustomTypes = ws.carCustomTypes.filter { it.id != ct.id }) }
                                customNames = customNames - ct.id
                                customIcons = customIcons - ct.id
                            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    Text("Новая категория", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(onClick = { pickKey = "new" }) { CatGlyph(newIcon.ifBlank { firstFree }, "x_tag") }
                        OutlinedTextField(newName, { newName = it }, Modifier.weight(1f), label = { Text("Название") }, singleLine = true)
                    }
                    TextButton(enabled = newName.isNotBlank(), onClick = {
                        val id = newId()
                        val chosen = newIcon.ifBlank { firstFree }
                        vm.updateWork { ws -> ws.copy(carCustomTypes = ws.carCustomTypes + CarCustomType(id, newName.trim(), chosen)) }
                        customNames = customNames + (id to newName.trim())
                        customIcons = customIcons + (id to chosen)
                        newName = ""
                        newIcon = ""
                    }) { Text("+ Добавить категорию") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = pickKey == null, onClick = {
                vm.updateWork { ws ->
                    ws.copy(
                        carTypeNames = names.mapValues { (k, v) -> v.trim().ifBlank { CarEventType.entries.firstOrNull { it.name == k }?.title ?: v } },
                        carTypeIcons = icons.mapValues { (k, v) -> v.trim().ifBlank { CAR_EVENT_DEFAULT_ICONS[k] ?: "x_tag" } },
                        carCustomTypes = ws.carCustomTypes.map { ct ->
                            ct.copy(name = customNames[ct.id]?.trim()?.ifBlank { ct.name } ?: ct.name, icon = customIcons[ct.id]?.trim()?.ifBlank { ct.icon } ?: ct.icon)
                        },
                    )
                }
                vm.message = "Категории Авто сохранены"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
