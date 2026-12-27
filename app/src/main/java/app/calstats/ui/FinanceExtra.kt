@file:OptIn(ExperimentalMaterial3Api::class)

package app.calstats.ui

import android.content.Intent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import app.calstats.work.BankNotify
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.BankQueue
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.BankImport
import app.calstats.work.FinanceMath
import app.calstats.work.LoanMath
import app.calstats.work.Recurring
import app.calstats.work.SplitMath
import app.calstats.work.TxType
import app.calstats.work.newId
import java.time.LocalDate
import java.time.YearMonth

private fun money(k: Long) = SplitMath.money(k)
private val INC = Color(0xFF3F8A5A)
private val EXP = Color(0xFFC0583F)

/** Операции из уведомлений банков + предложение включить автоучёт. */
fun LazyListScope.bankInbox(vm: MainViewModel) {
    // Счета к оплате из уведомлений (налоговая, ЖКХ, штрафы…) — отдельно от операций
    item(key = "bank_bills") {
        val ctx = LocalContext.current
        val bills = vm.bankPending.filter { it.isBill }
        if (bills.isEmpty()) return@item
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f))) {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Text("🔔 К оплате: ${bills.size}", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleSmall)
                bills.reversed().forEach { b ->
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(b.merchant.ifBlank { b.bank }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(money(b.amount), fontWeight = FontWeight.SemiBold)
                        }
                        Text("${b.bank} · ${Fmt.dateNoYear(LocalDate.parse(b.date))} · ${b.raw.take(120)}", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row {
                            val launch = remember(b.pkg) { b.pkg.takeIf { it.isNotBlank() }?.let { ctx.packageManager.getLaunchIntentForPackage(it) } }
                            if (launch != null) TextButton(onClick = { runCatching { ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Text("Оплатить в банке") }
                            TextButton(onClick = { vm.dropBank(setOf(b.id)); vm.message = "Отмечено как оплаченное. Сама оплата придёт операцией из банка" }) { Text("Оплачено") }
                            TextButton(onClick = { vm.dropBank(setOf(b.id)) }) { Text("Скрыть") }
                            TextButton(onClick = { vm.spamBank(b) }) { Text("Реклама") }
                        }
                    }
                }
            }
        }
    }
    item(key = "bank_inbox") {
        val ctx = LocalContext.current
        val list = vm.bankPending.filter { !it.isBill }
        if (list.isEmpty()) {
            if (!BankQueue.enabled(ctx) && !vm.bankHintHidden) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Траты без ручного ввода", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Приложение может замечать уведомления банков (Т-Банк, Сбер, Альфа, ВТБ и др.) и записывать операции — с подтверждением или автоматически. Другие уведомления не читаются. Настройка — «⋮ → 🏦 Банки».",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("Включить") }
                            TextButton(onClick = { vm.hideBankHint() }) { Text("Не нужно") }
                        }
                    }
                }
            }
            return@item
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Из уведомлений банка: ${list.size}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = { vm.acceptBank(list.map { it.id }.toSet()) }) { Text("Добавить все") }
                }
                list.takeLast(8).reversed().forEach { t ->
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(t.merchant.ifBlank { if (t.income) "Поступление" else "Списание" }, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${t.bank} · ${Fmt.dateNoYear(LocalDate.parse(t.date))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text((if (t.income) "+" else "−") + money(t.amount), color = if (t.income) INC else EXP, fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { vm.acceptBank(setOf(t.id)) }) { Text("✓") }
                        TextButton(onClick = { vm.dropBank(setOf(t.id)) }) { Text("✕") }
                        TextButton(onClick = { vm.spamBank(t) }) { Text("🚫") }
                    }
                }
            }
        }
    }
}

