package app.calstats

import android.os.Build
import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import app.calstats.ui.AppTheme
import app.calstats.ui.ColorsScreen
import app.calstats.ui.DirectionScreen
import app.calstats.ui.EditScreen
import app.calstats.ui.HomeScreen
import app.calstats.ui.IncomingDialog
import app.calstats.ui.IncomingFileDialog
import app.calstats.ui.PermissionScreen
import app.calstats.ui.SettingsScreen

class MainActivity : ComponentActivity() {
    companion object {
        /** Открыть модуль из уведомления. */
        const val EXTRA_TAB = "tab"
        const val EXTRA_QUICK = "quick"
    }

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashLog.install(this)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            val dark = app.calstats.ui.isDarkTheme(vm.themeMode)
            androidx.compose.runtime.LaunchedEffect(dark) {
                // Значки строки состояния — под выбранную тему, а не под системную.
                enableEdgeToEdge(
                    statusBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                    navigationBarStyle = if (dark) androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    else androidx.activity.SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
                )
            }
            AppTheme(vm.themeMode) {
                App(vm)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleShare(intent)
    }

    /** Записать на поднесённую NFC-метку URI действия. */
    private fun writeNfcTag(intent: Intent): Boolean {
        val payload = vm.nfcWritePayload ?: return false
        val tag: android.nfc.Tag? = intent.getParcelableExtra(android.nfc.NfcAdapter.EXTRA_TAG)
        if (tag == null) return false
        val msg = android.nfc.NdefMessage(android.nfc.NdefRecord.createUri(payload))
        val ndef = android.nfc.tech.Ndef.get(tag)
        if (ndef != null) {
            runCatching { ndef.connect(); ndef.writeNdefMessage(msg) }
                .onSuccess { vm.message = "Метка записана"; vm.nfcWritePayload = null }
                .onFailure { vm.message = "Не удалось записать метку: ${it.message}" }
            return true
        }
        val fmt = android.nfc.tech.NdefFormatable.get(tag)
        if (fmt != null) {
            runCatching { fmt.connect(); fmt.format(msg) }
                .onSuccess { vm.message = "Метка записана"; vm.nfcWritePayload = null }
                .onFailure { vm.message = "Не удалось записать метку: ${it.message}" }
            return true
        }
        vm.message = "Эта метка не поддерживает запись NDEF"
        return true
    }

    private fun ndefText(intent: Intent): String? {
        val msgs = intent.getParcelableArrayExtra(android.nfc.NfcAdapter.EXTRA_NDEF_MESSAGES) ?: return null
        val m = msgs.firstOrNull() as? android.nfc.NdefMessage ?: return null
        val rec = m.records.firstOrNull() ?: return null
        return runCatching { rec.toUri()?.toString() ?: String(rec.payload) }.getOrNull()
    }

