@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.calstats.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.CancellationSignal
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.calstats.AtRestFiles
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Screen
import app.calstats.Tab
import app.calstats.work.DocKind
import app.calstats.work.docKindIcon
import app.calstats.work.docKindTitle
import app.calstats.work.DocState
import app.calstats.work.DocsMath
import app.calstats.work.DocsOps
import app.calstats.work.Document
import app.calstats.work.Recurring
import app.calstats.work.SplitMath
import app.calstats.work.TxType
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit

private enum class DView(val title: String) { DOCS("Документы"), TIMELINE("Сроки"), BIZ("Личная визитка") }

private val OK_C = Color(0xFF4F7A5A)
private val SOON_C = Color(0xFFC27B44)
private val EXP_C = Color(0xFFB04A3F)

/** Модуль «Документы и подписки» — с замком раздела (пароль/отпечаток). */
@Composable
fun DocsTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    DocsContent(vm, snackbar)
}

@Composable
private fun DocsContent(vm: MainViewModel, snackbar: SnackbarHostState) {
    var view by navView(vm, "docs", DView.DOCS)
    var addBiz by remember { mutableStateOf(false) }
    var sharedOpen by remember { mutableStateOf(false) }
    val locked = vm.docsLock && !vm.docsUnlocked

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Документы", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                actions = { TextButton(onClick = { sharedOpen = true }) { Text("🤝 Общие") } },
            )
        },
        floatingActionButton = {
            if (!locked) {
                ExtendedFloatingActionButton(
                    onClick = {
                        when (view) {
                            DView.DOCS -> vm.push(Screen.DocEdit(null))
                            DView.TIMELINE -> vm.push(Screen.DocEdit(null))
                            else -> addBiz = true
                        }
                    },
                    icon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), null) },
                    text = { Text(if (view == DView.BIZ) "Визитка" else "Документ") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            LocalModuleHeader.current?.let { h -> androidx.compose.foundation.layout.Box(Modifier.padding(horizontal = 16.dp)) { h() } }
            SubTabs("docs", DView.entries.map { it.name to it.title }, view.name, Modifier.padding(horizontal = 16.dp)) { view = DView.valueOf(it) }
            when {
                locked -> LockedView(vm)
                view == DView.BIZ -> BizCardsView(vm)
                view == DView.TIMELINE -> DocsTimeline(vm)
                else -> DocsList(vm)
            }
        }
    }
    if (addBiz) BizCardDialog(vm, app.calstats.work.BizCard(app.calstats.work.newId())) { addBiz = false }
    if (sharedOpen) SharedDocumentsDialog(vm) { sharedOpen = false }
}

// ======================= ЗАЩИТА =======================

fun canLock(ctx: Context): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    val bm = ctx.getSystemService(BiometricManager::class.java) ?: return false
    return if (Build.VERSION.SDK_INT >= 30) {
        bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    } else {
        @Suppress("DEPRECATION")
        bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
    }
}

/** Отпечаток, лицо или PIN телефона — системным окном Android. */
fun unlock(ctx: Context, onOk: () -> Unit) {
    if (Build.VERSION.SDK_INT < 29) {
        onOk()
        return
    }
    val b = BiometricPrompt.Builder(ctx).setTitle("Документы").setSubtitle("Подтвердите, что это вы")
    if (Build.VERSION.SDK_INT >= 30) {
        b.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
    } else {
        @Suppress("DEPRECATION")
        b.setDeviceCredentialAllowed(true)
    }
    b.build().authenticate(
        CancellationSignal(),
        ctx.mainExecutor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) = onOk()
        },
    )
}

@Composable
private fun LockedView(vm: MainViewModel) {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { unlock(ctx) { vm.docsUnlocked = true } }
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_lock), null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        Text("Документы защищены", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(12.dp))
        Button(onClick = { unlock(ctx) { vm.docsUnlocked = true } }) { Text("Открыть") }
    }
}

// ======================= СРОКИ ДОКУМЕНТОВ =======================

