@file:OptIn(ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.GroupStats
import app.calstats.MainViewModel
import app.calstats.Screen
import app.calstats.Stats

/** Вкладка «Анализ»: дни, события и часы по направлениям. */
@Composable
fun AnalysisTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val stats = remember(vm.instances, vm.data, vm.period, vm.calendars, vm.now) {
        val w = vm.periodWindow()
        Stats.groupStats(vm.groups(), w, vm.now, vm.today)
            .sortedWith(
                compareByDescending<GroupStats> { it.agg.minutes }
                    .thenByDescending { it.agg.days }
                    .thenByDescending { it.last?.begin ?: 0L },
            )
    }
    val total = remember(stats) {
        val all = HashSet<java.time.LocalDate>()
        stats.forEach { all.addAll(it.agg.dates) }
        Triple(all.size, stats.sumOf { it.agg.events }, stats.sumOf { it.agg.minutes })
    }
    val maxMinutes = stats.maxOfOrNull { it.agg.minutes } ?: 0L
    val maxDays = stats.maxOfOrNull { it.agg.days } ?: 0
    val unnamed = stats.count { !it.group.named }
    var feedDate by remember { mutableStateOf<java.time.LocalDate?>(null) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Анализ", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                actions = {
                    IconButton(onClick = { vm.syncNow() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_refresh), "Синхронизировать") }
                    IconButton(onClick = { vm.push(Screen.Colors) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_edit), "Названия направлений") }
                    IconButton(onClick = { vm.push(Screen.Settings()) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_settings), "Настройки") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if (vm.loading && !vm.loadedOnce) LinearProgressIndicator(Modifier.fillMaxWidth())
            LazyColumn(
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { PeriodSelector(vm.period, vm.loadStart) { vm.period = it } }
                item {
                    Card(
                        onClick = { feedDate = vm.today },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f)),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text("📅 Лента дня", style = MaterialTheme.typography.titleSmall)
                            Text("События, траты, задачи и отметки — по порядку", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item(key = "rhythm") { RhythmCard(vm) }
                item {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.secondary,
                            contentColor = MaterialTheme.colorScheme.onSecondary,
                        ),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(20.dp)) {
                            Text("Итого за период", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(12.dp))
                            Row(Modifier.fillMaxWidth()) {
                                BigNumber(total.first.toString(), "дней", Modifier.weight(1f))
                                BigNumber(total.second.toString(), "событий", Modifier.weight(1f))
                                BigNumber(Fmt.hours(total.third), "часов", Modifier.weight(1f))
                            }
                        }
                    }
                }
                if (vm.drinks.isNotEmpty()) {
                    item { SobrietyCard(vm) }
                }
                item(key = "modules") { ModulesAnalysis(vm) }
                if (unnamed > 0) {
                    item {
                        Card(
                            onClick = { vm.push(Screen.Colors) },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                        ) {
                            Text(
                                "Цветов без названия: $unnamed. Нажмите, чтобы назначить им направления.",
                                Modifier.padding(16.dp),
                            )
                        }
                    }
                }
                if (vm.loadedOnce && stats.isEmpty()) {
                    item {
                        Text(
                            "Пока нечего анализировать. Добавьте события во вкладке «Календарь» или проверьте, " +
                                "какие календари включены в настройках.",
                            Modifier.padding(vertical = 24.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (stats.isNotEmpty()) {
                    item {
                        Text("Направления", style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                items(stats, key = { it.group.key }) { s ->
                    val share = if (maxMinutes > 0) s.agg.minutes.toFloat() / maxMinutes
                    else if (maxDays > 0) s.agg.days.toFloat() / maxDays else 0f
                    DirectionCard(s, vm, share) { vm.push(Screen.Direction(s.group.key)) }
                }
            }
        }
    }
    feedDate?.let { d -> DayFeedDialog(vm, d) { feedDate = null } }
}

@Composable
private fun BigNumber(value: String, label: String, modifier: Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineMedium)
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.7f))
    }
}

