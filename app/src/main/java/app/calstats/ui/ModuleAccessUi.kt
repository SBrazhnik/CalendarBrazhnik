package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.calstats.MainViewModel
import app.calstats.ModuleAccess
import app.calstats.ModuleAccessGrant
import app.calstats.ModuleData
import app.calstats.ModuleDataInfo
import app.calstats.work.ModuleSnapshots
import app.calstats.work.ShoppingModule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun moduleAccessTitle(key: String): String =
    app.calstats.Tab.entries.firstOrNull { it.name.equals(key, ignoreCase = true) }?.title ?: key

private val moduleAccessOptions = app.calstats.Tab.modules.filter { it != app.calstats.Tab.DEV }.map { it.name.lowercase() to it.title }

@Composable
fun ModuleAccessDialog(vm: MainViewModel, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<ModuleAccessGrant>>(emptyList()) }
    var dataItems by remember { mutableStateOf<List<ModuleDataInfo>>(emptyList()) }
    var myId by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var module by remember { mutableStateOf("shopping") }
    var phone by remember { mutableStateOf("") }
    var role by remember { mutableStateOf("view") }

    fun reload() {
        loading = true
        error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { ModuleAccess.list(ctx) to ModuleData.list(ctx) } }
            r.onSuccess { (a, d) -> myId = a.myId; items = a.items; dataItems = d.items; loading = false }
                .onFailure { error = it.message ?: "Нет связи с сервером"; loading = false }
        }
    }
    fun op(name: String, work: () -> Unit) {
        busy = true
        error = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching(work) }
            r.onSuccess { reload() }.onFailure { error = "$name: ${it.message ?: "ошибка"}"; loading = false }
            busy = false
        }
    }
    LaunchedEffect(Unit) { reload() }

    Dialog(onDismissRequest = { if (!busy) onClose() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(14.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text("Права на уровне модулей", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).padding(top = 12.dp))
                    TextButton(onClick = onClose) { Text("Закрыть") }
                }
                Text("Владелец выбирает раздел и открывает его другому пользователю приложения по номеру телефона: только смотреть или редактировать. Право хранится на сервере и видно обеим сторонам.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Кому открыть доступ", style = MaterialTheme.typography.labelLarge)
                DropdownTabs(moduleAccessOptions, module) { module = it }
                OutlinedTextField(phone, { phone = it }, label = { Text("Номер телефона: +7 999 123-45-67") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(role == "view", { role = "view" }, label = { Text("Смотреть") })
                    FilterChip(role == "edit", { role = "edit" }, label = { Text("Редактировать") })
                }
                OutlinedButton(enabled = !busy && phone.isNotBlank(), onClick = {
                    val snapshot = ModuleSnapshots.snapshot(vm.work, module)
                    op("Приглашение") {
                        ModuleAccess.invite(ctx, module, phone, role)
                        if (snapshot != null) {
                            val cur = ModuleData.list(ctx).items.firstOrNull { it.ownerId == myId && it.module == module }
                            ModuleData.save(ctx, module, myId, cur?.version ?: 0, snapshot)
                        }
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text("Открыть доступ · ${moduleAccessTitle(module)}") }

                val mine = items.filter { it.ownerId == myId }
                Text("Мои открытые разделы", style = MaterialTheme.typography.titleMedium)
                if (mine.isEmpty()) Text("Пока никому не открывали доступ", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                mine.forEach { g ->
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text("${g.userName} · ${moduleAccessTitle(g.module)}", style = MaterialTheme.typography.bodyMedium)
                            Text(if (g.role == "edit") "Редактировать" else "Только смотреть", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        TextButton(enabled = !busy, onClick = { op("Отзыв доступа") { ModuleAccess.revoke(ctx, g.module, g.userId) } }) { Text("Отозвать") }
                    }
                }
                val incoming = items.filter { it.userId == myId }
                Text("Разделы, открытые мне", style = MaterialTheme.typography.titleMedium)
                if (incoming.isEmpty()) Text("Пока никто не открывал вам разделы", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                incoming.forEach { g ->
                    Text("${g.ownerName} открыл(а) «${moduleAccessTitle(g.module)}» · ${if (g.role == "edit") "редактирование" else "просмотр"}", style = MaterialTheme.typography.bodyMedium)
                }
                val ownerShared = items.filter { it.ownerId == myId && it.module in ModuleSnapshots.SUPPORTED }.map { it.module }.distinct()
                if (ownerShared.isNotEmpty()) {
                    Text("Загрузить мои текущие данные", style = MaterialTheme.typography.labelLarge)
                    ownerShared.forEach { m ->
                        TextButton(enabled = !busy, onClick = {
                            val snap = ModuleSnapshots.snapshot(vm.work, m) ?: return@TextButton
                            op("Загрузка: ${moduleAccessTitle(m)}") {
                                val cur = ModuleData.list(ctx).items.firstOrNull { it.ownerId == myId && it.module == m }
                                ModuleData.save(ctx, m, myId, cur?.version ?: 0, snap)
                            }
                        }) { Text("Обновить снимок: ${moduleAccessTitle(m)}") }
                    }
                }
                val shopping = dataItems.filter { it.module == "shopping" }
                Text("Общие разделы (снимки данных)", style = MaterialTheme.typography.titleMedium)
                if (shopping.isEmpty() && dataItems.none { it.module in ModuleSnapshots.SUPPORTED }) Text("Снимков пока нет. Откройте доступ к разделу или загрузите свои данные.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                shopping.forEach { info ->
                    val sd = ShoppingModule.decode(info.data)
                    if (sd != null) {
                        Text("${info.ownerName} · ${if (info.role == "edit") "можно редактировать" else "только смотреть"} · ${sd.items.count { !it.done }}/${sd.items.size} не куплено", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        sd.lists.forEach { list ->
                            val its = sd.items.filter { it.listId == list.id }
                            Text("${list.emoji} ${list.name}: " + its.joinToString { (if (it.done) "✓ " else "") + it.name + (if (it.qty.isNotBlank()) " (${it.qty})" else "") }.ifBlank { "пусто" }, style = MaterialTheme.typography.bodySmall)
                        }
                        if (info.role == "edit" && info.ownerId != myId) {
                            sd.items.filter { !it.done }.take(6).forEach { it ->
                                TextButton(enabled = !busy, onClick = {
                                    op("Покупка") {
                                        val cur = ModuleData.list(ctx).items.firstOrNull { it.ownerId == info.ownerId && it.module == "shopping" }
                                        val data = ShoppingModule.decode(cur?.data ?: info.data) ?: sd
                                        val next = data.copy(items = data.items.map { x -> if (x.id == it.id) x.copy(done = true) else x })
                                        ModuleData.save(ctx, "shopping", info.ownerId, cur?.version ?: info.version, ShoppingModule.encode(next))
                                    }
                                }) { Text("Куплено: ${it.name}") }
                            }
                        }
                    }
                }
                dataItems.filter { it.module in ModuleSnapshots.SUPPORTED && it.module != "shopping" }.forEach { info ->
                    val lines = ModuleSnapshots.lines(info.data, info.module)
                    Text("${moduleAccessTitle(info.module)} · ${info.ownerName} · ${if (info.role == "edit") "редактирование" else "только смотреть"} · записей: ${lines.size}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (lines.isEmpty()) Text("Снимок пуст", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    lines.take(8).forEach { line -> Text("• $line", style = MaterialTheme.typography.bodySmall) }
                    if (lines.size > 8) Text("и ещё ${lines.size - 8}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