@Composable
private fun DocsTimeline(vm: MainViewModel) {
    val today = vm.today
    val docs = vm.work.documents.filter { !it.archived && it.expiry != null }.sortedBy { it.expiry }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Сроки документов", style = MaterialTheme.typography.labelLarge)
                    Text(
                        when {
                            docs.isEmpty() -> "Документов со сроком нет"
                            DocsMath.attention(docs, today).isEmpty() -> "Всё в порядке"
                            else -> "${DocsMath.attention(docs, today).size} " + Fmt.plural(DocsMath.attention(docs, today).size.toLong(), "требует", "требуют", "требуют") + " внимания"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        "Шкала от сегодняшнего дня: сверху — что закончится раньше. Нажмите на документ, чтобы открыть его.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (docs.isEmpty()) item {
            Text(
                "Добавьте паспорт, страховку, гарантию или справку и укажите срок действия — документ появится на этой шкале.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        }
        if (docs.any { it.expiry!!.isBefore(today) }) {
            item { Text("Просрочено", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp)) }
        }
        items(docs, key = { it.id }) { d ->
            val date = d.expiry!!
            val days = DocsMath.daysLeft(d, today) ?: 0
            val st = DocsMath.state(d, today)
            val daysText = when {
                days < 0 -> "просрочено ${-days} ${Fmt.plural(-days, "день", "дня", "дней")} назад"
                days == 0L -> "сегодня"
                else -> "через $days ${Fmt.plural(days, "день", "дня", "дней")}"
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), verticalAlignment = Alignment.Top) {
                Column(Modifier.width(62.dp).padding(top = 2.dp), horizontalAlignment = Alignment.End) {
                    Text(Fmt.dateNoYear(date), style = MaterialTheme.typography.labelLarge)
                    Text(date.year.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Box(Modifier.width(26.dp).fillMaxHeight()) {
                    Box(Modifier.width(2.dp).fillMaxHeight().align(Alignment.TopCenter).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)))
                    Box(Modifier.size(11.dp).align(Alignment.TopCenter).clip(CircleShape).background(stateColor(st)))
                }
                Card(
                    onClick = { vm.push(Screen.DocEdit(d.id)) },
                    modifier = Modifier.weight(1f).padding(bottom = 8.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        CatGlyph(vm.work.docKindIcon(d.kind), d.kind.emoji)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(d.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (d.owner.isNotBlank()) Text(d.owner, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (d.remindDays > 0) Text("Напомню за ${d.remindDays} дн.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text(daysText, style = MaterialTheme.typography.labelMedium, color = stateColor(st))
                    }
                }
            }
        }
    }
}

// ======================= СПИСОК ДОКУМЕНТОВ =======================

@Composable
private fun DocsList(vm: MainViewModel) {
    val ctx = LocalContext.current
    val today = vm.today
    // Семья: фильтр по владельцу
    var who by navView(vm, "docsOwner", "")
    val owners = vm.work.documents.filter { !it.archived }.map { it.owner.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    val docs = vm.work.documents.filter { !it.archived && (who.isEmpty() || it.owner.trim() == who) }
    val attention = DocsMath.attention(docs, today)
    val rest = docs.filter { it !in attention }.sortedWith(compareBy({ it.owner }, { it.kind.ordinal }))
    val archived = vm.work.documents.filter { it.archived }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "cal_DOCS") { CalendarExportCard(vm, app.calstats.CalendarExport.Source.DOCS) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Сроки документов", style = MaterialTheme.typography.labelLarge)
                    Text(
                        when {
                            docs.isEmpty() -> "Документов пока нет"
                            attention.isEmpty() -> "Всё в порядке"
                            else -> "${attention.size} " + Fmt.plural(attention.size.toLong(), "требует", "требуют", "требуют") + " внимания"
                        },
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        "Напомню заранее, за неделю и накануне. Номера и фото хранятся только на телефоне.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        if (owners.size > 1) item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = who.isEmpty(), onClick = { who = "" }, label = { Text("Вся семья") })
                owners.forEach { o -> FilterChip(selected = who == o, onClick = { who = if (who == o) "" else o }, label = { Text(o) }) }
            }
        }
        if (docs.isEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Быстро добавить", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(DocKind.PASSPORT, DocKind.INTL_PASSPORT, DocKind.DRIVER, DocKind.OSAGO, DocKind.TECH, DocKind.DMS, DocKind.WARRANTY).forEach { k ->
                            FilterChip(selected = false, onClick = {
                                val d = Document(newId(), k, remindDays = k.remindDays.coerceAtLeast(7))
                                vm.updateWork { DocsOps.upsert(it, d) }
                                vm.push(Screen.DocEdit(d.id))
                            }, label = { Row(verticalAlignment = Alignment.CenterVertically) { CatGlyph(vm.work.docKindIcon(k), k.emoji); Spacer(Modifier.width(4.dp)); Text(vm.work.docKindTitle(k)) } })
                        }
                    }
                }
            }
        }
        item {
            OutlinedButton(onClick = { scanReceipt(ctx, vm) }, modifier = Modifier.fillMaxWidth()) { Text("🧾 Гарантия по QR-коду чека") }
        }
        if (attention.isNotEmpty()) {
            item { Text("Внимание", style = MaterialTheme.typography.titleMedium, color = SOON_C) }
            items(attention, key = { it.id }) { d -> DocCard(vm, d) }
        }
        if (rest.isNotEmpty()) {
            if (attention.isNotEmpty()) item { Text("Остальные", style = MaterialTheme.typography.titleMedium) }
            items(rest, key = { it.id }) { d -> DocCard(vm, d) }
        }
        if (archived.isNotEmpty()) {
            item { Text("Архив", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
            items(archived, key = { "a" + it.id }) { d -> DocCard(vm, d) }
        }
        if (canLock(ctx) || vm.docsLock) {
            item {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Защита отпечатком или PIN", style = MaterialTheme.typography.bodyMedium)
                        Text("Спрашивать при открытии документов", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = vm.docsLock, onCheckedChange = { on ->
                        if (on) unlock(ctx) { vm.changeDocsLock(true) } else unlock(ctx) { vm.changeDocsLock(false) }
                    })
                }
            }
        }
    }
}

