@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.calstats.ui

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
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
import androidx.core.content.FileProvider
import app.calstats.Cloud
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Messenger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.time.ZoneId

private fun humanSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes Б"
    bytes < 1024 * 1024 -> String.format(java.util.Locale.US, "%.1f КБ", bytes / 1024.0)
    else -> String.format(java.util.Locale.US, "%.1f МБ", bytes / (1024.0 * 1024.0))
}

private fun safeFileName(name: String): String =
    name.replace(Regex("[\\\\/:*?\"<>|\\r\\n]"), "_").take(120).ifBlank { "файл" }

private data class PreparedAttachment(val name: String, val mime: String, val bytes: ByteArray)

/** Прочитать выбранный файл; большие фото сжать, чтобы вложение влезло в лимит. */
private fun prepareAttachment(ctx: Context, uri: Uri): PreparedAttachment {
    val resolver = ctx.contentResolver
    var name = "файл"
    var sizeHint = -1L
    runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val ni = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (ni >= 0) name = c.getString(ni)?.takeIf { it.isNotBlank() } ?: name
                val si = c.getColumnIndex(OpenableColumns.SIZE)
                if (si >= 0) sizeHint = c.getLong(si)
            }
        }
    }
    if (sizeHint > 20L * 1024 * 1024) throw IllegalArgumentException("Файл больше 20 МБ")
    var mime = runCatching { resolver.getType(uri) }.getOrNull() ?: "application/octet-stream"
    var bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalArgumentException("Не удалось прочитать файл")
    if (bytes.size > 20 * 1024 * 1024) throw IllegalArgumentException("Файл больше 20 МБ")
    if (mime.startsWith("image/") && mime != "image/gif") {
        val bmp = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()
        if (bmp != null) {
            val maxSide = 1600
            val big = bmp.width > maxSide || bmp.height > maxSide
            if (big || bytes.size > 1_500_000) {
                val scale = if (big) maxSide.toFloat() / maxOf(bmp.width, bmp.height) else 1f
                val w = (bmp.width * scale).toInt().coerceAtLeast(1)
                val h = (bmp.height * scale).toInt().coerceAtLeast(1)
                val scaled = if (w == bmp.width && h == bmp.height) bmp else Bitmap.createScaledBitmap(bmp, w, h, true)
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, 82, out)
                if (out.size() < bytes.size || big) {
                    bytes = out.toByteArray()
                    mime = "image/jpeg"
                    name = name.substringBeforeLast('.', name) + ".jpg"
                }
            }
        }
    }
    if (bytes.size > 6 * 1024 * 1024) throw IllegalArgumentException("Файл больше 6 МБ")
    return PreparedAttachment(safeFileName(name), mime, bytes)
}

/** Сохранить файл в «Загрузки» (Android 10+) или в папку приложения (старые версии). */
private fun saveToDownloads(ctx: Context, name: String, mime: String, bytes: ByteArray): String {
    val safe = safeFileName(name)
    if (Build.VERSION.SDK_INT >= 29) {
        val resolver = ctx.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, safe)
            put(MediaStore.Downloads.MIME_TYPE, mime.ifBlank { "application/octet-stream" })
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Зелёный ритм")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw IllegalStateException("Не удалось создать файл")
        try {
            resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: throw IllegalStateException("Не удалось записать файл")
            val done = ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        } catch (e: Exception) {
            runCatching { resolver.delete(uri, null, null) }
            throw e
        }
        return "Загрузки / Зелёный ритм"
    }
    val dir = File(ctx.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: File(ctx.filesDir, "downloads"), "Зелёный ритм").apply { mkdirs() }
    val f = File(dir, safe)
    f.writeBytes(bytes)
    return f.absolutePath
}

private fun writeShareFile(ctx: Context, fileId: Long, name: String, bytes: ByteArray): File {
    val dir = File(ctx.filesDir, "share/chat").apply { mkdirs() }
    val f = File(dir, "${fileId}_${safeFileName(name)}")
    f.writeBytes(bytes)
    return f
}

