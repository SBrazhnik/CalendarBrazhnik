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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.work.CarEventType
import app.calstats.work.CAR_EVENT_DEFAULT_ICONS
import app.calstats.work.carEventIcon
import app.calstats.work.carEventTitle

@Composable
fun CarEventNamesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val current = vm.work
    var names by remember {
        mutableStateOf(CarEventType.entries.associate { it.name to carEventTitle(current, it) })
    }
    var icons by remember {
        mutableStateOf(CarEventType.entries.associate { it.name to carEventIcon(current, it) })
    }
    var pickFor by remember { mutableStateOf<CarEventType?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Названия типов записей авто") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val picking = pickFor
                if (picking != null) {
                    Text("Иконка: ${names[picking.name].orEmpty()}", style = MaterialTheme.typography.titleSmall)
                    val taken = icons.filterKeys { it != picking.name }.values.filter { vectorCatRes(it) != null }.toSet()
                    CatIconPicker(vm, icons[picking.name].orEmpty(), taken) { key ->
                        icons = icons + (picking.name to key)
                        pickFor = null
                    }
                    TextButton(onClick = { pickFor = null }) { Text("← Назад к типам записей") }
                } else {
                    Text("Можно переименовать типы записей и выбрать векторную иконку из общей палитры. Занятые другими типами иконки скрыты.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    CarEventType.entries.forEach { t ->
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TextButton(onClick = { pickFor = t }, modifier = Modifier.width(66.dp)) {
                                CatGlyph(icons[t.name].orEmpty(), t.emoji)
                            }
                            OutlinedTextField(
                                names[t.name].orEmpty(),
                                { v -> names = names + (t.name to v) },
                                modifier = Modifier.weight(1f),
                                label = { Text("${t.title} → новое название") },
                                singleLine = true,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = pickFor == null, onClick = {
                vm.updateWork { ws ->
                    val map = names.mapValues { (k, v) ->
                        v.trim().ifBlank { CarEventType.entries.firstOrNull { it.name == k }?.title ?: v }
                    }
                    val iconMap = icons.mapValues { (k, v) ->
                        v.trim().ifBlank { CAR_EVENT_DEFAULT_ICONS[k] ?: "x_tag" }
                    }
                    ws.copy(carTypeNames = map, carTypeIcons = iconMap)
                }
                vm.message = "Названия типов записей авто сохранены"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
