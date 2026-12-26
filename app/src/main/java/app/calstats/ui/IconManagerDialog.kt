package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel

/** Отдельный раздел управления всей базой значков: просмотр, скрытие и возврат. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
fun IconManagerDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val hidden = vm.work.hiddenCatIcons.toSet()
    val q = query.trim().lowercase().replace('ё', 'е')
    val all = VECTOR_CAT_ICONS.distinctBy { it.key }.filter {
        q.isBlank() || it.label.lowercase().replace('ё', 'е').contains(q) || it.keys.lowercase().replace('ё', 'е').contains(q)
    }
    val active = all.filter { it.key !in hidden }
    val hiddenVisible = all.filter { it.key in hidden }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Значки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Нажмите на значок, чтобы скрыть его из палитр категорий. Скрытые значки остаются здесь — нажмите, чтобы вернуть.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(query, { query = it }, label = { Text("Поиск значка") }, singleLine = true)
                Text("Активные · ${active.size}", style = MaterialTheme.typography.titleSmall)
                if (active.isEmpty()) Text("Ничего не найдено", style = MaterialTheme.typography.bodySmall)
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    active.forEach { ic ->
                        FilterChip(selected = false, onClick = {
                            vm.updateWork { ws -> ws.copy(hiddenCatIcons = (ws.hiddenCatIcons + ic.key).distinct()) }
                        }, label = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(ic.res), ic.label, Modifier.size(20.dp))
                                androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
                                Text(ic.label)
                            }
                        })
                    }
                }
                if (hiddenVisible.isNotEmpty()) {
                    Text("Скрытые · ${hiddenVisible.size}", style = MaterialTheme.typography.titleSmall)
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        hiddenVisible.forEach { ic ->
                            FilterChip(selected = false, onClick = {
                                vm.updateWork { ws -> ws.copy(hiddenCatIcons = ws.hiddenCatIcons - ic.key) }
                            }, label = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(painterResource(ic.res), ic.label, Modifier.size(20.dp))
                                    androidx.compose.foundation.layout.Spacer(Modifier.size(4.dp))
                                    Text(ic.label)
                                }
                            })
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
}
