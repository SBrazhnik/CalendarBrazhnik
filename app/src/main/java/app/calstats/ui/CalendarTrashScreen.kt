package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.calstats.CalendarRepository
import app.calstats.CalendarTrash
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.R
import java.time.Instant
import java.time.LocalDate

/** «Корзина событий»: удалённое событие календаря можно вернуть в течение срока хранения. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarTrashScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val items = remember(tick) {
        CalendarTrash.prune(ctx)
        CalendarTrash.list(ctx)
    }
    val days = remember(tick) { CalendarTrash.retentionDays(ctx) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Корзина событий", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { vm.pop() }) {
                        Icon(painterResource(R.drawable.ic_x_back), "Назад")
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
                Text(
                    "Удалённые события хранятся $days дней — их можно вернуть. Удаление из «Анализа» и из редактора сохраняет событие сюда.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(7, 30, 90).forEach { d ->
                        FilterChip(
                            selected = days == d,
                            onClick = { CalendarTrash.setRetentionDays(ctx, d); tick++ },
                            label = { Text("$d дней") },
                        )
                    }
                }
            }
            if (items.isEmpty()) item {
                Text("Корзина пуста. Сюда попадают удалённые события календаря.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(items, key = { it.id }) { e ->
                val calName = vm.calendars.firstOrNull { it.key == e.calendarKey }?.name
                    ?: vm.calendars.firstOrNull { it.id == e.calendarId }?.name ?: "календарь"
                val day = Instant.ofEpochMilli(e.dtStart).atZone(vm.zone).toLocalDate()
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(e.title.ifBlank { "(без названия)" }, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${Fmt.dateWithDow(day)} · $calName · удалено ${Fmt.date(Instant.ofEpochMilli(e.deletedAt).atZone(vm.zone).toLocalDate())}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row {
                            TextButton(onClick = {
                                val repo = CalendarRepository(ctx)
                                val cal = repo.calendars().firstOrNull { it.key == e.calendarKey }
                                    ?: vm.calendars.firstOrNull { it.writable }
                                if (cal == null) {
                                    vm.message = "Нет календаря, куда восстановить событие"
                                    return@TextButton
                                }
                                val end = e.dtEnd ?: (e.dtStart + 3_600_000L)
                                val ok = repo.insert(cal.id, e.title, e.description, e.dtStart, end, e.allDay, e.colorKey, e.rrule, e.reminders) != null
                                if (ok) {
                                    CalendarTrash.remove(ctx, e.id)
                                    tick++
                                    vm.message = "Событие восстановлено в «${cal.name}»"
                                    repo.requestSync(listOf(cal))
                                    vm.reload()
                                } else vm.message = "Не удалось восстановить событие"
                            }) { Text("Восстановить") }
                            TextButton(onClick = {
                                CalendarTrash.remove(ctx, e.id)
                                tick++
                                vm.message = "Событие удалено навсегда"
                            }) { Text("Удалить навсегда", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                }
            }
        }
    }
}
