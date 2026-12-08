package app.calstats.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.Account
import app.calstats.Cloud
import app.calstats.MainViewModel
import app.calstats.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val fmt = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("ru"))

/** Выбор: где хранить данные. По умолчанию — только на телефоне. */
@Composable
fun StorageChoice(mode: String, enabled: Boolean = true, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(
            Triple("local", "Только на телефоне", "На сервере — только аккаунт. Данные не покидают телефон."),
            Triple("cloud", "На телефоне и на сервере", "Синхронизация, восстановление на новом телефоне, просмотр в веб-кабинете zritm.ru."),
        ).forEach { (k, t, d) ->
            Card(
                Modifier.fillMaxWidth().selectable(selected = mode == k, enabled = enabled, onClick = { onChange(k) }),
                colors = CardDefaults.cardColors(containerColor = if (mode == k) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerLow),
            ) {
                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                    RadioButton(selected = mode == k, onClick = null, enabled = enabled, modifier = Modifier.padding(top = 2.dp, end = 8.dp))
                    Column {
                        Text(t, style = MaterialTheme.typography.titleSmall)
                        Text(d, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Второй шаг входа: 6-значный код из письма (при сбросе пароля — ещё и новый пароль). */
@Composable
fun EmailCodeDialog(vm: MainViewModel) {
    val ec = vm.emailCode ?: return
    val need = ec.need
    var code by remember(need) { mutableStateOf("") }
    var pass by remember(need) { mutableStateOf("") }
    var err by remember(need) { mutableStateOf<String?>(null) }
    var info by remember(need) { mutableStateOf<String?>(null) }
    val reset = need.mode == "reset"
    val ok = code.length == 6 && (!reset || pass.length >= 8)
    val submit = { if (ok && !vm.cloudBusy) { err = null; vm.cloudVerify(code, pass.takeIf { reset }) { e -> err = e } } }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(when (need.mode) { "reset" -> "Сброс пароля"; "reg" -> "Подтвердите почту"; else -> "Подтвердите вход" }) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Мы отправили 6-значный код на ${need.email}. Если письма нет — загляните в «Спам».", style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(code, { v -> code = v.filter(Char::isDigit).take(6); if (code.length == 6 && !reset) submit() }, Modifier.fillMaxWidth(),
                    label = { Text("Код из письма") }, singleLine = true,
                    textStyle = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 6.sp),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword))
                if (reset) OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("Новый пароль (от 8 символов)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                if (vm.cloudBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                info?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { info = null; vm.cloudResend { e -> err = e; if (e == null) info = "Новый код отправлен" } }) { Text("Отправить код ещё раз") }
            }
        },
        confirmButton = { TextButton(enabled = ok && !vm.cloudBusy, onClick = submit) { Text(if (reset) "Сменить пароль" else "Подтвердить") } },
        dismissButton = { TextButton(onClick = { vm.emailCode = null }) { Text("Отмена") } },
    )
}

