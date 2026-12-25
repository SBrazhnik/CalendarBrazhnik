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
import app.calstats.work.PET_EVENT_DEFAULT_ICONS
import app.calstats.work.PetEventType
import app.calstats.work.petEventIcon
import app.calstats.work.petEventTitle

@Composable
fun PetEventTypesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val current = vm.work
    var names by remember { mutableStateOf(PetEventType.entries.associate { it.name to petEventTitle(current, it) }) }
    var icons by remember { mutableStateOf(PetEventType.entries.associate { it.name to petEventIcon(current, it) }) }
    var pickFor by remember { mutableStateOf<PetEventType?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Типы событий питомцев") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val picking = pickFor
                if (picking != null) {
                    Text("Иконка: ${names[picking.name].orEmpty()}", style = MaterialTheme.typography.titleSmall)
                    val taken = (PET_EVENT_DEFAULT_ICONS.values + icons.filterKeys { it != picking.name }.values).filter { vectorCatRes(it) != null }.toSet()
                    CatIconPicker(vm, icons[picking.name].orEmpty(), taken) { key -> icons = icons + (picking.name to key); pickFor = null }
                    TextButton(onClick = { pickFor = null }) { Text("← Назад к типам событий") }
                } else {
                    Text("Переименуйте типы событий и выберите векторные иконки из общей палитры.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    PetEventType.entries.forEach { t ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { pickFor = t }, modifier = Modifier.width(62.dp)) { CatGlyph(icons[t.name].orEmpty(), t.emoji) }
                            OutlinedTextField(names[t.name].orEmpty(), { v -> names = names + (t.name to v) }, Modifier.weight(1f), label = { Text("${t.title} → новое название") }, singleLine = true)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = pickFor == null, onClick = {
                vm.updateWork { ws ->
                    ws.copy(
                        petTypeNames = names.mapValues { (k, v) -> v.trim().ifBlank { PetEventType.entries.firstOrNull { it.name == k }?.title ?: v } },
                        petTypeIcons = icons.mapValues { (k, v) -> v.trim().ifBlank { PET_EVENT_DEFAULT_ICONS[k] ?: "x_tag" } },
                    )
                }
                vm.message = "Типы событий питомцев сохранены"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
