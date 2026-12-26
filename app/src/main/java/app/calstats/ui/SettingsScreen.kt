@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.runtime.key
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.FilterChip
import androidx.compose.ui.unit.dp
import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.layout.imePadding
import app.calstats.DrinkReminder
import app.calstats.Fmt
import java.time.LocalTime
import app.calstats.MainViewModel

@Composable
fun SettingsScreen(vm: MainViewModel, snackbar: SnackbarHostState, startTab: Int = 1) {
    var pendingRestore by remember { mutableStateOf<Uri?>(null) }
    var pendingPassRestore by remember { mutableStateOf<Uri?>(null) }
    var askExport by remember { mutableStateOf(false) }
    var exportPass by remember { mutableStateOf<String?>(null) }
    var vacTick by remember { mutableStateOf(0) }
    val ctx = LocalContext.current
    var askBackupPass by remember { mutableStateOf(false) }
    var passTick by remember { mutableStateOf(0) }
    val backupPassSet = remember(passTick) { app.calstats.Backup.hasPass(ctx) }
    var vaultTick by remember { mutableStateOf(0) }
    var cloudRestoreAsk by remember { mutableStateOf(false) }
    val cloudLogged = remember(vaultTick) { app.calstats.Cloud.loggedIn(ctx) }
    val cloudIsCloud = remember(vaultTick) { app.calstats.Cloud.isCloud(ctx) }
    val vaultAuto = remember(vaultTick) { app.calstats.CloudVault.autoFor(ctx, app.calstats.Cloud.email(ctx)) }
    var permTick by remember { mutableStateOf(0) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permTick++
        if (!granted) {
            ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
        }
    }
    val notifAllowed = remember(permTick, vm.now) { DrinkReminder.canNotify(ctx) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) vm.exportBackup(uri, exportPass)
        exportPass = null
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) pendingRestore = uri
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.setBackupFolder(uri)
    }
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.exportCsv(uri)
    }
    val icsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importIcs(uri)
    }

    var settingsTab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(startTab) }
    val isAdmin = remember { app.calstats.Installs.isAdmin(ctx) }
    val tabs = if (isAdmin) SETTINGS_TABS + "Инструменты" else SETTINGS_TABS
    if (settingsTab >= tabs.size) settingsTab = 1
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Профиль и настройки", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = { vm.pop() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_back), "Назад") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier
                .padding(pad)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          androidx.compose.runtime.CompositionLocalProvider(LocalSettingsTab provides settingsTab) {
            // Разделы — сеткой «пилюль», ниже содержимое выбранного (как на corpdance).
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                maxItemsInEachRow = 3,
            ) {
                tabs.forEachIndexed { i, title ->
                    val sel = settingsTab == i
                    Box(
                        Modifier.weight(1f).height(44.dp)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .background(if (sel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                            .clickable { settingsTab = i },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(title, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            if (settingsTab == 0) ProfileContent(vm)
            if (isAdmin && settingsTab == SETTINGS_TABS.size) AdminTools(vm)
            if (settingsTab == 1) {
            // Тема — карточки-превью.
            Text("Тема", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                app.calstats.ThemeMode.entries.forEach { t ->
                    val sw = when (t) {
                        app.calstats.ThemeMode.SYSTEM -> listOf(0xFFF3F2F7, 0xFF0C1913, 0xFFD4A960)
                        app.calstats.ThemeMode.LIGHT -> listOf(0xFFF3F2F7, 0xFFFFFFFF, 0xFF121721)
                        app.calstats.ThemeMode.DARK -> listOf(0xFF121721, 0xFF1D222A, 0xFFC9B8FF)
                        app.calstats.ThemeMode.FOREST -> listOf(0xFF0C1913, 0xFF172A20, 0xFFD4A960)
                    }
                    val selected = vm.themeMode == t
                    Column(
                        Modifier.weight(1f)
                            .clip(androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .border(if (selected) 2.dp else 1.dp, if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .clickable { vm.changeTheme(t) }
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // Мини-превью экрана: фон, карточка, акцент
                        Box(
                            Modifier.fillMaxWidth().height(54.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
                                .background(androidx.compose.ui.graphics.Color(sw[0])).padding(6.dp),
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Box(Modifier.fillMaxWidth().height(16.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Color(sw[1])))
                                Box(Modifier.width(26.dp).height(8.dp).clip(androidx.compose.foundation.shape.RoundedCornerShape(4.dp)).background(androidx.compose.ui.graphics.Color(sw[2])))
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(if (t == app.calstats.ThemeMode.SYSTEM) "Авто" else t.title, style = MaterialTheme.typography.labelMedium, maxLines = 1, fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.Bold else null)
                    }
                }
            }
            }

            Section("Правила «если — то»") {
                var editRule by remember { mutableStateOf<app.calstats.work.AutoRule?>(null) }
                Text(
                    "Когда вы добавляете расход и условие выполняется — приложение само создаёт задачу, заметку, покупку или вещь. Например: категория содержит «Такси» → задача «Записать расходы на такси».",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                vm.work.autoRules.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                r.name.ifBlank { r.actionText.ifBlank { r.matchValue } },
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                (if (r.matchField == "category") "категория" else "описание") + " содержит «${r.matchValue}» → " +
                                    (app.calstats.work.AUTO_RULE_ACTIONS.toMap()[r.action] ?: r.action),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        androidx.compose.material3.Switch(checked = r.enabled, onCheckedChange = { v ->
                            vm.updateWork { w -> w.copy(autoRules = w.autoRules.map { if (it.id == r.id) it.copy(enabled = v) else it }) }
                        })
                        Text("✕", Modifier.padding(start = 4.dp).clickable {
                            vm.updateWork { w -> w.copy(autoRules = w.autoRules.filter { it.id != r.id }) }
                        }, color = MaterialTheme.colorScheme.outline)
                    }
                }
                OutlinedButton(onClick = { editRule = app.calstats.work.AutoRule(app.calstats.work.newId(), "") }, modifier = Modifier.fillMaxWidth()) {
                    Text("Добавить правило")
                }
                editRule?.let { r -> AutoRuleDialog(vm, r) { editRule = null } }
            }

            Section("NFC-метки") {
                var nfcPick by remember { mutableStateOf(false) }
                Text(
                    "Запишите на NFC-метку действие и касайтесь ею телефона: отметка привычки, дела, стакан воды или быстрая запись.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { nfcPick = true }, modifier = Modifier.fillMaxWidth()) { Text("Записать NFC-метку") }
                vm.nfcWritePayload?.let {
                    Text("Ждём метку… Приложите её к задней панели телефона.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
                if (nfcPick) AlertDialog(
                    onDismissRequest = { nfcPick = false },
                    title = { Text("Что записать на метку") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            listOf(
                                "🧹 Быстрая запись" to "zritm://nfc/quick",
                                "💧 Добавить 250 мл воды" to "zritm://nfc/water",
                            ).forEach { (label, uri) ->
                                TextButton(onClick = { vm.nfcWritePayload = uri; nfcPick = false; vm.message = "Приложите метку к задней панели телефона" }, modifier = Modifier.fillMaxWidth()) { Text(label) }
                            }
                            vm.work.habits.filter { !it.archived }.forEach { h ->
                                TextButton(
                                    onClick = { vm.nfcWritePayload = "zritm://nfc/habit/${h.id}"; nfcPick = false; vm.message = "Приложите метку к задней панели телефона" },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("🔁 Отметить: ${h.name}") }
                            }
                            vm.work.chores.forEach { c ->
                                TextButton(
                                    onClick = { vm.nfcWritePayload = "zritm://nfc/chore/${c.id}"; nfcPick = false; vm.message = "Приложите метку к задней панели телефона" },
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text("🏠 Отметить дело: ${c.title}") }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { nfcPick = false }) { Text("Закрыть") } },
                )
            }

            Section("Режим отпуска или болезни") {
                val vac = remember(vm.now / 60_000, vacTick) { app.calstats.VacationMode.info(ctx) }
                var showVacDialog by remember { mutableStateOf(false) }
                Text(
                    if (vac != null) "${vac.emoji} ${vac.title} до ${app.calstats.Fmt.date(vac.until)} включительно. Привычки не считаются, утренние и вечерние напоминания не приходят."
                    else "На время отпуска или болезни привычки не считаются, а утренние и вечерние напоминания не приходят. События и лекарства напоминаются как обычно.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (vac != null) {
                    OutlinedButton(onClick = {
                        app.calstats.VacationMode.clear(ctx); vacTick++
                        vm.message = "Режим выключен"
                    }, modifier = Modifier.fillMaxWidth()) { Text("Выключить режим") }
                } else {
                    OutlinedButton(onClick = { showVacDialog = true }, modifier = Modifier.fillMaxWidth()) { Text("Включить на даты") }
                }
                if (showVacDialog) VacationDialog(vm) { showVacDialog = false; vacTick++ }
            }

            Section("Защита") { LockSettings(vm) }

            Section("Корзина") {
                Text("Удалённое в любом модуле хранится 30 дней — можно вернуть.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { vm.push(app.calstats.Screen.Trash) }, modifier = Modifier.fillMaxWidth()) { Text("Открыть корзину") }
            }

            Section("Аккаунт и синхронизация") { CloudAccount(vm) }

            Section("Модули") {
                Text(
                    "Включено: " + vm.enabledModules.joinToString(", ") { it.title },
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { vm.push(app.calstats.Screen.Modules) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Включить, выключить, порядок")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Статистика использования модулей")
                        Text(
                            "Отправлять на zritm.ru только счётчики открытий модулей — без содержимого записей. Помогает понять, что развивать дальше. Выключите, если не хотите делиться.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.Switch(checked = vm.usageStatsEnabled, onCheckedChange = { vm.setUsageStats(it) })
                }
            }

            Section("Синхронизация с Google") {
                Text(
                    "Приложение работает с календарём телефона, который Android синхронизирует с Google: " +
                        "события из Google Календаря появляются здесь, а добавленные здесь — в Google Календаре.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { vm.syncNow() }, modifier = Modifier.fillMaxWidth()) { Text("Синхронизировать сейчас") }
            }

            Section("Корзина событий") {
                Text(
                    "Удалённые события календаря хранятся 30 дней (срок меняется в корзине) — оттуда их можно вернуть или удалить навсегда.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { vm.push(app.calstats.Screen.CalendarTrash) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Открыть корзину событий")
                }
            }

            Section("Направления и цвета") {
                Text(
                    "Направление — смысл события: работа, семья, спорт. Цвета Google Календаря уже здесь; можно переименовать направление, скрыть его из статистики, поменять цвет в приложении или добавить своё направление из палитры.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    vm.data.directions.entries.filter { it.value.name.isNotBlank() }.sortedBy { it.value.name }.forEach { (c, d) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(d.display ?: c, 18.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(d.name.ifBlank { "Без названия" } + if (d.hidden) " · скрыто" else "", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    vm.data.custom.forEach { c ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ColorDot(c.display, 18.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(c.name.ifBlank { "Без названия" } + " · своё", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Button(onClick = { vm.push(app.calstats.Screen.Colors) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Настроить направления и цвета")
                }
            }

            Section("Даты из модулей в календаре") {
                val es = remember { app.calstats.CalendarExport.Settings(ctx) }
                var ver by remember { mutableStateOf(0) }
                Text(
                    "Даты модулей — событиями с напоминанием. Общих календарей может быть несколько (разные почты); у модуля можно выбрать свои. Дубли и события в лишних календарях убираются сами.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CommonCalendars(vm) { ver++ }
                androidx.compose.runtime.key(ver) { CalendarExportWhere(vm) }
                app.calstats.CalendarExport.Source.entries.forEach { src ->
                    androidx.compose.runtime.key(src.name, ver) { CalendarExportCard(vm, src) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.exportDates(now = true) }) { Text("Обновить сейчас") }
                    TextButton(onClick = {
                        app.calstats.CalendarExport.Source.entries.forEach { es.setOn(it, false) }
                        ver++
                        Thread { app.calstats.CalendarExport.removeAll(ctx) }.start()
                        vm.message = "События из модулей убраны из календаря"
                    }) { Text("Убрать все") }
                }
            }

            Section("Импорт из календаря") {
                Text(
                    "Файл .ics из другого календаря (Google, Apple, Samsung…) — события добавятся в локальный «Календарь Ритма» с напоминанием за 15 минут. Повторяющиеся события переносятся как первое; до 1000 событий.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(onClick = { icsLauncher.launch(arrayOf("text/calendar", "text/*", "*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Выбрать файл .ics")
                }
            }

            Section("Дорога к событиям") { RouteSettings() }

            Section("Уведомления") {
                val ns = remember { app.calstats.Notify.Settings(ctx) }
                OutlinedButton(
                    onClick = { vm.push(app.calstats.Screen.NotifCenter) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Центр уведомлений и проверка разрешений") }
                var morning by remember { mutableStateOf(ns.morning) }
                var mTime by remember { mutableStateOf(ns.morningTime) }
                var evening by remember { mutableStateOf(ns.evening) }
                var eTime by remember { mutableStateOf(ns.eveningTime) }
                var events by remember { mutableStateOf(ns.events) }
                var weekly by remember { mutableStateOf(ns.weekly) }
                var before by remember { mutableStateOf(ns.before) }
                fun apply() { app.calstats.Notify.scheduleAll(ctx) }
                @Composable
                fun Toggle(title: String, sub: String, on: Boolean, set: (Boolean) -> Unit) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(title)
                            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = on, onCheckedChange = {
                            set(it)
                            apply()
                            if (it && !DrinkReminder.canNotify(ctx) && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        })
                    }
                }
                Toggle("Утренняя сводка", "События дня, задачи, платежи, долги, документы, привычки", morning) { morning = it; ns.morning = it }
                if (morning) OutlinedButton(onClick = {
                    TimePickerDialog(ctx, { _, h, m -> mTime = LocalTime.of(h, m); ns.morningTime = mTime; apply() }, mTime.hour, mTime.minute, true).show()
                }, modifier = Modifier.fillMaxWidth()) { Text("Утром в " + Fmt.time(mTime)) }
                Toggle("Напоминать о событиях", "Перед началом каждого события календаря", events) { events = it; ns.events = it }
                if (events) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(5, 10, 15, 30, 60).forEach { m ->
                            FilterChip(selected = before == m, onClick = { before = m; ns.before = m; apply() }, label = { Text(if (m < 60) "за $m мин" else "за 1 ч") })
                        }
                    }
                }
                Toggle("Вечерний итог", "Неотмеченные привычки, задачи и платежи на завтра", evening) { evening = it; ns.evening = it }
                if (evening) OutlinedButton(onClick = {
                    TimePickerDialog(ctx, { _, h, m -> eTime = LocalTime.of(h, m); ns.eveningTime = eTime; apply() }, eTime.hour, eTime.minute, true).show()
                }, modifier = Modifier.fillMaxWidth()) { Text("Вечером в " + Fmt.time(eTime)) }
                Toggle("Итог недели", "В воскресенье в 19:00: события, задачи, траты, привычки", weekly) { weekly = it; ns.weekly = it }
                TextButton(onClick = { app.calstats.Notify.handle(ctx, android.content.Intent(app.calstats.Notify.ACTION_MORNING).putExtra("force", true)) }) { Text("Показать утреннюю сводку сейчас") }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !app.calstats.Notify.exactAllowed(ctx)) {
                    Text(
                        "Точные напоминания отключены: Android может доставить уведомление с задержкой (иногда на следующий день).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Button(onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName)),
                            )
                        }
                    }) { Text("Разрешить точные напоминания") }
                }
                Text(
                    "Если события дублируются с календарём Samsung или Google, выключите напоминания там или здесь.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section("Учёт алкоголя") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ежедневный вопрос «Пили вчера?»")
                        Text(
                            "Уведомление с кнопками «Не пил» и «Пил» — отвечать можно не открывая приложение.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = vm.reminderEnabled, onCheckedChange = {
                        vm.changeReminderEnabled(it)
                        if (it && !DrinkReminder.canNotify(ctx) && Build.VERSION.SDK_INT >= 33) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    })
                }
                if (vm.reminderEnabled) {
                    OutlinedButton(
                        onClick = {
                            TimePickerDialog(ctx, { _, h, m -> vm.changeReminderTime(LocalTime.of(h, m)) },
                                vm.reminderTime.hour, vm.reminderTime.minute, true).show()
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Время напоминания: " + Fmt.time(vm.reminderTime)) }
                    if (!notifAllowed) {
                        Text(
                            "Уведомления для приложения выключены.",
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Button(
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                else ctx.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)),
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Разрешить уведомления") }
                    }
                    TextButton(onClick = { vm.testReminder() }) { Text("Показать уведомление сейчас") }
                    Text(
                        "На Samsung, если вопрос не приходит: Настройки → Приложения → Зелёный ритм → " +
                            "Батарея → «Без ограничений».",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Section("Какие календари считать") {
                if (vm.calendars.isEmpty()) {
                    Text("Календари не найдены. Проверьте, что на телефоне добавлен аккаунт Google.")
                }
                vm.calendars.forEach { c ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = c.key !in vm.data.excludedCalendars,
                            onCheckedChange = { vm.setCalendarIncluded(c, it) },
                        )
                        ColorDot(c.color)
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            Text(c.name)
                            Text(
                                c.accountName,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Section("Подсчёт") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Учитывать будущие события")
                        Text(
                            "Если выключено, считаются только прошедшие события (до текущего момента).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = vm.data.includeFuture, onCheckedChange = { vm.setIncludeFuture(it) })
                }
                Text(
                    "Дни — сколько разных дней было хотя бы одно событие направления. " +
                        "Часы считаются по событиям со временем; события «весь день» дают дни, но не часы.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Section("Резервная копия") {
                Text(
                    "В копию попадает всё: направления и цвета, все модули (задачи, финансы, долги, здоровье, привычки, " +
                        "документы, карты, покупки, цели, дневник, авто, питомцы), банковские карты, ключи чата, настройки, " +
                        "аккаунт (почта, имя, телефон), а также фото документов, карт, вложения и аватар. Один файл .zip. " +
                        "Архив всегда шифруется паролем (AES-256); без пароля копия не создаётся. Токены Telegram, GitHub и облачной сессии в копию не попадают. " +
                        "События остаются в Google Календаре.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Пароль резервной копии: " + if (backupPassSet) "задан" else "не задан", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Нужен для ручных и автоматических копий; хранится на телефоне в Android Keystore. Забыли — старые копии не открыть.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { askBackupPass = true }) { Text(if (backupPassSet) "Изменить" else "Задать") }
                }
                Button(
                    onClick = {
                        if (backupPassSet) { exportPass = null; exportLauncher.launch(vm.backupFileName()) }
                        else askExport = true
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Сохранить копию…") }
                Text(
                    "В окне выбора слева в меню будут «Google Диск» и «Яндекс Диск» (если приложения установлены) — выберите нужную папку там.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = { importLauncher.launch(arrayOf("application/zip", "application/json", "text/plain", "application/octet-stream")) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Восстановить из копии (.zip или старый .json)") }
                HorizontalDivider()
                Text("Автокопия раз в день", style = MaterialTheme.typography.titleSmall)
                val folder = vm.backupFolder
                if (folder == null) {
                    Text(
                        "Выберите папку — приложение будет само сохранять туда зашифрованную копию раз в сутки и хранить последние ${app.calstats.Backup.KEEP}. " +
                            "Работает с Яндекс Диском, памятью телефона и картой памяти. Google Диск постоянный доступ к папке не даёт — " +
                            "для него сохраняйте копию кнопкой выше.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(onClick = { if (backupPassSet) folderLauncher.launch(null) else askBackupPass = true }, modifier = Modifier.fillMaxWidth()) { Text("Выбрать папку для автокопии") }
                } else {
                    val last = vm.backupLast
                    Text(
                        "Папка: $folder\n" + (if (last > 0) "Последняя копия: " + java.time.Instant.ofEpochMilli(last).atZone(java.time.ZoneId.systemDefault())
                            .format(java.time.format.DateTimeFormatter.ofPattern("d MMM, HH:mm", java.util.Locale.forLanguageTag("ru"))) else "Копий ещё не было") +
                            (vm.backupError?.let { "\nОшибка: $it" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { if (backupPassSet) vm.backupToFolder(silent = false) else askBackupPass = true },
                            modifier = Modifier.weight(1f),
                        ) { Text("Сейчас") }
                        OutlinedButton(
                            onClick = { if (backupPassSet) folderLauncher.launch(null) else askBackupPass = true },
                            modifier = Modifier.weight(1f),
                        ) { Text("Сменить") }
                        TextButton(onClick = { vm.setBackupFolder(null) }) { Text("Откл.") }
                    }
                }
                HorizontalDivider()
                Text("Зашифрованная копия в облаке", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Сервер хранит только шифртекст. В копию входят все модули, настройки, банковские карты, ключи чата и аккаунт (почта, имя, телефон). " +
                        "Фото и файлы попадают в облако через облачную синхронизацию — для этого включите облачное хранение. " +
                        "На новом телефоне войдите в аккаунт, откройте этот раздел и нажмите «Восстановить из облака».",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!cloudLogged) {
                    Text("Сейчас вы не вошли в аккаунт zritm.ru — облачная копия недоступна.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                } else if (!cloudIsCloud) {
                    Text("Облачное хранение выключено — фото и файлы в облако не уходят. Включите его в настройках аккаунта.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Обновлять автоматически", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "После изменений (карты, задачи, настройки) копия в облаке обновляется сама. Пароль копии должен быть задан.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    androidx.compose.material3.Switch(checked = vaultAuto, onCheckedChange = { on ->
                        if (vm.setCloudVault(on)) vaultTick++
                    })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.cloudVaultSync(manual = true) }, modifier = Modifier.weight(1f)) {
                        Text("Сохранить в облако")
                    }
                    OutlinedButton(onClick = { cloudRestoreAsk = true }, modifier = Modifier.weight(1f)) {
                        Text("Восстановить из облака")
                    }
                }
                HorizontalDivider()
                Text(
                    "Выгрузка всех событий с направлениями в таблицу (открывается в Excel и Google Таблицах):",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { csvLauncher.launch(vm.csvFileName()) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Выгрузить события в CSV")
                }
            }
            Section("Категории") {
                var showWardrobeCats by remember { mutableStateOf(false) }
                var showCarNames by remember { mutableStateOf(false) }
                var showPetTypes by remember { mutableStateOf(false) }
                var showDocBookTypes by remember { mutableStateOf(false) }
                var showOtherLists by remember { mutableStateOf(false) }
                var showIconsInCats by remember { mutableStateOf(false) }
                Text(
                    "Настройки категорий по модулям: финансы, гардероб, авто, питомцы и другие списки.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { vm.push(app.calstats.Screen.FinanceCategories) }) {
                    Text("Категории финансов →")
                }
                OutlinedButton(onClick = { showWardrobeCats = true }) { Text("Категории гардероба →") }
                if (showWardrobeCats) WardrobeCategoriesDialog(vm) { showWardrobeCats = false }
                OutlinedButton(onClick = { showCarNames = true }) { Text("Категории Авто →") }
                if (showCarNames) CarEventNamesDialog(vm) { showCarNames = false }
                OutlinedButton(onClick = { showPetTypes = true }) { Text("Категории питомцев →") }
                if (showPetTypes) PetEventTypesDialog(vm) { showPetTypes = false }
                OutlinedButton(onClick = { showDocBookTypes = true }) { Text("Типы документов и книг →") }
                if (showDocBookTypes) DocBookTypesDialog(vm) { showDocBookTypes = false }
                OutlinedButton(onClick = { showOtherLists = true }) { Text("Другие списки →") }
                if (showOtherLists) OtherCategoryListsDialog(vm) { showOtherLists = false }
                OutlinedButton(onClick = { showIconsInCats = true }) { Text("Значки →") }
                if (showIconsInCats) IconManagerDialog(vm) { showIconsInCats = false }
            }
            Section("Значки") {
                var showIcons by remember { mutableStateOf(false) }
                Text("Общая база значков для всех категорий: все доступные иконки, поиск, скрытие и возврат.", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { showIcons = true }) { Text("Все значки →") }
                if (showIcons) IconManagerDialog(vm) { showIcons = false }
            }
            Section("Журнал ошибок") {
                var crash by remember { mutableStateOf(app.calstats.CrashLog.read(ctx)) }
                val crashText = crash
                if (crashText == null) {
                    Text("Ошибок не зафиксировано. Если приложение аварийно закроется, здесь появится версия, модель телефона, последний экран и стек ошибки.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Text(crashText.lines().take(14).joinToString("\n"), style = MaterialTheme.typography.labelSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            (ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager)
                                .setPrimaryClip(android.content.ClipData.newPlainText("crash", crashText))
                        }) { Text("Скопировать") }
                        TextButton(onClick = { app.calstats.CrashLog.clear(ctx); crash = null }) { Text("Очистить") }
                    }
                }
            }
            Section("Доступность и производительность") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Уменьшить анимации", style = MaterialTheme.typography.bodyMedium)
                        Text("Переходы между разделами будут мгновенными — полезно при чувствительности к движению и на слабых телефонах.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = vm.reduceMotion, onCheckedChange = { vm.changeReduceMotion(it) })
                }
                Text("Плитки Главной теперь озвучиваются со своим значением: название, число, подпись.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Section("Права на уровне модулей") {
                var show by remember { mutableStateOf(false) }
                Text("Кому открыть доступ: выберите раздел, номер телефона и роль. Права хранятся на сервере.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { show = true }) { Text("Открыть права разделов") }
                if (show) ModuleAccessDialog(vm) { show = false }
            }
            Spacer(Modifier.height(24.dp))
          }
        }
    }

    pendingRestore?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text("Восстановить данные из копии?") },
            text = { Text("Все модули, настройки, фото и файлы, банковские карты и ключи чата будут заменены данными из копии. Аккаунт (почта, имя, телефон) восстановится для входа, но пароль/токен в копию не входят — на новом телефоне нужно будет войти заново. После восстановления перезапустите приложение.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    vm.importBackup(uri) { pendingPassRestore = uri }
                }) { Text("Восстановить") }
            },
            dismissButton = { TextButton(onClick = { pendingRestore = null }) { Text("Отмена") } },
        )
    }

    // Копия с паролем: спросим его только если архив действительно защищён
    pendingPassRestore?.let { uri ->
        var pass by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pendingPassRestore = null },
            title = { Text("Копия защищена паролем") },
            text = {
                Column {
                    Text("Введите пароль, который задали при сохранении копии.")
                    OutlinedTextField(
                        pass, { pass = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Пароль") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = pass
                    pendingPassRestore = null
                    vm.importBackup(uri, p) { pendingPassRestore = uri }
                }) { Text("Восстановить") }
            },
            dismissButton = { TextButton(onClick = { pendingPassRestore = null }) { Text("Отмена") } },
        )
    }

    if (askBackupPass) {
        var p1 by remember { mutableStateOf("") }
        var p2 by remember { mutableStateOf("") }
        var perr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { askBackupPass = false },
            title = { Text(if (backupPassSet) "Изменить пароль копии" else "Пароль резервной копии") },
            text = {
                Column {
                    Text(
                        "Все резервные копии — ручные и автоматические — шифруются этим паролем. " +
                            "Он хранится на телефоне в Android Keystore; на новом телефоне введите его при восстановлении. " +
                            "Если забыть пароль, старые копии открыть нельзя.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (backupPassSet) Text(
                        "Старые копии остаются со старым паролем; новый пароль применяется к новым копиям.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    OutlinedTextField(
                        p1, { p1 = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        label = { Text("Пароль (не короче 8 символов)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    OutlinedTextField(
                        p2, { p2 = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Повторите пароль") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    perr?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    perr = null
                    when {
                        p1.length < 8 -> perr = "Пароль — не короче 8 символов"
                        p1 != p2 -> perr = "Пароли не совпадают"
                        else -> {
                            app.calstats.Backup.setBackupPass(ctx, p1)
                            passTick++
                            askBackupPass = false
                            vm.onBackupPasswordChanged()
                        }
                    }
                }) { Text("Сохранить пароль") }
            },
            dismissButton = { TextButton(onClick = { askBackupPass = false }) { Text("Отмена") } },
        )
    }

    if (askExport) {
        var p1 by remember { mutableStateOf("") }
        var p2 by remember { mutableStateOf("") }
        var perr by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { askExport = false },
            title = { Text("Пароль резервной копии") },
            text = {
                Column {
                    Text(
                        "Без пароля резервная копия не создаётся: архив шифруется AES-256, и его можно хранить в облаке или отправить по почте. " +
                            "Пароль сохранится на телефоне — он же будет использоваться для автокопий.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        p1, { p1 = it }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        label = { Text("Пароль (не короче 8 символов)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    OutlinedTextField(
                        p2, { p2 = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Повторите пароль") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    perr?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    perr = null
                    when {
                        p1.length < 8 -> perr = "Пароль — не короче 8 символов"
                        p1 != p2 -> perr = "Пароли не совпадают"
                        else -> {
                            askExport = false
                            app.calstats.Backup.setBackupPass(ctx, p1)
                            passTick++
                            exportPass = null
                            vm.onBackupPasswordChanged()
                            exportLauncher.launch(vm.backupFileName())
                        }
                    }
                }) { Text("Сохранить и продолжить") }
            },
            dismissButton = { TextButton(onClick = { askExport = false }) { Text("Отмена") } },
        )
    }

    if (cloudRestoreAsk) {
        var pass by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { cloudRestoreAsk = false },
            title = { Text("Восстановить из облака") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Введите пароль резервной копии, который задали на старом телефоне. " +
                            "Сервер пришлёт зашифрованную копию, приложение расшифрует её на этом телефоне. " +
                            "Текущие данные на этом телефоне будут заменены. Фото и файлы подгрузятся из облачной синхронизации; " +
                            "банковские карты, ключи чата и настройки — из этой копии.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(
                        pass, { pass = it }, modifier = Modifier.fillMaxWidth(),
                        label = { Text("Пароль резервной копии") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    if (pass.length < 8) {
                        err = "Пароль — не короче 8 символов"
                    } else {
                        cloudRestoreAsk = false
                        vm.restoreCloudBackup(pass) { vaultTick++ }
                    }
                }) { Text("Восстановить") }
            },
            dismissButton = { TextButton(onClick = { cloudRestoreAsk = false }) { Text("Отмена") } },
        )
    }
}

private val SETTINGS_TABS = listOf("Профиль", "Общие", "Уведомления", "Календарь", "Копии", "Категории")
private val SECTION_TAB = mapOf(
    "Модули" to 1, "Защита" to 1, "Корзина" to 1, "Синхронизация с Google" to 3, "Какие календари считать" to 3, "Подсчёт" to 3,
    "Даты из модулей в календаре" to 3, "Уведомления" to 2, "Учёт алкоголя" to 2, "Резервная копия" to 4, "Направления и цвета" to 3, "Корзина событий" to 3,
    "Импорт из календаря" to 3,
    "Дорога к событиям" to 3,
    "Категории" to 5,
    "Журнал ошибок" to 1,
    "Доступность и производительность" to 1,
    "Права на уровне модулей" to 1,
)
private val LocalSettingsTab = androidx.compose.runtime.compositionLocalOf { 0 }

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    if ((SECTION_TAB[title] ?: 1) != LocalSettingsTab.current) return
    Card(Modifier.fillMaxWidth(), colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}


@androidx.compose.runtime.Composable
private fun LockSettings(vm: MainViewModel) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var setPin by remember { mutableStateOf(false) }
    var confirmOff by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) } // перечитать настройки после изменения
    val on = vm.appLockOn
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("Пароль на вход", style = MaterialTheme.typography.bodyLarge)
            Text(if (on) "Включён · ${app.calstats.AppLock.pinLength(ctx)} цифр" else "4–6 цифр, хранится только в зашифрованном виде",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = on, onCheckedChange = { if (it) setPin = true else confirmOff = true })
    }
    if (on) {
        key(tick) {
            if (app.calstats.AppLock.bioAvailable(ctx)) Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Вход по отпечатку или лицу", style = MaterialTheme.typography.bodyLarge)
                    Text("Пароль остаётся запасным способом", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = app.calstats.AppLock.bio(ctx), onCheckedChange = { v ->
                    if (v) bioPrompt(ctx, "Включить вход по отпечатку", false) { app.calstats.AppLock.setBio(ctx, true); tick++ }
                    else { app.calstats.AppLock.setBio(ctx, false); tick++ }
                })
            } else Text("Отпечаток не настроен в телефоне — добавьте его в настройках Android, чтобы входить без пароля.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Что защищать", style = MaterialTheme.typography.labelLarge)
            app.calstats.AppLock.Scope.entries.forEach { s ->
                Row(Modifier.fillMaxWidth().clickable { app.calstats.AppLock.setScope(ctx, s); tick++ }, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.RadioButton(app.calstats.AppLock.scope(ctx) == s, { app.calstats.AppLock.setScope(ctx, s); tick++ })
                    Text(s.title, style = MaterialTheme.typography.bodyMedium)
                }
            }
            Text("Спрашивать снова, если приложение было свёрнуто", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                app.calstats.AppLock.TIMEOUTS.forEach { (m, label) ->
                    androidx.compose.material3.FilterChip(selected = app.calstats.AppLock.timeout(ctx) == m,
                        onClick = { app.calstats.AppLock.setTimeout(ctx, m); tick++ }, label = { Text(label) })
                }
            }
            OutlinedButton(onClick = { setPin = true }) { Text("Сменить пароль") }
        }
    }
    if (setPin) SetPinDialog(onDismiss = { setPin = false }) { pin ->
        app.calstats.AppLock.setPin(ctx, pin)
        setPin = false
        vm.appLockOn = true; vm.appLocked = false
        (ctx as? android.app.Activity)?.let { if (android.os.Build.VERSION.SDK_INT >= 33) it.setRecentsScreenshotEnabled(false) }
        vm.message = if (app.calstats.AppLock.bioAvailable(ctx) && !app.calstats.AppLock.bio(ctx)) "Пароль установлен. Можно включить вход по отпечатку" else "Пароль установлен"
        tick++
    }
    if (confirmOff) AlertDialog(
        onDismissRequest = { confirmOff = false },
        title = { Text("Отключить пароль?") },
        text = { Text("Приложение будет открываться без пароля и отпечатка.") },
        confirmButton = {
            TextButton(onClick = {
                confirmOff = false
                // Отключить может только владелец: подтверждение отпечатком или паролем телефона
                val off = {
                    app.calstats.AppLock.disable(ctx); vm.appLockOn = false; vm.appLocked = false
                    (ctx as? android.app.Activity)?.let { if (android.os.Build.VERSION.SDK_INT >= 33) it.setRecentsScreenshotEnabled(true) }
                    vm.message = "Пароль отключён"
                }
                if (app.calstats.AppLock.deviceSecure(ctx) && android.os.Build.VERSION.SDK_INT >= 29) bioPrompt(ctx, "Отключить пароль", true) { off() } else off()
            }) { Text("Отключить") }
        },
        dismissButton = { TextButton(onClick = { confirmOff = false }) { Text("Отмена") } },
    )
    Text("Замки разделов", style = MaterialTheme.typography.labelLarge)
    app.calstats.ModuleLock.Mod.entries.forEach { mod -> ModuleLockRow(vm, mod) }
}

@Composable
private fun ModuleLockRow(vm: MainViewModel, mod: app.calstats.ModuleLock.Mod) {
    val ctx = LocalContext.current
    var has by remember(mod) { mutableStateOf(app.calstats.ModuleLock.has(ctx, mod)) }
    var setPin by remember(mod) { mutableStateOf(false) }
    var tick by remember(mod) { mutableStateOf(0) }
    val bioAvail = remember { app.calstats.AppLock.bioAvailable(ctx) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(mod.title, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (has) "Закрыт: пароль раздела" + (if (app.calstats.ModuleLock.bio(ctx, mod) && bioAvail) " и отпечаток" else "") else "Открыт",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = has, onCheckedChange = { v ->
            if (v) setPin = true
            else {
                val off = { app.calstats.ModuleLock.reset(ctx, mod); has = false }
                if (app.calstats.AppLock.deviceSecure(ctx) && android.os.Build.VERSION.SDK_INT >= 29) bioPrompt(ctx, "Выключить замок «${mod.title}»", true) { off() } else off()
            }
        })
    }
    if (has && bioAvail) {
        key(tick) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Открывать по отпечатку или лицу", style = MaterialTheme.typography.bodyLarge)
                    Text("Пароль раздела останется запасным", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(checked = app.calstats.ModuleLock.bio(ctx, mod), onCheckedChange = { b ->
                    if (b) bioPrompt(ctx, "Включить отпечаток", false) { app.calstats.ModuleLock.setBio(ctx, mod, true); tick++ }
                    else { app.calstats.ModuleLock.setBio(ctx, mod, false); tick++ }
                })
            }
        }
    }
    if (has) TextButton(onClick = { setPin = true }) { Text("Сменить пароль раздела") }
    if (setPin) SetPinDialog(onDismiss = { setPin = false }) { pin ->
        app.calstats.ModuleLock.set(ctx, mod, pin)
        setPin = false
        has = true
        vm.message = "Замок раздела «${mod.title}» включён"
    }
}

@Composable
private fun VacationDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var mode by remember { mutableStateOf("vacation") }
    var from by remember { mutableStateOf(vm.today) }
    var until by remember { mutableStateOf(vm.today.plusDays(7)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Отпуск или болезнь") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mode == "vacation", { mode = "vacation" }, label = { Text("🏖 Отпуск") })
                    FilterChip(mode == "sick", { mode = "sick" }, label = { Text("🤒 Болезнь") })
                }
                OutlinedButton(onClick = {
                    android.app.DatePickerDialog(
                        ctx,
                        { _, y, m, d -> from = java.time.LocalDate.of(y, m + 1, d); if (until.isBefore(from)) until = from },
                        from.year, from.monthValue - 1, from.dayOfMonth,
                    ).show()
                }) { Text("С " + app.calstats.Fmt.date(from)) }
                OutlinedButton(onClick = {
                    android.app.DatePickerDialog(
                        ctx,
                        { _, y, m, d -> until = java.time.LocalDate.of(y, m + 1, d) },
                        until.year, until.monthValue - 1, until.dayOfMonth,
                    ).show()
                }) { Text("По " + app.calstats.Fmt.date(until)) }
                Text(
                    "Привычки на паузе, утренние и вечерние напоминания не приходят. События и лекарства напоминаются как обычно.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (until.isBefore(from)) vm.message = "Дата «по» раньше даты «с»"
                else {
                    app.calstats.VacationMode.set(ctx, mode, from, until)
                    vm.message = "Режим включён по " + app.calstats.Fmt.date(until)
                    onDismiss()
                }
            }) { Text("Включить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun AutoRuleDialog(vm: MainViewModel, r: app.calstats.work.AutoRule, onDismiss: () -> Unit) {
    val exists = vm.work.autoRules.any { it.id == r.id }
    var name by remember { mutableStateOf(r.name) }
    var field by remember { mutableStateOf(r.matchField) }
    var value by remember { mutableStateOf(r.matchValue) }
    var action by remember { mutableStateOf(r.action) }
    var text by remember { mutableStateOf(r.actionText) }
    var enabled by remember { mutableStateOf(r.enabled) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Правило" else "Новое правило") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название правила") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(field == "category", { field = "category" }, label = { Text("Категория") })
                    FilterChip(field == "note", { field = "note" }, label = { Text("Описание") })
                }
                OutlinedTextField(
                    value, { value = it },
                    label = { Text(if (field == "category") "Категория содержит…" else "Описание содержит…") }, singleLine = true,
                )
                Text("Что сделать", style = MaterialTheme.typography.labelLarge)
                app.calstats.work.AUTO_RULE_ACTIONS.forEach { (k, title) ->
                    FilterChip(action == k, { action = k }, label = { Text(title) })
                }
                OutlinedTextField(text, { text = it }, label = { Text("Текст записи (по умолчанию — описание расхода)") })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Switch(enabled, { enabled = it })
                    Spacer(Modifier.width(8.dp))
                    Text("Включено", style = MaterialTheme.typography.bodyMedium)
                }
                if (exists) TextButton(onClick = {
                    vm.updateWork { w -> w.copy(autoRules = w.autoRules.filter { it.id != r.id }) }
                    onDismiss()
                }) { Text("Удалить правило", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = value.isNotBlank(), onClick = {
                vm.updateWork { w ->
                    val item = r.copy(
                        name = name.trim(), matchField = field, matchValue = value.trim(),
                        action = action, actionText = text.trim(), enabled = enabled,
                    )
                    if (w.autoRules.any { it.id == item.id }) w.copy(autoRules = w.autoRules.map { if (it.id == item.id) item else it })
                    else w.copy(autoRules = w.autoRules + item)
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun RouteSettings() {
    val ctx = LocalContext.current
    var home by remember { mutableStateOf(app.calstats.Routes.home(ctx)) }
    var mode by remember { mutableStateOf(app.calstats.Routes.mode(ctx)) }
    var buffer by remember { mutableStateOf(app.calstats.Routes.buffer(ctx)) }
    var mb by remember { mutableStateOf(app.calstats.Routes.mapboxCustom(ctx)) }
    var saved by remember { mutableStateOf(false) }
    Text(
        "Укажите, откуда вы обычно выезжаете. В карточке события с местом появится время в пути, расстояние и во сколько выехать. Для машины время считается через Mapbox с учётом пробок; если Mapbox недоступен — запасной бесплатный OpenStreetMap (OSRM) с настраиваемым запасом. Адреса находит Nominatim.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(home, { home = it }, label = { Text("Домашний адрес: город, улица, дом") }, singleLine = true)
    Text("Как поедете", style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        app.calstats.Routes.Mode.entries.forEach { m ->
            FilterChip(selected = mode == m, onClick = { mode = m }, label = { Text(m.title) })
        }
    }
    if (mode == app.calstats.Routes.Mode.CAR) {
        Text("Запас на пробки и остановки", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0 to "Без запаса", 20 to "+20%", 40 to "+40%").forEach { (v, label) ->
                FilterChip(selected = buffer == v, onClick = { buffer = v }, label = { Text(label) })
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = {
            val b = if (mode == app.calstats.Routes.Mode.CAR) buffer else 0
            app.calstats.Routes.saveHome(ctx, home, mode, b)
            app.calstats.Routes.saveMapbox(ctx, mb)
            saved = true
        }) { Text("Сохранить") }
        if (saved) Text("Сохранено — маршруты появятся в карточке события", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    OutlinedTextField(
        mb, { mb = it }, label = { Text("Ключ Mapbox для пробок (pk.…, необязательно)") }, singleLine = true,
    )
    Text(
        "Пусто — общий ключ приложения. Свой публичный ключ Mapbox можно вставить, чтобы лимит считался на ваш аккаунт. Ключ хранится только на телефоне.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text("Данные карт: © OpenStreetMap contributors, © Mapbox.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}
