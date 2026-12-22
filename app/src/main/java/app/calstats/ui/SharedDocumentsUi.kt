package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.calstats.MainViewModel
import app.calstats.SharedObjectInfo
import app.calstats.SharedObjects
import app.calstats.work.Document
import app.calstats.work.WorkStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject

private fun sharedDocRole(role: String) = when (role) { "owner" -> "владелец"; "edit" -> "редактирование"; else -> "только смотреть" }

private fun sharedDocument(item: SharedObjectInfo): Document? = runCatching {
    WorkStore.json.decodeFromJsonElement(Document.serializer(), item.data)
}.getOrNull()

@Composable
fun SharedDocumentsDialog(vm: MainViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<SharedObjectInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<SharedObjectInfo?>(null) }
    var invite by remember { mutableStateOf<SharedObjectInfo?>(null) }

    fun reload() {
        loading = true
        error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { SharedObjects.list(ctx) } }
            r.onSuccess { items = it.filter { x -> x.kind == "document" }; loading = false }
                .onFailure { error = it.message ?: "Нет связи с сервером"; loading = false }
        }
    }
    fun op(name: String, work: () -> Unit) {
        busy = true
        error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(work) }
            r.onSuccess { reload() }.onFailure { error = "$name: ${it.message ?: "ошибка"}"; loading = false }
            busy = false
        }
    }
    LaunchedEffect(Unit) { reload() }

    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text("🤝 Общие документы", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(top = 12.dp))
                    TextButton(onClick = onClose) { Text("Закрыть") }
                }
                Text("Данные документа хранятся в общем доступе: заголовок, номер, сроки и заметки. Фото и вложения в общую версию не передаются.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy && !loading, onClick = { pick = true }) { Text("＋ Поделиться документом") }
                    TextButton(enabled = !loading, onClick = { reload() }) { Text("⟳") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!loading && items.isEmpty()) Text("Пока нет общих документов. Нажмите «＋ Поделиться документом» и выберите документ.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items, key = { it.id }) { item ->
                        val doc = sharedDocument(item)
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title.ifBlank { doc?.name ?: "Документ" }, style = MaterialTheme.typography.titleMedium)
                                Text("${item.ownerName.ifBlank { "Владелец" }} · ${sharedDocRole(item.role)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val details = listOfNotNull(
                                    doc?.owner?.takeIf { it.isNotBlank() }?.let { "Владелец: $it" },
                                    doc?.number?.takeIf { it.isNotBlank() }?.let { "№ $it" },
                                    doc?.issuer?.takeIf { it.isNotBlank() },
                                    doc?.expires?.takeIf { it.isNotBlank() }?.let { "до $it" },
                                    doc?.note?.takeIf { it.isNotBlank() },
                                )
                                Text(details.joinToString(" · ").ifBlank { doc?.name ?: item.title }, style = MaterialTheme.typography.bodyMedium)
                                if (item.owner == item.myId && item.members.size > 1) {
                                    Text("Доступ: " + item.members.filter { it.role != "owner" }.joinToString { "${it.name} (${sharedDocRole(it.role)})" }, style = MaterialTheme.typography.labelSmall)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (item.role != "view") TextButton(onClick = { edit = item }) { Text("Редактировать") }
                                    if (item.role == "owner") TextButton(onClick = { invite = item }) { Text("Пригласить") }
                                    if (item.role == "owner") TextButton(onClick = { op("Удаление") { SharedObjects.delete(ctx, item.id) } }) { Text("Удалить") }
                                }
                                if (item.role == "owner") {
                                    item.members.filter { it.role != "owner" }.forEach { m ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("${m.name} — ${sharedDocRole(m.role)}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                                            TextButton(enabled = !busy, onClick = { op("Отзыв доступа") { SharedObjects.revoke(ctx, item.id, m.id) } }) { Text("Отозвать") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (pick) AlertDialog(
        onDismissRequest = { if (!busy) pick = false },
        title = { Text("Каким документом поделиться?") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                vm.work.documents.filter { !it.archived }.forEach { d ->
                    TextButton(enabled = !busy, onClick = {
                        pick = false
                        op("Открытие доступа") {
                            val shared = d.copy(photos = emptyList(), files = emptyList())
                            SharedObjects.create(ctx, "document", d.name, WorkStore.json.encodeToJsonElement(Document.serializer(), shared).jsonObject)
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text(d.name) }
                }
                if (vm.work.documents.none { !it.archived }) Text("Своих документов пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = { pick = false }) { Text("Отмена") } },
    )

    edit?.let { item ->
        val d = sharedDocument(item)
        var title by remember(item.id) { mutableStateOf(item.title.ifBlank { d?.title.orEmpty() }) }
        var owner by remember(item.id) { mutableStateOf(d?.owner.orEmpty()) }
        var number by remember(item.id) { mutableStateOf(d?.number.orEmpty()) }
        var note by remember(item.id) { mutableStateOf(d?.note.orEmpty()) }
        var expires by remember(item.id) { mutableStateOf(d?.expires.orEmpty()) }
        AlertDialog(
            onDismissRequest = { if (!busy) edit = null },
            title = { Text("Общий документ") },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(owner, { owner = it }, label = { Text("На кого оформлен") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(number, { number = it }, label = { Text("Номер") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(expires, { expires = it }, label = { Text("Действует до (ГГГГ-ММ-ДД)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(note, { note = it }, label = { Text("Заметка") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                edit = null
                op("Сохранение") {
                    val fresh = sharedDocument(item)?.copy(title = title, owner = owner, number = number, note = note, expires = expires.ifBlank { null }, photos = emptyList(), files = emptyList())
                        ?: Document(item.id.toString(), title = title, owner = owner, number = number, note = note, expires = expires.ifBlank { null })
                    SharedObjects.save(ctx, item.id, item.version, title.ifBlank { item.title }, WorkStore.json.encodeToJsonElement(Document.serializer(), fresh).jsonObject)
                }
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("Отмена") } },
        )
    }

    invite?.let { item ->
        var phone by remember(item.id) { mutableStateOf("") }
        var role by remember(item.id) { mutableStateOf("view") }
        AlertDialog(
            onDismissRequest = { if (!busy) invite = null },
            title = { Text("Пригласить к документу") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Номер телефона пользователя приложения. Он должен быть привязан к аккаунту.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(phone, { phone = it }, label = { Text("+7 999 123-45-67") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(role == "view", { role = "view" }, label = { Text("Смотреть") })
                        FilterChip(role == "edit", { role = "edit" }, label = { Text("Редактировать") })
                    }
                }
            },
            confirmButton = { TextButton(enabled = !busy && phone.isNotBlank(), onClick = {
                invite = null
                op("Приглашение") { SharedObjects.invite(ctx, item.id, phone, role) }
            }) { Text("Пригласить") } },
            dismissButton = { TextButton(onClick = { invite = null }) { Text("Отмена") } },
        )
    }
}