    override fun onStart() {
        super.onStart()
        if (AppLock.shouldLock(this)) {
            vm.appLocked = true
            vm.quickInput = null; vm.checkIn = false
        }
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!AppLock.enabled(this))
    }

    override fun onStop() {
        super.onStop()
        AppLock.markBackground(this)
        // Документы снова закрываются, когда приложение уходит в фон (но не при выборе фото).
        if (!vm.keepDocsUnlocked) vm.docsUnlocked = false
    }

    override fun onResume() {
        super.onResume()
        vm.onResume()
    }

    /** Текст или ссылка из другого приложения (Samsung Notes, Keep, Яндекс, браузер, маркетплейс). */
    private fun handleShare(intent: Intent?) {
        // NFC-метка: запись (если включён режим записи) или выполнение действия с метки
        val nfcAction = intent?.action
        if (nfcAction == android.nfc.NfcAdapter.ACTION_TAG_DISCOVERED ||
            nfcAction == android.nfc.NfcAdapter.ACTION_NDEF_DISCOVERED ||
            nfcAction == android.nfc.NfcAdapter.ACTION_TECH_DISCOVERED
        ) {
            if (writeNfcTag(intent)) return
            val raw = intent.data?.toString() ?: ndefText(intent)
            if (raw != null) { vm.handleNfc(raw); return }
        }
        // Файл карты .pkpass: «Открыть с помощью» или «Поделиться»
        val stream = intent?.data ?: (if (intent?.action == Intent.ACTION_SEND) intent.getParcelableExtra<android.net.Uri>(Intent.EXTRA_STREAM) else null)
        // Электронная книга: «Открыть с помощью → Зелёный ритм»
        val t = intent?.type.orEmpty()
        val path = stream?.toString()?.lowercase().orEmpty()
        if (stream != null && (t == "application/epub+zip" || t.contains("fictionbook") || t.contains("fb2") || path.endsWith(".epub") || path.endsWith(".fb2") || path.endsWith(".fb2.zip"))) {
            intent?.data = null
            vm.stack.clear(); vm.stack.add(Screen.Main)
            if (!vm.isEnabled(Tab.READING)) vm.setModuleEnabled(Tab.READING, true)
            vm.tab = Tab.READING
            app.calstats.ui.importEbook(this, vm, stream, t.ifBlank { null })
            return
        }
        if (stream != null && (intent?.type?.contains("pkpass") == true || stream.toString().endsWith(".pkpass", true) || intent?.action == Intent.ACTION_VIEW)) {
            app.calstats.ui.importPkpass(this, stream)?.let { c ->
                vm.pendingCard = c
                vm.tab = Tab.CARDS
                if (!vm.isEnabled(Tab.CARDS)) vm.setModuleEnabled(Tab.CARDS, true)
                return
            }
        }
        if (stream != null && intent?.action == Intent.ACTION_SEND && (t.startsWith("image/") || t == "application/pdf")) {
            if (vm.acceptSharedFile(this, stream, t)) return
        }
        intent?.getStringExtra(EXTRA_QUICK)?.let { q ->
            intent.removeExtra(EXTRA_QUICK)
            vm.stack.clear(); vm.stack.add(Screen.Main)
            if (q.startsWith("note:")) {
                vm.tab = Tab.NOTES; vm.push(Screen.NoteEdit(q.removePrefix("note:")))
                return
            }
            if (q.startsWith("card:")) {
                vm.tab = Tab.CARDS; vm.showCardId = q.removePrefix("card:")
                return
            }
            when (q) {
                "voice" -> vm.quickInput = true
                "text" -> vm.quickInput = false
                "checkin" -> { vm.checkInFocus = null; vm.checkIn = true }
                "checkin_habits" -> { vm.checkInFocus = "habits"; vm.checkIn = true }
                "checkin_work" -> { vm.checkInFocus = "work"; vm.checkIn = true }
                "checkin_spend" -> { vm.checkInFocus = "spend"; vm.checkIn = true }
                "settings" -> vm.push(Screen.Settings())
                "feedback" -> vm.push(Screen.Feedback())
                "inbox" -> vm.push(Screen.Feedback(news = true))
                "morning" -> vm.morning = true
                "water" -> vm.message = "✓ " + vm.applySmart(app.calstats.work.SmartInput.Result(app.calstats.work.SmartInput.Kind.WATER, "250 мл", ml = 250))
                "meters" -> {
                    if (!vm.isEnabled(Tab.HOME_UTIL)) vm.setModuleEnabled(Tab.HOME_UTIL, true)
                    vm.tab = Tab.HOME_UTIL
                    val month = vm.today.toString().take(7)
                    vm.quickMeterId = vm.work.meters.firstOrNull { m ->
                        vm.work.meterReadings.none { it.meterId == m.id && it.date.startsWith(month) }
                    }?.id ?: vm.work.meters.firstOrNull()?.id
                }
                "cashback" -> { vm.subViews["cards"] = "CASHBACK"; vm.tab = Tab.CARDS }
                "cards" -> { if (!vm.isEnabled(Tab.CARDS)) vm.setModuleEnabled(Tab.CARDS, true); vm.tab = Tab.CARDS }
            }
            return
        }
        intent?.getStringExtra(EXTRA_TAB)?.let { t ->
            Tab.entries.firstOrNull { it.name == t }?.takeIf { vm.isEnabled(it) }?.let { vm.stack.clear(); vm.stack.add(Screen.Main); vm.tab = it }
        }
        if (intent?.action != Intent.ACTION_SEND) return
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { it.isNotBlank() } ?: return
        val pkg = referrer?.host.orEmpty()
        val source = when {
            pkg.contains("samsung.android.app.notes") -> "Samsung Notes"
            pkg.contains("google.android.keep") -> "Google Keep"
            pkg.contains("yandex") -> "Яндекс"
            pkg.contains("ozon") -> "Ozon"
            pkg.contains("wildberries") -> "Wildberries"
            else -> "Другое приложение"
        }
        // Трек-номер из приложения магазина или службы доставки → сразу в «Посылки»
        val track = Parcels.findTrack(text)
        if (track != null && Regex("(?iu)трек|отслеж|посылк|заказ|отправлени|track|cdek|сдэк|почт").containsMatchIn(text)) {
            val carrier = Parcels.CARRIERS.firstOrNull { text.contains(it, true) } ?: Parcels.guessCarrier(track)
            Parcels.upsert(this, Parcel(System.currentTimeMillis().toString(36), text.lineSequence().first().take(60), track, carrier))
            if (!vm.isEnabled(Tab.PARCELS)) vm.setModuleEnabled(Tab.PARCELS, true)
            vm.stack.clear(); vm.stack.add(Screen.Main); vm.tab = Tab.PARCELS
            vm.message = "📦 Посылка добавлена: $track"
            return
        }
        vm.incoming = SharedText(text, intent.getStringExtra(Intent.EXTRA_SUBJECT), source)
    }
}