/** Обязательная регистрация при первом запуске. */
@Composable
fun RegisterGate(vm: MainViewModel) {
    var register by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var storage by remember { mutableStateOf("local") }
    var err by remember { mutableStateOf<String?>(null) }
    var offline by remember { mutableStateOf(false) }
    EmailCodeDialog(vm)
    Scaffold { pad ->
        Column(
            Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(painterResource(R.drawable.ic_m_plants), null, Modifier.size(44.dp), tint = MaterialTheme.colorScheme.primary)
            Text(if (register) "Добро пожаловать в «Зелёный ритм»" else "Вход в аккаунт", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
            Text(
                if (register) "Создайте аккаунт — через него приходят новости приложения и работает связь с разработчиком. " +
                    "Где хранить ваши данные, решаете вы: по умолчанию — только на телефоне."
                else "Войдите с email и паролем, которые указывали при регистрации (в приложении или на zritm.ru).",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (vm.cloudBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (register) OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Имя") }, singleLine = true)
            OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
            OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text(if (register) "Пароль (от 8 символов)" else "Пароль") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
            if (register) {
                Text("Где хранить данные", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
                StorageChoice(storage) { storage = it }
                Text("Изменить можно в любой момент: Настройки → «Аккаунт и синхронизация».",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                enabled = !vm.cloudBusy && email.contains('@') && pass.length >= (if (register) 8 else 1),
                onClick = {
                    err = null
                    vm.cloudLogin(email, pass, name.takeIf { register }, register, storage) { e ->
                        err = e
                        offline = e != null && e.startsWith("Нет связи")
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(if (register) "Зарегистрироваться" else "Войти") }
            if (!register) TextButton(enabled = !vm.cloudBusy, onClick = {
                if (!email.contains('@')) err = "Введите email — пришлём код для сброса пароля"
                else { err = null; vm.cloudReset(email) { e -> err = e } }
            }, modifier = Modifier.fillMaxWidth()) { Text("Забыли пароль?") }
            TextButton(onClick = { register = !register; err = null }, modifier = Modifier.fillMaxWidth()) {
                Text(if (register) "У меня уже есть аккаунт — войти" else "Нет аккаунта — зарегистрироваться")
            }
            if (offline) OutlinedButton(onClick = { vm.regSkipped = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Продолжить без сети — зарегистрируюсь позже")
            }
        }
    }
}

/** «Приложение бесплатное» + благодарность переводом по номеру телефона. */
@Composable
fun ThanksDialog(vm: MainViewModel, first: Boolean = false, news: Account.News? = null, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf(Account.cachedInfo(ctx)) }
    var amount by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var sent by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { runCatching { Account.info(ctx) }.getOrNull() }?.let { info = it } }
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(painterResource(R.drawable.ic_x_heart), null) },
        title = { Text(if (sent) "Спасибо!" else news?.title ?: if (first) "Приложение бесплатное" else "Поддержать приложение") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (sent) {
                    Text("Благодарность отмечена — разработчик её увидит. Это очень помогает развивать приложение.")
                    return@Column
                }
                Text(news?.body?.takeIf { it.isNotBlank() } ?: info?.text ?: "Приложение бесплатное и без рекламы. Если оно вам помогает — можно отправить благодарность разработчику переводом по номеру телефона (СБП).")
                val phone = info?.phone.orEmpty()
                if (phone.isNotBlank()) {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text("Перевод по номеру (СБП)", style = MaterialTheme.typography.labelMedium)
                                Text(phone, style = MaterialTheme.typography.titleLarge)
                            }
                            IconButton(onClick = {
                                ctx.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Номер", phone.filter { it.isDigit() || it == '+' }))
                                vm.message = "Номер скопирован — вставьте его в банковском приложении"
                            }) { Icon(painterResource(R.drawable.ic_x_copy), "Скопировать номер") }
                        }
                    }
                    Text("Откройте приложение своего банка → перевод по номеру телефона → вставьте номер. Потом отметьте здесь — так разработчик узнает, что благодарность от вас.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (Cloud.loggedIn(ctx)) {
                        OutlinedTextField(amount, { amount = it.filter(Char::isDigit).take(7) }, Modifier.fillMaxWidth(), label = { Text("Сумма, ₽ (необязательно)") },
                            singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(note, { note = it.take(500) }, Modifier.fillMaxWidth(), label = { Text("Пару слов (необязательно)") })
                    }
                }
                err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            if (!sent && info?.phone?.isNotBlank() == true && Cloud.loggedIn(ctx)) TextButton(enabled = !busy, onClick = {
                busy = true; err = null
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Account.thanks(ctx, amount.toIntOrNull(), note.trim()) } }
                    busy = false
                    if (r.isSuccess) sent = true else err = r.exceptionOrNull()?.message ?: "Нет связи с сервером"
                }
            }) { Text("Я отправил благодарность") }
            else TextButton(onClick = onClose) { Text(if (sent) "Закрыть" else "Понятно") }
        },
        dismissButton = { if (!sent && info?.phone?.isNotBlank() == true) TextButton(onClick = onClose) { Text(if (first || news != null) "Позже" else "Закрыть") } },
    )
}

