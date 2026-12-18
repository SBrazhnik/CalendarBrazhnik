package app.calstats.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.calstats.Cloud
import app.calstats.MainViewModel
import app.calstats.PrivateCloud
import kotlinx.coroutines.launch

/** Аккаунт zritm.ru: регистрация, вход, синхронизация, веб-кабинет. */
@Composable
fun CloudAccount(vm: MainViewModel) {
    val ctx = LocalContext.current
    val ver = vm.cloudVer
    val logged = remember(ver) { Cloud.loggedIn(ctx) }
    if (vm.cloudBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
    if (!logged) {
        var register by remember { mutableStateOf(false) }
        var email by remember { mutableStateOf(Cloud.email(ctx)) }
        var pass by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        app.calstats.ui.EmailCodeDialog(vm)
        Text(
            "Зарегистрируйтесь — данные будут храниться и на вашем сервере zritm.ru, и их можно смотреть с компьютера в веб-кабинете. " +
                "Если телефон потеряется или сменится, всё восстановится после входа.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (register) OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("Имя") }, singleLine = true)
        OutlinedTextField(email, { email = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email))
        OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text(if (register) "Пароль (от 8 символов)" else "Пароль") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
        err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = !vm.cloudBusy && email.contains('@') && pass.length >= (if (register) 8 else 1), onClick = {
                err = null
                vm.cloudLogin(email, pass, name.takeIf { register }, register) { e -> err = e; if (e == null) pass = "" }
            }) { Text(if (register) "Зарегистрироваться" else "Войти") }
            TextButton(onClick = { register = !register; err = null }) { Text(if (register) "У меня есть аккаунт" else "Регистрация") }
        }
        if (!register) TextButton(enabled = !vm.cloudBusy, onClick = {
            if (!email.contains('@')) err = "Введите email — пришлём код для сброса пароля"
            else { err = null; vm.cloudReset(email) { e -> err = e } }
        }) { Text("Забыли пароль?") }
    } else {
        val last = remember(ver) { Cloud.lastSync(ctx) }
        val error = remember(ver) { Cloud.lastError(ctx) }
        var auto by remember { mutableStateOf(Cloud.auto(ctx)) }
        Text(Cloud.name(ctx).ifBlank { "Аккаунт" } + " · " + Cloud.email(ctx), style = MaterialTheme.typography.titleSmall)
        Text(
            if (!Cloud.isCloud(ctx)) "Данные хранятся только на телефоне" else if (last == 0L) "Ещё не синхронизировались" else "Синхронизировано: " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("ru")).format(java.util.Date(last)),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        val cloud = remember(ver) { Cloud.isCloud(ctx) }
        if (cloud) {
            // Сколько занято на сервере: данные + фото и файлы
            val used = remember(ver) { Cloud.used(ctx) }; val quota = remember(ver) { Cloud.quota(ctx) }
            fun mb(b: Long) = if (b < 10L * 1048576) "%.1f".format(b / 1048576.0) else (b / 1048576).toString()
            Text("В облаке: ${mb(used)} МБ" + if (quota >= 0) " из ${mb(quota)} МБ" else " · без лимита",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (quota > 0) androidx.compose.material3.LinearProgressIndicator(
                progress = { (used.toFloat() / quota).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                color = if (used > quota * 0.9) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            )
        }
        if (cloud) Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Автоматически")
                Text("через минуту после изменений и при открытии", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(auto, { auto = it; Cloud.setAuto(ctx, it) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (cloud) Button(enabled = !vm.cloudBusy, onClick = { vm.cloudSync() }) { Text("Синхронизировать") }
            OutlinedButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Cloud.SITE + "/app/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("Веб-кабинет") }
        }
        if (cloud) PrivateCloudCard(vm)
        PhoneCard(vm)
        AccountExtras(vm)
        DevicesCard(vm)
        TextButton(onClick = { vm.cloudLogout() }) { Text("Выйти из аккаунта") }
    }
}

/** Необязательное сквозное шифрование данных и файлов в облаке. */
@Composable
private fun PrivateCloudCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val on = remember(vm.cloudVer) { PrivateCloud.isOn(ctx) }
    var askOn by remember { mutableStateOf(false) }
    var askOff by remember { mutableStateOf(false) }
    var pass by remember { mutableStateOf("") }
    var pass2 by remember { mutableStateOf("") }
    var unlock by remember { mutableStateOf("") }
    LaunchedEffect(Unit) { vm.checkPrivateCloud() }
    Text("Приватное облако", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
    when {
        on -> {
            Text(
                "Включено: рабочие данные и файлы шифруются на телефоне перед отправкой. Сервер и веб-кабинет видят только шифртекст. " +
                    "Пароль не хранится на сервере — если забыть его, облачные данные не расшифровать. На новом телефоне пароль нужно ввести вручную.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(enabled = !vm.cloudBusy, onClick = { askOff = true }) { Text("Выключить") }
        }
        !vm.cloudPrivateChecked -> Text("Проверяю…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        vm.cloudPrivateLocked -> {
            Text(
                "В облаке уже лежат зашифрованные данные. Введите пароль приватного облака, чтобы открыть их на этом телефоне.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                unlock, { unlock = it }, Modifier.fillMaxWidth(), label = { Text("Пароль приватного облака") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            )
            Button(enabled = !vm.cloudBusy && unlock.length >= 8, onClick = {
                val p = unlock; unlock = ""; vm.unlockPrivateCloud(p)
            }) { Text("Открыть") }
        }
        else -> {
            Text(
                "Можно включить сквозное шифрование: рабочие данные и фото с файлами будут шифроваться на телефоне до отправки, " +
                    "а сервер будет хранить только шифртекст. Веб-кабинет в этом режиме данные не открывает. " +
                    "При включении серверная копия заменится текущими данными этого телефона.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(enabled = !vm.cloudBusy, onClick = { askOn = true }) { Text("Включить") }
        }
    }
    if (askOn) {
        AlertDialog(
            onDismissRequest = { askOn = false },
            title = { Text("Приватное облако") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Данные и файлы будут зашифрованы на этом телефоне. Сервер и веб-кабинет не смогут их прочитать. " +
                            "Пароль нигде не хранится на сервере; без него облачные данные не восстановить. " +
                            "Серверная копия будет заменена текущими данными с этого телефона.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    OutlinedTextField(pass, { pass = it }, Modifier.fillMaxWidth(), label = { Text("Пароль (от 8 символов)") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                    OutlinedTextField(pass2, { pass2 = it }, Modifier.fillMaxWidth(), label = { Text("Повторите пароль") }, singleLine = true,
                        visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
                }
            },
            confirmButton = {
                TextButton(enabled = !vm.cloudBusy && pass.length >= 8 && pass == pass2, onClick = {
                    val p = pass; askOn = false; pass = ""; pass2 = ""; vm.enablePrivateCloud(p)
                }) { Text("Включить") }
            },
            dismissButton = { TextButton(onClick = { askOn = false }) { Text("Отмена") } },
        )
    }
    if (askOff) {
        AlertDialog(
            onDismissRequest = { askOff = false },
            title = { Text("Выключить приватное облако?") },
            text = {
                Text(
                    "Серверная копия будет заменена текущими данными и файлами этого телефона в открытом виде, и веб-кабинет снова получит к ним доступ. " +
                        "Если на других устройствах ещё включён приватный режим, обновите их.",
                )
            },
            confirmButton = {
                TextButton(enabled = !vm.cloudBusy, onClick = { askOff = false; vm.disablePrivateCloud() }) { Text("Выключить") }
            },
            dismissButton = { TextButton(onClick = { askOff = false }) { Text("Отмена") } },
        )
    }
}

private fun formatPhoneUi(p: String): String {
    val d = p.filter { it.isDigit() }
    return if (d.length == 11 && (d[0] == '7' || d[0] == '8'))
        "+7 ${d.substring(1, 4)} ${d.substring(4, 7)}-${d.substring(7, 9)}-${d.substring(9, 11)}"
    else p
}

/** Телефон в аккаунте: по нему ищут и приглашают в совместные проекты. */
@Composable
private fun PhoneCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var phone by remember(vm.cloudVer) { mutableStateOf(formatPhoneUi(Cloud.phone(ctx))) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    Text("Телефон для общих проектов", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
    Text(
        "По этому номеру вас смогут найти и пригласить в совместный проект. Номер хранится в аккаунте zritm.ru и показывается только при поиске по нему.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            phone, { phone = it }, Modifier.weight(1f), label = { Text("+7 999 123-45-67") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
        )
        Button(enabled = phone.isNotBlank() && !busy, onClick = {
            busy = true; err = null
            scope.launch {
                val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Cloud.setPhone(ctx, phone) } }
                r.onSuccess {
                    phone = formatPhoneUi(it)
                    vm.message = "Телефон сохранён"
                    vm.cloudChanged()
                }.onFailure { err = it.message ?: "Не удалось сохранить номер" }
                busy = false
            }
        }) { Text("Сохранить") }
    }
    err?.let { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

/** Где выполнен вход: список устройств и отзыв сессии. */
@Composable
private fun DevicesCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Cloud.Session>>(emptyList()) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(tick) {
        busy = true; err = null
        val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Cloud.sessions(ctx) } }
        r.onSuccess { items = it }.onFailure { err = it.message }
        busy = false
    }
    val fmt = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("ru"))
    Text("Устройства", style = MaterialTheme.typography.titleMedium)
    Text(
        "Где выполнен вход в аккаунт. Потеряли телефон — отзовите его сессию, пароль для этого не нужен.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (items.isEmpty() && busy) Text("Загрузка…", style = MaterialTheme.typography.bodySmall)
    err?.let { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    items.forEach { s ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.device.ifBlank { "Устройство" } + if (s.current) " · это устройство" else "")
                Text(
                    "вход " + fmt.format(java.util.Date(s.created)) + " · активность " + fmt.format(java.util.Date(s.used)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (!s.current) TextButton(enabled = !busy, onClick = {
                scope.launch {
                    busy = true; err = null
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Cloud.revokeSession(ctx, s.id) } }
                        .onFailure { err = it.message }
                    tick++; vm.cloudChanged(); busy = false
                }
            }) { Text("Выйти") }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(enabled = !busy, onClick = { tick++ }) { Text("Обновить") }
        if (items.any { !it.current }) TextButton(enabled = !busy, onClick = {
            scope.launch {
                busy = true; err = null
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { runCatching { Cloud.revokeOtherSessions(ctx) } }
                    .onFailure { err = it.message }
                tick++; vm.cloudChanged(); busy = false
            }
        }) { Text("Выйти на всех других") }
    }
    Text("Сессия закрывается сама, если устройство не заходило 180 дней.",
        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Для администратора: сколько установок и скачиваний, уведомления о новых. */
@Composable
fun InstallStatsCard(ver: Int) {
    val ctx = LocalContext.current
    var stats by remember(ver) { mutableStateOf(app.calstats.Installs.cached(ctx)) }
    var admin by remember(ver) { mutableStateOf(app.calstats.Installs.isAdmin(ctx)) }
    var busy by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(ver, tick) {
        busy = true
        val s = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { app.calstats.Installs.load(ctx) }
        if (s != null) { stats = s; admin = true } else admin = app.calstats.Installs.isAdmin(ctx)
        busy = false
    }
    if (!admin) return
    val s = stats
    Text("Установки приложения", style = MaterialTheme.typography.titleMedium)
    if (s == null) {
        Text(if (busy) "Загрузка…" else "Нет данных", style = MaterialTheme.typography.bodySmall)
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                "${s.installs}" to "установок",
                "${s.active7}" to "активны 7 дн.",
                "${s.new1}" to "новых за сутки",
                (s.downloads?.toString() ?: "—") to "скачиваний APK",
            ).forEach { (v, t) ->
                Column(Modifier.weight(1f)) { Text(v, style = MaterialTheme.typography.titleLarge); Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        }
        val fmt = java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("ru"))
        s.latest.take(5).forEach {
            Text("${it.model.ifBlank { "Телефон" }} · сборка ${it.ver} · ${fmt.format(java.util.Date(it.first))}", style = MaterialTheme.typography.bodySmall)
        }
        Text("Аккаунтов на сайте: ${s.users}. Скачивания включают обновления из приложения.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    var notify by remember { mutableStateOf(app.calstats.Installs.notifyOn(ctx)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Уведомлять о новых установках", Modifier.weight(1f))
        Switch(notify, { notify = it; app.calstats.Installs.setNotify(ctx, it) })
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        TextButton(enabled = !busy, onClick = { tick++ }) { Text("Обновить") }
        TextButton(onClick = {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Cloud.SITE + "/app/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }) { Text("Подробно на сайте") }
    }
}

/** И на телефоне, и на сервере есть изменения — что оставить. */
@Composable
fun CloudConflictDialog(vm: MainViewModel) {
    val c = vm.cloudConflict ?: return
    val ctx = LocalContext.current
    AlertDialog(
        onDismissRequest = { vm.cloudConflict = null },
        title = { Text("Данные отличаются") },
        text = {
            Text(
                "На сервере есть другая версия данных" + (if (c.serverDevice.isNotBlank()) " (с устройства «${c.serverDevice}»" + (if (c.serverUpdated > 0) ", " + java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("ru")).format(java.util.Date(c.serverUpdated)) else "") + ")" else "") +
                    ", а на этом телефоне тоже есть изменения.\n\nЧто оставить? Прошлые версии на сервере сохраняются, их можно вернуть."
            )
        },
        confirmButton = { TextButton(onClick = { vm.cloudConflict = null; vm.cloudSync(Cloud.Force.PUSH) }) { Text("Данные телефона") } },
        dismissButton = { TextButton(onClick = { vm.cloudConflict = null; vm.cloudSync(Cloud.Force.PULL) }) { Text("С сервера") } },
    )
}
