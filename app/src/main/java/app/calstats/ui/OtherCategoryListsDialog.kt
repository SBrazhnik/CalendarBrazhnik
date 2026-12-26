package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.work.homeKindList
import app.calstats.work.propertyCategoryList
import app.calstats.work.serviceKindList
import app.calstats.work.stockCategoryList

private enum class OtherListKind(val title: String) {
    STOCK("Категории запасов"), PROPERTY("Категории вещей"), SERVICE("Типы работ"), HOME("Типы жилья"),
}

private fun listFor(vm: MainViewModel, kind: OtherListKind): List<String> = when (kind) {
    OtherListKind.STOCK -> vm.work.stockCategoryList()
    OtherListKind.PROPERTY -> vm.work.propertyCategoryList()
    OtherListKind.SERVICE -> vm.work.serviceKindList()
    OtherListKind.HOME -> vm.work.homeKindList()
}

private fun saveList(vm: MainViewModel, kind: OtherListKind, list: List<String>) {
    vm.updateWork { ws ->
        when (kind) {
            OtherListKind.STOCK -> ws.copy(stockCategoryNames = list)
            OtherListKind.PROPERTY -> ws.copy(propertyCategoryNames = list)
            OtherListKind.SERVICE -> ws.copy(serviceKindNames = list)
            OtherListKind.HOME -> ws.copy(homeKindNames = list)
        }
    }
}

/** «Другие списки» в едином формате: список карточек → диалог редактирования. */
@Composable
fun OtherCategoryListsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var editKind by remember { mutableStateOf<OtherListKind?>(null) }
    var editOld by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Другие списки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Нажмите на пункт, чтобы переименовать или удалить его; кнопка добавления — под списком.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OtherListKind.entries.forEach { kind ->
                    Text(kind.title, style = MaterialTheme.typography.titleMedium)
                    listFor(vm, kind).forEach { value ->
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { editKind = kind; editOld = value },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Text(value, Modifier.fillMaxWidth().padding(12.dp), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    OutlinedButton(onClick = { editKind = kind; editOld = null }, modifier = Modifier.fillMaxWidth()) { Text("+ Добавить") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
    editKind?.let { kind -> OtherListItemEditDialog(vm, kind, editOld) { editKind = null } }
}

@Composable
private fun OtherListItemEditDialog(vm: MainViewModel, kind: OtherListKind, old: String?, onDismiss: () -> Unit) {
    val values = listFor(vm, kind)
    var name by remember { mutableStateOf(old.orEmpty()) }
    val duplicate = values.any { it != old && it.equals(name.trim(), true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(old ?: kind.title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !duplicate, onClick = {
                val newName = name.trim()
                val next = if (old == null) values + newName else values.map { if (it == old) newName else it }
                saveList(vm, kind, next)
                vm.message = "Список сохранён"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (old != null && values.size > 1) TextButton(onClick = {
                    saveList(vm, kind, values.filter { it != old })
                    vm.message = "Пункт удалён"
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