private fun shareFile(ctx: Context, f: File, mime: String) {
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = mime.ifBlank { "application/octet-stream" }
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    runCatching { ctx.startActivity(Intent.createChooser(send, "Поделиться файлом").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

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
    androidx.compose.runtime.DisposableEffect(Unit) {
        app.calstats.ChatNotify.chatVisible = true
        onDispose { app.calstats.ChatNotify.chatVisible = false }
    }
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
    var attachUri by remember { mutableStateOf<Uri?>(null) }
    var attachBusy by remember { mutableStateOf(false) }
    val attachLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) attachUri = uri }

    fun findPeer(raw: String) {
        val q = raw.trim()
        if (q.isEmpty() || findBusy) return
        findBusy = true
        error = null
        scope.launch {
            try {
                val p = withContext(Dispatchers.IO) { Messenger.find(ctx, q) }
                when {
                    p.id == (inbox?.meId ?: 0) -> error = "Это ваш аккаунт — введите почту или телефон собеседника"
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
    }
    val pickContact = rememberContactPicker { c ->
        if (c.phone.isBlank()) {
            error = "У этого контакта не указан телефон"
        } else {
            email = c.phone
            findPeer(c.phone)
        }
    }

    suspend fun refresh() {
        if (!Cloud.loggedIn(ctx)) { loggedIn = false; return }
        try {
            inbox = withContext(Dispatchers.IO) { Messenger.inbox(ctx) }
            loggedIn = true
            error = null
            // ключи чата могли создаться только что — пусть попадут в облачную копию
            vm.cloudVaultSync()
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
    // Отправка выбранного файла (после выбора в системном проводнике)
    LaunchedEffect(attachUri) {
        val uri = attachUri ?: return@LaunchedEffect
        val p = peer ?: return@LaunchedEffect
        val cur = inbox ?: return@LaunchedEffect
        attachBusy = true
        sendError = null
        try {
            val up = withContext(Dispatchers.IO) { prepareAttachment(ctx, uri) }
            val cp = cur.items.lastOrNull { it.peer.id == p.id }?.peer ?: p
            if (cp.pub.isBlank()) throw IllegalStateException("У собеседника ещё нет ключа — попросите его открыть «Чат»")
            val sent = withContext(Dispatchers.IO) {
                Messenger.sendAttachment(ctx, cur.meId, cp, up.bytes, up.name, up.mime, input.trim())
            }
            inbox = inbox?.let { ix -> if (ix.items.any { it.id == sent.id }) ix else ix.copy(items = listOf(sent) + ix.items) }
            input = ""
            refresh()
        } catch (e: Exception) {
            sendError = e.message ?: "Не удалось отправить файл"
        } finally {
            attachUri = null
            attachBusy = false
        }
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
                                            val att = remember(m.id, meId, text) { text?.let { Messenger.parseAttachment(it) } }
                                            if (att != null) {
                                                AttachmentBubble(ctx, m, att, meId, snackbar) { sendError = it }
                                            } else {
                                                Text(
                                                    text ?: "[не удалось расшифровать: сообщение зашифровано другим ключом]",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = when {
                                                        text == null -> MaterialTheme.colorScheme.error
                                                        mine -> MaterialTheme.colorScheme.onSecondaryContainer
                                                        else -> MaterialTheme.colorScheme.onSurface
                                                    },
                                                )
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                val metaColor = if (mine) MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.onSurfaceVariant
                                                Text(timeLabel(m.sent), style = MaterialTheme.typography.labelSmall, color = metaColor)
                                                if (mine && m.readAt != null) Text("✓✓", style = MaterialTheme.typography.labelSmall, color = metaColor)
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
                            IconButton(
                                onClick = { runCatching { attachLauncher.launch(arrayOf("*/*")) } },
                                enabled = !attachBusy && !sendBusy,
                            ) {
                                if (attachBusy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                else Icon(painterResource(app.calstats.R.drawable.ic_x_attach), "Прикрепить файл")
                            }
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
                                                    val sent = withContext(Dispatchers.IO) { Messenger.send(ctx, i.meId, curPeer, text) }
                                                    inbox = inbox?.let { ix -> if (ix.items.any { it.id == sent.id }) ix else ix.copy(items = listOf(sent) + ix.items) }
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
                                    "Текст сообщений и вложения шифруются на этом телефоне (ECDH P-256 + AES-256-GCM). На сервере zritm.ru — только зашифрованные данные и служебные сведения «кто, кому, когда»: прочитать переписку при взломе базы нельзя.",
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
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(email, { email = it }, Modifier.weight(1f), label = { Text("Почта или телефон") }, singleLine = true)
                                Button(
                                    enabled = email.isNotBlank() && !findBusy,
                                    onClick = { findPeer(email) },
                                ) { Text("Найти") }
                            }
                            TextButton(enabled = !findBusy, onClick = pickContact) {
                                Text("📇 Из контактов")
                            }
                        }
                    }
                    error?.let { item(key = "err") { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) } }
                    if (convs.isEmpty()) item(key = "empty") {
                        Text(
                            "Пока нет переписок. Введите почту или номер телефона либо выберите контакт из телефонной книги.",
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
                                        val att = dec?.let { Messenger.parseAttachment(it) }
                                        val body = when {
                                            att != null -> "📎 ${att.name}" + (if (att.caption.isNotBlank()) " — " + att.caption.lineSequence().firstOrNull().orEmpty() else "")
                                            dec != null -> dec.lineSequence().firstOrNull().orEmpty()
                                            else -> "[не удалось расшифровать]"
                                        }.take(120)
                                        (if (last.from == i.meId) "Вы: " else "") + body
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

/** Карточка вложения в сообщении: скачать в телефон или поделиться. */
@Composable
private fun AttachmentBubble(
    ctx: Context, m: Messenger.Msg, att: Messenger.Attachment, meId: Int,
    snackbar: SnackbarHostState, onError: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf<String?>(null) }
    fun handle(share: Boolean) {
        if (busy != null) return
        busy = if (share) "share" else "save"
        onError(null)
        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) { Messenger.downloadAttachment(ctx, meId, m, att) }
                    ?: throw IllegalStateException("Не удалось скачать файл")
                if (share) {
                    val f = withContext(Dispatchers.IO) { writeShareFile(ctx, att.fileId, att.name, data) }
                    shareFile(ctx, f, att.mime)
                } else {
                    val where = withContext(Dispatchers.IO) { saveToDownloads(ctx, att.name, att.mime, data) }
                    snackbar.showSnackbar("Сохранено: $where / ${att.name}")
                }
            } catch (e: Exception) {
                onError(e.message ?: "Не удалось скачать вложение")
            } finally {
                busy = null
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("📎", style = MaterialTheme.typography.titleMedium)
            Column(Modifier.weight(1f)) {
                Text(att.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(humanSize(att.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (att.caption.isNotBlank()) Text(att.caption, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(
                onClick = { handle(false) },
                enabled = busy == null,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            ) { Text(if (busy == "save") "Скачивание…" else "Скачать") }
            TextButton(
                onClick = { handle(true) },
                enabled = busy == null,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
            ) { Text("Поделиться") }
        }
    }
}
