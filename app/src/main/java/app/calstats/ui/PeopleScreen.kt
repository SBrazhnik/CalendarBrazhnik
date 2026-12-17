@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.calstats.Cloud
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.SharedProjects
import app.calstats.work.Group
import app.calstats.work.ME
import app.calstats.work.PALETTE
import app.calstats.work.Person
import app.calstats.work.Project
import app.calstats.work.WorkOps
import app.calstats.work.newId
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Люди и группы: семья, коллеги, друзья — для задач и общих расходов. */
@Composable
fun PeopleScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    var editPerson by remember { mutableStateOf<Person?>(null) }
    var editGroup by remember { mutableStateOf<Group?>(null) }
    var editMe by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Люди и группы") },
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_back), "Назад") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item {
                Text(
                    "Добавьте близких, коллег и друзей. Им можно назначать задачи и делить с ними расходы. " +
                        "Группы удобны, чтобы сразу добавить всех: «Семья», «Ремонт», «Работа».",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item { SectionTitle("Группы") { editGroup = Group(newId(), "", emptyList(), PALETTE[w.groups.size % PALETTE.size]) } }
            if (w.groups.isEmpty()) item { Hint("Групп пока нет") }
            items(w.groups, key = { it.id }) { g ->
                Card(onClick = { editGroup = g }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(Color(g.color)), contentAlignment = Alignment.Center) {
                            Text(g.name.take(1).uppercase(), color = Color.White, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(g.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${g.memberIds.size} уч.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AvatarStack(g.memberIds.mapNotNull { w.person(it) })
                    }
                }
            }
            item { SectionTitle("Люди") { editPerson = Person(newId(), "", PALETTE[(w.people.size + 1) % PALETTE.size]) } }
            item {
                PersonCard(w.person(ME)!!, subtitle = "Это вы") { editMe = true }
            }
            items(w.people, key = { it.id }) { p ->
                val groups = w.groups.filter { p.id in it.memberIds }.joinToString(", ") { it.name }
                val pending = p.promises.count { !it.done }
            val sub = listOfNotNull(
                groups.ifEmpty { p.note }.takeIf { it.isNotBlank() },
                if (pending > 0) "обещаний: $pending" else null,
                p.gifts.takeIf { it.isNotBlank() }?.let { "🎁 " + it.take(40) },
            ).joinToString(" · ")
            PersonCard(p, subtitle = sub) { editPerson = p }
            }
        }
    }

    editPerson?.let { p ->
        var name by remember(p.id) { mutableStateOf(p.name) }
        var note by remember(p.id) { mutableStateOf(p.note) }
        var color by remember(p.id) { mutableStateOf(p.color) }
        var phone by remember(p.id) { mutableStateOf(p.phone) }
        var family by remember(p.id) { mutableStateOf(p.family) }
        var gifts by remember(p.id) { mutableStateOf(p.gifts) }
        var promises by remember(p.id) { mutableStateOf(p.promises) }
        var newPromise by remember(p.id) { mutableStateOf("") }
        val exists = w.people.any { it.id == p.id }
        AlertDialog(
            onDismissRequest = { editPerson = null },
            title = { Text(if (exists) "Человек" else "Новый человек") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ContactChip { c -> if (c.name.isNotBlank()) name = c.name; if (c.phone.isNotBlank()) phone = c.phone }
                    OutlinedTextField(
                        name, { name = it }, label = { Text("Имя") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    )
                    OutlinedTextField(note, { note = it }, label = { Text("Кто это (необязательно)") }, singleLine = true)
                    OutlinedTextField(phone, { phone = it }, label = { Text("Телефон") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Phone))
                    OutlinedTextField(gifts, { gifts = it }, label = { Text("Идеи подарков") }, minLines = 2)
                    Text("Обещания", style = MaterialTheme.typography.titleSmall)
                    promises.forEachIndexed { i, pr ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(pr.done, { done ->
                                promises = promises.mapIndexed { k, x -> if (k == i) x.copy(done = done) else x }
                            })
                            Column(Modifier.weight(1f)) {
                                Text(
                                    pr.text, style = MaterialTheme.typography.bodyMedium,
                                    textDecoration = if (pr.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                )
                                pr.due?.let { d -> Text("до " + Fmt.dateNoYear(LocalDate.parse(d)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                            TextButton(onClick = { promises = promises.filterIndexed { k, _ -> k != i } }) { Text("✕") }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(newPromise, { newPromise = it }, Modifier.weight(1f), label = { Text("Что обещал") }, singleLine = true)
                        TextButton(enabled = newPromise.isNotBlank(), onClick = {
                            promises = promises + app.calstats.work.PersonPromise(app.calstats.work.newId(), newPromise.trim())
                            newPromise = ""
                        }) { Text("+") }
                    }
                    ColorPicker(color) { color = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.material3.Checkbox(family, { family = it })
                        Text("Член семьи — виден в семейном пространстве", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    vm.updateWork { WorkOps.upsertPerson(it, p.copy(name = name.trim(), note = note.trim(), color = color, phone = phone.trim(), family = family, gifts = gifts.trim(), promises = promises)) }
                    editPerson = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row {
                    if (exists) {
                        TextButton(onClick = {
                            vm.updateWork { WorkOps.deletePerson(it, p.id) }
                            editPerson = null
                        }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { editPerson = null }) { Text("Отмена") }
                }
            },
        )
    }

    editGroup?.let { g ->
        var name by remember(g.id) { mutableStateOf(g.name) }
        var members by remember(g.id) { mutableStateOf(g.memberIds.toSet()) }
        var color by remember(g.id) { mutableStateOf(g.color) }
        val exists = w.groups.any { it.id == g.id }
        AlertDialog(
            onDismissRequest = { editGroup = null },
            title = { Text(if (exists) "Группа" else "Новая группа") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        name, { name = it }, label = { Text("Название") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    ColorPicker(color) { color = it }
                    Text("Участники", style = MaterialTheme.typography.titleSmall)
                    w.everyone.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { members = if (p.id in members) members - p.id else members + p.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = p.id in members, onCheckedChange = { members = if (it) members + p.id else members - p.id })
                            Avatar(p, 24.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(p.name)
                        }
                    }
                    if (w.people.isEmpty()) {
                        Text(
                            "Сначала добавьте людей в разделе «Люди».",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    vm.updateWork { WorkOps.upsertGroup(it, g.copy(name = name.trim(), memberIds = w.everyone.map { p -> p.id }.filter { id -> id in members }, color = color)) }
                    editGroup = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row {
                    if (exists) {
                        TextButton(onClick = {
                            vm.updateWork { WorkOps.deleteGroup(it, g.id) }
                            editGroup = null
                        }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                    }
                    TextButton(onClick = { editGroup = null }) { Text("Отмена") }
                }
            },
        )
    }

    if (editMe) {
        var name by remember { mutableStateOf(w.meName) }
        AlertDialog(
            onDismissRequest = { editMe = false },
            title = { Text("Ваше имя") },
            text = { OutlinedTextField(name, { name = it }, singleLine = true) },
            confirmButton = {
                TextButton(onClick = {
                    vm.updateWork { it.copy(meName = name.trim().ifEmpty { "Я" }) }
                    editMe = false
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { editMe = false }) { Text("Отмена") } },
        )
    }
}

@Composable
private fun SectionTitle(title: String, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        IconButton(onClick = onAdd) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), "Добавить") }
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun PersonCard(p: Person, subtitle: String, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(p, 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_edit), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

/** Несколько аватаров внахлёст. */
@Composable
fun AvatarStack(people: List<Person>, size: androidx.compose.ui.unit.Dp = 26.dp, max: Int = 4) {
    Row {
        people.take(max).forEachIndexed { i, p ->
            Box(
                Modifier
                    .offset(x = (-8 * i).dp)
                    .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
            ) { Avatar(p, size) }
        }
        if (people.size > max) {
            Text(
                "+${people.size - max}",
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.offset(x = (-8 * max + 4).dp).align(Alignment.CenterVertically),
            )
        }
    }
}

@Composable
fun ColorPicker(selected: Int, onPick: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PALETTE.forEach { c ->
            Box(
                Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(c))
                    .then(if (c == selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                    .clickable { onPick(c) },
            )
        }
    }
}

/** Создание и настройка проекта (в том числе общего — с участниками в облаке). */
@Composable
fun ProjectEditScreen(vm: MainViewModel, id: String?, snackbar: SnackbarHostState, sharedDefault: Boolean = false) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val w = vm.work
    val existing = w.project(id)
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var key by remember { mutableStateOf(existing?.key ?: "") }
    var keyTouched by remember { mutableStateOf(existing != null) }
    var color by remember { mutableStateOf(existing?.color ?: PALETTE[w.projects.size % PALETTE.size]) }
    var groupId by remember { mutableStateOf(existing?.groupId) }
    var description by remember { mutableStateOf(existing?.description ?: "") }
    var confirmDelete by remember { mutableStateOf(false) }
    var shared by remember { mutableStateOf(existing?.sharedId != null || (existing == null && sharedDefault)) }
    var pendingPhones by remember { mutableStateOf(listOf<String>()) }
    var invitePhone by remember { mutableStateOf("") }
    var inviteMsg by remember { mutableStateOf<String?>(null) }
    var phoneBusy by remember { mutableStateOf(false) }
    val logged = remember(vm.cloudVer) { Cloud.loggedIn(ctx) }
    val isShared = existing?.sharedId != null
    val canToggleShared = existing?.sharedId == null && logged
    val pickContact = rememberContactPicker { c ->
        if (c.phone.isBlank()) inviteMsg = "У этого контакта не указан телефон"
        else { invitePhone = c.phone; inviteMsg = null }
    }
    fun addPhone() {
        val q = invitePhone.trim()
        if (q.isEmpty() || phoneBusy) return
        phoneBusy = true
        inviteMsg = null
        scope.launch {
            try {
                val found = withContext(Dispatchers.IO) { SharedProjects.findPhone(ctx, q) }
                if (found == null) {
                    inviteMsg = "Пользователь с таким номером не найден: нет аккаунта zritm.ru или не указан телефон"
                } else if (existing != null && existing.sharedId != null) {
                    if (!existing.sharedOwner) {
                        inviteMsg = "Приглашать может только владелец проекта"
                    } else {
                        vm.inviteShared(existing.id, q) { err ->
                            inviteMsg = if (err == null) "Приглашён(а): $found" else err
                            if (err == null) invitePhone = ""
                        }
                    }
                } else {
                    pendingPhones = (pendingPhones + q).distinct()
                    inviteMsg = "Добавлен(а): $found — приглашение уйдёт после создания проекта"
                    invitePhone = ""
                }
            } catch (e: Exception) {
                inviteMsg = e.message ?: "Не удалось проверить номер"
            } finally {
                phoneBusy = false
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (existing == null) "Новый проект" else "Проект") },
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_back), "Назад") } },
                actions = {
                    if (existing != null) IconButton(onClick = { confirmDelete = true }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_delete), "Удалить") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it
                    if (!keyTouched) key = WorkOps.suggestKey(it)
                },
                label = { Text("Название проекта") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = key,
                onValueChange = {
                    keyTouched = true
                    key = it.uppercase().filter { ch -> ch.isLetterOrDigit() }.take(6)
                },
                label = { Text("Ключ (префикс задач, например ДОМ-12)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Цвет", style = MaterialTheme.typography.titleSmall)
            ColorPicker(color) { color = it }
            Text("Группа (кто участвует)", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.FilterChip(selected = groupId == null, onClick = { groupId = null }, label = { Text("Без группы") })
                w.groups.forEach { g ->
                    androidx.compose.material3.FilterChip(selected = groupId == g.id, onClick = { groupId = g.id }, label = { Text(g.name) })
                }
            }
            if (w.groups.isEmpty()) {
                OutlinedButton(onClick = { vm.push(app.calstats.Screen.People) }) { Text("Создать группу") }
            }
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Описание") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Общий проект", style = MaterialTheme.typography.titleSmall)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = shared, onCheckedChange = { if (canToggleShared) shared = it }, enabled = canToggleShared)
                Column(Modifier.weight(1f)) {
                    Text(
                        if (isShared) "Проект общий — доступен участникам" else "Сделать общим (в облаке)",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        when {
                            isShared -> "Задачи, доска, бэклог и спринты — как у обычного проекта; изменения видны всем участникам."
                            !logged -> "Войдите в аккаунт zritm.ru, чтобы сделать проект общим."
                            else -> "Проект и все его задачи сохранятся в облаке; участников можно пригласить по телефону или из контактов."
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (shared) {
                if (isShared) {
                    Text("Участники", style = MaterialTheme.typography.labelLarge)
                    existing?.sharedMembers?.forEach { m ->
                        Text(
                            m.name + if (m.name == existing?.sharedOwnerName) " · владелец" else "",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (existing?.sharedMembers.isNullOrEmpty()) Text("Пока только вы", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (existing?.sharedOwner != true) {
                        Text("Приглашать новых участников может только владелец проекта.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (pendingPhones.isNotEmpty()) {
                    Text("Будут приглашены после создания", style = MaterialTheme.typography.labelLarge)
                    pendingPhones.forEach { ph ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(ph, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(onClick = { pendingPhones = pendingPhones - ph }) { Text("Убрать") }
                        }
                    }
                }
                if (isShared && existing?.sharedOwner != true) {
                    // управление участниками только у владельца
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            invitePhone, { invitePhone = it }, Modifier.weight(1f), label = { Text("Телефон участника") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        )
                        TextButton(enabled = invitePhone.isNotBlank() && !phoneBusy, onClick = { addPhone() }) {
                            Text(if (isShared) "Пригласить" else "Добавить")
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(enabled = !phoneBusy, onClick = pickContact) { Text("📇 Из контактов") }
                        if (phoneBusy) Text("Проверяю номер…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    inviteMsg?.let { msg -> Text(msg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                }
            }
            Button(
                enabled = name.isNotBlank() && key.isNotBlank(),
                onClick = {
                    val p = (existing ?: Project(newId(), key, name, color)).copy(
                        name = name.trim(), key = key.trim(), color = color, groupId = groupId, description = description.trim(),
                    )
                    vm.updateWork { WorkOps.upsertProject(it, p) }
                    if (shared && existing?.sharedId == null) vm.makeProjectShared(p.id, pendingPhones)
                    vm.selectProject(p.id)
                    vm.pop()
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (existing == null) "Создать проект" else "Сохранить") }
        }
    }

    if (confirmDelete && existing != null) {
        val count = w.issues.count { it.projectId == existing.id }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить «${existing.name}»?") },
            text = {
                Text(
                    when {
                        existing.sharedId == null -> "Будут удалены задачи проекта ($count) и спринты."
                        existing.sharedOwner -> "Общий проект будет удалён у всех участников вместе с задачами ($count)."
                        else -> "Вы выйдете из общего проекта; у остальных участников он останется."
                    }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.deleteProjectAware(existing)
                    vm.pop()
                }) { Text(if (existing.sharedId != null && !existing.sharedOwner) "Выйти" else "Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}