/** Сообщение от разработчика — окном при открытии приложения. */
@Composable
fun NewsDialog(n: Account.News, onRead: () -> Unit, onAll: () -> Unit) {
    AlertDialog(
        onDismissRequest = onRead,
        icon = { Icon(painterResource(R.drawable.ic_x_bell), null) },
        title = { Text(n.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(fmt.format(java.util.Date(n.at)) + " · от разработчика", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                Text(n.body)
            }
        },
        confirmButton = { TextButton(onClick = onRead) { Text("Понятно") } },
        dismissButton = { TextButton(onClick = onAll) { Text("Ответить") } },
    )
}

/** Связь с разработчиком: чат обратной связи и все сообщения. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FeedbackScreen(vm: MainViewModel, startNews: Boolean) {
    val ctx = LocalContext.current
    var tab by remember { mutableIntStateOf(if (startNews) 1 else 0) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Связь с разработчиком") },
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(painterResource(R.drawable.ic_x_back), "Назад") } },
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            TabRow(selectedTabIndex = tab) {
                Tab(tab == 0, { tab = 0 }, text = { Text("Обратная связь") })
                Tab(tab == 1, { tab = 1 }, text = { Text("Сообщения") })
            }
            if (!Cloud.loggedIn(ctx)) {
                Text("Войдите в аккаунт: Настройки → «Аккаунт и синхронизация».", Modifier.padding(16.dp))
                return@Column
            }
            if (tab == 0) ChatPane(vm) else NewsPane()
        }
    }
}

@Composable
private fun ChatPane(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Account.Msg>?>(null) }
    var text by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    val state = rememberLazyListState()
    LaunchedEffect(Unit) {
        val r = withContext(Dispatchers.IO) { runCatching { Account.chat(ctx) } }
        list = r.getOrNull() ?: emptyList(); err = r.exceptionOrNull()?.let { "Нет связи с сервером" }
    }
    LaunchedEffect(list?.size) { list?.let { if (it.isNotEmpty()) state.scrollToItem(it.size) } }
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Text("Предложения по доработке, вопросы и ошибки — пишите сюда. Разработчик ответит здесь же, придёт уведомление.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (list == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            items(list.orEmpty(), key = { it.id }) { m ->
                val mine = !m.fromDev
                Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(
                        Modifier.widthIn(max = 300.dp)
                            .background(if (mine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        val c = if (mine) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                        Text(m.text, color = c)
                        Text((if (mine) "" else "Разработчик · ") + fmt.format(java.util.Date(m.at)), color = c.copy(alpha = 0.7f), fontSize = 11.sp)
                    }
                }
            }
        }
        err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp)) }
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(text, { text = it.take(4000) }, Modifier.weight(1f), placeholder = { Text("Ваше предложение или вопрос") }, maxLines = 5)
            IconButton(enabled = text.isNotBlank() && !busy, onClick = {
                busy = true; err = null
                val t = text.trim()
                scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { Account.send(ctx, t) } }
                    busy = false
                    r.getOrNull()?.let { list = it; text = "" } ?: run { err = "Не отправилось — проверьте интернет" }
                }
            }) { Icon(painterResource(R.drawable.ic_x_send), "Отправить") }
        }
    }
}

@Composable
private fun NewsPane() {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<Account.News>?>(null) }
    LaunchedEffect(Unit) {
        list = withContext(Dispatchers.IO) {
            runCatching { Account.news(ctx).also { l -> Account.markRead(ctx, l.filter { !it.read }.map { it.id }) } }.getOrDefault(emptyList())
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (list == null) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (list?.isEmpty() == true) item { Text("Сообщений от разработчика пока нет", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(list.orEmpty(), key = { it.id }) { n ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(n.title, style = MaterialTheme.typography.titleMedium)
                    Text(fmt.format(java.util.Date(n.at)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(n.body, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** Блок в настройках аккаунта: где хранятся данные, поддержка, связь. */
@Composable
fun AccountExtras(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var mode by remember(vm.cloudVer) { mutableStateOf(Cloud.storage(ctx)) }
    var ask by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    Text("Где хранятся данные", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
    StorageChoice(mode, enabled = !busy) { if (it != mode) ask = it }
    ask?.let { target ->
        AlertDialog(
            onDismissRequest = { ask = null },
            title = { Text(if (target == "local") "Хранить только на телефоне?" else "Хранить и на сервере?") },
            text = {
                Text(if (target == "local") "Копия данных на сервере zritm.ru будет удалена, синхронизация и веб-кабинет перестанут показывать данные. На телефоне всё останется."
                else "Данные будут синхронизироваться с сервером zritm.ru — их можно будет восстановить на новом телефоне и смотреть с компьютера.")
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = null; busy = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { runCatching { Cloud.setStorage(ctx, target) } }
                        busy = false
                        if (r.isSuccess) { mode = target; vm.cloudChanged(); if (target == "cloud") vm.cloudSync() ; vm.message = if (target == "cloud") "Данные будут храниться и на сервере" else "Данные хранятся только на телефоне" }
                        else vm.message = r.exceptionOrNull()?.message ?: "Нет связи с сервером"
                    }
                }) { Text("Да") }
            },
            dismissButton = { TextButton(onClick = { ask = null }) { Text("Отмена") } },
        )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        OutlinedButton(onClick = { vm.push(app.calstats.Screen.Feedback()) }) { IconText(painterResource(R.drawable.ic_x_message), "Обратная связь") }
    }
}