@Composable
private fun DocCard(vm: MainViewModel, d: Document) {
    val ctx = LocalContext.current
    val today = vm.today
    val state = DocsMath.state(d, today)
    val left = DocsMath.daysLeft(d, today)
    Card(
        onClick = { vm.push(Screen.DocEdit(d.id)) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(stateColor(state).copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) { CatGlyph(vm.work.docKindIcon(d.kind), d.kind.emoji) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(d.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    listOfNotNull(d.owner.takeIf { it.isNotBlank() }, d.number.takeIf { it.isNotBlank() }?.let { DocsMath.masked(it) })
                        .joinToString(" · ").ifBlank { vm.work.docKindTitle(d.kind) },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (left != null) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        when {
                            left < 0 -> "истёк"
                            left == 0L -> "сегодня"
                            left <= 60 -> Fmt.days(left)
                            else -> "до ${Fmt.monthShort(d.expiry!!.monthValue)} ${d.expiry!!.year}"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        color = stateColor(state),
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (d.photos.isNotEmpty()) Text("📷 ${d.photos.size}", style = MaterialTheme.typography.labelSmall)
                    if (d.files.isNotEmpty()) Text("📎 ${d.files.size}", style = MaterialTheme.typography.labelSmall)
                }
            } else {
                Column(horizontalAlignment = Alignment.End) {
                    if (d.photos.isNotEmpty()) Text("📷 ${d.photos.size}", style = MaterialTheme.typography.labelSmall)
                    if (d.files.isNotEmpty()) Text("📎 ${d.files.size}", style = MaterialTheme.typography.labelSmall)
                }
            }
            IconButton(onClick = {
                runCatching { shareDocument(ctx, d) }.onFailure { vm.message = "Не удалось поделиться документом" }
            }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_share), "Поделиться документом") }
        }
    }
}

private fun stateColor(s: DocState) = when (s) {
    DocState.OK -> OK_C
    DocState.SOON -> SOON_C
    DocState.EXPIRED -> EXP_C
    DocState.NONE -> Color(0xFF5A6B7D)
}

// ======================= ПОДПИСКИ =======================

