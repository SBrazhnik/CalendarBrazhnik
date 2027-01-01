@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.calstats.ui

import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.AtRestFiles
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Tab
import app.calstats.work.Account
import app.calstats.work.AccountType
import app.calstats.work.BankImport
import app.calstats.work.FinCategory
import app.calstats.work.FinanceMath
import app.calstats.work.FinanceOps
import app.calstats.work.Goal
import app.calstats.work.PALETTE
import app.calstats.work.Recurring
import app.calstats.work.RepeatPeriod
import app.calstats.work.SplitMath
import app.calstats.work.Transaction
import app.calstats.work.TxType
import app.calstats.work.Workspace
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private val INCOME_C = Color(0xFF2E8B6B)
private val EXPENSE_C = Color(0xFFD9667A)
private val FIN_VIEWS = listOf("OVERVIEW" to "Обзор", "EXP" to "Расходы", "INC" to "Доходы", "ACCOUNTS" to "Счета", "BUDGETS" to "Бюджеты", "PAYMENTS" to "Платежи", "DEBTS" to "Долги", "GOALS" to "Цели")

private fun money(k: Long) = SplitMath.money(k)

internal enum class FinPeriod(val title: String) {
    DAY("День"), WEEK("Неделя"), MONTH("Месяц"), YEAR("Год"), CUSTOM("Период"),
}

internal data class FinRange(val mode: FinPeriod, val anchor: LocalDate, val from: LocalDate, val to: LocalDate) {
    val month: YearMonth get() = YearMonth.from(from)
    val label: String get() = when (mode) {
        FinPeriod.DAY -> Fmt.date(from)
        FinPeriod.WEEK -> Fmt.range(from, to)
        FinPeriod.MONTH -> Fmt.monthTitle(from)
        FinPeriod.YEAR -> from.year.toString()
        FinPeriod.CUSTOM -> Fmt.range(from, to)
    }
}

internal fun finRange(mode: FinPeriod, anchor: LocalDate, customFrom: LocalDate, customTo: LocalDate): FinRange = when (mode) {
    FinPeriod.DAY -> FinRange(mode, anchor, anchor, anchor)
    FinPeriod.WEEK -> {
        val from = anchor.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
        FinRange(mode, anchor, from, from.plusDays(6))
    }
    FinPeriod.MONTH -> {
        val ym = YearMonth.from(anchor)
        FinRange(mode, anchor, ym.atDay(1), ym.atEndOfMonth())
    }
    FinPeriod.YEAR -> FinRange(mode, anchor, LocalDate.of(anchor.year, 1, 1), LocalDate.of(anchor.year, 12, 31))
    FinPeriod.CUSTOM -> {
        val from = minOf(customFrom, customTo)
        val to = maxOf(customFrom, customTo)
        FinRange(mode, from, from, to)
    }
}

/** Переключатель периода финансов — вынесен отдельным composable для UI-проверок. */
@Composable
internal fun FinPeriodChips(selected: FinPeriod, onSelect: (FinPeriod) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        FinPeriod.entries.forEach { p ->
            FilterChip(selected = selected == p, onClick = { onSelect(p) }, label = { Text(p.title) })
        }
    }
}

private val FIN_OVERVIEW_LABELS = mapOf(
    "hero" to "Итог за период", "map" to "Карта денег", "bank" to "Входящие из банка",
    "salary" to "До зарплаты", "savings" to "Накопления и капитал", "capital" to "Капитал по месяцам",
    "debts" to "Долги", "trends" to "Тренды", "donut" to "Круг расходов", "bars" to "График расходов",
    "budgets" to "Бюджеты", "upcoming" to "Ближайшие платежи и подписки", "recent" to "Последние операции",
)

@Composable
private fun FinOverviewSettingsDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Блоки обзора финансов") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Галочка — показывать блок. Стрелки — изменить порядок. Итог за период всегда остаётся сверху.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                vm.finOverviewOrder.forEachIndexed { i, key ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(key !in vm.finOverviewHidden, { vm.toggleFinOverview(key) }, enabled = key != "hero")
                        Text(FIN_OVERVIEW_LABELS[key] ?: key, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        IconButton(enabled = key != "hero" && i > 0, onClick = { vm.moveFinOverview(key, -1) }) { Text("↑") }
                        IconButton(enabled = key != "hero" && i < vm.finOverviewOrder.lastIndex, onClick = { vm.moveFinOverview(key, 1) }) { Text("↓") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
}

/** Сколько уйдёт на регулярные расходы за ближайшие [days] дней. */
private fun forecastTotal(w: Workspace, today: LocalDate, days: Int): Long =
    w.recurrings.filter { it.active && it.type == TxType.EXPENSE }.sumOf { r ->
        r.amount * r.occurrences(today, today.plusDays(days - 1L)).size
    }

/** Ближайшие списания подписок за период: платёж и дата. */
private fun upcomingSubscriptions(w: Workspace, today: LocalDate, days: Int): List<Pair<Recurring, LocalDate>> =
    w.recurrings.filter { it.active && it.subscription && it.type == TxType.EXPENSE }
        .mapNotNull { r -> r.occurrences(today, today.plusDays(days - 1L)).firstOrNull()?.let { r to it } }
        .sortedBy { it.second }

/** Модуль «Финансы» — с замком раздела (пароль/отпечаток). */
@Composable
fun FinanceTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    ModuleLockGate(app.calstats.ModuleLock.Mod.FINANCE) { FinanceContent(vm, snackbar) }
}

@Composable
private fun FinanceContent(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        val cur = vm.work
        if (FinanceOps.ensureDefaults(cur) != cur) vm.updateWork { FinanceOps.ensureDefaults(it) }
        val keys = VECTOR_CAT_ICONS.map { it.key }.toSet()
        if (vm.work.finCategories.any { !it.vectorMapped || it.vector !in keys } ||
            vm.work.finCategories.groupBy { it.vector }.any { it.value.size > 1 }) {
            vm.updateWork { ws -> dedupeCategoryIcons(ws) }
        }
    }
    val w = vm.work
    var view by navView(vm, "fin", "OVERVIEW")
    var month by remember { mutableStateOf(YearMonth.now()) }
    var periodMode by rememberSaveable { mutableStateOf(FinPeriod.MONTH.name) }
    var anchorDate by remember { mutableStateOf(vm.today) }
    var customFrom by remember { mutableStateOf(vm.today.withDayOfMonth(1)) }
    var customTo by remember { mutableStateOf(vm.today.withDayOfMonth(vm.today.lengthOfMonth())) }
    val period = runCatching { FinPeriod.valueOf(periodMode) }.getOrDefault(FinPeriod.MONTH)
    val range = remember(period, anchorDate, customFrom, customTo) { finRange(period, anchorDate, customFrom, customTo) }
    var openBank by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }
    var showTransfers by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var finOverviewSettings by remember { mutableStateOf(false) }
    // Старое сохранённое «Операции» / «Расходы и доходы» → «Расходы»
    LaunchedEffect(view) {
        if (view == "TXS") view = "EXP"
        if (view == "MAP" || view == "CATS" || view == "SPLIT") view = "OVERVIEW"
    }
    var txSheet by remember { mutableStateOf<Transaction?>(null) }
    var accountDialog by remember { mutableStateOf<Account?>(null) }
    var menu by remember { mutableStateOf(false) }
    var banks by remember { mutableStateOf(false) }
    var importRows by remember { mutableStateOf<List<BankImport.Row>?>(null) }
    var debtDialog by remember { mutableStateOf<app.calstats.work.Debt?>(null) }
    var debtSheet by remember { mutableStateOf<String?>(null) }
    var partyDialog by remember { mutableStateOf<app.calstats.work.Counterparty?>(null) }

    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val rows: List<BankImport.Row>? = withContext(Dispatchers.IO) {
                try {
                    ctx.contentResolver.openInputStream(uri)?.use { s -> BankImport.parse(BankImport.decode(s.readBytes())) }
                } catch (e: Exception) {
                    null
                }
            }
            when {
                rows == null -> vm.message = "Не удалось прочитать файл"
                rows.isEmpty() -> vm.message = "В файле не найдено операций. Нужна таблица CSV с колонками «Дата» и «Сумма»."
                else -> importRows = rows
            }
        }
    }

    fun newTx(type: TxType = TxType.EXPENSE) {
        val acc = w.accounts.firstOrNull { !it.archived }
        if (acc == null) {
            accountDialog = Account(newId(), "Карта")
            vm.message = "Сначала добавьте счёт"
            return
        }
        txSheet = Transaction(newId(), type, 0, acc.id, date = vm.today.toString())
    }

    fun shiftPeriod(step: Long) {
        anchorDate = when (period) {
            FinPeriod.DAY -> anchorDate.plusDays(step)
            FinPeriod.WEEK -> anchorDate.plusWeeks(step)
            FinPeriod.MONTH -> YearMonth.from(anchorDate).plusMonths(step).atDay(1)
            FinPeriod.YEAR -> anchorDate.plusYears(step).withDayOfYear(1)
            FinPeriod.CUSTOM -> anchorDate
        }
    }

    if (banks) BanksScreen(vm, onImport = { banks = false; importer.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/octet-stream", "application/vnd.ms-excel")) }) { banks = false }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Финансы", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                actions = {
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_more), "Ещё") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("🏦 Банки: автоучёт операций") }, onClick = { menu = false; banks = true })
                            DropdownMenuItem(text = { Text("🧾 Сканировать QR-код чека") }, onClick = { menu = false; vm.scanReceipt(ctx) })
                            DropdownMenuItem(text = { Text("Импорт выписки банка (CSV)") }, onClick = {
                                menu = false
                                importer.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/octet-stream", "application/vnd.ms-excel"))
                            })
                            DropdownMenuItem(text = { Text("Новый счёт") }, onClick = {
                                menu = false
                                accountDialog = Account(newId(), "", color = PALETTE[w.accounts.size % PALETTE.size])
                            })
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (view == "DEBTS") {
                ExtendedFloatingActionButton(
                    onClick = { debtDialog = app.calstats.work.Debt(newId(), "", date = vm.today.toString()) },
                    icon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), null) }, text = { Text("Долг") },
                )
            } else {
                ExtendedFloatingActionButton(onClick = { newTx() }, icon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), null) }, text = { Text("Операция") })
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            // «Общие расходы» (чеки на компанию) — бывший модуль «Расходы», открывается как раздел Финансов
            SubTabs("fin", FIN_VIEWS, view, Modifier.padding(horizontal = 12.dp)) { view = it }
            if (view == "BUDGETS") {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { month = month.minusMonths(1) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_l), "Назад") }
                    Text(
                        Fmt.monthName(month.monthValue) + if (month.year != vm.today.year) " ${month.year}" else "",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    IconButton(onClick = { month = month.plusMonths(1) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_r), "Вперёд") }
                }
            } else if (view in listOf("OVERVIEW", "EXP", "INC")) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    FinPeriodChips(period) { p ->
                        if (p == FinPeriod.CUSTOM && period != FinPeriod.CUSTOM) {
                            val ym = YearMonth.from(anchorDate)
                            customFrom = ym.atDay(1)
                            customTo = ym.atEndOfMonth()
                        }
                        if (p != FinPeriod.CUSTOM && period == FinPeriod.CUSTOM) anchorDate = customFrom
                        periodMode = p.name
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        if (period != FinPeriod.CUSTOM) {
                            IconButton(onClick = { shiftPeriod(-1) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_l), "Назад") }
                        }
                        Text(
                            range.label, Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                        if (period != FinPeriod.CUSTOM) {
                            IconButton(onClick = { shiftPeriod(1) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_r), "Вперёд") }
                        }
                    }
                    if (period == FinPeriod.CUSTOM) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { pickDate(ctx, customFrom) { customFrom = it } }) { Text("С " + Fmt.date(customFrom)) }
                            OutlinedButton(onClick = { pickDate(ctx, customTo) { customTo = it } }) { Text("По " + Fmt.date(customTo)) }
                        }
                    }
                }
            }
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (w.accounts.none { !it.archived }) {
                    item { StartCard(vm) { accountDialog = it } }
                }
                when (view) {
                    "OVERVIEW" -> {
                        overview(vm, range, onTx = { txSheet = it }, onView = { view = it }, onCustomize = { finOverviewSettings = true })
                        item(key = "ai_finance") { AiAdviceCard(vm, "finance", "Спросить ИИ о финансах") }
                    }
                    "EXP", "INC" -> transactions(vm, range, view, showTransfers, { showTransfers = it }) { txSheet = it }
                    "DEBTS" -> debtsSection(vm, onDebt = { debtDialog = it }, onParty = { partyDialog = it }, onOpen = { debtSheet = it.id }, onAccount = { accountDialog = it })
                    "BUDGETS" -> budgets(vm, month)
                    "PAYMENTS" -> payments(vm)
                    "GOALS" -> goals(vm)
                    "ACCOUNTS" -> accounts(vm, openBank, { openBank = it }) { accountDialog = it }
                }
            }
        }
    }

    txSheet?.let { t -> TxSheet(vm, t) { txSheet = null } }
    debtDialog?.let { d -> DebtDialog(vm, d) { debtDialog = null } }
    LaunchedEffect(vm.openDebt) { vm.openDebt?.let { debtSheet = it; vm.openDebt = null } }
    LaunchedEffect(vm.newDebt) { if (vm.newDebt) { debtDialog = app.calstats.work.Debt(newId(), "", date = vm.today.toString()); vm.newDebt = false } }
    debtSheet?.let { id -> DebtSheet(vm, id, onEdit = { debtSheet = null; debtDialog = it }) { debtSheet = null } }
    partyDialog?.let { p -> PartyDialog(vm, p) { partyDialog = null } }
    if (vm.loanCalc) LoanSheet(vm) { vm.loanCalc = false }
    accountDialog?.let { a -> AccountDialog(vm, a) { accountDialog = null } }
    if (finOverviewSettings) FinOverviewSettingsDialog(vm) { finOverviewSettings = false }
    importRows?.let { rows -> ImportDialog(vm, rows) { importRows = null } }
}

@Composable
private fun StartCard(vm: MainViewModel, onAccount: (Account) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("С чего начать", style = MaterialTheme.typography.titleMedium)
            Text(
                "Добавьте счета — карту, наличные, накопительный. Потом записывайте траты кнопкой «Операция» " +
                    "или загрузите выписку банка: меню ⋮ → «Импорт выписки».",
                style = MaterialTheme.typography.bodyMedium,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(onClick = { onAccount(Account(newId(), "Карта", AccountType.CARD, color = PALETTE[0])) }) { Text("💳 Карта") }
                OutlinedButton(onClick = { onAccount(Account(newId(), "Наличные", AccountType.CASH, color = PALETTE[1])) }) { Text("💵 Наличные") }
                OutlinedButton(onClick = { onAccount(Account(newId(), "Кредитная карта", AccountType.CREDIT, color = PALETTE[2])) }) { Text("🧾 Кредитная карта") }
            }
        }
    }
}

