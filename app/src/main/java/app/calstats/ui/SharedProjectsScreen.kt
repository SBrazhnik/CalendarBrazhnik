@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Cloud
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.Screen
import app.calstats.SharedMember
import app.calstats.SharedProject
import app.calstats.SharedProjectData
import app.calstats.SharedProjects
import app.calstats.SharedTask
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun prettyPhone(p: String): String {
    val d = p.filter { it.isDigit() }
    return if (d.length == 11 && (d[0] == '7' || d[0] == '8'))
        "+7 ${d.substring(1, 4)} ${d.substring(4, 7)}-${d.substring(7, 9)}-${d.substring(9, 11)}"
    else p
}

/** Совместные проекты в облаке: создание, приглашение по номеру телефона, общие задачи. */
@Composable
fun SharedProjectsScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val logged = remember { Cloud.loggedIn(ctx) }
    var projects by remember { mutableStateOf<List<SharedProject>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var openId by remember { mutableStateOf<Int?>(null) }
    var showCreate by remember { mutableStateOf(false) }
    var showInvite by remember { mutableStateOf(false) }
    var editTask by remember { mutableStateOf<SharedTask?>(null) }
    var input by remember { mutableStateOf("") }
    var confirmDelete by remember { mutableStateOf(false) }
    var confirmLeave by remember { mutableStateOf(false) }
    val myPhone = Cloud.phone(ctx)

    suspend fun reload() {
        if (!Cloud.loggedIn(ctx)) return
        try {
            projects = withContext(Dispatchers.IO) { SharedProjects.list(ctx) }
            error = null
        } catch (e: Exception) {
            error = e.message ?: "Нет связи с сервером"
        }
        loaded = true
    }

    fun apply(project: SharedProject, data: SharedProjectData, name: String = project.name, color: Int = project.color) {
        if (busy) return
        busy = true
        error = null
        projects = projects.map { if (it.id == project.id) it.copy(name = name, color = color, data = data) else it }
        scope.launch {
            try {
                val ver = withContext(Dispatchers.IO) { SharedProjects.save(ctx, project, name, color, data) }
                projects = projects.map {
                    if (it.id == project.id) it.copy(name = name, color = color, data = data, version = ver, updated = System.currentTimeMillis()) else it
                }
            } catch (e: Exception) {
                val msg = e.message ?: "Не удалось сохранить"
                error = msg
                try { reload() } catch (_: Exception) {}
                error = msg
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(logged) { if (logged) reload() else loaded = true }
    val project = openId?.let { id -> projects.firstOrNull { it.id == id } }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.pop() }) {
                        Icon(painterResource(R.drawable.ic_x_back), "Назад")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Text(
                        project?.name ?: "Совместные проекты",
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                actions = {
                    IconButton(enabled = logged && !busy, onClick = {
                        busy = true
                        scope.launch { reload(); busy = false }
                    }) { Icon(painterResource(R.drawable.ic_x_refresh), "Обновить") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when {
                !logged -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Чтобы пользоваться совместными проектами, войдите в аккаунт zritm.ru.", style = MaterialTheme.typography.bodyMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Spacer(Modifier.size(12.dp))
                    Button(onClick = { vm.push(Screen.Settings(1)) }) { Text("Открыть аккаунт") }
                }
                openId != null && project == null -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Проект не найден или доступ к нему закрыт.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.size(12.dp))
                    OutlinedButton(onClick = { openId = null; error = null }) { Text("К списку") }
                }
                project == null -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f))) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Общие проекты в облаке", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "Проект и его задачи хранятся на сервере zritm.ru и доступны всем участникам. Создайте проект, пригласите человека по номеру телефона — он увидит проект в этом разделе на своём телефоне.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (myPhone.isBlank()) {
                                    Text(
                                        "Ваш номер телефона не указан — пригласить вас пока нельзя. Укажите его в аккаунте.",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                                    )
                                    OutlinedButton(onClick = { vm.push(Screen.Settings(1)) }) { Text("Указать телефон") }
                                } else {
                                    Text("Ваш номер для приглашений: ${prettyPhone(myPhone)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                    item {
                        Button(enabled = !busy, onClick = { showCreate = true }) {
                            Icon(painterResource(R.drawable.ic_x_add), null)
                            Spacer(Modifier.size(6.dp))
                            Text("Новый общий проект")
                        }
                    }
                    error?.let { e ->
                        item { Text("⚠ $e", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    }
                    if (!loaded) item {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Загрузка…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (loaded && projects.isEmpty()) item {
                        Text(
                            "Пока нет совместных проектов. Создайте первый и пригласите участника — проверка по номеру покажет, есть ли у него аккаунт в приложении.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(projects, key = { it.id }) { p ->
                        Card(
                            onClick = { openId = p.id; error = null; editTask = null; input = "" },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(Color(p.color)))
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    val done = p.data.tasks.count { it.done }
                                    val total = p.data.tasks.size
                                    Text(
                                        "Задач: $done/$total · участников: ${p.members.size}" + (if (p.owner == p.myId) " · вы владелец" else ""),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    val names = p.members.joinToString(", ") { it.name }.take(120)
                                    if (names.isNotBlank()) Text(names, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Icon(painterResource(R.drawable.ic_x_chev_r), null)
                            }
                        }
                    }
                }
                else -> Column(Modifier.fillMaxSize()) {
                    val p = project ?: return@Box
                    LazyColumn(
                        Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("Участники", style = MaterialTheme.typography.titleMedium)
                                    p.members.forEach { m ->
                                        Text(
                                            m.name + (if (m.id == p.myId) " (вы)" else "") + (if (m.id == p.owner) " · владелец" else ""),
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                    if (p.members.isEmpty()) Text("Пока только вы", style = MaterialTheme.typography.bodySmall)
                                    if (p.owner == p.myId) Text(
                                        "Приглашение — по номеру телефона. Сначала проверьте, есть ли у человека аккаунт zritm.ru с таким номером.",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        if (p.owner == p.myId) OutlinedButton(enabled = !busy, onClick = { showInvite = true }) { Text("Пригласить по номеру") }
                                        else OutlinedButton(enabled = !busy, onClick = { confirmLeave = true }) { Text("Выйти из проекта") }
                                        if (p.owner == p.myId) TextButton(enabled = !busy, onClick = { confirmDelete = true }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                                    }
                                    Text(
                                        "Изменения сохраняются в облако сразу. Если проект уже обновили на другом телефоне, приложение попросит обновить список.",
                                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                        item {
                            Text(
                                "Задачи: ${p.data.tasks.count { it.done }} из ${p.data.tasks.size}",
                                style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                        if (p.data.tasks.isEmpty()) item {
                            Text("Пока задач нет — напишите первую в поле внизу.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        items(p.data.tasks, key = { it.id }) { task ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(
                                        checked = task.done,
                                        onCheckedChange = { v ->
                                            apply(p, p.data.copy(tasks = p.data.tasks.map { if (it.id == task.id) it.copy(done = v) else it }))
                                        },
                                        enabled = !busy,
                                    )
                                    Column(
                                        Modifier.weight(1f).padding(vertical = 6.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp),
                                    ) {
                                        Text(
                                            task.title,
                                            style = MaterialTheme.typography.bodyLarge,
                                            textDecoration = if (task.done) TextDecoration.LineThrough else null,
                                            color = if (task.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        )
                                        val meta = listOfNotNull(
                                            task.who.takeIf { it.isNotBlank() }?.let { "кому: $it" },
                                            task.due.takeIf { it.isNotBlank() }?.let { "срок: $it" },
                                            task.note.takeIf { it.isNotBlank() },
                                        ).joinToString(" · ")
                                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    IconButton(enabled = !busy, onClick = { editTask = task }) {
                                        Icon(painterResource(R.drawable.ic_x_edit), "Изменить задачу")
                                    }
                                }
                            }
                        }
                        error?.let { e ->
                            item { Text("⚠ $e", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedTextField(
                            input, { if (it.length <= 200) input = it }, Modifier.weight(1f),
                            placeholder = { Text("Новая задача…") }, singleLine = true,
                        )
                        FilledIconButton(
                            onClick = {
                                val title = input.trim()
                                if (title.isNotEmpty() && !busy) {
                                    input = ""
                                    apply(p, p.data.copy(tasks = p.data.tasks + SharedTask(id = newId(), title = title)))
                                }
                            },
                            enabled = input.isNotBlank() && !busy,
                        ) { Icon(painterResource(R.drawable.ic_x_add), "Добавить задачу") }
                    }
                }
            }
        }
    }

    if (showCreate) SharedProjectCreateDialog(ctx, onDismiss = { showCreate = false }) { id ->
        showCreate = false
        openId = id
        scope.launch { busy = true; reload(); busy = false }
    }
    if (showInvite && project != null) SharedProjectInviteDialog(vm, ctx, project, onDismiss = { showInvite = false }) {
        showInvite = false
        scope.launch { busy = true; reload(); busy = false }
    }
    editTask?.let { t ->
        if (project != null) SharedTaskDialog(
            task = t, members = project.members,
            onDismiss = { editTask = null },
            onSave = { nt ->
                editTask = null
                apply(project, project.data.copy(tasks = project.data.tasks.map { if (it.id == nt.id) nt else it }))
            },
            onDelete = {
                editTask = null
                apply(project, project.data.copy(tasks = project.data.tasks.filter { it.id != t.id }))
            },
        )
    }
    if (confirmDelete && project != null) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Удалить общий проект?") },
        text = { Text("«${project.name}» будет удалён у всех участников. Это действие нельзя отменить.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val id = project.id
                confirmDelete = false
                busy = true
                error = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SharedProjects.delete(ctx, id) }
                        openId = null
                        vm.message = "Общий проект удалён"
                        reload()
                    } catch (e: Exception) {
                        error = e.message ?: "Не удалось удалить"
                    } finally { busy = false }
                }
            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
    )
    if (confirmLeave && project != null) AlertDialog(
        onDismissRequest = { confirmLeave = false },
        title = { Text("Выйти из проекта?") },
        text = { Text("Проект останется у остальных участников, а у вас исчезнет из списка.") },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                val id = project.id
                confirmLeave = false
                busy = true
                error = null
                scope.launch {
                    try {
                        withContext(Dispatchers.IO) { SharedProjects.leave(ctx, id) }
                        openId = null
                        vm.message = "Вы вышли из проекта"
                        reload()
                    } catch (e: Exception) {
                        error = e.message ?: "Не удалось выйти"
                    } finally { busy = false }
                }
            }) { Text("Выйти") }
        },
        dismissButton = { TextButton(onClick = { confirmLeave = false }) { Text("Отмена") } },
    )
}

@Composable
private fun SharedProjectCreateDialog(ctx: android.content.Context, onDismiss: () -> Unit, onCreated: (Int) -> Unit) {
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Новый общий проект") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { if (it.length <= 120) name = it }, label = { Text("Название: Ремонт, Поездка…") }, singleLine = true)
                Text(
                    "Проект сохранится в облаке. Пока участников нет, он виден только вам; пригласить можно по номеру телефона.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !busy, onClick = {
                busy = true; err = null
                scope.launch {
                    try {
                        val id = withContext(Dispatchers.IO) { SharedProjects.create(ctx, name.trim(), 0xFF3F7C9A.toInt()) }
                        onCreated(id)
                    } catch (e: Exception) {
                        err = e.message ?: "Не удалось создать проект"
                    } finally { busy = false }
                }
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun SharedProjectInviteDialog(vm: MainViewModel, ctx: android.content.Context, project: SharedProject, onDismiss: () -> Unit, onInvited: () -> Unit) {
    val scope = rememberCoroutineScope()
    var phone by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    var checked by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Пригласить по номеру") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Сначала проверим, есть ли у человека аккаунт zritm.ru с таким номером: без указанного телефона в аккаунте приглашение не сработает.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        phone, { phone = it }, Modifier.weight(1f), label = { Text("+7 999 123-45-67") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    )
                    TextButton(
                        enabled = phone.isNotBlank() && !checking && !busy,
                        onClick = {
                            checking = true; checked = false; found = null; error = null
                            scope.launch {
                                try {
                                    found = withContext(Dispatchers.IO) { SharedProjects.findPhone(ctx, phone) }
                                    checked = true
                                } catch (e: Exception) {
                                    error = e.message ?: "Не удалось проверить номер"
                                } finally { checking = false }
                            }
                        },
                    ) { Text(if (checking) "Проверяю…" else "Проверить") }
                }
                if (checked) {
                    if (found != null) Text("✅ Пользователь найден: $found", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    else Text("❌ Пользователь с таким номером не найден — нет аккаунта zritm.ru или не указан телефон.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Text("После приглашения человек увидит проект в «Задачи» → «Общие» на своём телефоне.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = phone.isNotBlank() && !busy && !checking, onClick = {
                busy = true; error = null
                scope.launch {
                    try {
                        val name = withContext(Dispatchers.IO) { SharedProjects.invite(ctx, project.id, phone) }
                        vm.message = if (name.isBlank()) "Приглашение отправлено" else "Приглашён(а): $name"
                        onInvited()
                    } catch (e: Exception) {
                        error = e.message ?: "Не удалось пригласить"
                    } finally { busy = false }
                }
            }) { Text("Пригласить") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Закрыть") } },
    )
}

@Composable
private fun SharedTaskDialog(
    task: SharedTask, members: List<SharedMember>,
    onDismiss: () -> Unit, onSave: (SharedTask) -> Unit, onDelete: () -> Unit,
) {
    var title by remember { mutableStateOf(task.title) }
    var who by remember { mutableStateOf(task.who) }
    var due by remember { mutableStateOf(task.due) }
    var note by remember { mutableStateOf(task.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Задача проекта") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { if (it.length <= 200) title = it }, label = { Text("Что сделать") }, singleLine = true)
                if (members.isNotEmpty()) {
                    Text("Кому", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = who.isBlank(), onClick = { who = "" }, label = { Text("Никому") })
                        members.forEach { m ->
                            FilterChip(selected = who == m.name, onClick = { who = if (who == m.name) "" else m.name }, label = { Text(m.name) })
                        }
                    }
                }
                OutlinedTextField(due, { if (it.length <= 40) due = it }, label = { Text("Срок: 2026-12-31 (необязательно)") }, singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text("Заметка") })
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                onSave(task.copy(title = title.trim(), who = who.trim(), due = due.trim(), note = note.trim()))
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
