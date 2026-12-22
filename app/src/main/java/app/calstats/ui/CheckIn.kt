package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import app.calstats.applySmart
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.TextButton
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import app.calstats.ui.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import app.calstats.MainViewModel
import app.calstats.Tab
import app.calstats.work.HabitKind
import app.calstats.work.HabitMath
import app.calstats.work.HabitOps
import app.calstats.work.HealthOps
import app.calstats.work.JournalEntry
import app.calstats.work.SplitMath
import app.calstats.work.TxType

/** «Итог дня» за минуту: настроение, привычки, вода, траты, запись в дневник. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun CheckInSheet(vm: MainViewModel) {
    val day = vm.today
    val w = vm.work
    val habitsRequester = remember { BringIntoViewRequester() }
    val workRequester = remember { BringIntoViewRequester() }
    val spendRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(vm.checkInFocus) {
        val focus = vm.checkInFocus ?: return@LaunchedEffect
        val target = when (focus) {
            "habits" -> habitsRequester
            "work" -> workRequester
            "spend" -> spendRequester
            else -> null
        }
        if (target != null) {
            delay(350)
            target.bringIntoView()
        }
        vm.checkInFocus = null
    }
    val entry = w.journal.firstOrNull { it.date == day.toString() }
    var best by remember { mutableStateOf(entry?.best.orEmpty()) }
    var note by remember { mutableStateOf(entry?.text.orEmpty()) }
    fun done() {
        if (best != entry?.best.orEmpty() || note != entry?.text.orEmpty()) {
            vm.updateWork { ww ->
                val cur = ww.journal.firstOrNull { it.date == day.toString() } ?: JournalEntry(day.toString())
                val e = cur.copy(best = best.trim(), text = note.trim(), updated = System.currentTimeMillis())
                ww.copy(journal = ww.journal.filter { it.date != e.date } + e)
            }
        }
        vm.checkIn = false
        vm.checkInFocus = null
    }
    ModalBottomSheet(onDismissRequest = { done() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("🌙 Итог дня", style = MaterialTheme.typography.headlineSmall)

            if (vm.isEnabled(Tab.HEALTH)) MoodCard(vm, day)

            val habits = w.habits.filter { !it.archived && it.kind == HabitKind.DO && (it.perWeek != null || it.scheduled(day)) }
            if (vm.isEnabled(Tab.HABITS) && habits.isNotEmpty()) Block("Привычки", Modifier.bringIntoViewRequester(habitsRequester)) {
                habits.forEach { h ->
                    val ok = HabitMath.done(h, HabitMath.values(w.habitLogs, h.id), day)
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.updateWork { HabitOps.set(it, h.id, day, if (ok) null else h.target) } },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(ok, { c -> vm.updateWork { HabitOps.set(it, h.id, day, if (c) h.target else null) } })
                        Text("${h.emoji} ${h.name}", style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            val servicesSoon = w.services.filter { !it.nextDue(day).isAfter(day.plusDays(7)) }.sortedBy { it.nextDue(day) }
            if (vm.isEnabled(Tab.PROPERTY) && servicesSoon.isNotEmpty()) Block("Плановые работы", Modifier.bringIntoViewRequester(workRequester)) {
                servicesSoon.forEach { s ->
                    val next = s.nextDue(day)
                    val left = java.time.temporal.ChronoUnit.DAYS.between(day, next)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${s.kind}: ${s.title}", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                when {
                                    left < 0 -> "просрочено"
                                    left == 0L -> "сегодня"
                                    else -> "через $left дн."
                                } + (w.property.firstOrNull { it.id == s.propertyId }?.name?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = {
                            vm.updateWork { ws -> ws.copy(services = ws.services.map { if (it.id == s.id) it.done(day) else it }) }
                            vm.message = "✓ ${s.title}"
                        }) { Text("Выполнено") }
                    }
                }
            }

            if (vm.isEnabled(Tab.HEALTH)) Block("Вода") {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${HealthOps.water(w, day)} мл", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    OutlinedButton(onClick = { vm.updateWork { HealthOps.addWater(it, day, 250) } }) { Text("+ стакан") }
                }
            }

            if (vm.isEnabled(Tab.FINANCE)) Block("Траты за сегодня", Modifier.bringIntoViewRequester(spendRequester)) {
                val tx = w.transactions.filter { it.date == day.toString() && it.type == TxType.EXPENSE }
                Text(
                    if (tx.isEmpty()) "Пока ничего не записано" else "Всего ${SplitMath.money(tx.sumOf { it.amount })}",
                    style = MaterialTheme.typography.titleMedium,
                )
                tx.takeLast(5).forEach { t ->
                    Text("${w.category(t.categoryId)?.emoji ?: "•"} ${SplitMath.money(t.amount)} ${t.note}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                // Трата прямо здесь — всегда записывается как расход
                var spend by remember { mutableStateOf("") }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(spend, { spend = it }, Modifier.weight(1f), placeholder = { Text("500 продукты") }, singleLine = true)
                    Button(enabled = Regex("\\d").containsMatchIn(spend), onClick = {
                        val r = app.calstats.work.SmartInput.asKind(app.calstats.work.SmartInput.Kind.EXPENSE, spend, java.time.LocalDateTime.of(day, java.time.LocalTime.now()))
                        vm.message = vm.applySmart(r); spend = ""
                    }) { Text("Записать") }
                }
            }

            Block("Дневник") {
                OutlinedTextField(best, { best = it }, Modifier.fillMaxWidth(), label = { Text("Лучшее за день") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Пара слов о дне") }, minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            }
            Button(onClick = { done(); vm.message = "Итог дня сохранён. Спокойной ночи 🌙" }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Готово") }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun Block(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

/** «План дня» утром: мой день + три главных дела. Подсказывает задачи из списка, чтобы не вводить вручную. */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MorningSheet(vm: MainViewModel) {
    val top = remember { androidx.compose.runtime.mutableStateListOf("", "", "") }
    val ids = remember { androidx.compose.runtime.mutableStateListOf<String?>(null, null, null) }
    // Что стоит взять в день: просроченное, на сегодня, близкое и важное
    val pool = remember(vm.work.issues) { autoplan(vm.work, vm.today) }
    var shown by remember { mutableStateOf(0) }
    val picked = ids.filterNotNull()
    val chips = pool.filter { it.id !in picked }.drop(shown).take(3)
    fun addToPlan(i: app.calstats.work.Issue) {
        val idx = top.indexOfFirst { it.isBlank() }
        if (idx >= 0) { top[idx] = i.title; ids[idx] = i.id; shown++ }
    }
    fun done() {
        val entries = top.mapIndexed { i, v -> v.trim() to ids.getOrNull(i) }.filter { it.first.isNotBlank() }
        if (entries.isNotEmpty()) {
            vm.updateWork { w0 ->
                var w = w0
                if (w.projects.none { !it.archived }) w = app.calstats.work.WorkOps.upsertProject(w, app.calstats.work.Project(app.calstats.work.newId(), "ЛИЧ", "Личное", app.calstats.work.PALETTE[0]))
                val p = w.projects.first { !it.archived }
                entries.forEach { (t, id) ->
                    val src = id?.let { w.issue(it) }
                    if (src != null && src.title == t) {
                        // Уже существующая задача — просто ставим срок на сегодня, не создаём дубль
                        if (src.due != vm.today.toString()) w = app.calstats.work.WorkOps.updateIssue(w, src.copy(due = vm.today.toString()))
                    } else {
                        w = app.calstats.work.WorkOps.createIssue(w, app.calstats.work.Issue(app.calstats.work.newId(), p.id, 0, t, assigneeId = app.calstats.work.ME,
                            due = vm.today.toString(), priority = app.calstats.work.Priority.HIGH, labels = listOf("главное"))).first
                    }
                }
                w
            }
            if (!vm.isEnabled(Tab.TASKS)) vm.setModuleEnabled(Tab.TASKS, true)
            vm.message = "План на сегодня: ${entries.size}"
        }
        vm.morning = false
    }
    ModalBottomSheet(onDismissRequest = { done() }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("☀ План на ${app.calstats.Fmt.dayTitle(vm.today, vm.today).lowercase()}", style = MaterialTheme.typography.headlineSmall)
            MyDayCard(vm)
            Block("Три главных дела") {
                if (chips.isNotEmpty()) {
                    Text(
                        "Нажмите, чтобы взять в день — срок станет сегодняшним.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        chips.forEach { c ->
                            androidx.compose.material3.FilterChip(
                                selected = false,
                                onClick = { addToPlan(c) },
                                label = { Text(planChip(c, vm.today), maxLines = 1) },
                            )
                        }
                        if (pool.size > shown + chips.size) {
                            androidx.compose.material3.TextButton({ shown += 3 }) { Text("Другие") }
                        }
                    }
                }
                top.forEachIndexed { i, v ->
                    OutlinedTextField(
                        v, { top[i] = it; ids[i] = null }, Modifier.fillMaxWidth(),
                        placeholder = { Text("${i + 1}.") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                }
            }
            Button(onClick = { done() }, modifier = Modifier.fillMaxWidth().height(52.dp)) { Text("Хорошего дня") }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** Задачи для подсказки в «Плане дня»: сначала просроченные, потом на сегодня и важные. */
private fun autoplan(w: app.calstats.work.Workspace, today: java.time.LocalDate): List<app.calstats.work.Issue> =
    w.issues
        .filter { it.assigneeId == app.calstats.work.ME && it.status != app.calstats.work.Status.DONE && it.parentId == null }
        .sortedByDescending { i ->
            val days = i.dueDate?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }
            val base = when {
                days == null -> 10L
                days < 0 -> 1000L + (-days)
                days == 0L -> 900L
                days <= 3 -> 800L - days
                days <= 14 -> 500L - days
                else -> 100L
            }
            base + when (i.priority) {
                app.calstats.work.Priority.HIGHEST -> 50L
                app.calstats.work.Priority.HIGH -> 30L
                app.calstats.work.Priority.MEDIUM -> 10L
                else -> 0L
            }
        }
        .take(9)

private fun planChip(i: app.calstats.work.Issue, today: java.time.LocalDate): String {
    val days = i.dueDate?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it) }
    val mark = when {
        days == null -> ""
        days < 0 -> "⚠ "
        days == 0L -> "• "
        else -> ""
    }
    val title = if (i.title.length > 28) i.title.take(27) + "…" else i.title
    return mark + title
}