// ======================= ОБЗОР =======================

private fun LazyListScope.overview(vm: MainViewModel, range: FinRange, onTx: (Transaction) -> Unit, onView: (String) -> Unit, onCustomize: () -> Unit) {
    val w = vm.work
    val txs = FinanceMath.inRange(w.transactions, range.from, range.to)
    val inc = FinanceMath.income(txs)
    val exp = FinanceMath.expense(txs)
    item(key = "ov_tools") {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Обзор · " + range.label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            TextButton(onClick = onCustomize) { Text("⚙ Настроить обзор") }
        }
    }
    val visible = vm.finOverviewOrder.filter { it == "hero" || it !in vm.finOverviewHidden }
    visible.forEach { key ->
        when (key) {
            "hero" -> item(key = "hero") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                    Column(Modifier.fillMaxWidth().padding(20.dp)) {
                        Text("Все счета", style = MaterialTheme.typography.labelLarge)
                        Text(money(FinanceMath.total(w)), style = MaterialTheme.typography.headlineMedium)
                        Spacer(Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Доходы", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                Text("+" + money(inc), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Расходы", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                                Text("−" + money(exp), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                            androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.onSecondary.copy(alpha = 0.2f))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text("Итог периода", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                                Text(SplitMath.money(inc - exp, sign = true), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }
            }
            "map" -> item(key = "moneymap") { MoneyMapPanel(vm, range) { onTx(it) } }
            "bank" -> bankInbox(vm)
            "salary" -> forecastCard(vm)
            "savings" -> savingsCard(vm) { onView("DEBTS") }
            "capital" -> capitalHistoryCard(vm)
            "debts" -> debtsOverview(vm, onDebts = { onView("DEBTS") }, onOpen = { vm.openDebt = it.id }, onNew = { onView("DEBTS"); vm.newDebt = true })
            "trends" -> trendsCard(vm)
            "donut" -> if (exp > 0) item(key = "donut") { ExpenseDonutCard(w, txs, exp) }
            "bars" -> if (txs.any { it.type == TxType.EXPENSE }) item(key = "daily") { ExpenseBarsCard(vm, range) }
            "budgets" -> {
                val budgets = w.budgets
                val budgetTxs = FinanceMath.inMonth(w.transactions, range.month)
                if (budgets.isNotEmpty()) item(key = "budgets") {
                    Card(onClick = { onView("BUDGETS") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Бюджеты за месяц", style = MaterialTheme.typography.titleSmall)
                            budgets.sortedByDescending { b -> budgetTxs.filter { it.type == TxType.EXPENSE && it.categoryId == b.categoryId }.sumOf { it.amount } * 100 / b.monthlyLimit.coerceAtLeast(1) }
                                .take(3).forEach { b -> BudgetRow(vm, b.categoryId, b.monthlyLimit, budgetTxs) }
                        }
                    }
                }
            }
            "upcoming" -> {
                val forecast7 = forecastTotal(w, vm.today, 7)
                val forecast30 = forecastTotal(w, vm.today, 30)
                val subs30 = upcomingSubscriptions(w, vm.today, 30)
                val upcoming = w.recurrings.filter { it.active && !it.next.isAfter(vm.today.plusDays(14)) }.sortedBy { it.next }
                if (upcoming.isNotEmpty() || forecast30 > 0) item(key = "upcoming") {
                    Card(onClick = { onView("PAYMENTS") }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Ближайшие платежи и подписки", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                                Column {
                                    Text("7 дней", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(money(forecast7), style = MaterialTheme.typography.titleMedium)
                                }
                                Column {
                                    Text("30 дней", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(money(forecast30), style = MaterialTheme.typography.titleMedium)
                                }
                            }
                            if (subs30.isNotEmpty()) {
                                Text("Подписки скоро спишутся", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                subs30.take(3).forEach { (r, d) ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                        Text("${Fmt.dateNoYear(d)} · ${money(r.amount)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            val bills = upcoming.filter { !it.subscription }.take(3)
                            if (bills.isNotEmpty()) {
                                Text("Ближайшие платежи", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                bills.forEach { r -> PaymentLine(vm, r) }
                            }
                        }
                    }
                }
            }
            "recent" -> {
                val recent = FinanceMath.inRange(w.transactions, range.from, range.to)
                    .sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.created }).take(5)
                if (recent.isNotEmpty()) {
                    item(key = "recent_h") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Последние операции", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            TextButton(onClick = { onView("EXP") }) { Text("Все") }
                        }
                    }
                    items(recent, key = { "r" + it.id }) { t -> TxRow(vm, t) { onTx(t) } }
                }
            }
        }
    }
}

@Composable
private fun Donut(parts: List<Pair<Color, Long>>, total: Long, selected: Int? = null, onPick: ((Int) -> Unit)? = null) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(
        Modifier.size(140.dp).pointerInput(parts, total) {
            if (onPick != null) detectTapGestures { p ->
                val stroke = 18.dp.toPx()
                val cx = size.width / 2f
                val cy = size.height / 2f
                val dx = p.x - cx
                val dy = p.y - cy
                val r = kotlin.math.sqrt(dx * dx + dy * dy)
                if (r in (size.width / 2f - stroke)..(size.width / 2f)) {
                    val angle = ((kotlin.math.atan2(dy.toDouble(), dx.toDouble()) * 180.0 / kotlin.math.PI + 90.0 + 360.0) % 360.0).toFloat()
                    var start = 0f
                    var hit = -1
                    for (i in parts.indices) {
                        val sweep = 360f * parts[i].second / total.coerceAtLeast(1)
                        if (angle >= start && angle < start + sweep) { hit = i; break }
                        start += sweep
                    }
                    if (hit >= 0) onPick(hit)
                }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(140.dp)) {
            val stroke = 18.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, Offset(inset, inset), arcSize, style = Stroke(stroke))
            var start = -90f
            parts.forEachIndexed { index, (c, v) ->
                val sweep = 360f * v / total.coerceAtLeast(1)
                val alpha = if (selected == null || selected == index) 1f else 0.28f
                drawArc(c.copy(alpha = alpha), start, (sweep - 1.5f).coerceAtLeast(0.5f), false, Offset(inset, inset), arcSize, style = Stroke(stroke))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("расходы", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(total), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

@Composable
private fun ExpenseDonutCard(w: Workspace, txs: List<Transaction>, exp: Long) {
    val byCat = FinanceMath.byCategory(txs)
    var pickedId by remember { mutableStateOf<String?>(null) }
    var catMenu by remember { mutableStateOf(false) }
    val picked = byCat.firstOrNull { it.first == pickedId }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Общий расход", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(money(exp), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Donut(
                byCat.map { (id, v) -> (w.category(id)?.color?.let { Color(it) } ?: Color.Gray) to v },
                exp,
                selected = byCat.indexOfFirst { it.first == pickedId }.takeIf { it >= 0 },
                onPick = { i -> pickedId = byCat[i].first },
            )
            Box {
                OutlinedButton(onClick = { catMenu = true }) {
                    Text((picked?.let { w.category(it.first)?.name } ?: "Все категории") + "  ▾")
                }
                DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                    byCat.forEach { (id, v) ->
                        val c = w.category(id)
                        DropdownMenuItem(
                            text = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CatGlyph(c?.vector.orEmpty(), c?.emoji ?: "")
                                    Spacer(Modifier.width(6.dp))
                                    Text("${c?.name ?: "Без категории"} · ${money(v)} · ${v * 100 / exp.coerceAtLeast(1)}%")
                                }
                            },
                            onClick = { catMenu = false; pickedId = id },
                        )
                    }
                }
            }
            if (picked != null) {
                val c = w.category(picked.first)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatGlyph(c?.vector.orEmpty(), c?.emoji ?: "")
                    Spacer(Modifier.width(6.dp))
                    Text("${c?.name ?: "Без категории"}: ${money(picked.second)} · ${picked.second * 100 / exp.coerceAtLeast(1)}%", style = MaterialTheme.typography.bodySmall)
                }
                txs.filter { it.categoryId.orEmpty() == picked.first }.sortedByDescending { it.amount }.take(5).forEach { tx ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(tx.note.ifBlank { "Без описания" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelSmall)
                        Text(tx.date.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("  " + money(tx.amount), style = MaterialTheme.typography.labelSmall)
                    }
                }
            } else {
                Text("Нажмите на кусок круга или выберите категорию в списке — покажу сумму, процент и операции.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun ExpenseBarsCard(vm: MainViewModel, range: FinRange) {
    val w = vm.work
    val txs = remember(w.transactions, range.from, range.to) {
        FinanceMath.inRange(w.transactions, range.from, range.to).filter { it.type == TxType.EXPENSE }
    }
    val days = (ChronoUnit.DAYS.between(range.from, range.to) + 1L).toInt().coerceAtLeast(1)
    val byMonth = days > 45
    val buckets: List<Long>
    val monthLabels: List<String>
    if (byMonth) {
        val startMonth = YearMonth.from(range.from)
        val endMonth = YearMonth.from(range.to)
        val count = ((endMonth.year * 12 + endMonth.monthValue) - (startMonth.year * 12 + startMonth.monthValue) + 1).coerceAtLeast(1)
        val sums = LongArray(count)
        txs.forEach { t ->
            val ym = YearMonth.from(t.localDate)
            val idx = (ym.year * 12 + ym.monthValue) - (startMonth.year * 12 + startMonth.monthValue)
            if (idx in sums.indices) sums[idx] += t.amount
        }
        buckets = sums.toList()
        monthLabels = (0 until count).map { i -> Fmt.monthShort(YearMonth.from(startMonth).plusMonths(i.toLong()).monthValue) }
    } else {
        val sums = LongArray(days)
        txs.forEach { t ->
            val idx = ChronoUnit.DAYS.between(range.from, t.localDate).toInt()
            if (idx in sums.indices) sums[idx] += t.amount
        }
        buckets = sums.toList()
        monthLabels = emptyList()
    }
    val total = buckets.sum()
    val max = buckets.maxOrNull()?.coerceAtLeast(1L) ?: 1L
    val todayIdx = when {
        vm.today !in range.from..range.to -> -1
        byMonth -> {
            val todayMonth = YearMonth.from(vm.today)
            val startMonth = YearMonth.from(range.from)
            (todayMonth.year * 12 + todayMonth.monthValue) - (startMonth.year * 12 + startMonth.monthValue)
        }
        else -> ChronoUnit.DAYS.between(range.from, vm.today).toInt()
    }
    val bar = MaterialTheme.colorScheme.primary
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (days == 1) "Расходы за день" else if (byMonth) "Расходы по месяцам" else "Расходы по дням", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Text(money(total), style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            Canvas(Modifier.fillMaxWidth().height(82.dp)) {
                if (buckets.isNotEmpty()) {
                    val bw = size.width / buckets.size
                    buckets.forEachIndexed { i, v ->
                        val h = size.height * v / max
                        drawRoundRect(
                            color = if (i == todayIdx) EXPENSE_C else bar.copy(alpha = 0.85f),
                            topLeft = Offset(i * bw + bw * 0.12f, size.height - h),
                            size = Size((bw * 0.76f).coerceAtLeast(1f), h.coerceAtLeast(if (v > 0) 2f else 0f)),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(3f, 3f),
                        )
                    }
                }
            }
            if (byMonth) {
                val picks = if (monthLabels.size <= 6) monthLabels.indices.toList() else listOf(0, monthLabels.size / 2, monthLabels.lastIndex)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    picks.forEach { i -> Text(monthLabels[i], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(Fmt.dateNoYear(range.from), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (days > 1) Text(Fmt.dateNoYear(range.to), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(
                "В среднем ${money(total / days)} в день",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

// ======================= ОПЕРАЦИИ =======================

private fun LazyListScope.transactions(vm: MainViewModel, range: FinRange, filter: String, showTransfers: Boolean, setTransfers: (Boolean) -> Unit, onTx: (Transaction) -> Unit) {
    val w = vm.work
    val all = FinanceMath.inRange(w.transactions, range.from, range.to)
    val income = filter == "INC"
    val type = if (income) TxType.INCOME else TxType.EXPENSE
    val total = if (income) FinanceMath.income(all) else FinanceMath.expense(all)
    val transfers = all.count { it.type == TxType.TRANSFER }
    item(key = "txsum") {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text((if (income) "Доходы" else "Расходы") + " · " + range.label, style = MaterialTheme.typography.labelLarge)
                Text((if (income) "+" else "−") + money(total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = if (income) INCOME_C else MaterialTheme.colorScheme.onSurface)
                // По категориям: доля и сумма
                val byCat = all.filter { it.type == type }.groupBy { it.categoryId }.mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }
                val sum = byCat.sumOf { it.value }.coerceAtLeast(1)
                byCat.take(8).forEach { (cid, v) ->
                    val c = w.category(cid)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(c?.vector.orEmpty(), c?.emoji ?: "•")
                            Spacer(Modifier.width(6.dp))
                            Text(c?.name ?: "Без категории", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text("${v * 100 / sum}% · " + money(v), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                if (!income && transfers > 0) FilterChip(selected = showTransfers, onClick = { setTransfers(!showTransfers) }, label = { Text("Переводы между счетами · $transfers") })
            }
        }
    }
    // Одинаковые сумма, счёт и дата — обычно одно списание, пришедшее дважды (пуш + SMS, банк + Mir Pay)
    val dups = app.calstats.work.FinanceOps.duplicates(w)
    if (dups.isNotEmpty()) item(key = "dups") {
        var open by remember { mutableStateOf(false) }
        var info by remember { mutableStateOf<String?>(null) }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.25f))) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Возможные дубли: ${dups.sumOf { it.size - 1 }}", style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Одинаковые сумма, счёт и дата. Выберите, какую запись оставить, — остальные удалим.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { info = null; open = true }) { Text("Проверить") }
            }
        }
        if (open) AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Возможные дубли") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    info?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary) }
                    dups.take(20).forEach { g ->
                        val t0 = g.first()
                        androidx.compose.runtime.key(t0.id) {
                            val defaultKeep = g.firstOrNull { it.origin.isNotBlank() && !FinanceOps.isPaymentSource(it.origin) }?.id
                                ?: g.minByOrNull { it.created }?.id
                            var keepId by remember { mutableStateOf<String?>(defaultKeep) }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "${Fmt.dateNoYear(t0.localDate)} · ${money(t0.amount)} · ${t0.type.title.lowercase()} · записей: ${g.size}",
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                                g.sortedBy { it.created }.forEach { t ->
                                    val selected = keepId == t.id
                                    val c = w.category(t.categoryId)
                                    val whenText = run {
                                        val dt = java.time.Instant.ofEpochMilli(t.created).atZone(java.time.ZoneId.systemDefault())
                                        (if (dt.toLocalDate() == vm.today) "" else Fmt.dateNoYear(dt.toLocalDate()) + " ") + Fmt.time(dt.toLocalTime())
                                    }
                                    Row(
                                        Modifier.fillMaxWidth().clickable { keepId = t.id },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        androidx.compose.material3.RadioButton(selected = selected, onClick = { keepId = t.id })
                                        Column(Modifier.weight(1f)) {
                                            Text(t.note.ifBlank { "без описания" }, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                listOfNotNull(
                                                    c?.name,
                                                    t.origin.takeIf { it.isNotBlank() }?.let { "из «$it»" } ?: t.source.takeIf { it.isNotBlank() },
                                                    "создано $whenText",
                                                ).joinToString(" · "),
                                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                        if (selected) Text("оставить", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                val acc = w.account(t0.accountId)
                                val bd = acc?.balanceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                                if (bd != null && t0.localDate.isBefore(bd)) Text(
                                    "Записи раньше даты остатка (${Fmt.dateNoYear(bd)}) — на остаток счёта они не влияют.",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                TextButton(enabled = keepId != null && g.size > 1, onClick = {
                                    val curW = vm.work
                                    val ids = g.map { it.id }.toSet()
                                    val current = curW.transactions.filter { it.id in ids }
                                    val keep = current.firstOrNull { it.id == keepId } ?: current.minByOrNull { it.created }
                                    if (keep != null && current.size > 1) {
                                        val removed = current.filter { it.id != keep.id }
                                        val before = curW.accounts.associate { it.id to FinanceMath.balance(it, curW.transactions) }
                                        vm.updateWork { ws -> removed.fold(ws) { a, x -> FinanceOps.deleteTx(a, x.id) } }
                                        val afterW = vm.work
                                        val changes = current.map { it.accountId }.distinct().mapNotNull { id ->
                                            val a = afterW.account(id) ?: return@mapNotNull null
                                            val b0 = before[id] ?: return@mapNotNull null
                                            val b1 = FinanceMath.balance(a, afterW.transactions)
                                            if (b0 == b1) null else "«${a.name}»: ${money(b0)} → ${money(b1)} (" + (if (b1 > b0) "+" else "−") + money(kotlin.math.abs(b1 - b0)) + ")"
                                        }
                                        val acc0 = afterW.account(keep.accountId)
                                        val bd0 = acc0?.balanceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                                        val tail = when {
                                            changes.isNotEmpty() -> changes.joinToString("; ")
                                            bd0 != null && keep.localDate.isBefore(bd0) ->
                                                "Остаток счёта не изменился: записи раньше даты остатка (${Fmt.dateNoYear(bd0)})."
                                            else -> "Остаток счёта не изменился."
                                        }
                                        val msg = "Удалено записей: ${removed.size}. $tail"
                                        info = msg
                                        vm.message = msg
                                    }
                                }) { Text("Удалить остальные") }
                            }
                        }
                    }
                    if (dups.size > 20) Text("Показаны первые 20 групп из ${dups.size}.", style = MaterialTheme.typography.labelSmall)
                    Text(
                        "Если одно списание приходит и от банка, и от Mir Pay — отключите лишний источник: «Финансы» → «Банки» → «Источники уведомлений».",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("Закрыть") } },
        )
    }
    val txs = all.filter { it.type == type || (!income && showTransfers && it.type == TxType.TRANSFER) }
    if (txs.isEmpty()) {
        item { Text("Операций за этот месяц нет.", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(8.dp)) }
        return
    }
    txs.groupBy { it.localDate }.toSortedMap(compareByDescending<LocalDate> { it }).forEach { (d, list) ->
        item(key = "d$d") {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(Fmt.dayTitle(d, vm.today), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                val e = if (income) FinanceMath.income(list) else FinanceMath.expense(list)
                if (e > 0) Text((if (income) "+" else "−") + money(e), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        items(list.sortedByDescending { it.created }, key = { it.id }) { t -> TxRow(vm, t) { onTx(t) } }
    }
}

@Composable
private fun TxRow(vm: MainViewModel, t: Transaction, onClick: () -> Unit) {
    val w = vm.work
    val c = w.category(t.categoryId)
    val acc = w.account(t.accountId)
    var menu by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    Box {
    Card(modifier = Modifier.combinedClickable(onClick = onClick, onLongClick = { menu = true }), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background((c?.color?.let { Color(it) } ?: MaterialTheme.colorScheme.surfaceVariant).copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                if (t.type == TxType.TRANSFER) Text("⇄", fontSize = 18.sp)
                else CatGlyph(c?.vector.orEmpty(), c?.emoji ?: "•")
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when (t.type) {
                        TxType.TRANSFER -> "${acc?.name} → ${w.account(t.toAccountId)?.name}"
                        else -> c?.name ?: "Без категории"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = listOfNotNull(
                    t.note.takeIf { it.isNotBlank() },
                    t.origin.takeIf { it.isNotBlank() }?.let { "из «$it»" },
                    acc?.name?.takeIf { t.type != TxType.TRANSFER },
                ).joinToString(" · ")
                if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(
                when (t.type) {
                    TxType.EXPENSE -> "−" + money(t.amount)
                    TxType.INCOME -> "+" + money(t.amount)
                    TxType.TRANSFER -> money(t.amount)
                },
                fontWeight = FontWeight.Bold,
                color = when (t.type) {
                    TxType.INCOME -> INCOME_C
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
            Text("⋮", Modifier.padding(start = 6.dp).clickable { menu = true }, fontSize = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
        DropdownMenuItem(text = { Text("Изменить") }, onClick = { menu = false; onClick() })
        DropdownMenuItem(text = { Text("Удалить", color = MaterialTheme.colorScheme.error) }, onClick = { menu = false; confirmDelete = true })
    }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Удалить операцию?") },
        text = { Text("Операция будет удалена из «Финансов». Это действие нельзя отменить.") },
        confirmButton = {
            TextButton(onClick = {
                confirmDelete = false
                vm.updateWork { FinanceOps.deleteTx(it, t.id) }
                vm.message = "Операция удалена"
            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
    )
}

// ======================= БЮДЖЕТЫ =======================

private fun LazyListScope.budgets(vm: MainViewModel, month: YearMonth) {
    val w = vm.work
    val txs = FinanceMath.inMonth(w.transactions, month)
    val totalLimit = w.budgets.sumOf { it.monthlyLimit }
    val totalSpent = w.budgets.sumOf { b -> txs.filter { it.type == TxType.EXPENSE && it.categoryId == b.categoryId }.sumOf { it.amount } }
    item(key = "bh") {
        Text(
            "Лимит трат на месяц по категориям. Полоса краснеет, когда трат больше лимита.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (w.budgets.isNotEmpty()) {
        item(key = "btotal") {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Всего по бюджетам: ${money(totalSpent)} из ${money(totalLimit)}", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(8.dp))
                    Progress(totalSpent, totalLimit)
                }
            }
        }
    }
    items(FinanceOps.sortedCategories(w.finCategories.filter { !it.income && !it.archived }), key = { "b" + it.id }) { c ->
        var edit by remember { mutableStateOf(false) }
        val limit = w.budgets.firstOrNull { it.categoryId == c.id }?.monthlyLimit
        Card(onClick = { edit = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(14.dp)) {
                if (limit != null) BudgetRow(vm, c.id, limit, txs)
                else {
                    val spent = txs.filter { it.type == TxType.EXPENSE && it.categoryId == c.id }.sumOf { it.amount }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(c.vector, c.emoji)
                            Spacer(Modifier.width(6.dp))
                            Text(c.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        Text(if (spent > 0) money(spent) else "", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(8.dp))
                        Text("+ лимит", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (edit) {
            var text by remember { mutableStateOf(limit?.let { SplitMath.plain(it) } ?: "") }
            AlertDialog(
                onDismissRequest = { edit = false },
                title = { Row(verticalAlignment = Alignment.CenterVertically) { CatGlyph(c.vector, c.emoji); Spacer(Modifier.width(6.dp)); Text(c.name) } },
                text = {
                    OutlinedTextField(
                        text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } },
                        label = { Text("Лимит в месяц, ₽") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        vm.updateWork { FinanceOps.setBudget(it, c.id, SplitMath.parse(text)) }
                        edit = false
                    }) { Text("Сохранить") }
                },
                dismissButton = {
                    TextButton(onClick = {
                        vm.updateWork { FinanceOps.setBudget(it, c.id, null) }
                        edit = false
                    }) { Text(if (limit != null) "Убрать лимит" else "Отмена") }
                },
            )
        }
    }
}

@Composable
private fun BudgetRow(vm: MainViewModel, categoryId: String, limit: Long, monthTxs: List<Transaction>) {
    val c = vm.work.category(categoryId)
    val spent = monthTxs.filter { it.type == TxType.EXPENSE && it.categoryId == categoryId }.sumOf { it.amount }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                CatGlyph(c?.vector.orEmpty(), c?.emoji ?: "")
                Spacer(Modifier.width(6.dp))
                Text(c?.name ?: "?", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("${money(spent)} / ${money(limit)}", style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.height(6.dp))
        Progress(spent, limit)
        val left = limit - spent
        Text(
            if (left >= 0) "осталось ${money(left)}" else "перерасход ${money(-left)}",
            style = MaterialTheme.typography.labelSmall,
            color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
    }
}

@Composable
private fun Progress(value: Long, max: Long) {
    val f = if (max <= 0) 0f else value.toFloat() / max
    LinearProgressIndicator(
        progress = { f.coerceIn(0f, 1f) },
        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)),
        color = when {
            f > 1f -> MaterialTheme.colorScheme.error
            f > 0.85f -> Color(0xFFE5A100)
            else -> MaterialTheme.colorScheme.primary
        },
        trackColor = MaterialTheme.colorScheme.surfaceVariant,
    )
}

// ======================= ПЛАТЕЖИ И ПОДПИСКИ =======================

private fun LazyListScope.payments(vm: MainViewModel) {
    val w = vm.work
    val list = w.recurrings.sortedWith(compareBy({ !it.active }, { it.next }))
    item(key = "ph") {
        var add by remember { mutableStateOf(false) }
        var tpl by remember { mutableStateOf(false) }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("Подписки и регулярные платежи", style = MaterialTheme.typography.labelLarge)
                Text("${money(list.filter { it.active && it.type == TxType.EXPENSE }.sumOf { it.monthly })} в месяц", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "${money(list.filter { it.active && it.type == TxType.EXPENSE }.sumOf { it.monthly } * 12)} в год",
                    style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Ближайшие 7 дней: ${money(forecastTotal(w, vm.today, 7))} · 30 дней: ${money(forecastTotal(w, vm.today, 30))}",
                    style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { add = true }) { Text("+ Добавить", color = MaterialTheme.colorScheme.onSecondary) }
                    OutlinedButton(onClick = { tpl = true }) { Text("Готовый список", color = MaterialTheme.colorScheme.onSecondary) }
                }
            }
        }
        if (add) RecurringDialog(vm, Recurring(newId(), "", 0, nextDate = vm.today.toString())) { add = false }
        if (tpl) {
            var chosen by remember { mutableStateOf(setOf<String>()) }
            AlertDialog(
                onDismissRequest = { tpl = false },
                title = { Text("Что бывает у всех") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Отметьте — добавим с пустой суммой, потом впишете свою. Расчёт сразу учтёт эти платежи.", style = MaterialTheme.typography.bodySmall)
                        app.calstats.work.PLAN_TEMPLATES.forEach { t ->
                            val on = chosen.contains(t.name)
                            Row(
                                Modifier.fillMaxWidth().clickable { chosen = if (on) chosen - t.name else chosen + t.name }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Checkbox(on, { chosen = if (on) chosen - t.name else chosen + t.name })
                                Column {
                                    Text(t.name)
                                    Text(t.hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(enabled = chosen.isNotEmpty(), onClick = {
                        vm.updateWork { w ->
                            chosen.fold(w) { acc, n ->
                                val t = app.calstats.work.PLAN_TEMPLATES.first { it.name == n }
                                val base = Recurring(newId(), t.name, 0, period = t.period, nextDate = vm.today.toString(),
                                    days = t.days, months = t.months, approx = true, subscription = false)
                                FinanceOps.upsertRecurring(acc, base.copy(nextDate = (base.nextAfter(vm.today) ?: vm.today).toString()))
                            }
                        }
                        vm.message = "Добавлено: ${chosen.size}. Впишите суммы — прогноз учтёт их"
                        tpl = false
                    }) { Text("Добавить") }
                },
                dismissButton = { TextButton(onClick = { tpl = false }) { Text("Отмена") } },
            )
        }
    }
    item(key = "pay_calendar") {
        val ym = YearMonth.from(vm.today)
        val occurrences = w.recurrings.filter { it.active && it.type == TxType.EXPENSE }
            .flatMap { r -> r.occurrences(ym.atDay(1), ym.atEndOfMonth()).map { r to it } }
            .sortedBy { it.second }
        if (occurrences.isNotEmpty()) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Календарь списаний · ${Fmt.monthTitle(vm.today)}", style = MaterialTheme.typography.titleSmall)
                    Text("Всего ${money(occurrences.sumOf { it.first.amount })} · платежей ${occurrences.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    occurrences.groupBy { it.second.dayOfMonth }.toSortedMap().forEach { (day, items) ->
                        Row(Modifier.fillMaxWidth()) {
                            Text("$day", Modifier.width(32.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                            Column(Modifier.weight(1f)) {
                                items.forEach { (r, _) ->
                                    Row {
                                        Text(r.name + if (r.subscription) " 🔁" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                        Text(money(r.amount), style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (list.isEmpty()) {
        item { Text("Добавьте подписки (музыка, кино, облако), ЖКХ, кредит, аренду — приложение напомнит о них на Главной.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
    } else {
        item(key = "p_tip") {
            Text(
                "Как отметить оплату: нажмите «✓ Оплачено» у платежа — расход сразу запишется в операции, а срок сдвинется на следующий месяц (или другой период). Кнопка есть у каждого активного платежа. Если платёж уже прошёл в банке, при импорте выписки он отметится сам.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
    items(list, key = { "p" + it.id }) { r ->
        var edit by remember { mutableStateOf(false) }
        Card(onClick = { edit = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Box(Modifier.padding(12.dp)) { PaymentLine(vm, r) }
        }
        if (edit) RecurringDialog(vm, r) { edit = false }
    }
}

@Composable
internal fun PaymentLine(vm: MainViewModel, r: Recurring) {
    val days = ChronoUnit.DAYS.between(vm.today, r.next)
    val c = vm.work.category(r.categoryId)
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (c != null) CatGlyph(c.vector, c.emoji) else Text(if (r.subscription) "🔁" else "📅", fontSize = 18.sp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(r.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    !r.active -> "приостановлен"
                    days < 0 -> "просрочен на ${Fmt.days(-days)}"
                    days == 0L -> "сегодня"
                    days == 1L -> "завтра"
                    else -> "${Fmt.dateNoYear(r.next)} · через ${Fmt.days(days)}"
                } + " · " + r.period.title.lowercase(),
                style = MaterialTheme.typography.bodySmall,
                color = if (r.active && days <= 1) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(money(r.amount), fontWeight = FontWeight.Bold)
            if (r.active) {
                TextButton(onClick = {
                    vm.updateWork { FinanceOps.payRecurring(it, r.id, vm.today) }
                    vm.message = "«${r.name}» оплачен, следующий — ${Fmt.dateNoYear(r.advanced().next)}"
                }, contentPadding = PaddingValues(horizontal = 8.dp)) { Text("✓ Оплачено") }
            }
        }
    }
}

@Composable
internal fun RecurringDialog(vm: MainViewModel, r: Recurring, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val w = vm.work
    val exists = w.recurrings.any { it.id == r.id }
    var name by remember { mutableStateOf(r.name) }
    var amount by remember { mutableStateOf(if (r.amount > 0) SplitMath.plain(r.amount) else "") }
    var period by remember { mutableStateOf(r.period) }
    var next by remember { mutableStateOf(r.next) }
    var account by remember { mutableStateOf(r.accountId ?: w.accounts.firstOrNull { !it.archived }?.id) }
    var category by remember { mutableStateOf(r.categoryId ?: w.finCategories.firstOrNull { it.name == "Подписки" }?.id) }
    var subscription by remember { mutableStateOf(r.subscription) }
    var active by remember { mutableStateOf(r.active) }
    var trial by remember { mutableStateOf(r.trialUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var daysText by remember { mutableStateOf(r.days.joinToString(", ")) }
    var monthsText by remember { mutableStateOf(r.months.joinToString(", ")) }
    var approx by remember { mutableStateOf(r.approx) }
    var dirColor by remember { mutableStateOf(r.directionColor) }
    var eventCals by remember { mutableStateOf(r.calendarKeys.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Платёж" else "Новый платёж") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название: Яндекс Плюс, ЖКХ, кредит") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                if (!exists && subscription && name.isBlank()) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        app.calstats.work.SUB_CATALOG.forEach { n -> FilterChip(selected = false, onClick = { name = n }, label = { Text(n) }) }
                    }
                }
                OutlinedTextField(amount, { v -> amount = v.filter { it.isDigit() || it == ',' || it == '.' } }, label = { Text("Сумма, ₽") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    RepeatPeriod.entries.forEach { p ->
                        FilterChip(selected = period == p, onClick = {
                            period = p
                            // при смене периода подставляем день и месяц из выбранной даты
                            if (p == RepeatPeriod.MONTHLY && daysText.isBlank()) daysText = next.dayOfMonth.toString()
                            if (p == RepeatPeriod.YEARLY) {
                                if (monthsText.isBlank()) monthsText = next.monthValue.toString()
                                if (daysText.isBlank()) daysText = next.dayOfMonth.toString()
                            }
                        }, label = { Text(p.title) })
                    }
                }
                if (period == RepeatPeriod.MONTHLY) OutlinedTextField(
                    daysText, { v -> daysText = v.filter { it.isDigit() || it == ',' || it == ' ' } },
                    label = { Text("Дни месяца: 5, 20") }, singleLine = true,
                    supportingText = { Text("Пусто — день из даты ниже. Можно несколько, например алименты 5 и 20.") },
                )
                if (period == RepeatPeriod.YEARLY) {
                    OutlinedTextField(
                        monthsText, { v -> monthsText = v.filter { it.isDigit() || it == ',' || it == ' ' } },
                        label = { Text("Месяцы: 12") }, singleLine = true,
                        supportingText = { Text("Через запятую: 3, 12 — транспортный и имущественный налог в разные месяцы.") },
                    )
                    OutlinedTextField(
                        daysText, { v -> daysText = v.filter { it.isDigit() || it == ',' || it == ' ' } },
                        label = { Text("День месяца: 1") }, singleLine = true,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(approx, { approx = it })
                    Text("Сумма примерная (налоги, ОСАГО)")
                }
                OutlinedButton(onClick = {
                    pickDate(ctx, next) { d ->
                        next = d
                        // выбранная дата сразу заполняет день и месяц — иначе поля перекрывают её при сохранении
                        if (period == RepeatPeriod.MONTHLY) daysText = d.dayOfMonth.toString()
                        if (period == RepeatPeriod.YEARLY) {
                            monthsText = d.monthValue.toString()
                            daysText = d.dayOfMonth.toString()
                        }
                    }
                }) { Text("Дата платежа: ${Fmt.date(next)}") }
                // Что реально сохранится — видно до нажатия «Сохранить»
                val pDays = daysText.split(',').mapNotNull { v -> v.trim().toIntOrNull()?.takeIf { it in 1..31 } }.distinct().sorted()
                val pMonths = monthsText.split(',').mapNotNull { v -> v.trim().toIntOrNull()?.takeIf { it in 1..12 } }.distinct().sorted()
                val preview = runCatching {
                    r.copy(period = period, nextDate = next.toString(), days = pDays, months = pMonths).nextAfter(vm.today)
                }.getOrNull()
                Text(
                    "Сохранится: " + (preview?.let { Fmt.date(it) } ?: "— проверьте день и месяц"),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (preview == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text("Направление в календаре", style = MaterialTheme.typography.titleSmall)
                var dirPicker by remember { mutableStateOf(false) }
                val dirOptions = remember(vm.data, vm.calendars, vm.instances) { vm.directionOptions() }
                OutlinedButton(onClick = { dirPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    val cur = dirOptions.firstOrNull { it.color == dirColor }
                    dirColor?.let { ColorDot(it, 12.dp) }
                    Spacer(Modifier.width(6.dp))
                    Text(if (dirColor == null) "Не указывать — цвет модуля" else (cur?.name ?: "Выбранный цвет"))
                }
                if (dirPicker) AlertDialog(
                    onDismissRequest = { dirPicker = false },
                    title = { Text("Направление в календаре") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clickable { dirColor = null; dirPicker = false },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                androidx.compose.material3.RadioButton(selected = dirColor == null, onClick = { dirColor = null; dirPicker = false })
                                Text("Не указывать — цвет модуля", style = MaterialTheme.typography.bodyMedium)
                            }
                            dirOptions.forEach { o ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { dirColor = o.color; dirPicker = false },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    androidx.compose.material3.RadioButton(selected = dirColor == o.color, onClick = { dirColor = o.color; dirPicker = false })
                                    ColorDot(o.color, 16.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(o.name, style = MaterialTheme.typography.bodyMedium)
                                        if (o.calendars.isNotEmpty()) Text(
                                            o.calendars.joinToString(", "),
                                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                            if (dirOptions.isEmpty()) Text(
                                "Сначала назовите направления в «Настройках» → «Календарь» → «Направления и цвета».",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    confirmButton = { TextButton(onClick = { dirPicker = false }) { Text("Готово") } },
                )
                Text("Календари для события", style = MaterialTheme.typography.titleSmall)
                var calsPicker by remember { mutableStateOf(false) }
                val writableCals = remember(vm.calendars) { vm.calendars.filter { it.writable } }
                OutlinedButton(onClick = { calsPicker = true }, modifier = Modifier.fillMaxWidth()) {
                    val names = writableCals.filter { it.key in eventCals }.joinToString { it.name }
                    Text(if (names.isBlank()) "Как в настройках «Платежей»" else names)
                }
                if (calsPicker) AlertDialog(
                    onDismissRequest = { calsPicker = false },
                    title = { Text("Календари для события") },
                    text = {
                        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            writableCals.forEach { c ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { eventCals = if (c.key in eventCals) eventCals - c.key else eventCals + c.key },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Checkbox(c.key in eventCals, { eventCals = if (c.key in eventCals) eventCals - c.key else eventCals + c.key })
                                    ColorDot(c.color, 14.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("${c.name} · ${c.accountName}", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { calsPicker = false }) { Text("Готово") } },
                )
                val recAccounts = w.accounts.filter { !it.archived }
                val recAccount = recAccounts.firstOrNull { it.id == account }
                CompactDropdown("Счёт", recAccount?.let { "${it.type.emoji} ${it.name}" } ?: "Выберите счёт", recAccounts, { "${it.type.emoji} ${it.name}" }, { account = it.id })
                val recCats = FinanceOps.sortedCategories(w.finCategories.filter { !it.income && !it.archived })
                val recCat = recCats.firstOrNull { it.id == category }
                val recCatLeading: (@Composable () -> Unit)? = if (recCat != null) { { CatGlyph(recCat.vector, recCat.emoji) } } else null
                CompactDropdown("Категория", recCat?.name ?: "Без категории", recCats, { it.name }, { category = it.id }, recCatLeading, { c -> CatGlyph(c.vector, c.emoji) })
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(subscription, { subscription = it })
                    Text("Подписка")
                }
                if (subscription) Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDate(ctx, trial ?: vm.today.plusDays(7)) { trial = it; next = it } }) {
                        Text(trial?.let { "Пробный период до ${Fmt.dateNoYear(it)}" } ?: "Есть пробный период")
                    }
                    if (trial != null) TextButton(onClick = { trial = null }) { Text("Убрать") }
                }
                if (exists) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(active, { active = it })
                    Text("Активен")
                }
                if (exists && r.active) OutlinedButton(onClick = {
                    vm.updateWork { FinanceOps.payRecurring(it, r.id, vm.today) }
                    vm.message = "«${r.name}» оплачен, следующий — ${Fmt.dateNoYear(r.advanced().next)}"
                    onDismiss()
                }, modifier = Modifier.fillMaxWidth()) { Text("✓ Отметить оплату сейчас") }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (SplitMath.parse(amount) ?: 0) > 0, onClick = {
                vm.updateWork {
                    val dlist = daysText.split(',').mapNotNull { value -> value.trim().toIntOrNull()?.takeIf { d -> d in 1..31 } }.distinct().sorted()
                    val mlist = monthsText.split(',').mapNotNull { value -> value.trim().toIntOrNull()?.takeIf { m -> m in 1..12 } }.distinct().sorted()
                    val base = r.copy(name = name.trim(), amount = SplitMath.parse(amount) ?: 0, period = period,
                        nextDate = next.toString(), accountId = account, categoryId = category, subscription = subscription, active = active,
                        trialUntil = trial?.takeIf { subscription }?.toString(), days = dlist, months = mlist, approx = approx,
                        directionColor = dirColor, calendarKeys = eventCals.toList())
                    FinanceOps.upsertRecurring(it, base.copy(nextDate = (base.nextAfter(vm.today) ?: next).toString()))
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { FinanceOps.deleteRecurring(it, r.id) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

// ======================= ЦЕЛИ =======================

private fun LazyListScope.goals(vm: MainViewModel) {
    val w = vm.work
    item(key = "gh") {
        var add by remember { mutableStateOf(false) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Копите на отпуск, машину или подушку безопасности.", Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { add = true }) { Text("+ Цель") }
        }
        if (add) GoalDialog(vm, Goal(newId(), "", 0, color = PALETTE[w.goals.size % PALETTE.size])) { add = false }
    }
    items(w.goals.sortedBy { it.done }, key = { "g" + it.id }) { g ->
        var edit by remember { mutableStateOf(false) }
        var topUp by remember { mutableStateOf(false) }
        Card(onClick = { edit = true }, colors = CardDefaults.cardColors(containerColor = Color(g.color).copy(alpha = 0.14f))) {
            Column(Modifier.fillMaxWidth().padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(g.emoji, fontSize = 26.sp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleMedium)
                        Text("${money(g.saved)} из ${money(g.target)}", style = MaterialTheme.typography.bodySmall)
                    }
                    if (!g.done) Button(onClick = { topUp = true }) { Text("Пополнить") }
                }
                Spacer(Modifier.height(10.dp))
                Progress(g.saved, g.target)
                g.deadline?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { d ->
                    val months = ChronoUnit.MONTHS.between(YearMonth.from(vm.today), YearMonth.from(d)).coerceAtLeast(1)
                    val left = (g.target - g.saved).coerceAtLeast(0)
                    Text(
                        "до ${Fmt.date(d)} · откладывать по ${money(left / months)} в месяц",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
                if (!g.done) {
                    val rate = remember(w.transactions, vm.today) {
                        val months = (1..3).map { YearMonth.from(vm.today).minusMonths(it.toLong()) }
                        val nets = months.map { m ->
                            val txs = w.transactions.filter { YearMonth.from(it.localDate) == m }
                            txs.filter { it.type == app.calstats.work.TxType.INCOME }.sumOf { it.amount } -
                                txs.filter { it.type == app.calstats.work.TxType.EXPENSE }.sumOf { it.amount }
                        }
                        if (nets.sum() > 0) nets.sum() / 3 else 0L
                    }
                    val left = g.target - g.saved
                    if (rate > 0 && left > 0) {
                        val monthsLeft = ((left + rate - 1) / rate).coerceAtLeast(1)
                        val eta = YearMonth.from(vm.today).plusMonths(monthsLeft)
                        val monthName = eta.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale("ru"))
                        Text(
                            "При темпе ${money(rate)}/мес — ещё ~$monthsLeft мес., к $monthName ${eta.year}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                }
            }
        }
        if (edit) GoalDialog(vm, g) { edit = false }
        if (topUp) {
            var text by remember { mutableStateOf("") }
            AlertDialog(
                onDismissRequest = { topUp = false },
                title = { Text("Пополнить «${g.name}»") },
                text = {
                    OutlinedTextField(text, { v -> text = v.filter { it.isDigit() || it == ',' || it == '.' } }, label = { Text("Сумма, ₽") },
                        singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                },
                confirmButton = {
                    TextButton(onClick = {
                        val a = SplitMath.parse(text) ?: 0
                        if (a > 0) vm.updateWork { FinanceOps.upsertGoal(it, g.copy(saved = g.saved + a, done = g.saved + a >= g.target)) }
                        topUp = false
                    }) { Text("Добавить") }
                },
                dismissButton = { TextButton(onClick = { topUp = false }) { Text("Отмена") } },
            )
        }
    }
}

@Composable
private fun GoalDialog(vm: MainViewModel, g: Goal, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exists = vm.work.goals.any { it.id == g.id }
    var name by remember { mutableStateOf(g.name) }
    var target by remember { mutableStateOf(if (g.target > 0) SplitMath.plain(g.target) else "") }
    var saved by remember { mutableStateOf(if (g.saved > 0) SplitMath.plain(g.saved) else "") }
    var deadline by remember { mutableStateOf(g.deadline?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var emoji by remember { mutableStateOf(g.emoji) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Цель" else "Новая цель") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("На что копим") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(target, { v -> target = v.filter { it.isDigit() || it == ',' || it == '.' } }, label = { Text("Нужно, ₽") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(saved, { v -> saved = v.filter { it.isDigit() || it == ',' || it == '.' } }, label = { Text("Уже есть, ₽") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = { pickDate(ctx, deadline ?: vm.today.plusMonths(6)) { deadline = it } }) {
                        Text(deadline?.let { "К дате: " + Fmt.date(it) } ?: "Срок (необязательно)")
                    }
                    if (deadline != null) TextButton(onClick = { deadline = null }) { Text("Убрать") }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("🎯", "✈", "🚗", "🏠", "🛡", "💻", "📱", "🎓", "💍", "🏖").forEach { e ->
                        Box(
                            Modifier.size(38.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (e == emoji) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                                .clickable { emoji = e },
                            contentAlignment = Alignment.Center,
                        ) { Text(e, fontSize = 18.sp) }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && (SplitMath.parse(target) ?: 0) > 0, onClick = {
                val t = SplitMath.parse(target) ?: 0
                val s = SplitMath.parse(saved) ?: 0
                vm.updateWork { FinanceOps.upsertGoal(it, g.copy(name = name.trim(), target = t, saved = s, deadline = deadline?.toString(), emoji = emoji, done = s >= t)) }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { FinanceOps.deleteGoal(it, g.id) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

// ======================= СЧЕТА =======================

private fun LazyListScope.accounts(vm: MainViewModel, openBank: String?, setBank: (String?) -> Unit, onEdit: (Account) -> Unit) {
    val w = vm.work
    // Банк → его счета и карты. Без банка (наличные и т.п.) — отдельной строкой «Без банка»
    val groups = w.accounts.sortedBy { it.archived }.groupBy { it.bank.trim() }
    val bank = openBank?.takeIf { it in groups.keys }
    if (bank == null) {
        item(key = "atotal") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Всего: ${money(FinanceMath.total(w))}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = { onEdit(Account(newId(), "", color = PALETTE[w.accounts.size % PALETTE.size], bank = "?")) }) { Text("+ Банк") }
            }
            val sav = FinanceMath.savings(w)
            Spacer(Modifier.height(6.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("Накоплено", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f))
                        Text(money(sav), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Можно тратить", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.75f))
                        Text(money(FinanceMath.spendable(w)), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
            }
        }
        groups.entries.sortedWith(compareBy({ it.key.isEmpty() }, { it.key.lowercase() })).forEach { (b, list) ->
            item(key = "bank_$b") {
                val active = list.filter { !it.archived }
                Card(onClick = { setBank(b) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(list.first().color)), contentAlignment = Alignment.Center) {
                            Text(if (b.isEmpty()) "💵" else "🏦", fontSize = 20.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (b.isEmpty()) "Без банка" else b, style = MaterialTheme.typography.titleMedium)
                            Text(active.joinToString(" · ") { it.name }.ifEmpty { "все счета в архиве" }, style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        val sum = active.filter { it.includeInTotal }.sumOf { FinanceMath.balance(it, w.transactions) }
                        Text(money(sum), fontWeight = FontWeight.Bold, color = if (sum < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
        return
    }
    // Внутри банка: счета и карты с остатками, и куда относить операции из его уведомлений
    val list = groups[bank].orEmpty()
    item(key = "bank_head") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { setBank(null) }) { Text("← Банки") }
            Text(if (bank.isEmpty()) "Без банка" else bank, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text(money(list.filter { !it.archived && it.includeInTotal }.sumOf { FinanceMath.balance(it, w.transactions) }), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
    accountItems(vm, list, onEdit)
    item(key = "bank_add") {
        androidx.compose.material3.OutlinedButton(onClick = { onEdit(Account(newId(), "", color = PALETTE[w.accounts.size % PALETTE.size], bank = bank)) }, modifier = Modifier.fillMaxWidth()) {
            Text("+ Счёт или карта")
        }
    }
    val active = list.filter { !it.archived }
    if (bank.isNotEmpty() && active.isNotEmpty()) item(key = "bank_notif") {
        val ctx = LocalContext.current
        val tick = vm.bankMapTick
        // Имя банка, как его называют уведомления («Альфа-Банк»), и карты, с которых уже приходили операции
        val seen = remember(tick) { app.calstats.BankQueue.seen(ctx) }.map { it.substringBefore('|') to it.substringAfter('|') }
            .filter { FinanceMath.sameBank(it.first, bank) }
        val notifBank = seen.firstOrNull()?.first ?: bank
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Операции из уведомлений банка", style = MaterialTheme.typography.titleSmall)
                Text("Банк не всегда пишет, с какой карты списание. Если в уведомлении есть последние цифры карты — операция попадёт на выбранный для этой карты счёт, иначе — на счёт по умолчанию.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                AccountPicker(vm, active, "По умолчанию", "bank:$notifBank", tick)
                seen.map { it.second }.filter { it.isNotBlank() }.distinct().forEach { card -> AccountPicker(vm, active, "Карта •• $card", "card:$card", tick) }
            }
        }
    }
}

private fun LazyListScope.accountItems(vm: MainViewModel, list: List<Account>, onEdit: (Account) -> Unit) {
    val w = vm.work
    items(list, key = { "a" + it.id }) { a ->
        val bal = FinanceMath.balance(a, w.transactions)
        val credit = a.type == AccountType.CREDIT
        val available = if (credit) FinanceMath.creditAvailable(a, w.transactions) else bal
        val debt = if (credit) FinanceMath.creditDebt(a, w.transactions) else 0L
        Card(onClick = { onEdit(a) }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(a.color)), contentAlignment = Alignment.Center) {
                    Text(a.type.emoji, fontSize = 20.sp)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name + if (a.archived) " (архив)" else "", style = MaterialTheme.typography.titleMedium)
                    Text(
                        buildList {
                            add(a.type.title)
                            if (credit) {
                                add("лимит " + if (a.creditLimit > 0) money(a.creditLimit) else "не указан")
                                add("долг банку ${money(debt)}")
                                if (available < 0) add("перерасход ${money(-available)}")
                            }
                            if (!a.includeInTotal) add("не в общем балансе")
                            if (a.excludeFromSpend) add("накопления, не в расчёте")
                        }.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (credit) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text(money(available), fontWeight = FontWeight.Bold, color = if (available < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                        Text("доступно", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    Text(money(bal), fontWeight = FontWeight.Bold, color = if (bal < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
private fun AccountDialog(vm: MainViewModel, a: Account, onDismiss: () -> Unit) {
    val w = vm.work
    val exists = w.accounts.any { it.id == a.id }
    val accNow = w.account(a.id) ?: a
    val currentBalance = if (exists) FinanceMath.balance(accNow, w.transactions) else 0L
    val shownBalance = if (a.type == AccountType.CREDIT) a.creditLimit + currentBalance else currentBalance
    var name by remember { mutableStateOf(a.name) }
    var type by remember { mutableStateOf(a.type) }
    var start by remember { mutableStateOf(if (shownBalance != 0L) SplitMath.plain(shownBalance) else "") }
    var creditLimitText by remember { mutableStateOf(if (a.creditLimit != 0L) SplitMath.plain(a.creditLimit) else "") }
    var bank by remember { mutableStateOf(a.bank.takeIf { it != "?" }.orEmpty()) }
    val newBank = a.bank == "?"
    var inTotal by remember { mutableStateOf(a.includeInTotal) }
    var exclude by remember { mutableStateOf(a.excludeFromSpend) }
    var archived by remember { mutableStateOf(a.archived) }
    var color by remember { mutableStateOf(a.color) }
    var confirmDelete by remember { mutableStateOf(false) }
    var breakdown by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Счёт" else "Новый счёт") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(bank, { bank = it }, label = { Text("Банк: Альфа-Банк, Сбер, Т-Банк…") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                val banks = w.accounts.map { it.bank.trim() }.filter { it.isNotEmpty() && it != "?" }.distinct()
                if (banks.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    banks.forEach { b -> FilterChip(selected = bank == b, onClick = { bank = if (bank == b) "" else b }, label = { Text(b) }) }
                }
                OutlinedTextField(name, { name = it }, label = { Text(if (newBank) "Первый счёт: карта, накопительный, кредитка" else "Счёт: зарплатная карта, накопительный…") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AccountType.entries.forEach { t ->
                        FilterChip(selected = type == t, onClick = {
                            if (t != type) {
                                val bal = if (exists) FinanceMath.balance(accNow, w.transactions) else 0L
                                val nextShown = if (t == AccountType.CREDIT) {
                                    (SplitMath.parse(creditLimitText) ?: a.creditLimit) + bal
                                } else bal
                                start = if (nextShown != 0L) SplitMath.plain(nextShown) else ""
                            }
                            type = t
                        }, label = { Text("${t.emoji} ${t.title}") })
                    }
                }
                if (type == AccountType.CREDIT) {
                    OutlinedTextField(
                        creditLimitText, { v -> creditLimitText = v.filter { it.isDigit() || it == ',' || it == '.' } },
                        label = { Text("Кредитный лимит, ₽") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    )
                }
                OutlinedTextField(
                    start, { v -> start = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' } },
                    label = { Text(if (type == AccountType.CREDIT) "Доступно сейчас, ₽" else "Текущий остаток, ₽") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                if (type == AccountType.CREDIT) {
                    val lim = SplitMath.parse(creditLimitText) ?: 0L
                    val avail = SplitMath.parse(start)
                    Text(
                        when {
                            lim <= 0 -> "Укажите кредитный лимит — долг посчитается как лимит минус доступная сумма."
                            avail == null -> "Введите, сколько сейчас доступно на карте."
                            avail <= lim -> "Долг банку: ${money(lim - avail)}"
                            else -> "Переплата банку: ${money(avail - lim)}"
                        },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ColorPicker(color) { color = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(inTotal, { inTotal = it })
                    Text("Учитывать в общем балансе")
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(exclude, { exclude = it })
                    Text("Накопления — не учитывать в «можно тратить»")
                }
                if (exists) Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(archived, { archived = it })
                    Text("В архиве")
                }
                if (exists) TextButton(onClick = { breakdown = true }) { Text("Разбор остатка") }
                if (exists) TextButton(onClick = { confirmDelete = true }) { Text("Удалить счёт", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    val base = FinanceOps.ensureDefaults(ws)
                    val cur = base.account(a.id) ?: a
                    val net = FinanceMath.netForAccount(cur.id, base.transactions)
                    val limitKop = if (type == AccountType.CREDIT) (SplitMath.parse(creditLimitText) ?: 0L) else 0L
                    val entered = SplitMath.parse(start)
                    val targetBalance = if (type == AccountType.CREDIT) {
                        val available = entered ?: if (exists && a.type == AccountType.CREDIT) {
                            cur.creditLimit + FinanceMath.balance(cur, base.transactions)
                        } else limitKop
                        available - limitKop
                    } else entered ?: 0L
                    FinanceOps.upsertAccount(base, cur.copy(
                        name = name.trim(), type = type, startBalance = targetBalance - net,
                        adjustment = 0L, balanceDate = null, creditLimit = limitKop,
                        includeInTotal = inTotal, excludeFromSpend = exclude, archived = archived, color = color, bank = bank.trim(),
                    ))
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
    if (breakdown) {
        val from = accNow.balanceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val accTxs = w.transactions.filter { it.accountId == accNow.id || it.toAccountId == accNow.id }
        val counted = accTxs.filter { from == null || !it.localDate.isBefore(from) }
        AlertDialog(
            onDismissRequest = { breakdown = false },
            title = { Text("Остаток «${a.name}»") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Начальный остаток: ${money(accNow.startBalance)}" + (from?.let { " на ${Fmt.date(it)}" } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    if (accNow.adjustment != 0L) Text(
                        "Ручная поправка к остатку: " + (if (accNow.adjustment > 0) "+" else "−") + money(kotlin.math.abs(accNow.adjustment)),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Операций учтено: ${counted.size}" +
                            (if (accTxs.size > counted.size) ", пропущено до даты остатка: ${accTxs.size - counted.size}" else ""),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    counted.sortedByDescending { it.localDate }.take(10).forEach { t ->
                        val sign = when (t.type) {
                            TxType.EXPENSE -> if (t.accountId == a.id) "−" else ""
                            TxType.INCOME -> if (t.accountId == a.id) "+" else ""
                            TxType.TRANSFER -> if (t.accountId == a.id) "−" else "+"
                        }
                        Text(
                            "${Fmt.dateNoYear(t.localDate)} · $sign${money(t.amount)} ${t.note}".trim(),
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    androidx.compose.material3.HorizontalDivider()
                    Text("Итого: ${money(FinanceMath.balance(accNow, w.transactions))}", style = MaterialTheme.typography.titleSmall)
                    if (from != null) Text(
                        "Если остаток уже был с учётом трат этого дня, поставьте дату на день раньше.",
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { breakdown = false }) { Text("Понятно") } },
        )
    }
    if (confirmDelete) {
        val n = w.transactions.count { it.accountId == a.id || it.toAccountId == a.id }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить «${a.name}»?") },
            text = { Text("Вместе с операциями этого счёта ($n). Чтобы сохранить историю, лучше отправить счёт в архив.") },
            confirmButton = {
                TextButton(onClick = {
                    vm.updateWork { FinanceOps.deleteAccount(it, a.id) }
                    confirmDelete = false
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

// ======================= ОПЕРАЦИЯ =======================

/** Компактный выпадающий выбор — вместо длинного ряда чипов. */
@Composable
internal fun <T> CompactDropdown(
    label: String, selectedText: String, items: List<T>, itemLabel: (T) -> String,
    onPick: (T) -> Unit, leading: (@Composable () -> Unit)? = null,
    itemLeading: (@Composable (T) -> Unit)? = null,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded, onExpandedChange = { expanded = !expanded }) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            singleLine = true,
            label = { Text(label) },
            leadingIcon = leading,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor().fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            itemLeading?.invoke(item)
                            Text(itemLabel(item))
                        }
                    },
                    onClick = { onPick(item); expanded = false },
                )
            }
        }
    }
}

/** Добавление и изменение операции; закрыли окно — введённое сохраняется. */
@Composable
fun TxSheet(vm: MainViewModel, t: Transaction, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val w = vm.work
    val exists = w.transactions.any { it.id == t.id }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember { mutableStateOf(t.type) }
    var amount by remember { mutableStateOf(if (t.amount > 0) SplitMath.plain(t.amount) else "") }
    var account by remember { mutableStateOf(t.accountId) }
    var toAccount by remember { mutableStateOf(t.toAccountId ?: w.accounts.firstOrNull { it.id != t.accountId && !it.archived }?.id) }
    var category by remember { mutableStateOf(t.categoryId) }
    var addCategory by remember { mutableStateOf(false) }
    var categoryTouched by remember { mutableStateOf(t.categoryId != null) }
    var autoCategory by remember { mutableStateOf<String?>(null) }
    var date by remember { mutableStateOf(t.localDate) }
    var note by remember { mutableStateOf(t.note) }
    var photo by remember { mutableStateOf(t.photo) }
    var aiPhoto by remember { mutableStateOf(false) }
    val photoFile = remember { java.io.File(ctx.filesDir, "receipts").apply { mkdirs() }.let { java.io.File(it, "${t.id}.jpg") } }
    val captureFile = remember { java.io.File(ctx.cacheDir, "camera").apply { mkdirs() }.let { java.io.File(it, "receipt-${t.id}.jpg") } }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && captureFile.length() > 0 && AtRestFiles.encryptPlainInto(ctx, captureFile, photoFile)) {
            photo = "receipts/${t.id}.jpg"
        }
        captureFile.delete()
    }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) runCatching {
            if (AtRestFiles.importUri(ctx, uri, photoFile) != null) photo = "receipts/${t.id}.jpg"
        }
    }
    var done by remember { mutableStateOf(false) }
    var links by remember { mutableStateOf<List<Pair<String, (app.calstats.work.Workspace) -> app.calstats.work.Workspace>>?>(null) }
    var linkChosen by remember { mutableStateOf<Set<Int>>(emptySet()) }
    val accounts = w.accounts.filter { !it.archived || it.id == t.accountId }

    LaunchedEffect(note, type) {
        if (type == TxType.TRANSFER || categoryTouched) return@LaunchedEffect
        val guess = app.calstats.work.FinanceOps.guessCategory(w, type, note)
        if (guess != null) {
            category = guess
            autoCategory = guess
        } else if (autoCategory != null && category == autoCategory) {
            category = null
            autoCategory = null
        }
    }

    fun save(): Boolean {
        if (done) return false
        val a = SplitMath.parse(amount) ?: return false
        if (a <= 0) return false
        if (type == TxType.TRANSFER && (toAccount == null || toAccount == account)) return false
        done = true
        var rulesFired = 0
        vm.updateWork {
            val saved = FinanceOps.upsertTx(
                it,
                t.copy(
                    type = type, amount = a, accountId = account,
                    toAccountId = if (type == TxType.TRANSFER) toAccount else null,
                    categoryId = if (type == TxType.TRANSFER) null else category,
                    date = date.toString(), note = note.trim(), photo = photo,
                ),
            )
            // Запоминаем выбор категории: следующие операции с тем же названием получат её сами
            val learned = if (type != TxType.TRANSFER) FinanceOps.learnRule(saved, note.trim(), category) else saved
            // Правила «если — то» — только для нового расхода
            if (!exists && type == TxType.EXPENSE) {
                val txNew = learned.transactions.lastOrNull()
                if (txNew != null) {
                    val (withRules, fired) = app.calstats.work.AutoRules.apply(learned, txNew)
                    rulesFired = fired
                    withRules
                } else learned
            } else learned
        }
        if (rulesFired > 0) vm.message = "Правила «если — то»: сработало $rulesFired"
        return true
    }

    /** Если это похоже на заправку, предложить записать её в «Авто». */
    fun carSuggestion(amountKop: Long): app.calstats.work.CarEvent? {
        if (type != TxType.EXPENSE || w.cars.isEmpty()) return null
        val cat = w.category(category)?.name?.lowercase().orEmpty()
        val txt = note.lowercase()
        val fuel = cat.contains("авто") ||
            listOf("заправ", "азс", "бензин", "топлив", "лукойл", "роснефт", "газпромнефт", "тнк", "shell").any { txt.contains(it) }
        if (!fuel) return null
        val car = w.cars.first()
        if (w.carEvents.any { it.carId == car.id && it.type == app.calstats.work.CarEventType.FUEL && it.date == date.toString() && it.cost == amountKop }) return null
        return app.calstats.work.CarEvent(app.calstats.work.newId(), car.id, app.calstats.work.CarEventType.FUEL, date.toString(), cost = amountKop, note = note.trim())
    }

    /** Похоже на покупку техники — предложить карточку имущества. */
    fun propertySuggestion(amountKop: Long): app.calstats.work.PropertyItem? {
        if (type != TxType.EXPENSE) return null
        val txt = note.lowercase()
        val tech = listOf(
            "холодильник", "стиральн", "телевизор", "ноутбук", "пылесос", "микроволн", "плит", "кондиционер",
            "смартфон", "телефон", "техник", "монитор", "наушник", "кофеварк", "мультиварк", "духовк", "компьютер",
            "мебель", "диван", "кресло",
        )
        if (tech.none { txt.contains(it) }) return null
        val title = note.trim().ifBlank { "Вещь" }
        if (w.property.any { it.name.equals(title, ignoreCase = true) }) return null
        return app.calstats.work.PropertyItem(app.calstats.work.newId(), title, price = amountKop, bought = date.toString(), warrantyUntil = date.plusYears(1).toString())
    }

    /** Похоже на покупку книги — предложить добавить в «Чтение». */
    fun bookSuggestion(): app.calstats.work.Book? {
        if (type != TxType.EXPENSE) return null
        val txt = note.lowercase()
        val cat = w.category(category)?.name?.lowercase().orEmpty()
        val isBook = listOf("книг", "учебник", "самоучител", "сборник").any { txt.contains(it) } || cat.contains("образован")
        if (!isBook) return null
        val title = note.trim().ifBlank { "Книга" }
        if (w.readBooks.any { it.title.equals(title, ignoreCase = true) }) return null
        return app.calstats.work.Book(app.calstats.work.newId(), title, status = app.calstats.work.BookStatus.PLAN)
    }

    /** Похоже на покупку техники — предложить сохранить гарантию в «Документы». */
    fun warrantySuggestion(): app.calstats.work.Document? {
        if (type != TxType.EXPENSE) return null
        val txt = note.lowercase()
        val tech = listOf(
            "холодильник", "стиральн", "телевизор", "ноутбук", "пылесос", "микроволн", "плит", "кондиционер",
            "смартфон", "телефон", "техник", "монитор", "наушник", "кофеварк", "мультиварк", "духовк", "компьютер",
        )
        if (tech.none { txt.contains(it) }) return null
        val title = note.trim()
        if (title.isBlank()) return null
        if (w.documents.any { it.title.equals(title, ignoreCase = true) && it.kind == app.calstats.work.DocKind.WARRANTY }) return null
        return app.calstats.work.Document(
            id = app.calstats.work.newId(), kind = app.calstats.work.DocKind.WARRANTY, title = title,
            issued = date.toString(), expires = date.plusYears(1).toString(), remindDays = 14,
            note = "Покупка " + SplitMath.money(SplitMath.parse(amount) ?: 0) + " ₽",
        )
    }

    ModalBottomSheet(onDismissRequest = {
        if (save() && !exists) vm.message = "Операция сохранена"
        onDismiss()
    }, sheetState = sheet) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).navigationBarsPadding().imePadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                TxType.entries.forEachIndexed { i, tt ->
                    SegmentedButton(
                        selected = type == tt,
                        onClick = {
                            type = tt
                            if (w.category(category)?.income != (tt == TxType.INCOME)) category = null
                            categoryTouched = false
                            autoCategory = null
                        },
                        shape = SegmentedButtonDefaults.itemShape(i, TxType.entries.size),
                        label = { Text(tt.title) },
                    )
                }
            }
            OutlinedButton(onClick = { onDismiss(); vm.newDebt = true }, modifier = Modifier.fillMaxWidth()) {
                Text("💳 Долг — открыть форму долга")
            }
            OutlinedTextField(
                value = amount,
                onValueChange = { v -> amount = v.filter { it.isDigit() || it == ',' || it == '.' } },
                label = { Text("Сумма, ₽") },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineMedium.copy(
                    color = when (type) {
                        TxType.INCOME -> INCOME_C
                        TxType.EXPENSE -> MaterialTheme.colorScheme.onSurface
                        TxType.TRANSFER -> MaterialTheme.colorScheme.onSurface
                    },
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.fillMaxWidth(),
            )
            val selectedAcc = accounts.firstOrNull { it.id == account }
            CompactDropdown(
                label = if (type == TxType.TRANSFER) "Откуда" else "Счёт",
                selectedText = selectedAcc?.let { "${it.type.emoji} ${it.name}" } ?: "Выберите счёт",
                items = accounts, itemLabel = { "${it.type.emoji} ${it.name}" }, onPick = { account = it.id },
            )
            val cutoff = selectedAcc?.balanceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (cutoff != null && date.isBefore(cutoff)) {
                Text(
                    "Дата операции раньше даты остатка (${Fmt.dateNoYear(cutoff)}) — на остаток этого счёта она не повлияет. Измените дату или дату остатка в настройках счёта.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
            }
            if (selectedAcc?.includeInTotal == false) {
                Text(
                    "Этот счёт отключён от общего баланса — операция не изменит «Все счета».",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                )
            }
            if (type == TxType.TRANSFER) {
                val destinations = accounts.filter { it.id != account }
                val selectedTo = destinations.firstOrNull { it.id == toAccount }
                CompactDropdown(
                    label = "Куда", selectedText = selectedTo?.let { "${it.type.emoji} ${it.name}" } ?: "Выберите счёт",
                    items = destinations, itemLabel = { "${it.type.emoji} ${it.name}" }, onPick = { toAccount = it.id },
                )
            } else {
                val catOptions = FinanceOps.sortedCategories(w.finCategories.filter { it.income == (type == TxType.INCOME) && !it.archived })
                val selectedCat = catOptions.firstOrNull { it.id == category }
                val catLeading: (@Composable () -> Unit)? = if (selectedCat != null) { { CatGlyph(selectedCat.vector, selectedCat.emoji) } } else null
                CompactDropdown(
                    label = "Категория", selectedText = selectedCat?.name ?: "Без категории",
                    items = catOptions, itemLabel = { it.name },
                    onPick = { c -> category = c.id; categoryTouched = true; autoCategory = null },
                    leading = catLeading, itemLeading = { c -> CatGlyph(c.vector, c.emoji) },
                )
                TextButton(onClick = { addCategory = true }) { Text("+ Своя категория") }
                if (!categoryTouched && category != null) Text(
                    "Категория подобрана автоматически — нажмите другую, чтобы поправить.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (addCategory) CategoryDialog(vm, income = type == TxType.INCOME, onDismiss = { addCategory = false }) { id ->
                    category = id
                    categoryTouched = true
                    autoCategory = null
                    addCategory = false
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = date == vm.today, onClick = { date = vm.today }, label = { Text("Сегодня") })
                FilterChip(selected = date == vm.today.minusDays(1), onClick = { date = vm.today.minusDays(1) }, label = { Text("Вчера") })
                OutlinedButton(onClick = { pickDate(ctx, date) { date = it } }) { Text(Fmt.dateNoYear(date)) }
            }
            OutlinedTextField(note, { note = it }, label = { Text("Комментарий") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            // Фото чека
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (photo != null) {
                    val bmp = remember(photo) { runCatching { android.graphics.BitmapFactory.decodeFile(AtRestFiles.materialize(ctx, photoFile).path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }) }.getOrNull() }
                    bmp?.let {
                        androidx.compose.foundation.Image(it.asImageBitmap(), "Чек", Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).clickable {
                            val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", AtRestFiles.materialize(ctx, photoFile))
                            runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg").addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                        }, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                    }
                    TextButton(onClick = { photo = null; AtRestFiles.delete(ctx, photoFile) }) { Text("Убрать фото") }
                    OutlinedButton(onClick = { aiPhoto = true }) { Text("✨ ИИ") }
                } else {
                    OutlinedButton(onClick = {
                        runCatching {
                            captureFile.delete()
                            captureFile.parentFile?.mkdirs()
                            captureFile.createNewFile()
                            takePhoto.launch(androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", captureFile))
                        }
                    }) { Text("📷 Фото чека") }
                    OutlinedButton(onClick = { pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("🖼") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (exists) OutlinedButton(onClick = {
                    done = true
                    vm.updateWork { FinanceOps.deleteTx(it, t.id) }
                    onDismiss()
                }, modifier = Modifier.height(52.dp)) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_delete), "Удалить") }
                Button(onClick = {
                    if (save()) {
                        val a = SplitMath.parse(amount) ?: 0
                        val list = mutableListOf<Pair<String, (app.calstats.work.Workspace) -> app.calstats.work.Workspace>>()
                        if (!exists) {
                            carSuggestion(a)?.let { ev ->
                                list += ("Заправка в «Авто»: " + SplitMath.money(ev.cost)) to { ws: app.calstats.work.Workspace -> ws.copy(carEvents = ws.carEvents + ev) }
                            }
                            bookSuggestion()?.let { b ->
                                list += ("Книга в «Чтение»: " + b.title) to { ws: app.calstats.work.Workspace -> ws.copy(readBooks = ws.readBooks + b) }
                            }
                            warrantySuggestion()?.let { d ->
                                list += ("Гарантия в «Документы»: " + d.title) to { ws: app.calstats.work.Workspace -> ws.copy(documents = ws.documents + d) }
                            }
                            propertySuggestion(a)?.let { item ->
                                list += ("Имущество: " + item.name + " · " + SplitMath.money(item.price)) to { ws: app.calstats.work.Workspace -> ws.copy(property = ws.property + item) }
                            }
                        }
                        if (list.isEmpty()) onDismiss() else { links = list; linkChosen = list.indices.toSet() }
                    }
                }, enabled = (SplitMath.parse(amount) ?: 0) > 0, modifier = Modifier.weight(1f).height(52.dp)) {
                    Text(if (exists) "Сохранить" else "Добавить")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
    if (aiPhoto && photo != null) {
        AiPhotoEditDialog(
            vm = vm,
            path = photo!!,
            onDismiss = { aiPhoto = false },
            save = { bmp ->
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val bytes = java.io.ByteArrayOutputStream()
                        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, bytes)
                        AtRestFiles.writeFromStream(ctx, photoFile, bytes.toByteArray().inputStream(), 10L * 1024 * 1024)
                        "receipts/${t.id}.jpg"
                    }.getOrNull()
                }
            },
            onSaved = { newPath -> photo = newPath; aiPhoto = false },
        )
    }
    links?.let { list ->
        AlertDialog(
            onDismissRequest = { links = null; onDismiss() },
            title = { Text("Добавить ещё?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Из этой покупки можно записать:", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    list.forEachIndexed { i, (label, _) ->
                        Row(
                            Modifier.fillMaxWidth().clickable { linkChosen = if (i in linkChosen) linkChosen - i else linkChosen + i },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(i in linkChosen, { linkChosen = if (i in linkChosen) linkChosen - i else linkChosen + i })
                            Text(label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = linkChosen.isNotEmpty(), onClick = {
                    val chosen = linkChosen.sorted().map { list[it].second }
                    links = null
                    vm.updateWork { ws -> chosen.fold(ws) { acc, f -> f(acc) } }
                    vm.message = "Добавлено связанных записей: ${chosen.size}"
                    onDismiss()
                }) { Text("Добавить") }
            },
            dismissButton = { TextButton(onClick = { links = null; onDismiss() }) { Text("Только расход") } },
        )
    }
}

@Composable
private fun ImportDialog(vm: MainViewModel, rows: List<BankImport.Row>, onDismiss: () -> Unit) {
    val w = vm.work
    var account by remember { mutableStateOf(w.accounts.firstOrNull { !it.archived }?.id) }
    val from = rows.minOf { it.date }
    val to = rows.maxOf { it.date }
    val exp = rows.filter { it.amount < 0 }.sumOf { -it.amount }
    val inc = rows.filter { it.amount > 0 }.sumOf { it.amount }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Импорт выписки") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Найдено операций: ${rows.size}\n${Fmt.range(from, to)}\nРасходы ${money(exp)} · доходы ${money(inc)}")
                if (w.accounts.none { !it.archived }) Text("Сначала создайте счёт", color = MaterialTheme.colorScheme.error)
                val impAccounts = w.accounts.filter { !it.archived }
                val impAccount = impAccounts.firstOrNull { it.id == account }
                CompactDropdown("На какой счёт загрузить", impAccount?.let { "${it.type.emoji} ${it.name}" } ?: "Выберите счёт", impAccounts, { "${it.type.emoji} ${it.name}" }, { account = it.id })
                Text(
                    "Категории подберутся автоматически, их можно поправить. Повторная загрузка той же выписки дублей не создаст.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = account != null, onClick = {
                val acc = account ?: return@TextButton
                var added = 0
                var matched = 0
                var skipped = 0
                vm.updateWork { ws: Workspace ->
                    val base = FinanceOps.ensureDefaults(ws)
                    val txs = BankImport.toTransactions(rows, acc, base.finCategories, "Выписка").map { tx ->
                        val guess = FinanceOps.guessCategory(base, tx.type, tx.note)
                        if (guess != null) tx.copy(categoryId = guess) else tx
                    }
                    // Защита от дублей: та же операция могла уже прийти уведомлением или быть в прошлой выписке
                    var probe = base
                    val fresh = txs.filter { tx ->
                        if (FinanceOps.isDuplicate(probe, tx)) { skipped++; false }
                        else { probe = probe.copy(transactions = probe.transactions + tx); true }
                    }
                    val r = FinanceOps.importTxs(base, fresh)
                    added = r.second
                    var w2 = r.first
                    // Сверка с плановыми платежами: списание из выписки закрывает платёж
                    for (tx in fresh) {
                        val rec = FinanceOps.matchRecurring(w2, tx) ?: continue
                        w2 = FinanceOps.markRecurringPaid(w2, rec.id)
                        matched++
                    }
                    w2
                }
                vm.message = "Загружено операций: $added" +
                    (if (matched > 0) " · совпало с платежами: $matched" else "") +
                    (if (skipped > 0) " · пропущено дублей: $skipped" else "")
                onDismiss()
            }) { Text("Загрузить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Suppress("unused")
private fun keepTypes(c: FinCategory) = c


/** Прогноз до зарплаты (дни зарплаты — в настройке карточки). */
private fun LazyListScope.forecastCard(vm: MainViewModel) {
    if (vm.work.accounts.none { !it.archived }) return
    item(key = "forecast") {
        val ctx = LocalContext.current
        val sp = remember { ctx.getSharedPreferences("finance", android.content.Context.MODE_PRIVATE) }
        var paydays by remember { mutableStateOf(sp.getString("paydays", "5,20")!!.split(',').mapNotNull { it.trim().toIntOrNull() }) }
        var edit by remember { mutableStateOf(false) }
        var whatIf by remember { mutableStateOf(false) }
        val f = remember(vm.work, paydays, vm.today) { app.calstats.work.Forecast.compute(vm.work, vm.today, paydays) }
        Card(onClick = { edit = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("До зарплаты ${f.days} ${Fmt.plural(f.days, "день", "дня", "дней")} · ${Fmt.dateNoYear(f.payday)}", style = MaterialTheme.typography.titleSmall)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Можно тратить в день", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(money(f.perDay), style = MaterialTheme.typography.titleLarge, maxLines = 1, softWrap = false)
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Останется при обычных тратах", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                        Text(SplitMath.money(f.left, sign = true), style = MaterialTheme.typography.titleLarge,
                            color = if (f.left < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface, maxLines = 1, softWrap = false)
                    }
                }
                Text("Средние траты ${money(f.avgDay)}/день" + if (f.bills > 0) " · платежи до зарплаты ${money(f.bills)}" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val sav = app.calstats.work.FinanceMath.savings(vm.work)
                if (sav > 0) Text("Накопления ${money(sav)} в расчёт не входят",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (f.left < 0) Text("⚠ При таком темпе денег не хватит — сократите траты до ${money(f.perDay)} в день", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
        TextButton(onClick = { whatIf = true }) { Text("🧮 Что если потратить?") }
        if (edit) {
            var txt by remember { mutableStateOf(paydays.joinToString(", ")) }
            AlertDialog(
                onDismissRequest = { edit = false },
                title = { Text("Дни зарплаты") },
                text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Числа месяца через запятую, например «5, 20» (аванс и зарплата).", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(txt, { txt = it.filter { c -> c.isDigit() || c == ',' || c == ' ' } }, singleLine = true)
                } },
                confirmButton = { TextButton(onClick = {
                    val l = txt.split(',').mapNotNull { it.trim().toIntOrNull()?.takeIf { d -> d in 1..31 } }.distinct().sorted()
                    if (l.isNotEmpty()) { paydays = l; sp.edit().putString("paydays", l.joinToString(",")).apply() }
                    edit = false
                }) { Text("Сохранить") } },
                dismissButton = { TextButton(onClick = { edit = false }) { Text("Отмена") } },
            )
        }
        if (whatIf) {
            var amount by remember { mutableStateOf("") }
            val extra = SplitMath.parse(amount) ?: 0L
            val leftAfter = f.left - extra
            val perAfter = ((f.balance - f.bills - extra) / f.days).coerceAtLeast(0)
            AlertDialog(
                onDismissRequest = { whatIf = false },
                title = { Text("Что если потратить?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(amount, { v -> amount = v.filter { it.isDigit() || it == ',' || it == '.' } },
                            label = { Text("Сумма покупки, ₽") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        Text("До зарплаты ${f.days} дн. · останется ${SplitMath.money(leftAfter, sign = true)}", style = MaterialTheme.typography.bodyMedium)
                        Text("Можно тратить в день: ${money(perAfter)}", style = MaterialTheme.typography.titleMedium)
                        if (leftAfter < 0) Text("⚠ Денег до зарплаты не хватит", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(onClick = { whatIf = false }) { Text("Понятно") } },
            )
        }
    }
}

// ======================= КАТЕГОРИИ =======================

private data class CatIcon(val emoji: String, val label: String, val keys: String)

/** Стандартный набор значков для категорий: эмодзи + понятная подпись для поиска. */
private val CAT_ICONS = listOf(
    CatIcon("🏷", "Категория", "категория тег прочее"),
    CatIcon("💼", "Работа", "работа зарплата"),
    CatIcon("🏠", "Дом", "дом жилье"),
    CatIcon("🚗", "Авто", "машина авто"),
    CatIcon("🍽", "Кафе и рестораны", "еда кафе ресторан"),
    CatIcon("🛒", "Продукты", "продукты магазин"),
    CatIcon("💊", "Здоровье", "здоровье аптека лекарства"),
    CatIcon("🎁", "Подарки", "подарки"),
    CatIcon("📚", "Образование", "образование книги учеба"),
    CatIcon("✈", "Путешествия", "путешествия отпуск"),
    CatIcon("🎉", "Развлечения", "развлечения праздник"),
    CatIcon("🐾", "Животные", "животные питомцы"),
    CatIcon("👕", "Одежда", "одежда обувь"),
    CatIcon("💳", "Карты и кредиты", "карта кредит банк"),
    CatIcon("📱", "Связь", "связь телефон мобильный"),
    CatIcon("🔧", "Ремонт", "ремонт инструменты"),
    CatIcon("🎓", "Учёба", "учеба школа университет"),
    CatIcon("☕", "Кофе", "кофе напитки"),
    CatIcon("🏋", "Спорт", "спорт фитнес тренировка"),
    CatIcon("🧾", "Платежи и квитанции", "платежи квитанции счета"),
    CatIcon("🎬", "Кино", "кино фильмы"),
    CatIcon("🧸", "Игрушки", "игрушки дети"),
    CatIcon("🚿", "Душ", "душ ванная гигиена"),
    CatIcon("🪴", "Растения", "растения цветы дача"),
    CatIcon("👶", "Дети", "дети ребенок малыш"),
    CatIcon("🧒", "Ребёнок", "дети ребенок"),
    CatIcon("🍼", "Малыш", "дети малыш питание"),
    CatIcon("🎒", "Школа", "дети школа ранец"),
    CatIcon("🏫", "Садик и школа", "дети садик школа"),
    CatIcon("👨‍👩‍👧", "Семья", "семья дети родители"),
    CatIcon("👪", "Родители и дети", "семья родители дети"),
    CatIcon("👵", "Бабушка", "родители бабушка"),
    CatIcon("👴", "Дедушка", "родители дедушка"),
    CatIcon("🧓", "Родители", "родители старшие"),
    CatIcon("❤️", "Забота", "забота родители семья"),
    CatIcon("🏡", "Дом родителей", "родители дом дача"),
    CatIcon("⚖️", "Алименты и юрист", "алименты суд юрист права"),
    CatIcon("💔", "Развод", "развод алименты семья"),
    CatIcon("💸", "Выплаты", "алименты выплаты перевод деньги"),
    CatIcon("👨‍👧", "Отец и ребёнок", "алименты дети отец"),
    CatIcon("👩‍👦", "Мать и ребёнок", "алименты дети мать"),
    CatIcon("🤝", "Поддержка", "алименты поддержка помощь"),
    CatIcon("🚕", "Такси", "такси транспорт"),
    CatIcon("🚌", "Транспорт", "транспорт автобус метро"),
    CatIcon("⛽", "Бензин", "бензин заправка азс"),
    CatIcon("🅿", "Парковка", "парковка"),
    CatIcon("🚙", "Машина", "авто машина"),
    CatIcon("🛁", "Ванна", "ванна гигиена"),
    CatIcon("🧼", "Гигиена", "мыло гигиена"),
    CatIcon("🚽", "Туалет", "туалет сантехника"),
    CatIcon("🪥", "Зубная щётка", "зубы гигиена"),
    CatIcon("🧻", "Бумага", "бумага туалетная"),
    CatIcon("🧹", "Уборка", "уборка клининг"),
    CatIcon("🧺", "Хозтовары", "хозтовары быт"),
    CatIcon("🔌", "Электричество", "электричество свет"),
    CatIcon("💧", "Вода", "вода"),
    CatIcon("🔥", "Газ и отопление", "газ отопление"),
    CatIcon("🏘", "ЖКХ", "жкх квартплата коммуналка"),
    CatIcon("🗑", "Мусор", "мусор вывоз"),
    CatIcon("🏗", "Стройка", "стройка ремонт"),
    CatIcon("🪑", "Мебель", "мебель"),
    CatIcon("🖥", "Техника", "техника электроника"),
    CatIcon("📷", "Фото и видео", "фото видео"),
    CatIcon("🎨", "Хобби", "хобби творчество"),
    CatIcon("🧶", "Рукоделие", "рукоделие вязание"),
    CatIcon("🚴", "Велосипед", "велосипед спорт"),
    CatIcon("🏊", "Бассейн", "бассейн плавание"),
    CatIcon("🧘", "Йога", "йога медитация"),
    CatIcon("🧠", "Психолог", "психолог терапия"),
    CatIcon("🧑‍⚕️", "Врач", "врач медицина"),
    CatIcon("💉", "Анализы", "анализы врач"),
    CatIcon("🏥", "Больница", "больница клиника"),
    CatIcon("🦷", "Стоматология", "зубы стоматолог"),
    CatIcon("💄", "Красота", "красота косметика"),
    CatIcon("✂", "Стрижка", "стрижка парикмахер"),
    CatIcon("🐶", "Собака", "собака питомец"),
    CatIcon("🐱", "Кошка", "кошка питомец"),
    CatIcon("🌸", "Цветы", "цветы букет"),
    CatIcon("🎵", "Музыка", "музыка"),
    CatIcon("🎮", "Игры", "игры"),
    CatIcon("📺", "ТВ", "тв телевизор"),
    CatIcon("🏖", "Отпуск", "отпуск пляж"),
    CatIcon("🏨", "Отель", "отель гостиница"),
    CatIcon("🎂", "День рождения", "день рождения"),
    CatIcon("💍", "Свадьба", "свадьба"),
    CatIcon("🎊", "Праздник", "праздник"),
    CatIcon("🏦", "Банк", "банк кредит"),
    CatIcon("📈", "Инвестиции", "инвестиции"),
    CatIcon("💰", "Накопления", "накопления сбережения"),
    CatIcon("🎯", "Цели", "цели"),
    CatIcon("🛡", "Страховка", "страховка осаго"),
    CatIcon("🏛", "Налоги и госуслуги", "налоги госуслуги"),
    CatIcon("📦", "Доставка", "доставка"),
    CatIcon("📮", "Почта", "почта"),
    CatIcon("🧳", "Багаж", "багаж"),
    CatIcon("🎫", "Билеты", "билеты"),
    CatIcon("🪪", "Документы", "документы паспорт"),
    CatIcon("🧑‍💼", "Подработка", "подработка фриланс"),
    CatIcon("📊", "Бизнес", "бизнес"),
    CatIcon("🛠", "Сервис", "сервис услуги"),
    CatIcon("🔄", "Подписки", "подписки"),
    CatIcon("🌐", "Интернет", "интернет"),
    CatIcon("📰", "Газеты и журналы", "газеты журналы"),
    CatIcon("🤲", "Благотворительность", "благотворительность пожертвование помощь charity"),
    CatIcon("🫶", "Добрые дела", "добрые дела волонтерство помощь"),
    CatIcon("🎗️", "Фонд и поддержка", "фонд благотворительность поддержка"),
    CatIcon("🐕", "Приют", "приют собака помощь животным"),
    CatIcon("💡", "Свет и лампы", "свет лампы электрика"),
    CatIcon("🥗", "Здоровое питание", "питание салат"),
    CatIcon("🥐", "Выпечка", "выпечка хлеб"),
    CatIcon("🍔", "Фастфуд", "фастфуд бургер"),
    CatIcon("🍷", "Алкоголь", "алкоголь вино"),
    CatIcon("🚭", "Курение", "курение сигареты"),
    CatIcon("👓", "Очки", "очки зрение"),
    CatIcon("👜", "Сумки", "сумка аксессуар"),
    CatIcon("⌚", "Часы", "часы аксессуар"),
    CatIcon("💻", "Компьютер", "компьютер ноутбук"),
    CatIcon("🖨️", "Печать", "печать принтер"),
    CatIcon("🧑‍🏫", "Репетитор", "репетитор учитель"),
    CatIcon("🧑‍💻", "IT и фриланс", "айти программирование фриланс"),
    CatIcon("🚚", "Грузоперевозки", "грузоперевозки доставка груз"),
    CatIcon("🏢", "Офис", "офис аренда"),
    CatIcon("🐦", "Птицы", "птицы попугай"),
    CatIcon("🐠", "Рыбы", "рыбы аквариум"),
    CatIcon("🐹", "Грызуны", "хомяк грызун"),
    CatIcon("🌱", "Семена и рассада", "семена рассада"),
    CatIcon("🥋", "Единоборства", "единоборства карате"),
    CatIcon("⛷️", "Лыжи", "лыжи снег"),
    CatIcon("🏓", "Настольный теннис", "теннис"),
    CatIcon("🎸", "Гитара", "гитара музыка"),
    CatIcon("🎹", "Фортепиано", "фортепиано пианино музыка"),
    CatIcon("🎤", "Караоке", "караоке пение"),
    CatIcon("🧴", "Уход за кожей", "крем косметика"),
    CatIcon("🪒", "Бритьё", "бритва"),
    CatIcon("🛣️", "Платные дороги", "дорога платная"),
    CatIcon("🚔", "Штрафы", "штрафы гибдд"),
    CatIcon("🧑‍🎨", "Творчество и курсы", "творчество рисование курсы"),
    CatIcon("🛏️", "Спальня", "кровать спальня"),
    CatIcon("🍵", "Чай", "чай напитки"),
    CatIcon("🫖", "Чайник", "чайник чай заварка"),
    CatIcon("🛞", "Шины", "шины колеса авто"),
    CatIcon("🧰", "Инструменты", "инструменты ремонт"),
    CatIcon("🧑‍🔧", "Мастер", "мастер ремонт"),
    CatIcon("🏧", "Банкомат", "банкомат снятие"),
    CatIcon("👔", "Рубашка", "рубашка одежда рубашки"),
    CatIcon("👚", "Футболка и блузка", "футболка блузка одежда"),
    CatIcon("👗", "Платье", "платье одежда"),
    CatIcon("👖", "Джинсы и брюки", "джинсы брюки одежда"),
    CatIcon("👟", "Кроссовки", "кроссовки обувь"),
    CatIcon("👞", "Туфли", "туфли обувь"),
    CatIcon("🧢", "Кепка", "кепка головной убор одежда"),
    CatIcon("🩳", "Шорты", "шорты одежда"),
    CatIcon("🧦", "Носки", "носки одежда"),
)

@Composable
internal fun CatIconPicker(vm: MainViewModel, emoji: String, taken: Set<String> = emptySet(), onEmoji: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    val q = query.trim().lowercase().replace('ё', 'е')
    val hidden = vm.work.hiddenCatIcons.toSet()
    val icons = (if (q.isBlank()) VECTOR_CAT_ICONS else VECTOR_CAT_ICONS.filter {
        it.label.lowercase().replace('ё', 'е').contains(q) || it.keys.lowercase().replace('ё', 'е').contains(q)
    }).distinctBy { it.key }.filter { it.key !in taken && it.key !in hidden }
    Text(
        "Значки одного линейного стиля — как в разделах приложения. Значки, уже занятые другими категориями этого типа, скрыты.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    OutlinedTextField(query, { query = it }, label = { Text("Поиск значка") }, singleLine = true)
    if (icons.isEmpty()) Text(
        "Ничего не найдено — измените запрос.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        icons.forEach { ic ->
            FilterChip(selected = emoji == ic.key, onClick = { onEmoji(ic.key) }, label = {
                Icon(androidx.compose.ui.res.painterResource(ic.res), ic.label, Modifier.size(22.dp))
            })
        }
    }
    if (emoji.isNotBlank() && VECTOR_CAT_ICONS.any { it.key == emoji }) {
        TextButton(onClick = {
            vm.updateWork { ws -> ws.copy(hiddenCatIcons = (ws.hiddenCatIcons + emoji).distinct()) }
        }) { Text("Скрыть выбранный значок из палитры") }
    }
    if (hidden.isNotEmpty()) {
        Text("Скрытые значки — нажмите, чтобы вернуть", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            hidden.mapNotNull { key -> VECTOR_CAT_ICONS.firstOrNull { it.key == key } }.forEach { ic ->
                FilterChip(selected = false, onClick = {
                    vm.updateWork { ws -> ws.copy(hiddenCatIcons = ws.hiddenCatIcons - ic.key) }
                }, label = { Icon(androidx.compose.ui.res.painterResource(ic.res), ic.label, Modifier.size(22.dp)) })
            }
        }
    }
}

@Composable
fun FinanceCategoriesScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    LaunchedEffect(Unit) {
        val keys = VECTOR_CAT_ICONS.map { it.key }.toSet()
        val hasDupes = vm.work.finCategories.any { !it.vectorMapped || it.vector.isBlank() || it.vector !in keys } ||
            vm.work.finCategories.groupBy { it.vector }.any { it.value.size > 1 }
        if (hasDupes) {
            vm.updateWork { ws -> dedupeCategoryIcons(ws) }
            vm.message = "Повторяющиеся значки категорий заменены"
        }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Категории финансов", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { vm.pop() }) {
                        Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_back), "Назад")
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
        ) { categories(vm) }
    }
}

private fun dedupeCategoryIcons(w: Workspace): Workspace {
    val used = mutableSetOf<String>()
    var changed = false
    val keys = VECTOR_CAT_ICONS.map { it.key }
    val next = w.finCategories.map { c ->
        val preferred = preferredCategoryVector(c.name, c.emoji).takeIf { it != null && it !in used }
        val chosen = when {
            c.vectorMapped && c.vector in keys && c.vector !in used -> c.vector
            preferred != null -> preferred
            else -> keys.firstOrNull { it !in used } ?: "finance"
        }
        used.add(chosen)
        if (c.vector != chosen || !c.vectorMapped) { changed = true; c.copy(vector = chosen, vectorMapped = true) } else c
    }
    return if (changed) w.copy(finCategories = next) else w
}

private fun deleteFinanceCategory(vm: MainViewModel, c: app.calstats.work.FinCategory) {
    vm.updateWork { ws ->
        ws.copy(
            finCategories = ws.finCategories.filter { it.id != c.id },
            transactions = ws.transactions.map { if (it.categoryId == c.id) it.copy(categoryId = null) else it },
            budgets = ws.budgets.filter { it.categoryId != c.id },
            recurrings = ws.recurrings.map { if (it.categoryId == c.id) it.copy(categoryId = null) else it },
            catRules = ws.catRules.filter { it.categoryId != c.id },
        )
    }
    vm.message = "Категория удалена; операции перенесены в «Без категории»"
}

private fun LazyListScope.categories(vm: MainViewModel) {
    val w = vm.work
    item(key = "cats_head") {
        var addExpense by remember { mutableStateOf(false) }
        var addIncome by remember { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Свои категории для расходов и доходов. Нажмите на категорию, чтобы переименовать, сменить значок, скрыть из выбора или удалить (если по ней ещё нет операций).",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { addExpense = true }) { Text("+ Расход") }
                OutlinedButton(onClick = { addIncome = true }) { Text("+ Доход") }
            }
        }
        if (addExpense) CategoryDialog(vm, income = false, onDismiss = { addExpense = false }) { }
        if (addIncome) CategoryDialog(vm, income = true, onDismiss = { addIncome = false }) { }
    }
    listOf(false to "Расходы", true to "Доходы").forEach { (income, title) ->
        item(key = "cat_h_$income") { Text(title, style = MaterialTheme.typography.titleMedium) }
        val list = FinanceOps.sortedCategories(w.finCategories.filter { it.income == income })
        if (list.isEmpty()) item(key = "cat_e_$income") {
            Text("Категорий пока нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(list, key = { "cat_" + it.id }) { c ->
            var edit by remember { mutableStateOf(false) }
            var askDelete by remember { mutableStateOf(false) }
            Card(
                modifier = Modifier.combinedClickable(onClick = { edit = true }, onLongClick = { askDelete = true }),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            ) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CatGlyph(c.vector, c.emoji)
                    Spacer(Modifier.width(10.dp))
                    Text(
                        c.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                        color = if (c.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    if (c.archived) Text("скрыта", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (edit) CategoryEditDialog(vm, c) { edit = false }
            if (askDelete) AlertDialog(
                onDismissRequest = { askDelete = false },
                title = { Text("Удалить категорию «${c.name}»?") },
                text = { Text("Операции останутся «Без категории», бюджеты и правила категории удалятся. Действие нельзя отменить.") },
                confirmButton = {
                    TextButton(onClick = { deleteFinanceCategory(vm, c); askDelete = false }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Отмена") } },
            )
        }
    }
}

@Composable
private fun CategoryDialog(vm: MainViewModel, income: Boolean, onDismiss: () -> Unit, onCreated: (String) -> Unit) {
    val taken = vm.work.finCategories.map { it.vector }.filter { it.isNotBlank() }.toSet()
    val firstFree = VECTOR_CAT_ICONS.firstOrNull { it.key !in taken }?.key ?: "finance"
    var name by remember { mutableStateOf("") }
    var emoji by remember { mutableStateOf(firstFree) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (income) "Новая категория дохода" else "Новая категория расхода") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Название") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Text("Значок", style = MaterialTheme.typography.labelLarge)
                CatIconPicker(vm, emoji, taken) { emoji = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val id = "cat_" + app.calstats.work.newId()
                val pal = app.calstats.work.PALETTE
                val color = pal[vm.work.finCategories.size % pal.size]
                val chosen = emoji.ifBlank { "finance" }
                vm.updateWork { ws ->
                    app.calstats.work.FinanceOps.upsertCategory(ws, app.calstats.work.FinCategory(id = id, name = name.trim(), emoji = "", income = income, color = color, vector = chosen, vectorMapped = true))
                }
                onCreated(id)
            }) { Text("Добавить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun CategoryEditDialog(vm: MainViewModel, c: app.calstats.work.FinCategory, onDismiss: () -> Unit) {
    val taken = vm.work.finCategories.filter { it.id != c.id }.map { it.vector }.filter { it.isNotBlank() }.toSet()
    var name by remember { mutableStateOf(c.name) }
    var emoji by remember { mutableStateOf(c.vector.ifBlank { "finance" }) }
    val w = vm.work
    val used = w.transactions.any { it.categoryId == c.id } || w.budgets.any { it.categoryId == c.id } ||
        w.recurrings.any { it.categoryId == c.id }
    var confirmDelete by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(c.name) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Название") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                )
                Text("Значок", style = MaterialTheme.typography.labelLarge)
                CatIconPicker(vm, emoji, taken) { emoji = it }
                Text(
                    if (used) "Категория используется в операциях, бюджетах или платежах. При удалении операции останутся без категории, а бюджеты и правила для неё будут удалены."
                    else "Категория не используется — её можно удалить.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    app.calstats.work.FinanceOps.upsertCategory(ws, c.copy(name = name.trim(), vector = emoji.ifBlank { "finance" }, vectorMapped = true))
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    vm.updateWork { ws ->
                        app.calstats.work.FinanceOps.upsertCategory(ws, c.copy(archived = !c.archived))
                    }
                    onDismiss()
                }) { Text(if (c.archived) "Показать" else "Скрыть") }
                TextButton(onClick = { confirmDelete = true }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Удалить категорию «${c.name}»?") },
        text = { Text("Операции этой категории останутся, но станут «Без категории». Бюджеты и правила категории будут удалены. Действие нельзя отменить.") },
        confirmButton = {
            TextButton(onClick = {
                deleteFinanceCategory(vm, c)
                onDismiss()
            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
    )
}

/** Ручная корректировка текущего остатка счёта: разница хранится отдельной поправкой. */
@Composable
private fun BalanceAdjustDialog(vm: MainViewModel, accountId: String, onDismiss: () -> Unit) {
    val cur = vm.work.account(accountId) ?: return
    val current = FinanceMath.balance(cur, vm.work.transactions)
    var fact by remember { mutableStateOf(SplitMath.plain(current)) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Корректировка остатка") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Сейчас в приложении: ${money(current)}", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    fact, { v -> fact = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' } },
                    label = { Text("Фактический остаток сейчас, ₽") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Text(
                    "Разница сохранится как ручная поправка к остатку счёта. Расходы, доходы и бюджеты она не меняет; поправку видно в «Разборе остатка» и можно сбросить.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (cur.adjustment != 0L) TextButton(onClick = {
                    vm.updateWork { ws ->
                        val acc = ws.account(accountId) ?: return@updateWork ws
                        FinanceOps.upsertAccount(ws, acc.copy(adjustment = 0))
                    }
                    vm.message = "Ручная корректировка сброшена"
                    onDismiss()
                }) { Text("Сбросить корректировку") }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val target = SplitMath.parse(fact)
                if (target == null) {
                    error = "Введите сумму, например 15000"
                } else {
                    val delta = target - current
                    if (delta != 0L) {
                        vm.updateWork { ws ->
                            val acc = ws.account(accountId) ?: return@updateWork ws
                            FinanceOps.upsertAccount(ws, acc.copy(adjustment = acc.adjustment + delta))
                        }
                        vm.message = "Остаток скорректирован: ${money(current)} → ${money(target)}"
                    }
                    onDismiss()
                }
            }) { Text("Скорректировать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
