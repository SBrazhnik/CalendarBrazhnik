@file:OptIn(ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import app.calstats.EventInstance
import app.calstats.distinctEvents
import app.calstats.Stats
import java.time.Instant
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.ColorUtils
import app.calstats.CalView
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Screen
import app.calstats.Sobriety
import java.time.LocalDate

val SOBER_COLOR = Color(0xFF2FA36B)
val DRANK_COLOR = Color(0xFFD64545)

/** Цвет текста поверх цвета события: на светлых — тёмный, на тёмных — белый. */
fun onEventColor(c: Int): Color = if (ColorUtils.calculateLuminance(c) > 0.6) Color(0xFF1F1F1F) else Color.White

/**
 * Модуль «Календарь»: сверху месяц (смахните вверх — свернётся до дат и цветных полос),
 * снизу детализация выбранного дня с переключением режима.
 */
@Composable
fun CalendarTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val byDay = remember(vm.instances, vm.calendars) { vm.eventsByDay() }
    val visibleEvents = remember(vm.instances, vm.calendars) {
        val ids = vm.visibleCalendarIds()
        vm.instances.filter { it.calendarId in ids }.distinctEvents()
    }
    var moreMenu by remember { mutableStateOf(false) }
    var sharedCal by remember { mutableStateOf(false) }
    val d = vm.selectedDate
    // Погода и курс: обновляем при открытии и при переходе на другой месяц
    LaunchedEffect(java.time.YearMonth.from(d)) { runCatching { DayInfoSync.refresh(ctx, vm, java.time.YearMonth.from(d)) } }
    val title = Fmt.monthName(d.monthValue) + if (d.year != vm.today.year) " ${d.year}" else ""
    val collapsed = vm.monthCollapsed

    // Прокрутка детализации вверх сворачивает месяц, прокрутка вниз до упора — разворачивает.
    val nested = remember(vm) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (available.y < -6f && !vm.monthCollapsed) {
                    vm.changeMonthCollapsed(true)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 12f && vm.monthCollapsed && source == NestedScrollSource.UserInput) {
                    vm.changeMonthCollapsed(false)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { pickDate(ctx, vm.selectedDate) { vm.selectedDate = it } }
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(title, style = MaterialTheme.typography.titleLarge)
                        Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_d), "Перейти к дате")
                    }
                },
                actions = {
                    TodayButton(vm.today.dayOfMonth) { vm.selectedDate = vm.today }
                    IconButton(onClick = { vm.changeMonthCollapsed(!collapsed) }) {
                        Icon(if (collapsed) androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_d) else androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_u), if (collapsed) "Развернуть месяц" else "Свернуть месяц")
                    }
                    Box {
                        IconButton(onClick = { moreMenu = true }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_more), "Ещё") }
                        DropdownMenu(expanded = moreMenu, onDismissRequest = { moreMenu = false }) {
                            DropdownMenuItem(
                                text = { Text("Синхронизировать") },
                                leadingIcon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_refresh), null) },
                                onClick = {
                                    moreMenu = false
                                    vm.syncNow()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Корзина событий") },
                                leadingIcon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_delete), null) },
                                onClick = {
                                    moreMenu = false
                                    vm.push(app.calstats.Screen.CalendarTrash)
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Настройки") },
                                leadingIcon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_settings), null) },
                                onClick = {
                                    moreMenu = false
                                    vm.push(Screen.Settings(3))
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("🤝 Общие календари") },
                                onClick = { moreMenu = false; sharedCal = true },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // Событие голосом: «Совещание завтра с 10 до 12 в направление Работа»
                androidx.compose.material3.SmallFloatingActionButton(
                    onClick = { vm.quickInput = true },
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                ) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_voice), "Событие голосом", Modifier.size(20.dp)) }
                Spacer(Modifier.height(12.dp))
                FloatingActionButton(
                    onClick = { vm.push(Screen.Edit(presetDate = vm.selectedDate)) },
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), "Новое событие") }
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().nestedScroll(nested)) {
            if (vm.loading && !vm.loadedOnce) LinearProgressIndicator(Modifier.fillMaxWidth())
            // Месяц: свайп вверх/вниз по нему сворачивает и разворачивает
            var drag by remember { mutableFloatStateOf(0f) }
            Box(
                Modifier.pointerInput(Unit) {
                    detectVerticalDragGestures(
                        onDragStart = { drag = 0f },
                        onDragEnd = {
                            if (drag < -40f) vm.changeMonthCollapsed(true)
                            if (drag > 40f) vm.changeMonthCollapsed(false)
                        },
                        onVerticalDrag = { _, dy -> drag += dy },
                    )
                },
            ) {
                MonthPane(vm, visibleEvents, collapsed)
            }
            // Ручка и режимы детализации
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier.fillMaxSize().padding(top = 6.dp),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clickable { vm.changeMonthCollapsed(!collapsed) }
                            .pointerInput(Unit) {
                                detectVerticalDragGestures(
                                    onDragStart = { drag = 0f },
                                    onDragEnd = {
                                        if (drag < -30f) vm.changeMonthCollapsed(true)
                                        if (drag > 30f) vm.changeMonthCollapsed(false)
                                    },
                                    onVerticalDrag = { _, dy -> drag += dy },
                                )
                            }
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(width = 36.dp, height = 4.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        CalView.entries.forEach { v ->
                            FilterChip(selected = vm.calView == v, onClick = { vm.calView = v }, label = { Text(v.title) })
                        }
                    }
                    Box(Modifier.fillMaxSize()) {
                        when (vm.calView) {
                            CalView.LIST -> DayList(vm, vm.selectedDate, byDay[vm.selectedDate].orEmpty())
                            CalView.SCHEDULE -> ScheduleView(vm, byDay)
                            else -> TimelineView(vm, byDay, vm.calView.days)
                        }
                    }
                }
            }
        }
    }
    if (sharedCal) SharedCalendarsDialog(vm) { sharedCal = false }
}