@Composable
private fun SubsView(vm: MainViewModel) {
    val today = vm.today
    val subs = DocsMath.subscriptions(vm.work)
    val active = subs.filter { it.active && it.type == TxType.EXPENSE }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "cal_PAYMENTS") { CalendarExportCard(vm, app.calstats.CalendarExport.Source.PAYMENTS) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Text("Подписки", style = MaterialTheme.typography.labelLarge)
                    Text("${SplitMath.money(active.sumOf { it.monthly })} в месяц", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "${SplitMath.money(active.sumOf { it.monthly } * 12)} в год · активных ${active.size}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    val week = active.count { ChronoUnit.DAYS.between(today, it.next) in 0..7 }
                    if (week > 0) Text("На этой неделе списаний: $week", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        if (subs.isEmpty()) {
            item {
                Text(
                    "Добавьте подписки — напомню накануне списания и за 2 дня до конца пробного периода. " +
                        "Те же подписки видны в «Финансах» → «Платежи».",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        items(subs, key = { it.id }) { r ->
            var edit by remember { mutableStateOf(false) }
            Card(onClick = { edit = true }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(12.dp)) {
                    PaymentLine(vm, r)
                    DocsMath.trialLeft(r, today)?.let { t ->
                        Text(
                            "⏳ Пробный период: " + if (t == 0L) "заканчивается сегодня" else "ещё ${Fmt.days(t)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = SOON_C,
                            modifier = Modifier.padding(start = 28.dp, top = 2.dp),
                        )
                    }
                }
            }
            if (edit) RecurringDialog(vm, r) { edit = false }
        }
        if (subs.isNotEmpty()) {
            item {
                Text(
                    "Отменили подписку? Откройте её и снимите «Активен» — она перестанет учитываться в сумме.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ======================= КАРТОЧКА ДОКУМЕНТА =======================

@Composable
fun DocEditScreen(vm: MainViewModel, id: String?, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val original = remember(id) { vm.work.documents.firstOrNull { it.id == id } }
    val docId = remember(id) { id ?: newId() }
    var kind by remember { mutableStateOf(original?.kind ?: DocKind.PASSPORT) }
    var title by remember { mutableStateOf(original?.title ?: "") }
    var owner by remember { mutableStateOf(original?.owner ?: "") }
    var number by remember { mutableStateOf(original?.number ?: "") }
    var issuer by remember { mutableStateOf(original?.issuer ?: "") }
    var issued by remember { mutableStateOf(original?.issued?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var expires by remember { mutableStateOf(original?.expiry) }
    var remind by remember { mutableStateOf(original?.remindDays ?: kind.remindDays.coerceAtLeast(7)) }
    var note by remember { mutableStateOf(original?.note ?: "") }
    var photos by remember { mutableStateOf(original?.photos ?: emptyList()) }
    var files by remember { mutableStateOf(original?.files ?: emptyList()) }
    var archived by remember { mutableStateOf(original?.archived ?: false) }
    var showNumber by remember { mutableStateOf(original == null) }
    var deleted by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var viewPhoto by remember { mutableStateOf<String?>(null) }
    var aiPhoto by remember { mutableStateOf<String?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var found by remember { mutableStateOf<app.calstats.work.DocScan.Found?>(null) }

    if (vm.docsLock && !vm.docsUnlocked) {
        LaunchedEffect(Unit) { unlock(ctx) { vm.docsUnlocked = true } }
        Scaffold(topBar = {
            TopAppBar(title = { Text("Документ") }, navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_back), "Назад") } })
        }) { pad -> Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { Button(onClick = { unlock(ctx) { vm.docsUnlocked = true } }) { Text("Открыть") } } }
        return
    }

    fun build() = Document(
        id = docId, kind = kind, title = title.trim(), owner = owner.trim(), number = number.trim(), issuer = issuer.trim(),
        issued = issued?.toString(), expires = expires?.toString(), remindDays = remind, note = note.trim(), photos = photos,
        archived = archived, created = original?.created ?: System.currentTimeMillis(), files = files,
    )

    // Автосохранение при выходе с экрана.
    DisposableEffect(Unit) {
        onDispose {
            if (!deleted) {
                val d = build()
                val empty = original == null &&
                    d.title.isEmpty() && d.owner.isEmpty() && d.number.isEmpty() && d.issuer.isEmpty() &&
                    d.issued == null && d.expires == null && d.photos.isEmpty() && d.files.isEmpty() &&
                    d.note.isEmpty() && !d.archived && d.kind == DocKind.PASSPORT &&
                    d.remindDays == DocKind.PASSPORT.remindDays.coerceAtLeast(7)
                if (!empty && d != original) vm.updateWork { DocsOps.upsert(it, d) }
            }
        }
    }

    // Сканер документов Google: обрезка по краям, выравнивание, несколько страниц
    fun recognize(fileName: String? = null, auto: Boolean = false) {
        if (scanning) return
        val name = fileName ?: photos.firstOrNull()
        if (name == null) {
            if (!auto) vm.message = "Сначала добавьте фото документа"
            return
        }
        scanning = true
        runCatching {
            val img = com.google.mlkit.vision.common.InputImage.fromFilePath(ctx, android.net.Uri.fromFile(AtRestFiles.materialize(ctx, photoFile(ctx, name))))
            com.google.mlkit.vision.text.TextRecognition.getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS).process(img)
        }.onFailure {
            scanning = false
            vm.message = "Не удалось запустить распознавание"
        }.onSuccess { task ->
            task.addOnSuccessListener { t ->
                scanning = false
                val f = app.calstats.work.DocScan.parse(t.text)
                if (f.numbers.isNotEmpty() && number.isBlank()) {
                    number = f.numbers.first()
                    showNumber = true
                }
                if (issued == null) f.issued(vm.today)?.let { issued = it }
                if (expires == null) f.expires(vm.today)?.let { expires = it }
                if (f.numbers.isEmpty() && f.dates.isEmpty()) {
                    if (!auto) found = f else vm.message = "На фото не удалось распознать даты и номер"
                } else {
                    found = f
                }
            }.addOnFailureListener {
                scanning = false
                vm.message = "Не удалось распознать: нужны сервисы Google Play"
            }
        }
    }

    val scanner = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        vm.keepDocsUnlocked = false
        val r = com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult.fromActivityResultIntent(res.data) ?: return@rememberLauncherForActivityResult
        val added = r.pages.orEmpty().mapNotNull { copyPhoto(ctx, it.imageUri) }
        photos = photos + added
        if (added.isNotEmpty()) {
            vm.message = "Отсканировано страниц: ${added.size}"
            if (number.isBlank() || expires == null || issued == null) recognize(added.first(), auto = true)
        }
    }
    fun scan() {
        val act = ctx as? android.app.Activity ?: return
        val opts = com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.Builder()
            .setGalleryImportAllowed(true).setPageLimit(10)
            .setResultFormats(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.RESULT_FORMAT_JPEG)
            .setScannerMode(com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions.SCANNER_MODE_FULL).build()
        vm.keepDocsUnlocked = true
        com.google.mlkit.vision.documentscanner.GmsDocumentScanning.getClient(opts).getStartScanIntent(act)
            .addOnSuccessListener { scanner.launch(androidx.activity.result.IntentSenderRequest.Builder(it).build()) }
            .addOnFailureListener { vm.keepDocsUnlocked = false; vm.message = "Сканер недоступен: нужны сервисы Google Play" }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { uris ->
        vm.keepDocsUnlocked = false
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        val added = uris.mapNotNull { copyPhoto(ctx, it) }
        photos = photos + added
        if (added.size < uris.size) vm.message = "Часть фото не удалось сохранить"
        if (added.isNotEmpty() && (number.isBlank() || expires == null || issued == null)) recognize(added.first(), auto = true)
    }
    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val stored = copyAttachment(ctx, uri)
        if (stored == null) vm.message = "Не удалось прикрепить файл (нужен файл до 25 МБ)"
        else files = files + stored
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (original == null) "Новый документ" else kind.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_back), "Назад") } },
                actions = {
                    IconButton(onClick = {
                        runCatching { shareDocument(ctx, build()) }.onFailure { vm.message = "Не удалось поделиться документом" }
                    }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_share), "Поделиться") }
                    if (original != null) IconButton(onClick = { confirmDelete = true }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_delete), "Удалить") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Тип", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DocKind.entries.forEach { k ->
                    FilterChip(selected = kind == k, onClick = {
                        kind = k
                        if (original == null) remind = k.remindDays.coerceAtLeast(7)
                    }, label = { Row(verticalAlignment = Alignment.CenterVertically) { CatGlyph(vm.work.docKindIcon(k), k.emoji); Spacer(Modifier.width(4.dp)); Text(vm.work.docKindTitle(k)) } })
                }
            }
            OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Название (если нужно своё)") }, placeholder = { Text(kind.title) },
                singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))

            Text("Чей документ", style = MaterialTheme.typography.labelLarge)
            val names = (listOf(vm.work.meName) + vm.work.people.map { it.name } + vm.work.documents.map { it.owner })
                .filter { it.isNotBlank() }.distinct()
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                names.take(10).forEach { n -> FilterChip(selected = owner == n, onClick = { owner = if (owner == n) "" else n }, label = { Text(n) }) }
                ContactChip(label = "📇 Контакт") { c -> owner = c.name.ifBlank { c.phone } }
            }
            OutlinedTextField(owner, { owner = it }, Modifier.fillMaxWidth(), label = { Text("Владелец") }, singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))

            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    if (showNumber) number else DocsMath.masked(number),
                    { if (showNumber) number = it },
                    Modifier.weight(1f),
                    label = { Text("Серия и номер") },
                    singleLine = true,
                    readOnly = !showNumber,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                )
                TextButton(onClick = { showNumber = !showNumber }) { Text(if (showNumber) "Скрыть" else "Показать") }
            }
            if (number.isNotBlank()) {
                TextButton(onClick = {
                    val cm = ctx.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText(kind.title, number.trim()))
                    vm.message = "Номер скопирован"
                }, contentPadding = PaddingValues(0.dp)) { Text("Скопировать номер") }
            }
            OutlinedTextField(issuer, { issuer = it }, Modifier.fillMaxWidth(), label = { Text("Кем выдан / компания") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate(ctx, issued ?: vm.today) { issued = it } }, Modifier.weight(1f)) {
                    Text(issued?.let { "Выдан ${Fmt.date(it)}" } ?: "Дата выдачи")
                }
                OutlinedButton(onClick = { pickDate(ctx, expires ?: vm.today.plusYears(1)) { expires = it } }, Modifier.weight(1f)) {
                    Text(expires?.let { "До ${Fmt.date(it)}" } ?: "Действует до")
                }
            }
            if (kind == DocKind.PASSPORT && expires == null) {
                TextButton(onClick = {
                    pickDate(ctx, vm.today.minusYears(30), "Дата рождения владельца") { b ->
                        val e = DocsMath.passportExpiry(b, vm.today)
                        if (e != null) expires = e else vm.message = "После 45 лет паспорт бессрочный"
                    }
                }, contentPadding = PaddingValues(0.dp)) { Text("Рассчитать срок по дате рождения (замена в 20 и 45 лет)") }
            }
            if (expires != null) {
                Text("Напомнить заранее", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 14, 30, 60, 90, 180).forEach { r ->
                        FilterChip(selected = remind == r, onClick = { remind = r }, label = { Text(if (r < 30) "за $r дн." else "за ${r / 30} мес.") })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        vm.push(Screen.Edit(presetDate = expires, presetAllDay = true, presetTitle = "Истекает: ${title.ifBlank { kind.title }}" + owner.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty()))
                    }) { Text("📅 В календарь") }
                    TextButton(onClick = { expires = null }) { Text("Бессрочный") }
                }
            }

            Text("Фото", style = MaterialTheme.typography.labelLarge)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                photos.forEach { p ->
                    Box {
                        Thumb(ctx, p, Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).clickable { viewPhoto = p })
                        IconButton(
                            onClick = { photos = photos - p },
                            modifier = Modifier.align(Alignment.TopEnd).size(28.dp).clip(RoundedCornerShape(14.dp)).background(Color(0x99000000)),
                        ) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_close), "Убрать", Modifier.size(16.dp), tint = Color.White) }
                    }
                }
                Box(
                    Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable {
                        vm.keepDocsUnlocked = true
                        picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    contentAlignment = Alignment.Center,
                ) { Text("+ фото", color = MaterialTheme.colorScheme.primary) }
                Box(
                    Modifier.size(96.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable { scan() },
                    contentAlignment = Alignment.Center,
                ) { Text("📄 скан", color = MaterialTheme.colorScheme.primary) }
            }
            if (photos.isNotEmpty()) OutlinedButton(onClick = {
                runCatching {
                    val f = docPdf(ctx, title.ifBlank { kind.title }, photos)
                    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
                    ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("application/pdf")
                        .putExtra(android.content.Intent.EXTRA_STREAM, uri).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION), "PDF документа"))
                }.onFailure { vm.message = "Не удалось собрать PDF" }
            }) { Text("📤 Отправить PDF (${photos.size} стр.)") }
            if (photos.isNotEmpty()) {
                OutlinedButton(onClick = {
                    recognize()
                }, enabled = !scanning) { Text(if (scanning) "Распознаю…" else "🔍 Распознать номер и даты с фото") }
            }
            Text(
                "После добавления фото приложение само попробует распознать срок действия и номер — проверьте поля.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Сфотографируйте разворот камерой телефона и выберите снимок. Фото и файлы хранятся внутри приложения и не попадают в облачную копию.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("Файлы", style = MaterialTheme.typography.labelLarge)
            if (files.isEmpty()) Text(
                "Можно прикрепить PDF, Word, Excel, сканы — любой файл до 25 МБ, и отправить его.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            files.forEach { stored ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(attName(stored), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    TextButton(onClick = {
                        shareDocFile(ctx, photoFile(ctx, stored), attName(stored), mimeOf(attName(stored)))
                    }) { Text("Отправить") }
                    IconButton(onClick = {
                        files = files - stored
                        AtRestFiles.delete(ctx, photoFile(ctx, stored))
                    }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_close), "Убрать файл") }
                }
            }
            OutlinedButton(onClick = { filePicker.launch(arrayOf("*/*")) }) { Text("📎 Прикрепить файл") }
            OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Заметка") }, minLines = 2,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
            if (original != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(archived, { archived = it })
                    Spacer(Modifier.width(10.dp))
                    Text("В архиве (заменён, утерян, не нужен)")
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    found?.let { f ->
        AlertDialog(
            onDismissRequest = { found = null },
            title = { Text("Найдено на фото") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (f.numbers.isEmpty() && f.dates.isEmpty()) Text("Ничего не нашлось. Попробуйте более чёткое фото.")
                    if (f.numbers.isNotEmpty()) Text("Номер — нажмите, чтобы вставить", style = MaterialTheme.typography.labelLarge)
                    f.numbers.forEach { n -> OutlinedButton(onClick = { number = n; showNumber = true }) { Text(n) } }
                    if (f.dates.isNotEmpty()) Text("Даты", style = MaterialTheme.typography.labelLarge)
                    f.dates.sorted().forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(Fmt.date(d), Modifier.weight(1f))
                            TextButton(onClick = { issued = d }) { Text("выдан") }
                            TextButton(onClick = { expires = d }) { Text("до") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { found = null }) { Text("Готово") } },
        )
    }
    viewPhoto?.let { p ->
        Dialog(onDismissRequest = { viewPhoto = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { viewPhoto = null }, contentAlignment = Alignment.Center) {
                Thumb(ctx, p, Modifier.fillMaxWidth(), full = true)
                TextButton(
                    onClick = { aiPhoto = p; viewPhoto = null },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
                ) { Text("✨ ИИ-обработать фото", color = Color.White) }
            }
        }
    }
    aiPhoto?.let { p ->
        AiPhotoEditDialog(
            vm = vm,
            path = "docs/$p",
            onDismiss = { aiPhoto = null },
            save = { bmp ->
                runCatching {
                    val name = app.calstats.work.newId() + ".jpg"
                    val bytes = java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 95, it) }.toByteArray()
                    AtRestFiles.writeFromStream(ctx, photoFile(ctx, name), bytes.inputStream(), 10L * 1024 * 1024)
                    name
                }.getOrNull()
            },
            onSaved = { newName -> photos = photos - p + newName; aiPhoto = null },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Удалить документ?") },
            text = { Text("Данные и фото документа будут удалены с телефона.") },
            confirmButton = {
                TextButton(onClick = {
                    deleted = true
                    (original?.photos.orEmpty() + photos).distinct().forEach { AtRestFiles.delete(ctx, photoFile(ctx, it)) }
                    (original?.files.orEmpty() + files).distinct().forEach { AtRestFiles.delete(ctx, photoFile(ctx, it)) }
                    vm.updateWork { DocsOps.delete(it, docId) }
                    confirmDelete = false
                    vm.pop()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Отмена") } },
        )
    }
}

private fun photoFile(ctx: Context, name: String) = File(File(ctx.filesDir, "docs"), name)

/** Копирует выбранное фото в папку приложения, уменьшая до 2000 px. */
private fun copyPhoto(ctx: Context, uri: Uri): String? = runCatching {
    val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    var sample = 1
    while (maxOf(opts.outWidth, opts.outHeight) / sample > 2000) sample *= 2
    val bmp = ctx.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
    } ?: return null
    val dir = File(ctx.filesDir, "docs").apply { mkdirs() }
    val name = newId() + ".jpg"
    val bytes = java.io.ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }.toByteArray()
    AtRestFiles.writeBytes(ctx, File(dir, name), bytes)
    bmp.recycle()
    name
}.getOrNull()

