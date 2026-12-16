@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Cloud
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Messenger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

private fun timeLabel(ms: Long): String {
    val dt = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return if (dt.toLocalDate() == java.time.LocalDate.now()) Fmt.time(dt.toLocalTime()) else Fmt.dateNoYear(dt.toLocalDate())
}

/** Модуль «Чат»: личные сообщения пользователям zritm.ru со сквозным шифрованием. */
@Composable
fun ChatTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    ModuleLockGate(app.calstats.ModuleLock.Mod.MESSAGES) { ChatContent(vm, snackbar) }
}

@Composable
private fun ChatContent(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var loggedIn by remember { mutableStateOf(Cloud.loggedIn(ctx)) }
    var inbox by remember { mutableStateOf<Messenger.Inbox?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var openPeer by remember { mutableStateOf<Messenger.Peer?>(null) }
    var email by remember { mutableStateOf("") }
    var findBusy by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var sendBusy by remember { mutableStateOf(false) }
    var sendError by remember { mutableStateOf<String?>(null) }
    var showInfo by remember { mutableStateOf(false) }
    val chatList = rememberLazyListState()

    suspend fun refresh() {
        if (!Cloud.loggedIn(ctx)) { loggedIn = false; return }
        try {
            inbox = withContext(Dispatchers.IO) { Messenger.inbox(ctx) }
            loggedIn = true
            error = null
        } catch (e: Exception) {
            if (inbox == null) error = e.message ?: "Нет связи с сервером"
        }
    }

    LaunchedEffect(loggedIn, openPeer?.id) {
        if (loggedIn) {
            while (true) {
                refresh()
                delay(if (openPeer != null) 5000 else 12000)
            }
        }
    }
    LaunchedEffect(openPeer?.id) {
        val p = openPeer ?: return@LaunchedEffect
        runCatching { withContext(Dispatchers.IO) { Messenger.markRead(ctx, p.id) } }
        refresh()
    }

    val peer = openPeer
    val meId = inbox?.meId ?: 0
    val msgs = if (peer != null) inbox?.items?.filter { it.peer.id == peer.id }?.sortedBy { it.id }.orEmpty() else emptyList()
    LaunchedEffect(peer?.id, msgs.size) {
        if (peer != null && (msgs.any { it.to == meId && it.readAt == null })) {
            runCatching { withContext(Dispatchers.IO) { Messenger.markRead(ctx, peer.id) } }
            refresh()
        }
        if (msgs.isNotEmpty()) runCatching { chatList.animateScrollToItem(msgs.size - 1) }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (peer != null) IconButton(onClick = { openPeer = null; error = null }) {
                        Icon(painterResource(app.calstats.R.drawable.ic_x_back), "К списку чатов")
                    } else MenuButton()
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = {
                    Text(
                        peer?.let { it.name.ifBlank { it.email.ifBlank { "Чат" } } } ?: "Чат",
                        style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        val i = inbox
        val convs = remember(i?.items, i?.meId) {
            val list0 = i?.items.orEmpty()
            val me = i?.meId ?: 0
            list0.groupBy { it.peer.id }.map { (_, list) ->
                val sorted = list.sortedByDescending { it.id }
                Triple(sorted.first().peer, sorted.first(), list.count { it.to == me && it.readAt == null })
            }.sortedByDescending { it.second.id }
        }
        Column(Modifier.padding(pad).fillMaxSize()) {
            when {
                !loggedIn -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("🔐", style = MaterialTheme.typography.headlineLarge)
                    Text("Чат для пользователей zritm.ru", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Сообщения шифруются прямо на телефоне, сервер хранит только зашифрованный текст. Войдите в аккаунт zritm.ru: «Профиль и настройки» → «Общие» → «Аккаунт и синхронизация».",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { loggedIn = Cloud.loggedIn(ctx) }) { Text("Проверить снова") }
                }
                i == null -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (error != null) {
                        Text("Не удалось открыть чат: $error", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Button(onClick = { scope.launch { refresh() } }) { Text("Повторить") }
                    } else {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(12.dp))
                        Text("Загрузка…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                peer != null -> {
                    val curPeer = i.items.lastOrNull { it.peer.id == peer.id }?.peer ?: peer
                    Column(Modifier.fillMaxSize()) {
                        if (curPeer.pub.isBlank()) Text(
                            "У собеседника пока нет ключа — попросите его открыть «Чат».",
                            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                        )
                        LazyColumn(
                            Modifier.weight(1f).fillMaxWidth(),
                            state = chatList,
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (msgs.isEmpty()) item(key = "empty") {
                                Text(
                                    "Напишите первое сообщение — оно уйдёт зашифрованным.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            items(msgs, key = { it.id }) { m ->
                                val mine = m.from == meId
                                val text = remember(m.id, meId) { Messenger.decrypt(ctx, meId, m) }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
                                ) {
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(
                                            containerColor = if (mine) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                        ),
                                    ) {
                                        Column(Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                                            Text(
                                                text ?: "[не удалось расшифровать: сообщение зашифровано другим ключом]",
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = if (text == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                            )
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(timeLabel(m.sent), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                if (mine && m.readAt != null) Text("✓✓", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        sendError?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(horizontal = 16.dp))
                        }
                        Row(
                            Modifier.fillMaxWidth().imePadding().navigationBarsPadding().padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            OutlinedTextField(
                                input, { if (it.length <= 4000) input = it }, Modifier.weight(1f),
                                placeholder = { Text("Сообщение…") }, maxLines = 4,
                            )
                            FilledIconButton(
                                onClick = {
                                    val text = input.trim()
                                    if (text.isNotEmpty() && !sendBusy) {
                                        if (curPeer.pub.isBlank()) {
                                            sendError = "У собеседника ещё нет ключа"
                                        } else {
                                            sendBusy = true
                                            sendError = null
                                            scope.launch {
                                                try {
                                                    withContext(Dispatchers.IO) { Messenger.send(ctx, i.meId, curPeer, text) }
                                                    input = ""
                                                    refresh()
                                                } catch (e: Exception) {
                                                    sendError = e.message ?: "Не отправлено"
                                                } finally {
                                                    sendBusy = false
                                                }
                                            }
                                        }
                                    }
                                },
                                enabled = input.isNotBlank() && !sendBusy,
                            ) { Icon(painterResource(app.calstats.R.drawable.ic_x_chev_u), "Отправить") }
                        }
                    }
                }
                else -> LazyColumn(
                    Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item(key = "intro") {
                        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                            Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("🔐 Сквозное шифрование", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Текст сообщений шифруется на этом телефоне (ECDH P-256 + AES-256-GCM). На сервере zritm.ru — только зашифрованные данные и служебные сведения «кто, кому, когда»: прочитать переписку при взломе базы нельзя.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                TextButton(onClick = { showInfo = !showInfo }, contentPadding = PaddingValues(0.dp)) {
                                    Text(if (showInfo) "Скрыть подробности" else "Как это устроено")
                                }
                                if (showInfo) Text(
                                    "Ключ создаётся на этом телефоне и не попадает в облако и резервные копии. Если переустановить приложение или очистить его данные, старые сообщения расшифровать не получится. Собеседник должен один раз открыть «Чат», чтобы у него появился ключ.",
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                                Text("Вы: ${i.meName.ifBlank { i.meEmail }} · ${i.meEmail}".trim(), style = MaterialTheme.typography.labelSmall)
                                if (i.myPub.isNotBlank()) Text(
                                    "Отпечаток вашего ключа: ${Messenger.fingerprint(i.myPub)}",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                                )
                            }
                        }
                    }
                    item(key = "find") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(email, { email = it }, Modifier.weight(1f), label = { Text("Почта собеседника") }, singleLine = true)
                            Button(
                                enabled = email.isNotBlank() && !findBusy,
                                onClick = {
                                    findBusy = true
                                    error = null
                                    scope.launch {
                                        try {
                                            val p = withContext(Dispatchers.IO) { Messenger.find(ctx, email) }
                                            when {
                                                p.id == i.meId -> error = "Это ваша почта — введите почту собеседника"
                                                p.pub.isBlank() -> error = "${p.name.ifBlank { p.email }} ещё не открывал(а) «Чат». Попросите открыть модуль — тогда появится ключ."
                                                else -> {
                                                    email = ""
                                                    sendError = null
                                                    openPeer = p
                                                }
                                            }
                                        } catch (e: Exception) {
                                            error = e.message ?: "Не удалось найти"
                                        } finally {
                                            findBusy = false
                                        }
                                    }
                                },
                            ) { Text("Найти") }
                        }
                    }
                    error?.let { item(key = "err") { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } }
                    if (convs.isEmpty()) item(key = "empty") {
                        Text(
                            "Пока нет переписок. Введите почту человека, с которым хотите общаться.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    items(convs, key = { it.first.id }) { c ->
                        val p = c.first
                        val last = c.second
                        val unread = c.third
                        Card(
                            onClick = { error = null; sendError = null; openPeer = p },
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(p.name.ifBlank { p.email }, style = MaterialTheme.typography.titleSmall)
                                    val preview = remember(last.id, i.meId) {
                                        val dec = Messenger.decrypt(ctx, i.meId, last)
                                        (if (last.from == i.meId) "Вы: " else "") +
                                            (dec?.lineSequence()?.firstOrNull()?.take(120) ?: "[не удалось расшифровать]")
                                    }
                                    Text(preview, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(timeLabel(last.sent), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    if (unread > 0) Text("● $unread", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