/** Список выбранного дня: отметка алкоголя, события, мои задачи со сроком. */
@Composable
private fun DayList(vm: MainViewModel, date: LocalDate, events: List<EventInstance>) {
    val sorted = remember(events) { events.sortedWith(compareBy({ !it.allDay }, { it.begin })) }
    val issues = remember(vm.work, date) { vm.myIssuesByDue()[date].orEmpty().sortedBy { it.done } }
    var slotOpen by remember { mutableStateOf(false) }
    val timed = remember(sorted) { sorted.filter { !it.allDay }.sortedBy { it.begin } }
    val warnings = remember(timed, vm.calendars) {
        val out = ArrayList<String>()
        var overlaps = 0
        var maxEnd = Long.MIN_VALUE
        timed.forEach { e ->
            if (e.begin < maxEnd) overlaps++
            maxEnd = maxOf(maxEnd, e.end)
        }
        if (overlaps > 0) out += "⚠ Накладки: $overlaps ${Fmt.plural(overlaps.toLong(), "пересечение", "пересечения", "пересечений")} в расписании"
        var occupied = 0L
        var curStart = -1L
        var curEnd = -1L
        timed.forEach { e ->
            if (e.begin >= curEnd) {
                if (curStart >= 0) occupied += curEnd - curStart
                curStart = e.begin
                curEnd = e.end
            } else curEnd = maxOf(curEnd, e.end)
        }
        if (curStart >= 0) occupied += curEnd - curStart
        val busyMin = occupied / 60_000L
        if (busyMin >= 480) out += "⚠ Плотный день: событий на ${Fmt.hours(busyMin)} ч"
        val heavy = timed.groupBy { it.calendarId }.mapValues { (_, list) -> list.sumOf { (it.end - it.begin).coerceAtLeast(0) } }
            .maxByOrNull { it.value }
        if (heavy != null && heavy.value / 60_000L >= 360) {
            val name = vm.calendars.firstOrNull { it.id == heavy.key }?.name ?: "календарь"
            out += "⚠ Много времени в направлении «$name»: ${Fmt.hours(heavy.value / 60_000L)} ч"
        }
        out
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Column {
                Text(Fmt.dayTitle(date, vm.today), style = MaterialTheme.typography.titleLarge)
                Text(
                    Fmt.relativeDay(date, vm.today) + " · " +
                        if (sorted.isEmpty()) "нет событий"
                        else "${sorted.size} ${Fmt.plural(sorted.size.toLong(), "событие", "события", "событий")}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (warnings.isNotEmpty()) item(key = "load_warn") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    warnings.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer) }
                }
            }
        }
        item(key = "slot_button") {
            androidx.compose.material3.TextButton(onClick = { slotOpen = true }) { Text("🕔 Найти свободное окно на этот день") }
        }
        item(key = "dayinfo") { DayInfoCard(vm, date) }
        if (!date.isAfter(vm.today)) {
            item(key = "drink") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) { DrinkRow(vm, date, divider = false) }
            }
        }
        if (sorted.isEmpty() && issues.isEmpty()) {
            item {
                Text(
                    "Свободный день. Нажмите «+», чтобы что-нибудь запланировать.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }
        vm.birthdays.filter { it.day == java.time.MonthDay.from(date) }.forEach { bd ->
            val b = app.calstats.Birthdays.text(bd, date)
            item(key = "bd$b") {
                val ctxB = androidx.compose.ui.platform.LocalContext.current
                var greet by remember { mutableStateOf(false) }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        // нажатие на имя — карточка контакта в телефоне
                        Text("🎂  $b", Modifier.weight(1f).clickable { app.calstats.Birthdays.open(ctxB, bd) }.padding(vertical = 14.dp),
                            style = MaterialTheme.typography.bodyMedium)
                        androidx.compose.material3.TextButton(onClick = { greet = true }) { IconText(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_party), "Поздравить") }
                    }
                }
                if (greet) GreetingDialog("День рождения ${bd.name}", contactId = bd.contactId) { greet = false }
            }
        }
        items(sorted, key = { "e${it.eventId}_${it.begin}" }) { e -> DayEventCard(vm, e, date) }
        if (issues.isNotEmpty()) {
            item { Text("Задачи на этот день", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
            items(issues, key = { "i${it.id}" }) { i ->
                Card(
                    onClick = { vm.push(Screen.IssueDetail(i.id)) },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        TaskCheck(i.done, null) { vm.toggleIssueDone(i) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                i.title,
                                style = MaterialTheme.typography.bodyLarge,
                                textDecoration = if (i.done) TextDecoration.LineThrough else null,
                            )
                            Text(vm.work.key(i), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        StatusPill(i.status)
                    }
                }
            }
        }
    }
    if (slotOpen) {
        var minutes by remember { mutableStateOf(45) }
        val zone = java.time.ZoneId.systemDefault()
        val dayStart = date.atTime(9, 0).atZone(zone).toInstant().toEpochMilli()
        val dayEnd = date.atTime(21, 0).atZone(zone).toInstant().toEpochMilli()
        val dur = minutes * 60_000L
        val slots = ArrayList<Pair<Long, Long>>()
        var cur = dayStart
        timed.sortedBy { it.begin }.forEach { e ->
            val b = e.begin.coerceAtLeast(dayStart)
            val en = e.end.coerceAtMost(dayEnd)
            if (b < en) {
                if (b - cur >= dur) slots += cur to b
                cur = maxOf(cur, en)
            }
        }
        if (dayEnd - cur >= dur) slots += cur to dayEnd
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { slotOpen = false },
            title = { Text("Свободное окно · ${Fmt.dateNoYear(date)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(30, 45, 60, 90).forEach { m -> FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m мин") }) }
                    }
                    if (slots.isEmpty()) Text("В рабочие часы 9:00–21:00 свободного окна на $minutes мин нет.", style = MaterialTheme.typography.bodyMedium)
                    slots.take(5).forEach { (a, b) ->
                        val from = Instant.ofEpochMilli(a).atZone(zone).toLocalTime()
                        val to = Instant.ofEpochMilli(b).atZone(zone).toLocalTime()
                        Text("🕔 ${Fmt.time(from)}–${Fmt.time(to)}", style = MaterialTheme.typography.titleSmall)
                    }
                    if (slots.size > 5) Text("и ещё ${slots.size - 5} окон", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { androidx.compose.material3.TextButton(onClick = { slotOpen = false }) { Text("Закрыть") } },
        )
    }
}

