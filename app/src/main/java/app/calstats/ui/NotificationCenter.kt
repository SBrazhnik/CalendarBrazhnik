package app.calstats.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.calstats.DrinkReminder
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Notify
import app.calstats.R
import app.calstats.TelegramBot
import java.time.LocalDate
import java.time.LocalTime

/** Центр уведомлений: разрешения, тестовая отправка и ближайшие напоминания. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    @Suppress("DEPRECATION")
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationsAllowed = remember(tick) {
        NotificationManagerCompat.from(ctx).areNotificationsEnabled() && DrinkReminder.canNotify(ctx)
    }
    val exactAllowed = remember(tick) { Notify.exactAllowed(ctx) }
    val dailyChannel = remember(tick) { Notify.channelEnabled(ctx, "daily") }
    val eventsChannel = remember(tick) { Notify.channelEnabled(ctx, "events") }
    val batteryOk = remember(tick) {
        ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == true
    }
    val tg = remember(tick) { TelegramBot(ctx).state() }
    var dedupDaily by remember(tg.dedupDaily) { mutableStateOf(tg.dedupDaily) }
    val upcoming = remember(tick) { Notify.upcoming(ctx) }

    fun openNotificationSettings() {
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName),
            )
        }
    }

    fun requestNotifications() {
        if (Build.VERSION.SDK_INT >= 33 && !DrinkReminder.canNotify(ctx)) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            openNotificationSettings()
        }
    }

    fun openChannel(channel: String) {
        if (Build.VERSION.SDK_INT < 26) {
            openNotificationSettings()
            return
        }
        runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, channel),
            )
        }.onFailure { openNotificationSettings() }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Центр уведомлений", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    androidx.compose.material3.IconButton(onClick = { vm.pop() }) {
                        androidx.compose.material3.Icon(painterResource(R.drawable.ic_x_back), "Назад")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val ns = Notify.Settings(ctx)
                var quiet by remember(tick) { mutableStateOf(ns.quietHours) }
                var from by remember(tick) { mutableStateOf(ns.quietFrom) }
                var to by remember(tick) { mutableStateOf(ns.quietTo) }
                fun pick(initial: LocalTime, save: (LocalTime) -> Unit) {
                    android.app.TimePickerDialog(ctx, { _, h, m -> save(LocalTime.of(h, m)) }, initial.hour, initial.minute, true).show()
                }
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Тихие часы", style = MaterialTheme.typography.titleMedium)
                                Text("В это время уведомления приходят в шторку без звука и вибрации, а автоматические сводки в Telegram не отправляются.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Switch(checked = quiet, onCheckedChange = { quiet = it; ns.quietHours = it })
                        }
                        if (quiet) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { pick(from) { from = it; ns.quietFrom = it } }) { Text("С " + Fmt.time(from)) }
                            Text("до")
                            OutlinedButton(onClick = { pick(to) { to = it; ns.quietTo = it } }) { Text(Fmt.time(to)) }
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Проверка", style = MaterialTheme.typography.titleMedium)
                        CheckRow(
                            "Уведомления", notificationsAllowed,
                            "Разрешены", "Выключены — напоминания не будут показаны",
                            "Разрешить", ::requestNotifications,
                        )
                        CheckRow(
                            "Точные напоминания", exactAllowed,
                            "Разрешены", "Android может задержать напоминание",
                            "Разрешить", {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${ctx.packageName}")),
                                    )
                                }
                            },
                        )
                        CheckRow(
                            "Работа в фоне", batteryOk,
                            "Без ограничений", "Телефон может усыплять приложение",
                            "Разрешить", {
                                runCatching {
                                    ctx.startActivity(
                                        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}")),
                                    )
                                }
                            },
                        )
                        CheckRow(
                            "Канал «Сводка дня»", dailyChannel,
                            "Включён", "Выключен — утренняя и вечерняя сводки не показываются",
                            "Открыть", { openChannel("daily") },
                        )
                        CheckRow(
                            "Канал «События»", eventsChannel,
                            "Включён", "Выключен — напоминания о событиях не показываются",
                            "Открыть", { openChannel("events") },
                        )
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Проверить сводки", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Тест показывает уведомление сразу и не меняет расписание.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = notificationsAllowed && dailyChannel,
                                onClick = {
                                    Notify.handle(ctx, Intent(Notify.ACTION_MORNING).putExtra("force", true))
                                    tick++
                                    vm.message = "Утренняя сводка отправлена"
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Утро") }
                            OutlinedButton(
                                enabled = notificationsAllowed && dailyChannel,
                                onClick = {
                                    Notify.handle(ctx, Intent(Notify.ACTION_EVENING).putExtra("force", true))
                                    tick++
                                    vm.message = "Вечерний итог отправлен"
                                },
                                modifier = Modifier.weight(1f),
                            ) { Text("Вечер") }
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Telegram", style = MaterialTheme.typography.titleMedium)
                        if (tg.connected) {
                            Text(
                                "Бот @${tg.botName}. Сводка в Telegram ${if (tg.daily) "включена" else "выключена"}.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("Не дублировать сводки", style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        "Если локальная сводка включена, Telegram не пришлёт её же ещё раз.",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(checked = dedupDaily, onCheckedChange = {
                                    dedupDaily = it
                                    TelegramBot(ctx).setFlag("dedup_daily", it)
                                    tick++
                                })
                            }
                        } else {
                            Text(
                                "Telegram не подключён. Подключить можно в «Профиль и настройки» → Telegram.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Ближайшие напоминания", style = MaterialTheme.typography.titleMedium)
                        if (upcoming.isEmpty()) {
                            Text("В ближайшее время напоминаний нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        upcoming.forEach { u ->
                            val day = if (u.at.toLocalDate() == LocalDate.now()) "сегодня" else Fmt.dateNoYear(u.at.toLocalDate())
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(u.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                Text("$day · ${Fmt.time(u.at.toLocalTime())}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckRow(
    title: String,
    ok: Boolean,
    okText: String,
    badText: String,
    action: String,
    onAction: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(if (ok) "✅" else "⚠️")
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            Text(
                if (ok) okText else badText,
                style = MaterialTheme.typography.bodySmall,
                color = if (ok) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
            )
        }
        if (!ok) TextButton(onClick = onAction) { Text(action) }
    }
}
