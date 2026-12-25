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
import app.calstats.work.carEventTitle
import app.calstats.work.carEventIcon
import app.calstats.work.CAR_EVENT_DEFAULT_ICONS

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
                Text("Можно переименовать типы записей и выбрать векторную иконку из общей палитры. Занятые другими типами иконки скрыты.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CarEventType.entries.forEach { t ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TextButton(onClick = { pickFor = t }, modifier = Modifier.width(76.dp)) {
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
        },
        confirmButton = {
            TextButton(onClick = {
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
    pickFor?.let { t ->
        AlertDialog(
            onDismissRequest = { pickFor = null },
            title = { Text("Иконка: ${names[t.name].orEmpty()}") },
            text = {
                val taken = icons.filterKeys { it != t.name }.values.filter { vectorCatRes(it) != null }.toSet()
                CatIconPicker(vm, icons[t.name].orEmpty(), taken) { key -> icons = icons + (t.name to key); pickFor = null }
            },
            confirmButton = { TextButton(onClick = { pickFor = null }) { Text("Готово") } },
            dismissButton = { TextButton(onClick = { pickFor = null }) { Text("Отмена") } },
        )
    }
}