@Composable
private fun DirectionCard(s: GroupStats, vm: MainViewModel, share: Float, onClick: () -> Unit) {
    val accent = Color(s.group.color)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ColorDot(s.group.color, 14.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    s.group.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (s.group.named) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "${Fmt.hours(s.agg.minutes)} ч",
                    style = MaterialTheme.typography.titleMedium,
                    color = accent,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { share.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
                color = accent,
                trackColor = accent.copy(alpha = 0.15f),
            )
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                StatBox(s.agg.days.toString(), "дней", Modifier.weight(1f))
                StatBox(s.agg.events.toString(), "событий", Modifier.weight(1f))
                StatBox(Fmt.hours(s.agg.minutes), "часов", Modifier.weight(1f))
            }
            Spacer(Modifier.height(10.dp))
            Text(lastText(s, vm), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

fun lastText(s: GroupStats, vm: MainViewModel): String {
    val last = s.last
    val part1 = when {
        last == null -> "Ещё не было"
        Stats.ongoing(last, vm.now, vm.today) -> "Идёт сейчас: ${last.title}"
        else -> {
            val day = Stats.lastDay(last, vm.zone)
            "Последнее: ${Fmt.date(day)} · ${Fmt.ago(day, vm.today)}"
        }
    }
    val next = s.next ?: return part1
    val nd = Stats.firstDay(next, vm.zone)
    return part1 + "\nСледующее: ${Fmt.dateNoYear(nd)} (${Fmt.ago(nd, vm.today)})"
}

/** Учёт алкоголя за выбранный период + текущая серия и рекорд. */
@Composable
private fun SobrietyCard(vm: MainViewModel) {
    val summary = remember(vm.drinks, vm.today) { app.calstats.Sobriety.summary(vm.drinks, vm.today) }
    val counts = remember(vm.drinks, vm.period, vm.today) {
        val first = vm.drinks.keys.minOrNull() ?: vm.today
        val start = maxOf(vm.period.start(vm.loadStart), first)
        val end = minOf(vm.period.endExclusive(vm.loadEnd), vm.today.plusDays(1))
        var sober = 0
        var drank = 0
        var d = start
        while (d.isBefore(end)) {
            when (vm.drinks[d]) {
                true -> drank++
                false -> sober++
                null -> {}
            }
            d = d.plusDays(1)
        }
        Triple(sober, drank, maxOf(0, java.time.temporal.ChronoUnit.DAYS.between(start, end).toInt()) - sober - drank)
    }
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("Без алкоголя", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 6.dp)) {
                Text(
                    (summary.streak ?: 0).toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    color = if ((summary.streak ?: 0) > 0) SOBER_COLOR else DRANK_COLOR,
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    Fmt.plural((summary.streak ?: 0).toLong(), "день", "дня", "дней") + " подряд · рекорд ${summary.longest}",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(bottom = 5.dp),
                )
            }
            val total = (counts.first + counts.second).coerceAtLeast(1)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
                if (counts.first > 0) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.weight(counts.first.toFloat() / total).fillMaxSize()
                            .then(Modifier.background(SOBER_COLOR)),
                    )
                }
                if (counts.second > 0) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.weight(counts.second.toFloat() / total).fillMaxSize()
                            .then(Modifier.background(DRANK_COLOR)),
                    )
                }
                if (counts.first + counts.second == 0) {
                    androidx.compose.foundation.layout.Box(
                        Modifier.weight(1f).fillMaxSize().then(Modifier.background(MaterialTheme.colorScheme.outlineVariant)),
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                StatBox(counts.first.toString(), "не пил", Modifier.weight(1f))
                StatBox(counts.second.toString(), "пил", Modifier.weight(1f))
                StatBox(counts.third.toString(), "без отметки", Modifier.weight(1f))
            }
        }
    }
}
