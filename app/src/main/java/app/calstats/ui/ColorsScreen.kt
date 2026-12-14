@file:OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.border
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel

private class ColorInfo(val color: Int, val count: Int, val samples: List<String>, val calendars: List<String> = emptyList())
private class ColorGroup(val name: String, val colors: List<ColorInfo>)

@Composable
fun ColorsScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val infos = remember(vm.instances, vm.calendars, vm.data.excludedCalendars, vm.vendorColors) {
        val included = vm.includedCalendarIds()
        val counts = HashMap<Int, Int>()
        val titles = HashMap<Int, HashMap<String, Int>>()
        val cals = HashMap<Int, LinkedHashSet<String>>()
        val calName = vm.calendars.associate { it.id to it.name }
        for (i in vm.instances) {
            if (i.calendarId !in included) continue
            counts[i.color] = (counts[i.color] ?: 0) + 1
            val t = titles.getOrPut(i.color) { HashMap() }
            t[i.title] = (t[i.title] ?: 0) + 1
            cals.getOrPut(i.color) { LinkedHashSet() } += calName[i.calendarId] ?: "календарь"
        }
        // Названные направления и цвета календарей/сервисов — всегда (полный перечень);
        // безымянные цвета без событий показываем, чтобы им можно было дать название
        for (c in vm.data.directions.keys) if (c !in counts && vm.data.directions[c]?.name?.isNotBlank() == true) counts[c] = 0
        for (c in vm.vendorColors) if (c !in counts) counts[c] = 0
        counts.entries
            .filter { it.value > 0 || vm.data.directions[it.key]?.name?.isNotBlank() == true || it.key in vm.vendorColors }
            .sortedByDescending { it.value }
            .map { (color, n) ->
                val samples = titles[color]?.entries?.sortedByDescending { it.value }?.take(3)?.map { it.key } ?: emptyList()
                ColorInfo(color, n, samples, cals[color]?.toList() ?: emptyList())
            }
    }

    var editCustom by remember { mutableStateOf<app.calstats.CustomDirection?>(null) }
    // Цвета с одинаковым названием направления показываем одной карточкой — как в «Анализе»
    val groups = remember(infos, vm.data.directions) {
        val named = LinkedHashMap<String, MutableList<ColorInfo>>()
        val out = ArrayList<ColorGroup>()
        infos.forEach { info ->
            val n = vm.data.directions[info.color]?.name?.trim().orEmpty()
            if (n.isBlank()) out += ColorGroup("", listOf(info))
            else named.getOrPut(n.lowercase()) { mutableListOf() }.add(info)
        }
        named.values.forEach { list ->
            out += ColorGroup(vm.data.directions[list.first().color]?.name?.trim().orEmpty(), list)
        }
        out.sortedByDescending { g -> g.colors.sumOf { it.count } }
    }
    editCustom?.let { c -> CustomDirectionDialog(vm, c, infos.map { it.color }) { editCustom = null } }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Цвета и направления") },
                navigationIcon = {
                    IconButton(onClick = { vm.pop() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_back), "Назад") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize().imePadding(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    "Дайте каждому цвету название направления. Оттенки здесь могут немного отличаться от " +
                        "приложения Google Календарь — ориентируйтесь на примеры событий. Если нескольким " +
                        "цветам дать одинаковое название, они объединятся в одно направление — в том числе цвета " +
                        "событий из Samsung Календаря и Google Календаря.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Свои направления", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    androidx.compose.material3.TextButton(onClick = {
                        editCustom = app.calstats.CustomDirection(java.util.UUID.randomUUID().toString(), "", PALETTE_COLORS[7])
                    }) { Text("+ Направление") }
                }
                Text(
                    "Любое название и любой цвет. Событие попадает в направление по цвету в Google Календаре или по словам в названии (например, «тренировка, бассейн»).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(vm.data.custom, key = { "x" + it.id }) { c ->
                Card(Modifier.fillMaxWidth().clickable { editCustom = c }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        ColorDot(c.display, 32.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name.ifBlank { "Без названия" }, style = MaterialTheme.typography.titleSmall)
                            Text(
                                listOfNotNull(
                                    c.eventColor?.let { "цвет Google" },
                                    c.keywords.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "слова: "),
                                    if (c.hidden) "не в статистике" else null,
                                ).joinToString(" · ").ifBlank { "нет правил — добавьте цвет или слова" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        c.eventColor?.let { ColorDot(it, 16.dp) }
                    }
                }
            }
            item { Text("Цвета Google Календаря и других календарей", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(groups, key = { g -> g.colors.joinToString(",") { it.color.toString() } }) { g ->
                ColorGroupItem(g, vm)
            }
        }
    }
}

