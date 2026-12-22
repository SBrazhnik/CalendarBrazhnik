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
import app.calstats.work.SharedCalEvent
import app.calstats.work.SharedCalendarData
import app.calstats.work.SharedCalendarTime
import app.calstats.work.WorkStore
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.jsonObject
import java.time.LocalDate

private fun sharedCalRole(role: String) = when (role) { "owner" -> "владелец"; "edit" -> "редактирование"; else -> "только смотреть" }

private fun sharedCalData(item: SharedObjectInfo): SharedCalendarData =
    runCatching { WorkStore.json.decodeFromJsonElement(SharedCalendarData.serializer(), item.data) }.getOrDefault(SharedCalendarData())

@Composable
fun SharedCalendarsDialog(vm: MainViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<SharedObjectInfo>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var create by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<SharedObjectInfo?>(null) }
    var invite by remember { mutableStateOf<SharedObjectInfo?>(null) }

    fun reload() {
        loading = true
        error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { SharedObjects.list(ctx) } }
            r.onSuccess { items = it.filter { x -> x.kind == "calendar" }; loading = false }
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
                    Text("🤝 Общие календари", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(top = 12.dp))
                    TextButton(onClick = onClose) { Text("Закрыть") }
                }
                Text("Это отдельный общий календарь внутри «Зелёного ритма». События видят участники; право «Редактировать» позволяет добавлять и менять их. Календари Google настраиваются в самом Google Календаре.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy && !loading, onClick = { create = true }) { Text("＋ Новый общий календарь") }
                    TextButton(enabled = !loading, onClick = { reload() }) { Text("⟳") }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                if (!loading && items.isEmpty()) Text("Пока нет общих календарей. Создайте свой и пригласите участников.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(items, key = { it.id }) { item ->
                        val data = sharedCalData(item)
                        val events = data.events.sortedWith(compareBy({ it.date }, { it.time }))
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.title.ifBlank { "Общий календарь" }, style = MaterialTheme.typography.titleMedium)
                                Text("${item.ownerName.ifBlank { "Владелец" }} · ${sharedCalRole(item.role)} · событий: ${events.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                events.take(4).forEach { e -> Text("${e.date.let { d -> runCatching { app.calstats.Fmt.date(LocalDate.parse(d)) }.getOrDefault(d) }} ${e.time} — ${e.title}", style = MaterialTheme.typography.bodySmall) }
                                if (events.size > 4) Text("и ещё ${events.size - 4}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (item.owner == item.myId && item.members.size > 1) {
                                    Text("Доступ: " + item.members.filter { it.role != "owner" }.joinToString { "${it.name} (${sharedCalRole(it.role)})" }, style = MaterialTheme.typography.labelSmall)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (item.role != "view") TextButton(onClick = { edit = item }) { Text("Редактировать") }
                                    if (item.role == "owner") TextButton(onClick = { invite = item }) { Text("Пригласить") }
                                    if (item.role == "owner") TextButton(onClick = { op("Удаление") { SharedObjects.delete(ctx, item.id) } }) { Text("Удалить") }
                                }
                                if (item.role == "owner") {
                                    item.members.filter { it.role != "owner" }.forEach { m ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text("${m.name} — ${sharedCalRole(m.role)}", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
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

    if (create) AlertDialog(
        onDismissRequest = { if (!busy) create = false },
        title = { Text("Новый общий календарь") },
        text = {
            var name by remember { mutableStateOf("Общий календарь") }
            OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                create = false
                op("Создание календаря") {
                    SharedObjects.create(ctx, "calendar", name.trim(), WorkStore.json.encodeToJsonElement(SharedCalendarData.serializer(), SharedCalendarData()).jsonObject)
                }
            }) { Text("Создать") }
        },
        confirmButton = { TextButton(onClick = { create = false }) { Text("Отмена") } },
    )

    edit?.let { item ->
        val original = sharedCalData(item)
        var calTitle by remember(item.id) { mutableStateOf(item.title.ifBlank { "Общий календарь" }) }
        var data by remember(item.id) { mutableStateOf(original) }
        var eventFor by remember(item.id) { mutableStateOf<SharedCalEvent?>(null) }
        var adding by remember(item.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!busy) edit = null },
            title = { Text("Общий календарь") },
            text = {
                Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(calTitle, { calTitle = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    val sorted = data.events.sortedWith(compareBy({ it.date }, { it.time }))
                    if (sorted.isEmpty()) Text("Событий пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    sorted.forEach { ev ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(ev.title.ifBlank { "Без названия" }, style = MaterialTheme.typography.bodyMedium)
                                Text("${ev.date} ${ev.time} · ${ev.minutes} мин", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (data.events.any { it.id != ev.id && SharedCalendarTime.overlaps(it, ev) }) Text("⚠ Пересекается с другим событием", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                            }
                            TextButton(onClick = { eventFor = ev }) { Text("Изменить") }
                            TextButton(onClick = { data = data.copy(events = data.events.filter { it.id != ev.id }) }) { Text("✕") }
                        }
                    }
                    OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth()) { Text("＋ Событие") }
                }
                if (adding) SharedCalEventDialog(SharedCalEvent(newId(), "", LocalDate.now().toString()), onDismiss = { adding = false }) { ev ->
                    data = data.copy(events = data.events + ev)
                    adding = false
                }
                eventFor?.let { ev ->
                    SharedCalEventDialog(ev, onDismiss = { eventFor = null }) { changed ->
                        data = data.copy(events = data.events.map { if (it.id == ev.id) changed else it })
                        eventFor = null
                    }
                }
            },
            confirmButton = { TextButton(enabled = !busy, onClick = {
                edit = null
                op("Сохранение") { SharedObjects.save(ctx, item.id, item.version, calTitle.ifBlank { item.title }, WorkStore.json.encodeToJsonElement(SharedCalendarData.serializer(), data).jsonObject) }
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { edit = null }) { Text("Отмена") } },
        )
    }

    invite?.let { item ->
        var phone by remember(item.id) { mutableStateOf("") }
        var role by remember(item.id) { mutableStateOf("view") }
        AlertDialog(
            onDismissRequest = { if (!busy) invite = null },
            title = { Text("Пригласить в календарь") },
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

@Composable
private fun SharedCalEventDialog(event: SharedCalEvent, onDismiss: () -> Unit, onSave: (SharedCalEvent) -> Unit) {
    var title by remember(event.id) { mutableStateOf(event.title) }
    var date by remember(event.id) { mutableStateOf(event.date) }
    var time by remember(event.id) { mutableStateOf(event.time) }
    var minutes by remember(event.id) { mutableStateOf(event.minutes.toString()) }
    var note by remember(event.id) { mutableStateOf(event.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (event.title.isBlank()) "Новое событие" else "Событие") },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Название") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(date, { date = it }, label = { Text("Дата: ГГГГ-ММ-ДД") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(time, { time = it }, label = { Text("Время: ЧЧ:ММ (пусто — 09:00)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit) }, label = { Text("Минут") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(note, { note = it }, label = { Text("Заметка") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = { TextButton(enabled = title.isNotBlank() && date.isNotBlank(), onClick = {
            onSave(event.copy(title = title.trim(), date = date.trim(), time = time.trim(), minutes = minutes.toIntOrNull()?.coerceIn(1, 1440) ?: 60, note = note.trim()))
        }) { Text("Готово") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