@Composable
private fun DayEventCard(vm: MainViewModel, e: EventInstance, day: LocalDate) {
    val time = if (e.allDay) {
        val first = Stats.firstDay(e, vm.zone)
        val last = Stats.lastDay(e, vm.zone)
        if (first == last) "Весь день" else "Весь день · ${Fmt.dateNoYear(first)} – ${Fmt.dateNoYear(last)}"
    } else {
        val s = Instant.ofEpochMilli(e.begin).atZone(vm.zone)
        val en = Instant.ofEpochMilli(e.end).atZone(vm.zone)
        val from = if (s.toLocalDate() == day) Fmt.time(s.toLocalTime()) else Fmt.dateNoYear(s.toLocalDate()) + " " + Fmt.time(s.toLocalTime())
        val to = if (en.toLocalDate() == day) Fmt.time(en.toLocalTime()) else Fmt.dateNoYear(en.toLocalDate()) + " " + Fmt.time(en.toLocalTime())
        "$from – $to"
    }
    val direction = vm.directionName(e.color)
    Card(
        onClick = { vm.push(Screen.Edit(e.eventId, e.begin, e.end)) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .padding(start = 10.dp, top = 10.dp, bottom = 10.dp)
                    .width(5.dp)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(Color(e.color)),
            )
            Column(Modifier.padding(horizontal = 12.dp, vertical = 12.dp).weight(1f)) {
                Text(time, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (direction != null) {
                    Text(direction, style = MaterialTheme.typography.labelMedium, color = Color(e.color), modifier = Modifier.padding(top = 2.dp))
                }
            }
            if (!e.allDay && e.end > e.begin) {
                Text(
                    Fmt.duration((e.end - e.begin) / 60_000L),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically).padding(end = 14.dp),
                )
            }
        }
    }
}

