package app.calstats.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.Screen
import app.calstats.Tab
import app.calstats.work.Chores
import app.calstats.work.Issue
import app.calstats.work.IssueType
import app.calstats.work.ME
import app.calstats.work.Person
import app.calstats.work.Project
import app.calstats.work.SplitMath
import app.calstats.work.Status
import app.calstats.work.WorkOps
import app.calstats.work.newId
import app.calstats.work.bookKindTitle
import app.calstats.work.docKindTitle
import java.time.LocalDate
import java.time.YearMonth

/**
 * Семейное пространство: что делает каждый член семьи, домашние дела, покупки и общие деньги.
 * Данные — из этого аккаунта; «что видно семье» настраивается здесь же.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FamilyTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    androidx.compose.runtime.LaunchedEffect(Unit) { vm.familyRefresh() }
    val w = vm.work
    val today = vm.today
    val prefs = remember { ctx.getSharedPreferences("family", Context.MODE_PRIVATE) }
    var tick by remember { mutableStateOf(0) }
    var addTask by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    val family = w.people.filter { it.id != ME && it.family }
    val showTasks = remember(tick) { prefs.getBoolean("show_tasks", true) }
    val showChores = remember(tick) { prefs.getBoolean("show_chores", true) }
    val showShopping = remember(tick) { prefs.getBoolean("show_shopping", true) }
    val showMoney = remember(tick) { prefs.getBoolean("show_money", true) }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Семья", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(painterResource(R.drawable.ic_x_settings), "Что видно семье")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Семейное пространство", style = MaterialTheme.typography.titleMedium)
                        if (family.isEmpty()) {
                            Text(
                                "Отметьте членов семьи в разделе «Люди» — здесь появятся их задания, домашние дела, покупки и общие деньги.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = { vm.push(Screen.People) }) { Text("Открыть «Люди»") }
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AvatarStack(family, 26.dp)
                                Text(family.joinToString(", ") { it.name }, style = MaterialTheme.typography.bodyMedium)
                            }
                            Text(
                                "Членов семьи: ${family.size}. Что показывать на этом экране — кнопка ⚙ вверху.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item { FamilyAccessCard(vm) }
            if (family.isNotEmpty()) {
                if (showTasks) {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Задания", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { addTask = true }) { Text("+ Задание") }
                        }
                    }
                    family.forEach { p ->
                        val mine = w.issues.filter { it.assigneeId == p.id && it.status != Status.DONE }
                        item(key = "t" + p.id) {
                            Card(
                                onClick = { vm.tab = Tab.TASKS },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.Top) {
                                    Avatar(p, 26.dp)
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            p.name + " · " + mine.size + " " + app.calstats.Fmt.plural(mine.size.toLong(), "задача", "задачи", "задач"),
                                            style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                                        )
                                        mine.sortedBy { it.dueDate ?: LocalDate.MAX }.take(3).forEach { i ->
                                            Text(
                                                "• " + i.title + (i.dueDate?.let { d -> if (d.isBefore(today)) " — просрочено" else " — до " + Fmt.dateNoYear(d) } ?: ""),
                                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        if (mine.isEmpty()) Text("Открытых задач нет", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        mine.firstOrNull()?.let { i ->
                                            Text(
                                                "Нажмите, чтобы открыть задачи и передать другому",
                                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                if (showChores) {
                    item { Text("Домашние дела", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
                    if (w.chores.isEmpty()) item {
                        Text("Добавьте дела в «Дом» → «Дела по дому» — здесь будет видно, чья очередь.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    w.chores.forEach { c ->
                        item(key = "c" + c.id) {
                            val nextId = if (c.people.isEmpty()) null else c.people[c.turn % c.people.size]
                            val nextName = nextId?.let { w.person(it)?.name ?: it }
                            val done = c.lastDone?.let { Fmt.dateNoYear(LocalDate.parse(it)) }
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(c.title, style = MaterialTheme.typography.bodyMedium)
                                        Text(
                                            (nextName?.let { "Сейчас: $it" } ?: "Без очереди") + (done?.let { " · было $it" } ?: ""),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    TextButton(onClick = {
                                        vm.updateWork { x -> x.copy(chores = x.chores.map { if (it.id == c.id) Chores.done(it, today) else it }) }
                                        vm.message = "«${c.title}» выполнено — ход перешёл дальше"
                                    }) { Text("Готово") }
                                }
                            }
                        }
                    }
                }
                if (showShopping) {
                    item { Text("Покупки", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
                    val lists = w.shopLists.filter { !it.archived }
                    if (lists.isEmpty()) item {
                        Text("Списков покупок пока нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    lists.forEach { l ->
                        val open = w.shopItems.filter { it.listId == l.id && !it.done }
                        item(key = "s" + l.id) {
                            Card(
                                onClick = { vm.tab = Tab.SHOPPING },
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            ) {
                                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("${l.emoji} ${l.name}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                        Text("${open.size}", style = MaterialTheme.typography.bodyMedium)
                                    }
                                    open.take(4).forEach { i ->
                                        Text("• " + i.name + if (i.qty.isNotBlank()) " — ${i.qty}" else "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                    if (open.isEmpty()) Text("Всё куплено ✓", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                if (showMoney) {
                    item { Text("Общие деньги", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
                    val bal = SplitMath.balances(w.expenses)
                    val month = YearMonth.from(today)
                    val spent = w.expenses.filter {
                        runCatching { val d = LocalDate.parse(it.date); !d.isBefore(month.atDay(1)) && !d.isAfter(month.atEndOfMonth()) }.getOrDefault(false)
                    }.sumOf { it.amount }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("За месяц: " + SplitMath.money(spent), style = MaterialTheme.typography.bodyMedium)
                                val parts = bal.filter { it.value != 0L && it.key != ME }
                                parts.forEach { (pid, v) ->
                                    val name = w.person(pid)?.name ?: pid
                                    Text(
                                        name + ": " + if (v > 0) "потратил больше на " + SplitMath.money(v) else "должен " + SplitMath.money(-v),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (parts.isEmpty()) Text("Взаимных долгов нет", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                TextButton(onClick = { vm.tab = Tab.MONEY }) { Text("Открыть «Общие расходы» →") }
                            }
                        }
                    }
                }
            }
        }
    }
    if (addTask) AssignTaskDialog(vm, family) { addTask = false }
    if (showSettings) {
        AlertDialog(
            onDismissRequest = { showSettings = false },
            title = { Text("Что видно семье") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(
                        "show_tasks" to "Задания", "show_chores" to "Домашние дела",
                        "show_shopping" to "Покупки", "show_money" to "Общие деньги",
                    ).forEach { (k, label) ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                prefs.edit().putBoolean(k, !prefs.getBoolean(k, true)).apply()
                                tick++
                            },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(prefs.getBoolean(k, true), {
                                prefs.edit().putBoolean(k, !prefs.getBoolean(k, true)).apply()
                                tick++
                            })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Text(
                        "Настройки семейного экрана — на этом устройстве. Данные принадлежат вашему аккаунту; чтобы делиться ими между разными телефонами, нужен общий доступ на сервере.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showSettings = false }) { Text("Готово") } },
        )
    }
}

@Composable
private fun FamilyAccessCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val logged = app.calstats.Cloud.loggedIn(ctx)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Общий доступ между телефонами", style = MaterialTheme.typography.titleMedium)
            if (!logged) {
                Text(
                    "Чтобы семья была на разных телефонах, войдите в аккаунт zritm.ru: «Настройки» → «Аккаунт и синхронизация».",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                return@Column
            }
            val f = vm.family
            var shareOpen by remember { mutableStateOf(false) }
            var eventOpen by remember { mutableStateOf(false) }
            var budgetOpen by remember { mutableStateOf(false) }
            if (f == null) {
                var famName by remember { mutableStateOf("") }
                var joinCode by remember { mutableStateOf("") }
                OutlinedTextField(famName, { famName = it }, label = { Text("Название семьи") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                androidx.compose.material3.Button(onClick = { vm.familyCreate(famName) }, enabled = !vm.familyBusy, modifier = Modifier.fillMaxWidth()) { Text("Создать семью") }
                OutlinedTextField(
                    joinCode.uppercase(),
                    { joinCode = it.uppercase().filter { ch -> ch.isLetterOrDigit() } },
                    label = { Text("Код приглашения") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedButton(onClick = { vm.familyJoin(joinCode) }, enabled = joinCode.isNotBlank() && !vm.familyBusy, modifier = Modifier.fillMaxWidth()) { Text("Присоединиться") }
            } else {
                Text("${f.name} · участников: ${f.members.size}", style = MaterialTheme.typography.bodyMedium)
                f.members.forEach { m ->
                    Text(
                        "• " + m.name.ifBlank { m.email } + if (m.email.isNotBlank() && m.name.isNotBlank()) " — ${m.email}" else "",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (f.code != null) {
                    Text(
                        "Код: ${f.code}" + (f.codeUntil?.let { u -> " · действует до " + Fmt.date(java.time.Instant.ofEpochMilli(u).atZone(vm.zone).toLocalDate()) } ?: ""),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.familyInvite() }, enabled = !vm.familyBusy) { Text(if (f.code == null) "Пригласить" else "Новый код") }
                    TextButton(onClick = { vm.familyLeave() }, enabled = !vm.familyBusy) { Text(if (f.owner == f.myId) "Распустить семью" else "Выйти") }
                }
                var showList by remember { mutableStateOf(true) }
                var showCal by remember { mutableStateOf(true) }
                var showBudget by remember { mutableStateOf(true) }
                androidx.compose.material3.HorizontalDivider()
                Row(Modifier.fillMaxWidth().clickable { showList = !showList }, verticalAlignment = Alignment.CenterVertically) {
                    Text("Общий список", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text(if (showList) "▾" else "▸", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (showList) {
                    var itemText by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(itemText, { itemText = it }, Modifier.weight(1f), label = { Text("Что добавить") }, singleLine = true)
                    androidx.compose.material3.Button(onClick = {
                        if (itemText.isNotBlank()) { vm.familyBoardAdd(itemText); itemText = "" }
                    }, enabled = !vm.familyBusy) { Text("+") }
                }
                f.boardItems.filter { it.kind != "calevent" && it.kind != "fbudget" }.groupBy { it.kind }.forEach { (k, list) ->
                    val title = mapOf(
                        "board" to "Общее", "task" to "Задачи", "shopping" to "Покупки", "chore" to "Дела по дому",
                        "wish" to "Желания", "wardrobe" to "Гардероб", "property" to "Имущество", "service" to "Обслуживание", "stock" to "Запасы",
                        "note" to "Заметки", "folder" to "Папки заметок", "movie" to "Кино", "reading" to "Чтение",
                        "trip" to "Поездки", "goal" to "Цели", "recipe" to "Рецепты",
                        "event" to "События", "habit" to "Привычки", "budget" to "Бюджеты", "expense" to "Расходы", "doc" to "Документы",
                    )[k] ?: k
                    Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                    list.forEach { i ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(i.done, { vm.familyBoardToggle(i.id) })
                            Column(Modifier.weight(1f)) {
                                Text(
                                    i.text + if (i.sub.isNotBlank()) " · ${i.sub}" else "",
                                    style = MaterialTheme.typography.bodyMedium,
                                    textDecoration = if (i.done) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
                                    color = if (i.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                )
                                if (i.by.isNotBlank()) Text("добавил(а): ${i.by}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text("✕", Modifier.padding(start = 4.dp).clickable { vm.familyBoardRemove(i.id) }, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
                if (f.boardItems.isEmpty()) {
                    Text(
                        "Список пуст — добавьте общее дело или покупку, его увидят все участники на своих телефонах.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                }
                OutlinedButton(
                    onClick = { shareOpen = true }, enabled = !vm.familyBusy, modifier = Modifier.fillMaxWidth(),
                ) { Text("Поделиться из модулей…") }
                androidx.compose.material3.HorizontalDivider()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable { showCal = !showCal }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Общий календарь", style = MaterialTheme.typography.titleSmall)
                        Text(if (showCal) " ▾" else " ▸", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { eventOpen = true }, enabled = !vm.familyBusy) { Text("+ Событие") }
                }
                if (showCal) {
                val sharedCal = f.boardItems.filter { it.kind == "calevent" }.sortedWith(compareBy({ it.day }, { it.time }))
                if (sharedCal.isEmpty()) {
                    Text(
                        "Пока пусто — добавьте общее событие: его увидят все участники на своих телефонах и в ленте дня.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                sharedCal.forEach { i ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(i.text, style = MaterialTheme.typography.bodyMedium)
                            val whenTxt = i.day.takeIf { it.isNotBlank() }?.let { d -> runCatching { Fmt.dateNoYear(java.time.LocalDate.parse(d)) }.getOrDefault(d) }
                            Text(
                                listOfNotNull(whenTxt, i.time.takeIf { it.isNotBlank() }, i.by.takeIf { it.isNotBlank() }?.let { "добавил(а): $it" }).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("✕", Modifier.padding(start = 4.dp).clickable { vm.familyBoardRemove(i.id) }, color = MaterialTheme.colorScheme.outline)
                    }
                }
                }
                androidx.compose.material3.HorizontalDivider()
                val monthKey = vm.today.toString().take(7)
                val monthBudget = f.boardItems.filter { it.kind == "fbudget" && it.day.startsWith(monthKey) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable { showBudget = !showBudget }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Семейный бюджет", style = MaterialTheme.typography.titleSmall)
                        Text(if (showBudget) " ▾" else " ▸", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = { budgetOpen = true }, enabled = !vm.familyBusy) { Text("+ Трата") }
                }
                if (showBudget) {
                Text("За этот месяц: ${app.calstats.work.SplitMath.money(monthBudget.sumOf { it.amount })}", style = MaterialTheme.typography.bodyMedium)
                val byPerson = monthBudget.groupBy { it.by.ifBlank { "—" } }.mapValues { e -> e.value.sumOf { it.amount } }
                if (byPerson.isNotEmpty()) {
                    Text(
                        byPerson.entries.joinToString(" · ") { (n, s) -> "$n: ${app.calstats.work.SplitMath.money(s)}" },
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (monthBudget.isEmpty()) {
                    Text("Общих трат в этом месяце нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                monthBudget.sortedByDescending { it.day }.forEach { i ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(i.text + " — " + app.calstats.work.SplitMath.money(i.amount), style = MaterialTheme.typography.bodyMedium)
                            Text(
                                listOfNotNull(
                                    i.day.takeIf { it.isNotBlank() }?.let { d -> runCatching { Fmt.dateNoYear(java.time.LocalDate.parse(d)) }.getOrDefault(d) },
                                    i.by.takeIf { it.isNotBlank() },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text("✕", Modifier.padding(start = 4.dp).clickable { vm.familyBoardRemove(i.id) }, color = MaterialTheme.colorScheme.outline)
                    }
                }
                }
            }
            vm.familyError?.let { Text("Ошибка: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            TextButton(onClick = { vm.familyRefresh() }, enabled = !vm.familyBusy) { Text(if (vm.familyBusy) "Обновление…" else "Обновить") }
            if (shareOpen) FamilyShareDialog(vm) { shareOpen = false }
            if (eventOpen) FamilyEventDialog(vm) { eventOpen = false }
            if (budgetOpen) FamilyBudgetDialog(vm) { budgetOpen = false }
        }
    }
}

@Composable
private fun FamilyEventDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(vm.today) }
    var time by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Общее событие семьи") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Что") }, singleLine = true)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        android.app.DatePickerDialog(ctx, { _, y, m, d -> date = java.time.LocalDate.of(y, m + 1, d) }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                    }) { Text(Fmt.dateNoYear(date)) }
                    OutlinedTextField(
                        time, { v -> time = v.filter { it.isDigit() || it == ':' }.take(5) }, Modifier.weight(1f),
                        label = { Text("Время, напр. 18:00") }, singleLine = true,
                    )
                }
                Text(
                    "Событие увидят все участники семьи на своих телефонах — и в ленте дня. Время можно не указывать.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                vm.familyAddEvent(title, date.toString(), time.trim())
                onDismiss()
            }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun FamilyBudgetDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var title by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(vm.today) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Общая трата семьи") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("На что") }, singleLine = true)
                OutlinedTextField(
                    amount, { v -> amount = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text("Сумма, ₽") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        android.app.DatePickerDialog(ctx, { _, y, m, d -> date = java.time.LocalDate.of(y, m + 1, d) }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                    }) { Text(Fmt.dateNoYear(date)) }
                }
                Text(
                    "В бюджете видно, кто сколько внёс; сумма считается за месяц. Это отдельный семейный учёт, личные финансы не меняются.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && amount.isNotBlank(), onClick = {
                val kop = Math.round((amount.replace(',', '.').toDoubleOrNull() ?: 0.0) * 100)
                vm.familyAddBudget(title, kop, date.toString())
                onDismiss()
            }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FamilyShareDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val w = vm.work
    val kinds = listOf(
        "Покупки", "Дела по дому", "Желания", "Гардероб", "Имущество", "Обслуживание", "Запасы", "Задачи",
        "Заметки", "Папки заметок", "Кино", "Чтение", "Поездки", "Цели", "Рецепты",
        "События", "Привычки", "Бюджеты", "Расходы", "Документы",
    )
    var kind by remember { mutableStateOf("Покупки") }
    val options: List<Triple<String, String, String>> = remember(kind, w, vm.instances) {
        when (kind) {
            "Задачи" -> w.issues.filter { it.status != app.calstats.work.Status.DONE }.map { i ->
                Triple(i.title, i.dueDate?.let { d -> "до ${app.calstats.Fmt.dateNoYear(d)}" } ?: "", "task:${i.id}")
            }
            "Покупки" -> w.shopLists.filter { !it.archived }.map { l ->
                val open = w.shopItems.filter { it.listId == l.id && !it.done }.joinToString(", ") { it.name }
                Triple(l.name, open.take(120), "shopping:${l.id}")
            }
            "Дела по дому" -> w.chores.map { c -> Triple(c.title, if (c.everyDays > 0) "каждые ${c.everyDays} дн." else "", "chore:${c.id}") }
            "Желания" -> w.wishLists.filter { !it.archived }.map { l ->
                val ws = w.wishes.filter { it.listId == l.id }.joinToString(", ") { it.title }
                Triple(l.emoji + " " + l.title.ifBlank { l.occasion.ifBlank { "Список желаний" } }, ws.take(120), "wish:${l.id}")
            }
            "Гардероб" -> w.wardrobe.map { g ->
                Triple(g.name, listOf(g.category, g.season, g.color).filter { it.isNotBlank() }.joinToString(" · "), "wardrobe:${g.id}")
            }
            "Имущество" -> w.property.map { p ->
                Triple(p.name, listOfNotNull(p.place.takeIf { it.isNotBlank() }, p.category, p.price.takeIf { it > 0 }?.let { app.calstats.work.SplitMath.money(it) }).joinToString(" · "), "property:${p.id}")
            }
            "Обслуживание" -> w.services.map { s ->
                Triple(
                    s.title,
                    listOfNotNull(s.kind, s.place.takeIf { it.isNotBlank() }, "каждые ${s.everyDays} дн.", app.calstats.Fmt.dateNoYear(s.nextDue(vm.today))).joinToString(" · "),
                    "service:${s.id}",
                )
            }
            "Запасы" -> w.stock.map { s ->
                Triple(s.name, listOfNotNull(s.qty.takeIf { it.isNotBlank() }, s.expires?.let { e -> "до $e" }).joinToString(" · "), "stock:${s.id}")
            }
            "Заметки" -> w.notes.filter { !it.archived }.map { n ->
                val folder = w.noteFolders.firstOrNull { it.id == n.folderId }?.name
                Triple(
                    n.title.ifBlank { n.body.lineSequence().firstOrNull().orEmpty().take(60) },
                    listOfNotNull(folder?.let { "папка: $it" }, if (n.isChecklist) "чек-лист" else null, n.body.take(80).takeIf { it.isNotBlank() && n.title.isNotBlank() }).joinToString(" · "),
                    "note:${n.id}",
                )
            }
            "Папки заметок" -> w.noteFolders.map { f ->
                val items = w.notes.filter { !it.archived && it.folderId == f.id }
                Triple(f.name, items.joinToString(", ") { it.title.ifBlank { "без названия" } }.take(120).ifBlank { "заметок: 0" }, "folder:${f.id}")
            }
            "Кино" -> w.movies.map { m ->
                Triple(
                    m.title + (m.year?.let { y -> " ($y)" } ?: ""),
                    listOfNotNull(m.status.title, m.genres.take(3).joinToString(", ").takeIf { it.isNotBlank() }).joinToString(" · "),
                    "movie:${m.id}",
                )
            }
            "Чтение" -> w.readBooks.map { b ->
                Triple(
                    b.title + if (b.author.isNotBlank()) " — ${b.author}" else "",
                    listOfNotNull(b.status.title, vm.work.bookKindTitle(b.kind), if (b.total > 0) "${b.current}/${b.total}" else null).joinToString(" · "),
                    "reading:${b.id}",
                )
            }
            "Поездки" -> w.trips.map { t ->
                Triple(
                    t.title + if (t.place.isNotBlank() && t.place != t.title) " — ${t.place}" else "",
                    listOfNotNull(t.start.takeIf { it.isNotBlank() }, t.end.takeIf { it.isNotBlank() && it != t.start }, t.budget.takeIf { b -> b > 0 }?.let { app.calstats.work.SplitMath.money(it) }).joinToString(" · "),
                    "trip:${t.id}",
                )
            }
            "Цели" -> w.lifeGoals.filter { !it.done }.map { g ->
                Triple(g.title, listOfNotNull(g.area.takeIf { it.isNotBlank() }, if (g.steps.isNotEmpty()) "шагов: ${g.steps.count { it.done }}/${g.steps.size}" else null, "год ${g.year}").joinToString(" · "), "goal:${g.id}")
            }
            "Рецепты" -> w.recipes.map { r ->
                Triple(r.title, listOfNotNull(r.minutes?.takeIf { it > 0 }?.let { "$it мин" }, if (r.ingredients.isNotEmpty()) "ингредиентов: ${r.ingredients.size}" else null).joinToString(" · "), "recipe:${r.id}")
            }
            "События" -> vm.instances.distinctBy { it.eventId }.sortedByDescending { it.begin }.take(200).map { e ->
                val day = java.time.Instant.ofEpochMilli(e.begin).atZone(vm.zone).toLocalDate()
                Triple(
                    e.title,
                    app.calstats.Fmt.dateNoYear(day) + if (e.allDay) " · весь день" else " · " + app.calstats.Fmt.time(java.time.Instant.ofEpochMilli(e.begin).atZone(vm.zone).toLocalTime()),
                    "event:${e.eventId}",
                )
            }
            "Привычки" -> w.habits.filter { !it.archived }.map { h ->
                Triple(h.name, if (h.perWeek != null) "${h.perWeek} раз в неделю" else "цель ${h.target}", "habit:${h.id}")
            }
            "Бюджеты" -> w.budgets.map { b ->
                Triple(w.category(b.categoryId)?.name ?: "Бюджет", "лимит " + app.calstats.work.SplitMath.money(b.monthlyLimit), "budget:${b.id}")
            }
            "Расходы" -> w.expenses.map { e ->
                Triple(e.title + " — " + app.calstats.work.SplitMath.money(e.amount), (w.books.firstOrNull { it.id == e.bookId }?.name ?: "") + " · " + e.date, "expense:${e.id}")
            }
            "Документы" -> w.documents.filter { !it.archived }.map { d ->
                Triple(vm.work.docKindTitle(d.kind) + ": " + d.name, d.expires?.let { e -> "до $e" } ?: "", "doc:${d.id}")
            }
            else -> emptyList()
        }
    }
    var checked by remember(kind) { mutableStateOf(setOf<Int>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Поделиться с семьёй") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Отметьте только то, что увидят участники семьи, — остальное остаётся личным.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    kinds.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k) }) }
                }
                if (options.isEmpty()) Text("В этом разделе пока нечего поделиться.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                options.forEachIndexed { i, (title, sub, _) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { checked = if (i in checked) checked - i else checked + i },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(i in checked, { checked = if (i in checked) checked - i else checked + i })
                        Column(Modifier.weight(1f)) {
                            Text(title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = checked.isNotEmpty(), onClick = {
                vm.familyBoardShare(
                    when (kind) {
                        "Задачи" -> "task"; "Покупки" -> "shopping"; "Дела по дому" -> "chore"; "Желания" -> "wish"
                        "Гардероб" -> "wardrobe"; "Имущество" -> "property"; "Обслуживание" -> "service"; "Запасы" -> "stock"
                        "Заметки" -> "note"; "Папки заметок" -> "folder"; "Кино" -> "movie"; "Чтение" -> "reading"
                        "Поездки" -> "trip"; "Цели" -> "goal"; "Рецепты" -> "recipe"
                        "События" -> "event"; "Привычки" -> "habit"; "Бюджеты" -> "budget"; "Расходы" -> "expense"; "Документы" -> "doc"
                        else -> "board"
                    },
                    checked.sorted().map { options[it] },
                )
                onDismiss()
            }) { Text("Поделиться") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun AssignTaskDialog(vm: MainViewModel, family: List<Person>, onDismiss: () -> Unit) {
    var who by remember { mutableStateOf(family.firstOrNull()?.id) }
    var title by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Задание члену семьи") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Кому", style = MaterialTheme.typography.labelLarge)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    family.forEach { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { who = p.id },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = who == p.id, onClick = { who = p.id })
                            Avatar(p, 22.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(p.name, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                OutlinedTextField(title, { title = it }, label = { Text("Что сделать") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank() && who != null, onClick = {
                vm.updateWork { ws ->
                    var x = ws
                    val p = x.projects.firstOrNull { !it.archived } ?: Project(
                        id = newId(), key = "СЕМ", name = "Семья", color = 0xFF3F7C9A.toInt(),
                    ).also { np -> x = x.copy(projects = x.projects + np) }
                    val (x2, _) = WorkOps.createIssue(
                        x,
                        Issue(id = newId(), projectId = p.id, number = 0, title = title.trim(), type = IssueType.TASK, assigneeId = who),
                    )
                    x2
                }
                vm.message = "Задание создано"
                onDismiss()
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
