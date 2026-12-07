package app.calstats.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.calstats.Cloud
import app.calstats.MainViewModel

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
    } else {
        val last = remember(ver) { Cloud.lastSync(ctx) }
        val error = remember(ver) { Cloud.lastError(ctx) }
        var auto by remember { mutableStateOf(Cloud.auto(ctx)) }
        Text(Cloud.name(ctx).ifBlank { "Аккаунт" } + " · " + Cloud.email(ctx), style = MaterialTheme.typography.titleSmall)
        Text(
            if (last == 0L) "Ещё не синхронизировались" else "Синхронизировано: " + java.text.SimpleDateFormat("d MMM, HH:mm", java.util.Locale("ru")).format(java.util.Date(last)),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        error?.let { Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Автоматически")
                Text("через минуту после изменений и при открытии", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(auto, { auto = it; Cloud.setAuto(ctx, it) })
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = !vm.cloudBusy, onClick = { vm.cloudSync() }) { Text("Синхронизировать") }
            OutlinedButton(onClick = {
                runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(Cloud.SITE + "/app/")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("Веб-кабинет") }
        }
        TextButton(onClick = { vm.cloudLogout() }) { Text("Выйти из аккаунта") }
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