@Composable
fun App(vm: MainViewModel) {
    val snackbar = remember { SnackbarHostState() }
    val msg = vm.message
    LaunchedEffect(msg) {
        if (msg != null) {
            snackbar.showSnackbar(msg)
            vm.message = null
        }
    }
    // NFC: пока идёт запись — перехватываем метки в приложении
    val nfcCtx = LocalContext.current
    LaunchedEffect(vm.nfcWritePayload) {
        val act = nfcCtx as? Activity ?: return@LaunchedEffect
        setNfcWriteMode(act, vm.nfcWritePayload != null)
    }
    val undo = vm.undo
    LaunchedEffect(undo) {
        if (undo != null) {
            val r = snackbar.showSnackbar("Удалено: ${undo.label}", actionLabel = "Отменить", duration = androidx.compose.material3.SnackbarDuration.Long)
            if (r == androidx.compose.material3.SnackbarResult.ActionPerformed) vm.undoDelete(undo)
            else if (vm.undo == undo) vm.undo = null
        }
    }

    if (!vm.hasPermission) {
        PermissionScreen(onGranted = { vm.onResume() })
        return
    }
    val lockCtx = LocalContext.current
    if (vm.appLocked && vm.appLockOn && AppLock.covers(lockCtx, vm.tab)) {
        app.calstats.ui.LockScreen(onUnlock = { vm.appLocked = false; vm.appLockOn = AppLock.enabled(lockCtx) })
        return
    }
    // Регистрация обязательна (данные по умолчанию остаются только на телефоне)
    val logged = remember(vm.cloudVer) { Cloud.loggedIn(lockCtx) }
    if (!logged && !vm.regSkipped) {
        app.calstats.ui.RegisterGate(vm)
        return
    }
    if (vm.onboarding) {
        app.calstats.ui.OnboardingScreen(vm)
        return
    }
    if (vm.thanksOpen) app.calstats.ui.ThanksDialog(vm) { vm.thanksOpen = false }
    vm.newsShow?.let { n ->
        // «Благодарность» администратор отправляет вручную — окно с номером и кнопкой «Я отправил»
        if (n.kind == "thanks") app.calstats.ui.ThanksDialog(vm, news = n) { vm.newsRead(n) }
        else app.calstats.ui.NewsDialog(n, onRead = { vm.newsRead(n) }, onAll = { vm.newsRead(n); vm.push(Screen.Feedback(news = true)) })
    }
    if (logged && vm.newsShow == null) app.calstats.ui.TelegramOffer(vm)

    // «Назад»: закрыть экран → вернуться к предыдущему модулю/виду → выйти двойным нажатием.
    val activity = LocalContext.current as? Activity
    var lastBack by remember { mutableLongStateOf(0L) }
    BackHandler(enabled = true) {
        when {
            vm.stack.size > 1 -> vm.pop()
            vm.tab != app.calstats.Tab.HOME -> vm.returnHomeFromBack()
            System.currentTimeMillis() - lastBack < 2000 -> activity?.finish()
            else -> {
                lastBack = System.currentTimeMillis()
                Toast.makeText(activity, "Нажмите «назад» ещё раз, чтобы выйти", Toast.LENGTH_SHORT).show()
            }
        }
    }

    vm.incoming?.let { IncomingDialog(vm, it) }
    vm.incomingFile?.let { IncomingFileDialog(vm, it) }
    if (vm.quickEvent) app.calstats.ui.QuickEventDialog(vm)
    vm.quickInput?.let { app.calstats.ui.QuickInputSheet(vm, it) }
    app.calstats.ui.CloudConflictDialog(vm)
    vm.pendingTx?.let { t -> app.calstats.ui.TxSheet(vm, t) { vm.pendingTx = null } }
    if (vm.checkIn) app.calstats.ui.CheckInSheet(vm)
    if (vm.morning) app.calstats.ui.MorningSheet(vm)
    vm.focus?.let { app.calstats.ui.FocusDialog(vm, it) }
    if (!vm.whatsNewChecked && vm.stack.size == 1) app.calstats.ui.WhatsNewDialog(vm)

    // Позиция прокрутки экрана сохраняется при переходах вглубь и назад
    val screenSaver = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
    val currentScreen = vm.stack.last()
    screenSaver.SaveableStateProvider(currentScreen.toString()) {
    when (val screen = vm.stack.last()) {
        Screen.Main -> HomeScreen(vm, snackbar)
        is Screen.Direction -> DirectionScreen(vm, screen.key, snackbar)
        is Screen.Edit -> EditScreen(vm, screen, snackbar)
        Screen.Colors -> ColorsScreen(vm, snackbar)
        Screen.CalendarTrash -> app.calstats.ui.CalendarTrashScreen(vm, snackbar)
        is Screen.Settings -> SettingsScreen(vm, snackbar, startTab = screen.tab)
        Screen.NotifCenter -> app.calstats.ui.NotificationCenterScreen(vm, snackbar)
        Screen.HealthDiag -> app.calstats.ui.HealthDiagnosticsScreen(vm, snackbar)
        Screen.FinanceCategories -> app.calstats.ui.FinanceCategoriesScreen(vm, snackbar)
        Screen.AdminTools -> SettingsScreen(vm, snackbar, startTab = 6)
        is Screen.IssueDetail -> app.calstats.ui.IssueScreen(vm, screen.id, snackbar)
        Screen.People -> app.calstats.ui.PeopleScreen(vm, snackbar)
        Screen.SharedProjects -> app.calstats.ui.SharedProjectsScreen(vm, snackbar)
        is Screen.ProjectEdit -> app.calstats.ui.ProjectEditScreen(vm, screen.id, snackbar, screen.sharedDefault)
        is Screen.Book -> app.calstats.ui.BookScreen(vm, screen.id, snackbar)
        is Screen.ExpenseEdit -> app.calstats.ui.ExpenseScreen(vm, screen.bookId, screen.expenseId, snackbar)
        Screen.Modules -> app.calstats.ui.ModulesScreen(vm, snackbar)
        Screen.Search -> app.calstats.ui.SearchScreen(vm, snackbar)
        Screen.Trash -> app.calstats.ui.TrashScreen(vm, snackbar)
        is Screen.Reader -> app.calstats.ui.ReaderScreen(vm, screen.bookId)
        is Screen.NoteEdit -> app.calstats.ui.NoteEditScreen(vm, screen.id, snackbar)
        is Screen.WishListDetail -> app.calstats.ui.WishListScreen(vm, screen.id, snackbar)
        is Screen.Feedback -> app.calstats.ui.FeedbackScreen(vm, screen.news)
        is Screen.DocEdit -> app.calstats.ui.DocEditScreen(vm, screen.id, snackbar)
        Screen.Profile -> app.calstats.ui.ProfileScreen(vm, snackbar)
        Screen.About -> app.calstats.ui.AboutScreen(vm, snackbar)
    }
    }
}

