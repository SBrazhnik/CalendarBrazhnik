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
import androidx.compose.material3.OutlinedButton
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

/** «Категории Авто» в том же формате, что и «Категории финансов»: список карточек → диалог редактирования. */
@Composable
fun CarEventNamesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val w = vm.work
    var editBuiltin by remember { mutableStateOf<CarEventType?>(null) }
    var editCustom by remember { mutableStateOf<CarCustomType?>(null) }
    var addCustom by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Категории Авто") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Нажмите на категорию, чтобы переименовать её и сменить иконку. Свои категории можно удалить, а также добавить новую.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Встроенные", style = MaterialTheme.typography.titleMedium)
                CarEventType.entries.forEach { t ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { editBuiltin = t },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(carEventIcon(w, t), t.emoji)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                carEventTitle(w, t), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                                color = if (t.name in w.carHiddenTypes) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }
                Text("Свои", style = MaterialTheme.typography.titleMedium)
                if (w.carCustomTypes.isEmpty()) Text("Своих категорий пока нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                w.carCustomTypes.forEach { ct ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { editCustom = ct },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(ct.icon, "x_tag")
                            Spacer(Modifier.width(10.dp))
                            Text(ct.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                OutlinedButton(onClick = { addCustom = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Своя категория") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
    editBuiltin?.let { t -> CarBuiltinEditDialog(vm, t) { editBuiltin = null } }
    editCustom?.let { ct -> CarCustomEditDialog(vm, ct) { editCustom = null } }
    if (addCustom) CarCustomEditDialog(vm, null) { addCustom = false }
}

@Composable
private fun CarBuiltinEditDialog(vm: MainViewModel, t: CarEventType, onDismiss: () -> Unit) {
    val w = vm.work
    var name by remember { mutableStateOf(carEventTitle(w, t)) }
    var icon by remember { mutableStateOf(carEventIcon(w, t)) }
    val taken = (CarEventType.entries.filter { it != t }.map { carEventIcon(w, it) } + w.carCustomTypes.map { it.icon }).toSet()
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
                vm.updateWork { ws -> ws.copy(carTypeNames = ws.carTypeNames + (t.name to name.trim()), carTypeIcons = ws.carTypeIcons + (t.name to icon)) }
                vm.message = "Категория сохранена"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    vm.updateWork { ws ->
                        ws.copy(carHiddenTypes = if (t.name in ws.carHiddenTypes) ws.carHiddenTypes - t.name else ws.carHiddenTypes + t.name)
                    }
                    onDismiss()
                }) { Text(if (t.name in w.carHiddenTypes) "Показать" else "Скрыть") }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

@Composable
private fun CarCustomEditDialog(vm: MainViewModel, ct: CarCustomType?, onDismiss: () -> Unit) {
    val w = vm.work
    var name by remember { mutableStateOf(ct?.name.orEmpty()) }
    var icon by remember { mutableStateOf(ct?.icon.orEmpty()) }
    val taken = (CarEventType.entries.map { carEventIcon(w, it) } + w.carCustomTypes.filter { it.id != ct?.id }.map { it.icon }).toSet()
    val firstFree = VECTOR_CAT_ICONS.firstOrNull { it.key !in taken && it.key !in icon }?.key ?: "x_tag"
    val shownIcon = icon.ifBlank { firstFree }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ct == null) "Новая категория" else ct.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                Text("Значок", style = MaterialTheme.typography.labelLarge)
                CatIconPicker(vm, shownIcon, taken) { icon = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    if (ct == null) ws.copy(carCustomTypes = ws.carCustomTypes + CarCustomType(newId(), name.trim(), shownIcon))
                    else ws.copy(carCustomTypes = ws.carCustomTypes.map { if (it.id == ct.id) it.copy(name = name.trim(), icon = shownIcon) else it })
                }
                vm.message = if (ct == null) "Категория добавлена" else "Категория сохранена"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (ct != null) TextButton(onClick = {
                    vm.updateWork { ws -> ws.copy(carCustomTypes = ws.carCustomTypes.filter { it.id != ct.id }) }
                    vm.message = "Категория удалена"
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
