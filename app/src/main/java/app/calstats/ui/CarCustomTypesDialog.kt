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
import app.calstats.work.newId

@Composable
fun CarCustomTypesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val types = vm.work.carCustomTypes
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf("") }
    var pickOpen by remember { mutableStateOf(false) }
    val used = (CAR_EVENT_DEFAULT_ICONS.values + vm.work.carTypeIcons.values + types.map { it.icon }).toSet()
    val firstFree = VECTOR_CAT_ICONS.firstOrNull { it.key !in used }?.key ?: "x_tag"
    val shownIcon = icon.ifBlank { firstFree }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Свои типы записей авто") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (types.isEmpty()) Text("Своих типов пока нет. Добавьте, например «Эвакуатор» или «Аренда».", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                types.forEach { t ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        CatGlyph(t.icon, "x_tag")
                        Text(t.name, Modifier.weight(1f).padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = {
                            vm.updateWork { ws -> ws.copy(carCustomTypes = ws.carCustomTypes.filter { it.id != t.id }) }
                        }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                    }
                }
                if (pickOpen) {
                    Text("Иконка нового типа", style = MaterialTheme.typography.titleSmall)
                    CatIconPicker(vm, shownIcon, used) { key -> icon = key; pickOpen = false }
                    TextButton(onClick = { pickOpen = false }) { Text("← Назад") }
                } else {
                    Text("Название и иконка нового типа", style = MaterialTheme.typography.titleSmall)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { pickOpen = true }) { CatGlyph(shownIcon, "x_tag") }
                        OutlinedTextField(name, { name = it }, Modifier.weight(1f), label = { Text("Название") }, singleLine = true)
                    }
                    TextButton(enabled = name.isNotBlank(), onClick = {
                        val chosen = icon.ifBlank { firstFree }
                        vm.updateWork { ws -> ws.copy(carCustomTypes = ws.carCustomTypes + CarCustomType(newId(), name.trim(), chosen)) }
                        name = ""
                        icon = ""
                    }) { Text("+ Добавить тип") }
                }
            }
        },
        confirmButton = { TextButton(enabled = !pickOpen, onClick = onDismiss) { Text("Готово") } },
    )
}