/** Направление: один или несколько цветов с одинаковым названием (Google, Samsung и др.). */
@Composable
private fun ColorGroupItem(g: ColorGroup, vm: MainViewModel) {
    var name by remember(g.colors.map { it.color }) { mutableStateOf(g.name) }
    val first = g.colors.first()
    var pick by remember { mutableStateOf(false) }
    var merge by remember { mutableStateOf(false) }
    if (merge) {
        var target by remember { mutableStateOf(g.colors.maxByOrNull { it.count }?.color ?: first.color) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { merge = false },
            title = { Text("Один цвет на всё направление") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "События остальных цветов направления будут перекрашены в выбранный цвет в самом календаре. " +
                            "События, у которых цвет задан календарём (например, Samsung), перекрасить нельзя — они останутся как есть.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    g.colors.forEach { c ->
                        Row(
                            Modifier.fillMaxWidth().clickable { target = c.color },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.RadioButton(selected = target == c.color, onClick = { target = c.color })
                            ColorDot(c.color, 18.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("${c.count} событий", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    vm.mergeDirectionColors(g.colors.map { it.color }, target)
                    merge = false
                }) { Text("Перекрасить") }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { merge = false }) { Text("Отмена") } },
        )
    }
    if (pick) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pick = false },
            title = { Text("Цвет в приложении") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    ColorPalette(vm.directionDisplay(first.color)) { c ->
                        g.colors.forEach { vm.setDirectionDisplay(it.color, c) }
                    }
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { pick = false }) { Text("Готово") } },
            dismissButton = { androidx.compose.material3.TextButton(onClick = {
                g.colors.forEach { vm.setDirectionDisplay(it.color, null) }
                pick = false
            }) { Text("Как в Google") } },
        )
    }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable { pick = true }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        g.colors.forEach { ColorDot(vm.directionDisplay(it.color), 24.dp) }
                    }
                }
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        g.colors.forEach { c -> vm.setDirectionName(c.color, it) }
                    },
                    label = { Text(if (g.colors.size > 1) "Направление · цветов: ${g.colors.size}" else "Направление") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            val count = g.colors.sumOf { it.count }
            val samples = g.colors.flatMap { it.samples }.distinct().take(3)
            val countText = "$count ${Fmt.plural(count.toLong(), "событие", "события", "событий")}"
            Text(
                if (samples.isEmpty()) countText else "$countText · например: ${samples.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            val calNames = g.colors.flatMap { it.calendars }.distinct()
            if (calNames.isNotEmpty()) {
                Text(
                    "В календарях: " + calNames.joinToString(", "),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (g.colors.size > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Цвета объединены — у них одинаковое название направления, как в «Анализе».",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.TextButton(onClick = { merge = true }) { Text("Один цвет") }
                    androidx.compose.material3.TextButton(onClick = {
                        val colors = g.colors.map { it.color }
                        colors.forEach { vm.setDirectionName(it, "") }
                        vm.data.custom.filter { (it.eventColor ?: it.display) in colors }.forEach { vm.deleteCustomDirection(it.id) }
                        name = ""
                    }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = g.colors.all { vm.data.directions[it.color]?.hidden == true },
                    onCheckedChange = { v -> g.colors.forEach { c -> vm.setDirectionHidden(c.color, v) } },
                )
                Text("Не учитывать в статистике", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ColorItem(info: ColorInfo, vm: MainViewModel) {
    val setting = vm.data.directions[info.color]
    var name by remember(info.color) { mutableStateOf(setting?.name ?: "") }
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            var pick by remember { mutableStateOf(false) }
            if (pick) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { pick = false },
                    title = { Text("Цвет в приложении") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState())) {
                            ColorPalette(setting?.display ?: info.color) { vm.setDirectionDisplay(info.color, it) }
                        }
                    },
                    confirmButton = { androidx.compose.material3.TextButton(onClick = { pick = false }) { Text("Готово") } },
                    dismissButton = { androidx.compose.material3.TextButton(onClick = { vm.setDirectionDisplay(info.color, null); pick = false }) { Text("Как в Google") } },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable { pick = true }) { ColorDot(setting?.display ?: info.color, 32.dp) }
                Spacer(Modifier.width(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        vm.setDirectionName(info.color, it)
                    },
                    label = { Text("Направление") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            val countText = "${info.count} ${Fmt.plural(info.count.toLong(), "событие", "события", "событий")}"
            Text(
                if (info.samples.isEmpty()) countText else "$countText · например: ${info.samples.joinToString(", ")}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(
                    checked = setting?.hidden == true,
                    onCheckedChange = { vm.setDirectionHidden(info.color, it) },
                )
                Text("Не учитывать в статистике", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}


/** Своё направление: название, любой цвет, цвет Google и слова. */
@Composable
private fun CustomDirectionDialog(vm: MainViewModel, c: app.calstats.CustomDirection, seen: List<Int>, onDismiss: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val exists = vm.data.custom.any { it.id == c.id }
    var name by remember { mutableStateOf(c.name) }
    var display by remember { mutableStateOf(c.display) }
    var eventColor by remember { mutableStateOf(c.eventColor) }
    var words by remember { mutableStateOf(c.keywords.joinToString(", ")) }
    var hidden by remember { mutableStateOf(c.hidden) }
    // Цвета, которые понимает Google Календарь: из аккаунта + уже встречавшиеся в событиях.
    val google = remember(vm.calendars) {
        val cal = vm.calendars.firstOrNull { it.accountType == "com.google" && it.primary } ?: vm.calendars.firstOrNull { it.accountType == "com.google" }
        val opts = cal?.let { runCatching { app.calstats.CalendarRepository(ctx).eventColors(it.accountName, it.accountType).map { o -> o.color } }.getOrNull() }.orEmpty()
        (opts + seen).distinct()
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Направление" else "Новое направление") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                Text("Цвет в приложении", style = MaterialTheme.typography.labelLarge)
                ColorPalette(display) { display = it }
                Text("Цвет события в Google Календаре", style = MaterialTheme.typography.labelLarge)
                Text(
                    "Google поддерживает только свои 11 цветов — выберите, каким цветом будут события этого направления. Можно не выбирать и определять направление только по словам.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.FilterChip(selected = eventColor == null, onClick = { eventColor = null }, label = { Text("Нет") })
                    google.forEach { g ->
                        Box(
                            Modifier.size(30.dp).clip(androidx.compose.foundation.shape.CircleShape)
                                .then(if (eventColor == g) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, androidx.compose.foundation.shape.CircleShape) else Modifier)
                                .clickable { eventColor = g },
                            contentAlignment = Alignment.Center,
                        ) { ColorDot(g, 24.dp) }
                    }
                }
                OutlinedTextField(words, { words = it }, label = { Text("Слова в названии события") }, placeholder = { Text("тренировка, бассейн, зал") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(hidden, { hidden = it })
                    Text("Не учитывать в статистике")
                }
                if (exists) androidx.compose.material3.TextButton(onClick = { vm.deleteCustomDirection(c.id); onDismiss() }) {
                    Text("Удалить направление", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            androidx.compose.material3.TextButton(enabled = name.isNotBlank(), onClick = {
                vm.upsertCustomDirection(c.copy(name = name.trim(), display = display, eventColor = eventColor,
                    keywords = words.split(',').map { it.trim() }.filter { it.isNotEmpty() }, hidden = hidden))
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