/** Включить/выключить приём NFC-меток в приложении, пока идёт запись. */
fun setNfcWriteMode(activity: Activity, enabled: Boolean) {
    val adapter = runCatching { android.nfc.NfcAdapter.getDefaultAdapter(activity) }.getOrNull() ?: return
    if (!enabled) {
        runCatching { adapter.disableForegroundDispatch(activity) }
        return
    }
    val flags = if (Build.VERSION.SDK_INT >= 31) android.app.PendingIntent.FLAG_MUTABLE else 0
    val pi = android.app.PendingIntent.getActivity(
        activity, 0,
        Intent(activity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        flags or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
    )
    val tech = arrayOf(arrayOf(android.nfc.tech.Ndef::class.java.name, android.nfc.tech.NdefFormatable::class.java.name))
    val filters = arrayOf(
        android.content.IntentFilter(android.nfc.NfcAdapter.ACTION_TAG_DISCOVERED),
        android.content.IntentFilter(android.nfc.NfcAdapter.ACTION_TECH_DISCOVERED),
        android.content.IntentFilter(android.nfc.NfcAdapter.ACTION_NDEF_DISCOVERED).apply { addDataType("*/*") },
    )
    runCatching { adapter.enableForegroundDispatch(activity, pi, filters, tech) }
}
