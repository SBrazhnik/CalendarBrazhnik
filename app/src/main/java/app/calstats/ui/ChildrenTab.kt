package app.calstats.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.Child
import app.calstats.work.Children
import app.calstats.work.ChildChore
import app.calstats.work.GrowthRecord
import app.calstats.work.Vaccination
import app.calstats.work.newId
import java.time.LocalDate
import java.util.Locale

private fun fmtNum(v: Double): String =
    if (v == Math.floor(v)) v.toInt().toString() else String.format(Locale.US, "%.1f", v).replace('.', ',')

private fun signed(v: Double): String {
    val n = fmtNum(Math.abs(v))
    return when {
        v > 0 -> "+$n"
        v < 0 -> "−$n"
        else -> "0"
    }
}

/** Модуль «Дети»: профиль ребёнка, рост и вес, прививки и осмотры, поручения со звёздочками. */
@Composable
fun ChildrenTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    val today = vm.today
    var selectedId by remember { mutableStateOf<String?>(null) }
    var editChild by remember { mutableStateOf<Child?>(null) }
    var isNewChild by remember { mutableStateOf(false) }
    var addGrowth by remember { mutableStateOf(false) }
    var addVac by remember { mutableStateOf(false) }
    var addChore by remember { mutableStateOf(false) }
    val kids = w.children.filter { !it.archived }
    val child = kids.firstOrNull { it.id == selectedId } ?: kids.firstOrNull()

    ModuleScaffold("Дети", snackbar, fab = "Ребёнок" to {
        isNewChild = true
        editChild = Child(newId(), "")
    }) {
        if (kids.isEmpty()) item(key = "kids_empty") {
            Text(
                "Добавьте профиль ребёнка: имя, дата рождения, садик или школа, заметки. Дальше можно вести рост и вес, записывать прививки и осмотры (напомним в утренней сводке) и давать поручения со звёздочками.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (kids.isNotEmpty()) item(key = "kids_chips") {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                kids.forEach { k ->
                    FilterChip(selected = child?.id == k.id, onClick = { selectedId = k.id }, label = { Text("${k.emoji} ${k.name}") })
                }
            }
        }
        val c = child
        if (c != null) {
            item(key = "child_" + c.id) {
                Flat(onClick = { isNewChild = false; editChild = c }) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(c.emoji, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(c.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    listOfNotNull(
                                        Children.age(c.birthDate, today).takeIf { it.isNotBlank() },
                                        c.school.takeIf { it.isNotBlank() },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (c.stars > 0) Text("⭐ ${c.stars}", style = MaterialTheme.typography.titleMedium)
                        }
                        if (c.notes.isNotBlank()) Text(c.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Нажмите, чтобы изменить профиль", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                    }
                }
            }

            // ---- Рост и вес ----
            val growth = w.growthLog.filter { it.childId == c.id }.sortedByDescending { it.date }
            item(key = "growth_h_" + c.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Рост и вес", style = MaterialTheme.typography.titleSmall)
                        val last = growth.firstOrNull()
                        Text(
                            if (last == null) "Пока нет замеров" else "Последний: " + listOfNotNull(
                                last.heightCm?.let { "рост ${fmtNum(it)} см" },
                                last.weightKg?.let { "вес ${fmtNum(it)} кг" },
                            ).joinToString(" · ") + " · " + Fmt.dateNoYear(runCatching { LocalDate.parse(last.date) }.getOrDefault(today)),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { addGrowth = true }) { Text("+ Замер") }
                }
            }
            if (growth.isEmpty()) item(key = "growth_e_" + c.id) {
                Text("Записывайте рост и вес — видно динамику и прибавку между замерами.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                itemsIndexed(growth.take(8), key = { _, g -> "g" + g.id }) { idx, g ->
                    val prev = growth.getOrNull(idx + 1)
                    Flat {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(Fmt.date(runCatching { LocalDate.parse(g.date) }.getOrDefault(today)), style = MaterialTheme.typography.bodyMedium)
                                val parts = listOfNotNull(
                                    g.heightCm?.let { v -> "рост ${fmtNum(v)} см" + (prev?.heightCm?.let { p -> " (" + signed(v - p) + ")" } ?: "") },
                                    g.weightKg?.let { v -> "вес ${fmtNum(v)} кг" + (prev?.weightKg?.let { p -> " (" + signed(v - p) + ")" } ?: "") },
                                )
                                if (parts.isNotEmpty()) Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (g.note.isNotBlank()) Text(g.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = { vm.updateWork { ws -> ws.copy(growthLog = ws.growthLog.filter { x -> x.id != g.id }) } }) { Text("✕") }
                        }
                    }
                }
            }

            // ---- Прививки и осмотры ----
            val vacs = w.vaccinations.filter { it.childId == c.id }.sortedWith(compareBy({ it.done }, { it.due }))
            item(key = "vac_h_" + c.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Прививки и осмотры", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { addVac = true }) { Text("+ Запись") }
                }
            }
            if (vacs.isEmpty()) item(key = "vac_e_" + c.id) {
                Text("Добавьте прививки и плановые осмотры — в утренней сводке напомним за 7 дней и в день срока.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                items(vacs, key = { "v" + it.id }) { v ->
                    val status = Children.vaccinationStatus(v, today)
                    val overdue = !v.done && runCatching { LocalDate.parse(v.due).isBefore(today) }.getOrDefault(false)
                    Flat {
                        Row(
                            Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(v.done, { on ->
                                vm.updateWork { ws ->
                                    ws.copy(vaccinations = ws.vaccinations.map {
                                        if (it.id == v.id) it.copy(done = on, doneDate = if (on) today.toString() else null) else it
                                    })
                                }
                            })
                            Column(Modifier.weight(1f)) {
                                Text(v.name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    status, style = MaterialTheme.typography.bodySmall,
                                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (v.note.isNotBlank()) Text(v.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            TextButton(onClick = {
                                vm.updateWork { ws -> ws.copy(vaccinations = ws.vaccinations.filter { x -> x.id != v.id }) }
                            }) { Text("✕") }
                        }
                    }
                }
            }

            // ---- Поручения и звёзды ----
            val chores = w.childChores.filter { it.childId == c.id }
            item(key = "chore_h_" + c.id) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Поручения и звёзды", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { addChore = true }) { Text("+ Поручение") }
                }
            }
            if (chores.isEmpty()) item(key = "chore_e_" + c.id) {
                Text("Например: «Убрать игрушки» ⭐1, «Почистить зубы» ⭐1, «Прочитать 10 страниц» ⭐2. Кнопка «Сделано» добавляет звёздочки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                items(chores, key = { "ch" + it.id }) { ch ->
                    Flat {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(ch.title, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "⭐ ${ch.reward}" +
                                        (if (ch.times > 0) " · сделано ${ch.times} раз" +
                                            (ch.lastDone?.let { d -> " · последний раз " + Fmt.dateNoYear(runCatching { LocalDate.parse(d) }.getOrDefault(today)) } ?: "")
                                        else ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(onClick = {
                                vm.updateWork { ws ->
                                    ws.copy(
                                        children = ws.children.map { if (it.id == c.id) it.copy(stars = it.stars + ch.reward) else it },
                                        childChores = ws.childChores.map { if (it.id == ch.id) it.copy(lastDone = today.toString(), times = it.times + 1) else it },
                                    )
                                }
                                vm.message = "⭐ +${ch.reward}: ${ch.title}"
                            }) { Text("Сделано") }
                            TextButton(onClick = { vm.updateWork { ws -> ws.copy(childChores = ws.childChores.filter { x -> x.id != ch.id }) } }) { Text("✕") }
                        }
                    }
                }
            }
        }
    }

    editChild?.let { c ->
        ChildDialog(vm, c) {
            editChild = null
            if (isNewChild && vm.work.children.any { it.id == c.id }) selectedId = c.id
        }
    }
    if (addGrowth && child != null) GrowthDialog(vm, child.id) { addGrowth = false }
    if (addVac && child != null) VaccinationDialog(vm, child.id) { addVac = false }
    if (addChore && child != null) ChildChoreDialog(vm, child.id) { addChore = false }
}

