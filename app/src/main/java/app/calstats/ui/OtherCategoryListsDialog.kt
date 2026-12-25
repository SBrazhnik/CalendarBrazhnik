package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import app.calstats.work.propertyCategoryList
import app.calstats.work.serviceKindList
import app.calstats.work.stockCategoryList
import app.calstats.work.homeKindList

@Composable
fun OtherCategoryListsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var stockNew by remember { mutableStateOf("") }
    var propertyNew by remember { mutableStateOf("") }
    var serviceNew by remember { mutableStateOf("") }
    var homeNew by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Другие списки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Категории запасов, вещей и типы работ. Изменения применяются в соответствующих разделах.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                EditableListSection("Категории запасов", vm.work.stockCategoryList(), stockNew, { stockNew = it }, { list ->
                    vm.updateWork { ws -> ws.copy(stockCategoryNames = list) }
                })
                EditableListSection("Категории вещей", vm.work.propertyCategoryList(), propertyNew, { propertyNew = it }, { list ->
                    vm.updateWork { ws -> ws.copy(propertyCategoryNames = list) }
                })
                EditableListSection("Типы работ", vm.work.serviceKindList(), serviceNew, { serviceNew = it }, { list ->
                    vm.updateWork { ws -> ws.copy(serviceKindNames = list) }
                })
                EditableListSection("Типы жилья", vm.work.homeKindList(), homeNew, { homeNew = it }, { list ->
                    vm.updateWork { ws -> ws.copy(homeKindNames = list) }
                })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
}

@Composable
private fun EditableListSection(
    title: String, values: List<String>, newValue: String, onNewValue: (String) -> Unit, onChange: (List<String>) -> Unit,
) {
    Text(title, style = MaterialTheme.typography.titleSmall)
    values.forEach { v ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(v, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            TextButton(enabled = values.size > 1, onClick = { onChange(values.filter { it != v }) }) {
                Text("Удалить", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    OutlinedTextField(newValue, onNewValue, label = { Text("Новый пункт") }, singleLine = true)
    TextButton(enabled = newValue.isNotBlank() && values.none { it.equals(newValue.trim(), true) }, onClick = {
        onChange(values + newValue.trim())
        onNewValue("")
    }) { Text("Добавить") }
}