@Composable
private fun Thumb(ctx: Context, name: String, modifier: Modifier, full: Boolean = false) {
    val bmp by produceState<Bitmap?>(null, name) {
        value = withContext(Dispatchers.IO) {
            val f = AtRestFiles.materialize(ctx, photoFile(ctx, name))
            if (!f.exists()) null
            else BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = if (full) 1 else 4 })
        }
    }
    val b = bmp
    if (b != null) {
        Image(b.asImageBitmap(), null, modifier, contentScale = if (full) ContentScale.Fit else ContentScale.Crop)
    } else {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh))
    }
}

// ======================= НА ГЛАВНОЙ =======================

@Composable
fun DocsSummary(vm: MainViewModel) {
    val today = vm.today
    val w = vm.work
    val attention = DocsMath.attention(w.documents, today)
    val soonSubs = DocsMath.subscriptions(w).filter { it.active && ChronoUnit.DAYS.between(today, it.next) in 0..3 }
    val docs = w.documents.count { !it.archived }
    Card(onClick = { vm.tab = Tab.DOCS }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardIcon(Tab.DOCS)
                Spacer(Modifier.width(8.dp))
                Text("Документы", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    if (attention.isEmpty()) "всё в порядке" else "внимание: ${attention.size}",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (attention.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else SOON_C,
                )
            }
            if (docs == 0 && soonSubs.isEmpty()) {
                Text("Добавьте паспорт, права, ОСАГО — напомню о сроках", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // Номера на Главной не показываем — только названия и сроки.
            attention.take(3).forEach { d ->
                val left = DocsMath.daysLeft(d, today) ?: 0
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CatGlyph(vm.work.docKindIcon(d.kind), d.kind.emoji)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "${d.name}" + d.owner.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty() +
                            " — " + if (left < 0) "истёк" else if (left == 0L) "истекает сегодня" else "через ${Fmt.days(left)}",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            soonSubs.take(3).forEach { r ->
                val d = ChronoUnit.DAYS.between(today, r.next)
                Text(
                    "🔁 ${r.name} — ${SplitMath.money(r.amount)} " + when (d) { 0L -> "сегодня"; 1L -> "завтра"; else -> "через ${Fmt.days(d)}" },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** Сканировать QR-код кассового чека: гарантия на год + (по желанию) расход в «Финансах». */
fun scanReceipt(ctx: Context, vm: MainViewModel) {
    val opts = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
        .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()
    com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, opts).startScan()
        .addOnSuccessListener { b ->
            val r = app.calstats.work.DocScan.receipt(b.rawValue.orEmpty())
            if (r == null) {
                vm.message = "Это не QR-код кассового чека"
                return@addOnSuccessListener
            }
            val d = Document(
                newId(), DocKind.WARRANTY, title = "Покупка на ${SplitMath.money(r.sum)}",
                issued = r.time.toLocalDate().toString(), expires = r.time.toLocalDate().plusYears(1).toString(), remindDays = 14,
                note = "Чек от ${Fmt.date(r.time.toLocalDate())}, сумма ${SplitMath.money(r.sum)}" + (r.fn?.let { ", ФН $it" } ?: ""),
            )
            vm.updateWork { DocsOps.upsert(it, d) }
            vm.push(Screen.DocEdit(d.id))
            vm.message = "Гарантия на год добавлена — укажите, что купили"
        }
        .addOnFailureListener { vm.message = "Сканер недоступен: нужны сервисы Google Play" }
}


/** Собрать фото документа в один PDF (страницы A4). */
private fun docPdf(ctx: Context, title: String, photos: List<String>): File {
    val doc = android.graphics.pdf.PdfDocument()
    photos.forEachIndexed { i, name ->
        val bmp = BitmapFactory.decodeFile(AtRestFiles.materialize(ctx, photoFile(ctx, name)).path) ?: return@forEachIndexed
        val pw = 595; val ph = 842
        val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(pw, ph, i + 1).create())
        val scale = minOf((pw - 40f) / bmp.width, (ph - 40f) / bmp.height)
        val w = bmp.width * scale; val h = bmp.height * scale
        val l = (pw - w) / 2; val t = (ph - h) / 2
        page.canvas.drawBitmap(bmp, null, android.graphics.RectF(l, t, l + w, t + h), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG))
        doc.finishPage(page)
        bmp.recycle()
    }
    val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
    val out = File(dir, title.replace(Regex("[\\\\/:*?\"<>|]"), "_").take(60) + ".pdf")
    out.outputStream().use { doc.writeTo(it) }
    doc.close()
    return out
}

// ======================= ВЛОЖЕНИЯ И ОТПРАВКА =======================

private fun attName(stored: String): String = stored.substringAfter("__", stored)

private fun mimeOf(name: String): String {
    val ext = name.substringAfterLast('.', "").lowercase()
    if (ext.isBlank()) return "application/octet-stream"
    return runCatching { android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) }
        .getOrNull() ?: "application/octet-stream"
}

/** Скопировать выбранный файл в папку документов; до 25 МБ. */
private fun copyAttachment(ctx: Context, uri: Uri): String? {
    val resolver = ctx.contentResolver
    var name = "файл"
    runCatching {
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.takeIf { it.isNotBlank() }?.let { name = it }
        }
    }
    val safe = name.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(100).ifBlank { "файл" }
    val stored = "att_${newId()}__$safe"
    val target = photoFile(ctx, stored)
    target.parentFile?.mkdirs()
    val input = resolver.openInputStream(uri) ?: return null
    return try {
        input.use { AtRestFiles.writeFromStream(ctx, target, it, 25L * 1024 * 1024) }
        stored
    } catch (e: Exception) {
        target.delete()
        null
    }
}

/** Отправить один файл (вложение документа) в другое приложение. */
private fun shareDocFile(ctx: Context, file: File, title: String, mime: String) {
    val plain = AtRestFiles.materialize(ctx, file)
    if (!plain.exists()) return
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", plain)
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).setType(mime)
        .putExtra(android.content.Intent.EXTRA_STREAM, uri)
        .putExtra(android.content.Intent.EXTRA_SUBJECT, title)
        .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { ctx.startActivity(android.content.Intent.createChooser(intent, "Поделиться файлом")) }
}

/** Поделиться документом: вложения + PDF из фото, а если вложений нет — текстом. */
private fun shareDocument(ctx: Context, d: Document) {
    val uris = mutableListOf<Uri>()
    d.files.forEach { stored ->
        val f = photoFile(ctx, stored)
        if (f.exists()) runCatching {
            uris += androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", AtRestFiles.materialize(ctx, f))
        }
    }
    if (d.photos.isNotEmpty()) {
        runCatching { docPdf(ctx, d.name, d.photos) }.getOrNull()?.let { pdf ->
            runCatching {
                uris += androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", pdf)
            }
        }
    }
    if (uris.isNotEmpty()) {
        val intent = if (uris.size == 1) {
            android.content.Intent(android.content.Intent.ACTION_SEND).setType("*/*")
                .putExtra(android.content.Intent.EXTRA_STREAM, uris.first())
        } else {
            android.content.Intent(android.content.Intent.ACTION_SEND_MULTIPLE).setType("*/*")
                .putParcelableArrayListExtra(android.content.Intent.EXTRA_STREAM, ArrayList(uris))
        }
        intent.addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { ctx.startActivity(android.content.Intent.createChooser(intent, "Поделиться документом")) }
    } else {
        val lines = listOfNotNull(
            d.name.takeIf { it.isNotBlank() },
            "Тип: ${d.kind.title}",
            d.owner.takeIf { it.isNotBlank() }?.let { "Владелец: $it" },
            d.number.takeIf { it.isNotBlank() }?.let { "Номер: $it" },
            d.issuer.takeIf { it.isNotBlank() }?.let { "Кем выдан: $it" },
            d.issued?.let { "Выдан: ${Fmt.date(LocalDate.parse(it))}" },
            d.expires?.let { "Действует до: ${Fmt.date(LocalDate.parse(it))}" },
            d.note.takeIf { it.isNotBlank() },
        ).joinToString("\n")
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
            .putExtra(android.content.Intent.EXTRA_TEXT, lines)
        runCatching { ctx.startActivity(android.content.Intent.createChooser(intent, "Поделиться документом")) }
    }
}