@Composable
private fun ChildDialog(vm: MainViewModel, c: Child, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exists = vm.work.children.any { it.id == c.id }
    var name by remember { mutableStateOf(c.name) }
    var emoji by remember { mutableStateOf(c.emoji) }
    var birth by remember { mutableStateOf(c.birthDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var school by remember { mutableStateOf(c.school) }
    var notes by remember { mutableStateOf(c.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) c.name else "Новый ребёнок") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Имя") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("🧒", "👦", "👧", "👶", "🧑").forEach { e ->
                        FilterChip(selected = emoji == e, onClick = { emoji = e }, label = { Text(e) })
                    }
                }
                OutlinedButton(onClick = { pickDate(ctx, birth ?: LocalDate.of(2018, 1, 1)) { birth = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text(birth?.let { "🎂 " + Fmt.date(it) } ?: "🎂 Дата рождения")
                }
                birth?.let {
                    Text("Возраст: " + Children.age(it.toString(), vm.today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedTextField(school, { school = it }, label = { Text("Садик или школа, класс") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(notes, { notes = it }, label = { Text("Заметки: аллергии, особенности, врач") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val nc = c.copy(name = name.trim(), emoji = emoji, birthDate = birth?.toString(), school = school.trim(), notes = notes.trim())
                vm.updateWork { ws -> ws.copy(children = if (exists) ws.children.map { if (it.id == c.id) nc else it } else ws.children + nc) }
                onDismiss()
            }) { Text(if (exists) "Сохранить" else "Добавить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { ws ->
                        ws.copy(
                            children = ws.children.filter { it.id != c.id },
                            growthLog = ws.growthLog.filter { it.childId != c.id },
                            vaccinations = ws.vaccinations.filter { it.childId != c.id },
                            childChores = ws.childChores.filter { it.childId != c.id },
                        )
                    }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

@Composable
private fun GrowthDialog(vm: MainViewModel, childId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var date by remember { mutableStateOf(vm.today) }
    var height by remember { mutableStateOf("") }
    var weight by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Замер роста и веса") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate(ctx, date) { date = it } }, modifier = Modifier.fillMaxWidth()) { Text("Дата: " + Fmt.date(date)) }
                OutlinedTextField(
                    height, { v -> height = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text("Рост, см") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    weight, { v -> weight = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text("Вес, кг") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(note, { note = it }, label = { Text("Заметка (необязательно)") }, singleLine = true)
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val h = height.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
                val wt = weight.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
                if (h == null && wt == null) {
                    error = "Укажите рост или вес"
                } else {
                    vm.updateWork { ws ->
                        ws.copy(growthLog = ws.growthLog + GrowthRecord(newId(), childId, date.toString(), h, wt, note.trim()))
                    }
                    onDismiss()
                }
            }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun VaccinationDialog(vm: MainViewModel, childId: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var due by remember { mutableStateOf(vm.today) }
    var note by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Прививка или осмотр") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Прививка", "Осмотр педиатра", "Стоматолог", "Анализы", "Медкомиссия").forEach { t ->
                        FilterChip(selected = name == t, onClick = { name = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedButton(onClick = { pickDate(ctx, due) { due = it } }, modifier = Modifier.fillMaxWidth()) { Text("Срок: " + Fmt.date(due)) }
                OutlinedTextField(note, { note = it }, label = { Text("Заметка (необязательно)") }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    ws.copy(vaccinations = ws.vaccinations + Vaccination(newId(), childId, name.trim(), due.toString(), note = note.trim()))
                }
                onDismiss()
            }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun ChildChoreDialog(vm: MainViewModel, childId: String, onDismiss: () -> Unit) {
    var title by remember { mutableStateOf("") }
    var reward by remember { mutableStateOf(1) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Поручение ребёнку") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    title, { title = it }, label = { Text("Что сделать") }, singleLine = true,
                    placeholder = { Text("Например: убрать игрушки") },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Text("Звёзд за выполнение", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..5).forEach { n ->
                        FilterChip(selected = reward == n, onClick = { reward = n }, label = { Text("⭐ $n") })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                vm.updateWork { ws -> ws.copy(childChores = ws.childChores + ChildChore(newId(), childId, title.trim(), reward)) }
                onDismiss()
            }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
