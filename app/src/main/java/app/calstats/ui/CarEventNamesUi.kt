package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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

@Composable
fun CarEventNamesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val current = vm.work
    var names by remember {
        mutableStateOf(CarEventType.entries.associate { it.name to carEventTitle(current, it) })
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Названия типов записей авто") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Можно переименовать типы записей: ТО, ремонт, заправка и другие. Иконки остаются стандартными.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CarEventType.entries.forEach { t ->
                    OutlinedTextField(
                        names[t.name].orEmpty(),
                        { v -> names = names + (t.name to v) },
                        label = { Text("${t.emoji} ${t.title} → новое название") },
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.updateWork { ws ->
                    val map = names.mapValues { (k, v) ->
                        v.trim().ifBlank { CarEventType.entries.firstOrNull { it.name == k }?.title ?: v }
                    }
                    ws.copy(carTypeNames = map)
                }
                vm.message = "Названия типов записей авто сохранены"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
