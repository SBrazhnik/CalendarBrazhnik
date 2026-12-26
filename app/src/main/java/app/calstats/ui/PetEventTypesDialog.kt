package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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

/** «Категории питомцев» в формате категорий финансов: список карточек → диалог редактирования. */
@Composable
fun PetEventTypesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val w = vm.work
    var editType by remember { mutableStateOf<PetEventType?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Категории питомцев") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Нажмите на категорию, чтобы переименовать её и сменить иконку.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                PetEventType.entries.forEach { t ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { editType = t },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(petEventIcon(w, t), t.emoji)
                            Spacer(Modifier.width(10.dp))
                            Text(petEventTitle(w, t), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
    editType?.let { t -> PetEventTypeEditDialog(vm, t) { editType = null } }
}

@Composable
private fun PetEventTypeEditDialog(vm: MainViewModel, t: PetEventType, onDismiss: () -> Unit) {
    val w = vm.work
    var name by remember { mutableStateOf(petEventTitle(w, t)) }
    var icon by remember { mutableStateOf(petEventIcon(w, t)) }
    val taken = PetEventType.entries.filter { it != t }.map { petEventIcon(w, it) }.toSet()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(t.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                Text("Значок", style = MaterialTheme.typography.labelLarge)
                CatIconPicker(vm, icon, taken) { icon = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    ws.copy(
                        petTypeNames = ws.petTypeNames + (t.name to name.trim()),
                        petTypeIcons = ws.petTypeIcons + (t.name to icon.ifBlank { PET_EVENT_DEFAULT_ICONS[t.name] ?: "x_tag" }),
                    )
                }
                vm.message = "Категория сохранена"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