/** После входа — предложить подключить общий Telegram-бот (один раз). */
@Composable
fun TelegramOffer(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val sp = remember { ctx.getSharedPreferences("account", android.content.Context.MODE_PRIVATE) }
    if (sp.getBoolean("tg_offered", false) || vm.telegramState.connected) return
    var bot by remember { mutableStateOf<String?>(null) }
    var waiting by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { bot = vm.telegram.sharedBot() }
    LaunchedEffect(waiting) {
        if (!waiting) return@LaunchedEffect
        repeat(60) {
            if (runCatching { vm.telegram.sharedCheck() }.getOrDefault(false)) {
                vm.refreshTelegram(); app.calstats.TelegramService.setEnabled(ctx, true)
                sp.edit().putBoolean("tg_offered", true).apply(); vm.message = "Telegram подключён"; hidden = true
                return@LaunchedEffect
            }
            kotlinx.coroutines.delay(3000)
        }
        waiting = false
    }
    val b = bot
    if (hidden || b.isNullOrBlank()) return
    fun later() { sp.edit().putBoolean("tg_offered", true).apply(); hidden = true }
    AlertDialog(
        onDismissRequest = { later() },
        icon = { Icon(painterResource(R.drawable.ic_x_send), null) },
        title = { Text("Подключить Telegram?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Бот @$b присылает утреннюю сводку и напоминания, а ваши сообщения ему — «кофе 250», «купить хлеб», «что сегодня?» — сразу попадают в приложение.")
                Text("Нажмите «Подключить», в Telegram — «Старт» и вернитесь сюда. Отключить можно в любой момент в «Подключениях».",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (waiting) LinearProgressIndicator(Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(enabled = !waiting, onClick = {
                scope.launch {
                    runCatching { vm.telegram.sharedLink() }
                        .onSuccess { url -> runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }; waiting = true }
                        .onFailure { vm.message = it.message ?: "Нет связи с сервером" }
                }
            }) { Text(if (waiting) "Жду «Старт»…" else "Подключить") }
        },
        dismissButton = { TextButton(onClick = { later() }) { Text("Не сейчас") } },
    )
}