/** Расходы и доходы по месяцам + прогноз до конца месяца / до зарплаты. */
fun LazyListScope.trendsCard(vm: MainViewModel) {
    item(key = "trends") {
        val w = vm.work
        val today = vm.today
        val months = (5 downTo 0).map { YearMonth.from(today).minusMonths(it.toLong()) }
        val exp = months.map { FinanceMath.expense(FinanceMath.inMonth(w.transactions, it)) }
        val inc = months.map { FinanceMath.income(FinanceMath.inMonth(w.transactions, it)) }
        if (exp.all { it == 0L } && inc.all { it == 0L }) return@item
        val max = (exp + inc).maxOrNull()?.coerceAtLeast(1) ?: 1
        // Прогноз: средние траты в день за текущий месяц
        val spent = exp.last()
        val day = today.dayOfMonth
        val perDay = spent / day
        val payday = vm.payday
        val until = if (payday != null) {
            var d = today.withDayOfMonth(minOf(payday, today.lengthOfMonth()))
            if (!d.isAfter(today)) d = today.plusMonths(1).let { it.withDayOfMonth(minOf(payday, it.lengthOfMonth())) }
            d
        } else today.withDayOfMonth(today.lengthOfMonth())
        val daysLeft = java.time.temporal.ChronoUnit.DAYS.between(today, until)
        val need = perDay * daysLeft
        val balance = FinanceMath.total(w)
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("По месяцам", style = MaterialTheme.typography.titleSmall)
                Canvas(Modifier.fillMaxWidth().height(110.dp)) {
                    val slot = size.width / months.size
                    val bw = slot * 0.3f
                    months.indices.forEach { i ->
                        val hi = (inc[i].toFloat() / max * size.height)
                        val he = (exp[i].toFloat() / max * size.height)
                        drawRoundRect(INC, Offset(i * slot + slot * 0.18f, size.height - hi), Size(bw, hi), CornerRadius(4f))
                        drawRoundRect(EXP, Offset(i * slot + slot * 0.52f, size.height - he), Size(bw, he), CornerRadius(4f))
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    months.forEach { Text(Fmt.monthShort(it.monthValue), Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                Text("● доходы  ● расходы", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    "В среднем ${money(perDay)} в день. " + (if (payday != null) "До зарплаты ($daysLeft дн.)" else "До конца месяца ($daysLeft дн.)") +
                        " уйдёт ещё ≈ ${money(need)}; останется ≈ ${money(balance - need)}.",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (balance - need < 0) EXP else MaterialTheme.colorScheme.onSurface,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("День зарплаты:", style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.width(6.dp))
                    listOf(null, 5, 10, 15, 20, 25).forEach { d ->
                        TextButton(onClick = { vm.changePayday(d) }, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp)) {
                            Text(d?.toString() ?: "—", fontWeight = if (payday == d) FontWeight.Bold else FontWeight.Normal,
                                color = if (payday == d) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Кредитный калькулятор: платёж, переплата, график; можно добавить платёж в «Платежи». */
@Composable
fun LoanSheet(vm: MainViewModel, onDismiss: () -> Unit) {
    var amount by remember { mutableStateOf("") }
    var rate by remember { mutableStateOf("") }
    var months by remember { mutableStateOf("12") }
    val a = BankImport.parseAmount(amount) ?: 0
    val r = rate.replace(',', '.').toDoubleOrNull() ?: 0.0
    val m = months.toIntOrNull() ?: 0
    val ok = a > 0 && m in 1..600
    val sched = remember(a, r, m) { if (ok) LoanMath.schedule(a, r, m) else emptyList() }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Кредитный калькулятор", style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(amount, { amount = it }, Modifier.weight(1.4f), label = { Text("Сумма, ₽") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(rate, { rate = it }, Modifier.weight(1f), label = { Text("% годовых") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(months, { months = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Месяцев") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(12, 24, 36, 60, 120, 240).forEach { x -> FilterChip(selected = m == x, onClick = { months = x.toString() }, label = { Text(if (x < 12 || x % 12 != 0) "$x мес" else "${x / 12} г") }) }
            }
            if (ok) {
                val pay = sched.first().payment
                val total = sched.sumOf { it.payment }
                Text("Платёж: ${money(pay)} в месяц", style = MaterialTheme.typography.titleMedium)
                Text("Всего выплатите ${money(total)}, переплата ${money(total - a)}", style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = {
                    vm.updateWork {
                        it.copy(recurrings = it.recurrings + Recurring(newId(), "Кредит", pay, nextDate = vm.today.plusMonths(1).toString(), subscription = false))
                    }
                    vm.message = "Платёж по кредиту добавлен в «Платежи»"
                    onDismiss()
                }) { Text("Добавить ежемесячный платёж в «Платежи»") }
                Text("График", style = MaterialTheme.typography.titleSmall)
                Row { listOf("№", "Платёж", "Проценты", "Долг", "Остаток").forEach { Text(it, Modifier.weight(1f), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(sched) { row ->
                        Row(Modifier.padding(vertical = 2.dp)) {
                            listOf("${row.n}", money(row.payment), money(row.interest), money(row.principal), money(row.left)).forEach {
                                Text(it, Modifier.weight(1f), fontSize = 11.sp, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Suppress("unused")
private val unusedTx = TxType.EXPENSE

/**
 * «Банки»: у банков РФ нет открытого доступа к счетам для сторонних приложений,
 * поэтому операции берутся из уведомлений банковских приложений на этом телефоне и из выписок.
 */
@Composable
fun BanksScreen(vm: MainViewModel, onImport: () -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(BankQueue.enabled(ctx)) }
    val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    androidx.compose.runtime.DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) enabled = BankQueue.enabled(ctx) }
        owner.lifecycle.addObserver(obs); onDispose { owner.lifecycle.removeObserver(obs) }
    }
    val accounts = vm.work.accounts.filter { !it.archived }
    val tick = vm.bankMapTick
    val seen = remember(tick, vm.bankPending) { BankQueue.seen(ctx).map { it.substringBefore('|') to it.substringAfter('|') } }
    val seenBanks = seen.map { it.first }.toSet()
    var test by remember { mutableStateOf("") }
    var balanceAlertsVersion by remember { mutableStateOf(0) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        androidx.compose.material3.Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().systemBarsPadding()) {
                Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onDismiss) { Text("←") }
                    Text("Банки", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                }
                androidx.compose.foundation.lazy.LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Text("Банки в России не дают сторонним приложениям прямой доступ к счетам. Поэтому «Зелёный ритм» берёт операции из уведомлений банковских приложений и SMS от банков на этом телефоне — покупки, переводы, зачисления, отмены — и записывает их в нужный счёт. Счета «к оплате» (налоги, ЖКХ, штрафы) не списываются, а попадают в блок «🔔 К оплате». Другие уведомления не читаются и никуда не отправляются.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    item(key = "balance_alerts") {
                        val alerts = remember(tick, vm.bankPending, balanceAlertsVersion) { app.calstats.BankBalances.list(ctx) }
                        if (alerts.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Остаток не сходится", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.error)
                                alerts.forEach { a ->
                                    val id = a.optString("id")
                                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                                        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Text("${a.optString("bank")} · ${a.optString("account")}", style = MaterialTheme.typography.titleSmall)
                                            Text("Банк сообщает: ${app.calstats.work.SplitMath.money(a.optLong("bankBalance"))}", style = MaterialTheme.typography.bodyMedium)
                                            Text("В приложении: ${app.calstats.work.SplitMath.money(a.optLong("appBalance"))}", style = MaterialTheme.typography.bodyMedium)
                                            Text("Проверьте последние операции или обновите остаток счёта в финансах.", style = MaterialTheme.typography.bodySmall)
                                            TextButton(onClick = { app.calstats.BankBalances.dismiss(ctx, id); balanceAlertsVersion++ }) { Text("Понятно") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("1. Доступ к уведомлениям", style = MaterialTheme.typography.titleSmall)
                                Text(if (enabled) "✓ Включено" else "Выключено — найдите «Зелёный ритм» в списке и разрешите доступ",
                                    color = if (enabled) INC else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                                if (!enabled) Button(onClick = { ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }) { Text("Открыть настройки") }
                                Text("Уведомления о покупках должны быть включены в самом банковском приложении. На Samsung также отключите для банка «Скрывать содержимое уведомлений».",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("2. Добавлять автоматически", style = MaterialTheme.typography.titleSmall)
                                    Text(if (vm.bankAuto) "Операции записываются сами, когда вы открываете приложение" else "Операции ждут подтверждения в «Финансах»",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                androidx.compose.material3.Switch(vm.bankAuto, { vm.changeBankAuto(it) })
                            }
                        }
                    }
                    item { Text("3. Какой счёт для какого банка", style = MaterialTheme.typography.titleSmall) }
                    if (accounts.isEmpty()) item { Text("Сначала добавьте счёт в «Финансах» (⋮ → Новый счёт).", style = MaterialTheme.typography.bodyMedium) }
                    else {
                        // Сначала банки, от которых уже были операции, потом остальные
                        val banks = (seenBanks.toList() + BankNotify.BANKS.values.distinct()).distinct()
                        banks.forEach { bank ->
                            item(key = "b_$bank") {
                                AccountPicker(vm, accounts, (if (bank in seenBanks) "🏦 " else "") + bank, "bank:$bank", tick)
                            }
                            seen.filter { it.first == bank && it.second.isNotBlank() }.forEach { (_, card) ->
                                item(key = "c_${bank}_$card") { AccountPicker(vm, accounts, "      карта •• $card", "card:$card", tick) }
                            }
                        }
                    }
                    item {
                        var srcTick by remember { mutableStateOf(0) }
                        val ignoredPkgs = remember(srcTick) { BankQueue.ignoredSources(ctx) }
                        val sources = remember(srcTick, seenBanks) {
                            val pm = ctx.packageManager
                            app.calstats.work.BankNotify.BANKS.map { (pkg, bank) ->
                                val label = runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrNull()
                                Triple(pkg, bank, label)
                            }.filter { (pkg, bank, label) -> label != null || bank in seenBanks || pkg in ignoredPkgs }
                                .sortedBy { (pkg, bank, _) -> if (pkg == "ru.nspk.mirpay") 0 else if (bank in seenBanks) 1 else 2 }
                                .distinctBy { it.first }
                        }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("4. Источники уведомлений", style = MaterialTheme.typography.titleSmall)
                                Text("Если одно списание приходит из двух приложений (например, банк и Mir Pay), выключите лишнее — его уведомления больше не читаются. Уже добавленные операции останутся; дубли можно убрать в «Финансах» → «Возможные дубли».",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (sources.isEmpty()) Text("Подходящие банковские приложения не найдены.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                sources.forEach { (pkg, bank, label) ->
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text(if (label.isNullOrBlank() || label == bank) bank else "$label · $bank", style = MaterialTheme.typography.bodyMedium)
                                            Text(if (pkg in ignoredPkgs) "не читается" else "уведомления учитываются", style = MaterialTheme.typography.labelSmall, color = if (pkg in ignoredPkgs) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        androidx.compose.material3.Switch(
                                            checked = pkg !in ignoredPkgs,
                                            onCheckedChange = { on ->
                                                if (on) BankQueue.unignoreSource(ctx, pkg) else {
                                                    BankQueue.ignoreSource(ctx, pkg)
                                                    val ids = vm.bankPending.filter { it.pkg == pkg }.map { it.id }.toSet()
                                                    if (ids.isNotEmpty()) vm.dropBank(ids)
                                                }
                                                srcTick++
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                    item {
                        val log = remember(vm.bankPending) { BankQueue.logList(ctx) }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Последние уведомления банков", style = MaterialTheme.typography.titleSmall)
                                if (log.isEmpty()) Text(if (enabled) "Пока ни одного. Если операция была, а здесь пусто — уведомление не дошло до телефона или скрыто (см. пункт 1)." else "Появятся после включения доступа.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                log.take(10).forEach { (t, bank, tr) ->
                                    val (text, res) = tr
                                    Text("${java.time.Instant.ofEpochMilli(t).atZone(java.time.ZoneId.systemDefault()).let { "%02d.%02d %02d:%02d".format(it.dayOfMonth, it.monthValue, it.hour, it.minute) }} · $bank → $res",
                                        style = MaterialTheme.typography.labelMedium, color = if (res == "не распознано") MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                                    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                                }
                                if (log.any { it.third.second == "не распознано" }) Text("Нераспознанные пришлите через «Доработку» — добавлю такой формат.", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    item {
                        var ign by remember(vm.bankPending) { mutableStateOf(BankQueue.ignoreList(ctx).toList()) }
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Реклама и лишнее", style = MaterialTheme.typography.titleSmall)
                                Text("Акции банков («плати 50 ₽ — получи 500 ₽», «кешбэк до 30%») отсеиваются сами. Если что-то всё же попало — нажмите 🚫 у операции в «Финансах», и похожие уведомления больше не придут.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                ign.forEach { k ->
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("🚫 $k…", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        TextButton(onClick = { BankQueue.unignore(ctx, k); ign = BankQueue.ignoreList(ctx).toList() }) { Text("вернуть") }
                                    }
                                }
                            }
                        }
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Проверить распознавание", style = MaterialTheme.typography.titleSmall)
                                Text("Вставьте текст уведомления банка — покажу, что приложение из него поймёт.", style = MaterialTheme.typography.bodySmall)
                                androidx.compose.material3.OutlinedTextField(test, { test = it }, Modifier.fillMaxWidth(), placeholder = { Text("Покупка 350 ₽ Пятёрочка, карта *1234") })
                                if (test.isNotBlank()) {
                                    val r = BankNotify.BANKS.keys.firstNotNullOfOrNull { BankNotify.parse(it, null, test, vm.today.toString(), "test") }
                                    Text(r?.let { (if (it.isBill) "Счёт к оплате " else if (it.income) "Доход +" else "Расход −") + money(it.amount) + (if (it.merchant.isNotBlank()) " · ${it.merchant}" else "") + (if (it.card.isNotBlank()) " · карта •• ${it.card}" else "") }
                                        ?: "Не распознано. Пришлите этот текст через «Доработку» — добавлю такой формат.",
                                        color = if (r != null) INC else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                    item {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Операции за прошлое", style = MaterialTheme.typography.titleSmall)
                                Text("Уведомления ловятся только с момента включения. Старые операции загрузите выпиской: в приложении банка — «Выписка» → формат CSV/Excel → сохранить файл.",
                                    style = MaterialTheme.typography.bodySmall)
                                androidx.compose.material3.OutlinedButton(onClick = onImport) { Text("Импорт выписки (CSV)") }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AccountPicker(vm: MainViewModel, accounts: List<app.calstats.work.Account>, label: String, key: String, tick: Int) {
    var open by remember { mutableStateOf(false) }
    val cur = remember(tick) { vm.bankAccount(key) }
    val name = accounts.firstOrNull { it.id == cur }?.name ?: if (key.startsWith("card:")) "как у банка" else "по умолчанию (${accounts.first().name})"
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Box {
            TextButton(onClick = { open = true }) { Text("$name ▾", maxLines = 1) }
            androidx.compose.material3.DropdownMenu(open, { open = false }) {
                androidx.compose.material3.DropdownMenuItem(text = { Text(if (key.startsWith("card:")) "Как у банка" else "По умолчанию") }, onClick = { open = false; vm.setBankAccount(key, null) })
                accounts.forEach { a -> androidx.compose.material3.DropdownMenuItem(text = { Text(a.name) }, onClick = { open = false; vm.setBankAccount(key, a.id) }) }
            }
        }
    }
}