/** Кнопка «Сегодня» — квадратик с числом, как в Google Календаре. */
@Composable
private fun TodayButton(day: Int, onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Box(
            Modifier
                .size(22.dp)
                .border(1.8.dp, MaterialTheme.colorScheme.onSurfaceVariant, RoundedCornerShape(5.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.toString(),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Компактная строка «Алкоголь: Не пил / Пил · N дней без алкоголя» для выбранного дня. */
@Composable
fun DrinkRow(vm: MainViewModel, date: LocalDate, divider: Boolean = true) {
    if (date.isAfter(vm.today)) return
    val mark = vm.drinks[date]
    val summary = remember(vm.drinks, vm.today) { Sobriety.summary(vm.drinks, vm.today) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Алкоголь", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            FilterChip(
                selected = mark == false,
                onClick = { vm.setDrink(date, if (mark == false) null else false) },
                label = { Text("Не пил") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = SOBER_COLOR, selectedLabelColor = Color.White),
            )
            Spacer(Modifier.width(6.dp))
            FilterChip(
                selected = mark == true,
                onClick = { vm.setDrink(date, if (mark == true) null else true) },
                label = { Text("Пил") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = DRANK_COLOR, selectedLabelColor = Color.White),
            )
        }
        val streak = summary.streak
        if (streak != null) {
            Text(
                Sobriety.streakText(summary) +
                    (summary.lastDrank?.let { " · последний раз ${Fmt.dateNoYear(it)}" } ?: "") +
                    if (summary.longest > 0) " · рекорд ${summary.longest}" else "",
                style = MaterialTheme.typography.bodySmall,
                color = if (streak > 0) SOBER_COLOR else DRANK_COLOR,
            )
        }
    }
    if (divider) HorizontalDivider()
}
