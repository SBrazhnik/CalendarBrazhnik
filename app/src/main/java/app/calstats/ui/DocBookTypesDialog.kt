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
import app.calstats.work.BookKind
import app.calstats.work.DocKind
import app.calstats.work.bookKindIcon
import app.calstats.work.bookKindTitle
import app.calstats.work.docKindIcon
import app.calstats.work.docKindTitle

@Composable
fun DocBookTypesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val w = vm.work
    var editDoc by remember { mutableStateOf<DocKind?>(null) }
    var editBook by remember { mutableStateOf<BookKind?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Типы документов и книг") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Нажмите на тип, чтобы переименовать его и сменить иконку.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Типы документов", style = MaterialTheme.typography.titleMedium)
                DocKind.entries.forEach { k ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { editDoc = k },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(w.docKindIcon(k), k.emoji)
                            Spacer(Modifier.width(10.dp))
                            Text(w.docKindTitle(k), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                Text("Виды книг", style = MaterialTheme.typography.titleMedium)
                BookKind.entries.forEach { k ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { editBook = k },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(w.bookKindIcon(k), k.emoji)
                            Spacer(Modifier.width(10.dp))
                            Text(w.bookKindTitle(k), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
    editDoc?.let { k -> DocKindEditDialog(vm, k) { editDoc = null } }
    editBook?.let { k -> BookKindEditDialog(vm, k) { editBook = null } }
}

@Composable
private fun DocKindEditDialog(vm: MainViewModel, k: DocKind, onDismiss: () -> Unit) {
    val w = vm.work
    var name by remember { mutableStateOf(w.docKindTitle(k)) }
    var icon by remember { mutableStateOf(w.docKindIcon(k)) }
    val taken = DocKind.entries.filter { it != k }.map { w.docKindIcon(it) }.toSet()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(k.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                Text("Значок", style = MaterialTheme.typography.labelLarge)
                CatIconPicker(vm, icon, taken - icon) { icon = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws -> ws.copy(docTypeNames = ws.docTypeNames + (k.name to name.trim()), docTypeIcons = ws.docTypeIcons + (k.name to icon)) }
                vm.message = "Тип документа сохранён"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun BookKindEditDialog(vm: MainViewModel, k: BookKind, onDismiss: () -> Unit) {
    val w = vm.work
    var name by remember { mutableStateOf(w.bookKindTitle(k)) }
    var icon by remember { mutableStateOf(w.bookKindIcon(k)) }
    val taken = BookKind.entries.filter { it != k }.map { w.bookKindIcon(it) }.toSet()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(k.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                Text("Значок", style = MaterialTheme.typography.labelLarge)
                CatIconPicker(vm, icon, taken - icon) { icon = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws -> ws.copy(bookTypeNames = ws.bookTypeNames + (k.name to name.trim()), bookTypeIcons = ws.bookTypeIcons + (k.name to icon)) }
                vm.message = "Вид книги сохранён"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
