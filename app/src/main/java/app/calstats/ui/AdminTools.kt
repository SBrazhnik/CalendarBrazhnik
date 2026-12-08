@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import app.calstats.Cloud
import app.calstats.MainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/* Инструменты администратора: всё, что раньше было только в веб-кабинете — общий Telegram-бот и письма,
   рассылка новостей, обращения пользователей, статистика установок, доступы и лимиты, благодарности. */

private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
private fun JsonObject.n(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
private fun JsonObject.o(k: String) = (this[k] as? JsonObject) ?: JsonObject(emptyMap())
private fun JsonObject.a(k: String) = (this[k] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }

private suspend fun api(ctx: Context, route: String, body: JsonObject? = null): JsonObject =
    withContext(Dispatchers.IO) { Cloud.request(ctx, route, body?.toString()) }

private val fmt = SimpleDateFormat("d MMM, HH:mm", Locale("ru"))
private fun whenStr(ms: Long) = if (ms <= 0) "—" else fmt.format(Date(ms))
private fun mb(bytes: Long) = if (bytes < 1024 * 1024) "${(bytes / 1024).coerceAtLeast(if (bytes > 0) 1 else 0)} КБ" else String.format(Locale.US, "%.1f МБ", bytes / 1048576.0)
private fun who(u: JsonObject) = u.s("name").ifBlank { u.s("email") }.ifBlank { "Аккаунт удалён" }

@Composable
private fun load(route: String, tick: Int): Result<JsonObject>? {
    val ctx = LocalContext.current
    val st by produceState<Result<JsonObject>?>(null, route, tick) { value = null; value = runCatching { api(ctx, route) } }
    return st
}

@Composable
private fun Loaded(res: Result<JsonObject>?, content: @Composable (JsonObject) -> Unit) {
    when {
        res == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp)) }
        res.isFailure -> Text(res.exceptionOrNull()?.message ?: "Нет связи с сервером", color = MaterialTheme.colorScheme.error)
        else -> content(res.getOrThrow())
    }
}

@Composable
private fun Block(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun Muted(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Item(title: String, sub: String, right: (@Composable () -> Unit)? = null, onClick: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
            if (sub.isNotBlank()) Muted(sub)
        }
        if (right != null) { Spacer(Modifier.width(8.dp)); right() }
    }
}

@Composable
private fun Stat(label: String, value: String, mod: Modifier) {
    Column(mod.clip12().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)) {
        Muted(label)
        Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
    }
}

private fun Modifier.clip12() = this.clip(RoundedCornerShape(12.dp))

private val ADMIN_SECTIONS = listOf("Telegram", "Рассылка", "Обращения", "Статистика", "Доступы", "Благодарности")

@Composable
fun AdminTools(vm: MainViewModel) {
    var sec by rememberSaveable { mutableIntStateOf(0) }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
        ADMIN_SECTIONS.forEachIndexed { i, t ->
            val sel = sec == i
            Box(
                Modifier.weight(1f).height(40.dp).clip12()
                    .background(if (sel) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    .clickable { sec = i },
                contentAlignment = Alignment.Center,
            ) { Text(t, style = MaterialTheme.typography.labelLarge, maxLines = 1, color = if (sel) MaterialTheme.colorScheme.onTertiaryContainer else MaterialTheme.colorScheme.onSurface) }
        }
    }
    when (sec) {
        0 -> TgAdmin(vm)
        1 -> NewsAdmin(vm)
        2 -> ChatsAdmin(vm)
        3 -> StatsAdmin()
        4 -> AccessAdmin(vm)
        else -> ThanksAdmin(vm)
    }
}

// ---------- Telegram: общий бот, ретранслятор, письма ----------

private val BOT_COMMANDS = listOf("today" to "План на сегодня", "tomorrow" to "Что завтра", "tasks" to "Мои задачи", "money" to "Финансы и траты",
    "debts" to "Долги", "habits" to "Привычки на сегодня", "health" to "Здоровье за сегодня", "shop" to "Список покупок",
    "reminders" to "Напоминания", "notes" to "Последние заметки", "help" to "Что умеет бот")
private fun commandsJson() = "[" + BOT_COMMANDS.joinToString(",") { (c, d) -> "{\"command\":\"$c\",\"description\":\"$d\"}" } + "]"

@Composable
private fun TgAdmin(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<Pair<Int, String>?>(null) }
    Loaded(load("tg_admin", tick)) { j ->
        val items = j.a("items")
        val bot = j.s("bot")
        var token by remember { mutableStateOf("") }
        var relay by remember(j) { mutableStateOf(j.s("relay")) }
        var text by remember { mutableStateOf("") }
        val go = { label: String, block: suspend () -> String ->
            busy = true; note = label
            scope.launch { note = runCatching { block() }.getOrElse { it.message ?: "Ошибка" }; busy = false; tick++ }
            Unit
        }
        Block(if (bot.isBlank()) "Общий бот не настроен" else "Общий бот @$bot") {
            if (j.s("hook_error").isNotBlank()) Text("Ошибка доставки: ${j.s("hook_error")}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            if (j.i("pending") > 0) Muted("В очереди Telegram: ${j.i("pending")}")
            Muted("Вставьте токен бота от @BotFather — сервер сам включит приём сообщений. Ретранслятор нужен, только если сервер не может связаться с Telegram; обычно поле оставляют пустым.")
            OutlinedTextField(relay, { relay = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Адрес ретранслятора") }, placeholder = { Text("https://zr-tg.имя.workers.dev") })
            OutlinedButton(enabled = !busy, onClick = { go("Сохраняю…") { api(ctx, "tg_setup", buildJsonObject { put("relay", relay); put("commands", commandsJson()) }); "Адрес сохранён" + if (bot.isNotBlank()) ", приём сообщений переключён" else "" } }) { Text("Сохранить адрес") }
            OutlinedTextField(token, { token = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text(if (bot.isBlank()) "Токен бота от @BotFather" else "Новый токен (сменить бота)") })
            OutlinedButton(enabled = !busy && token.isNotBlank(), onClick = { go("Проверяю токен…") { val r = api(ctx, "tg_setup", buildJsonObject { put("token", token); put("commands", commandsJson()) }); token = ""; "Бот @${r.s("bot")} подключён" } }) { Text("Сохранить токен") }
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 3) {
            val day = System.currentTimeMillis() - 86_400_000L
            Stat("Подключено", items.size.toString(), Modifier.weight(1f))
            Stat("За сутки", items.count { maxOf(it.l("last_in"), it.l("last_poll")) > day }.toString(), Modifier.weight(1f))
            Stat("Сообщений", items.sumOf { it.i("msgs_in") }.toString(), Modifier.weight(1f))
        }
        if (bot.isNotBlank()) Block("Письмо в Telegram") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted(target?.let { "Получит только: ${it.second}" } ?: "Получат все подключённые: ${items.size}")
                if (target != null) TextButton(onClick = { target = null }) { Text("Всем") }
            }
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3, label = { Text("Текст — придёт от @$bot") })
            Button(enabled = !busy && text.isNotBlank(), onClick = {
                val t = target
                go("Отправляю…") {
                    val r = api(ctx, "tg_broadcast", buildJsonObject { put("text", text.trim()); if (t != null) put("user", t.first) })
                    text = ""; target = null
                    val errs = (r["errors"] as? JsonArray).orEmpty().mapNotNull { e -> (e as? JsonPrimitive)?.contentOrNull }
                    "Доставлено ${r.i("sent")} из ${r.i("total")}" + if (errs.isNotEmpty()) " · ошибки: " + errs.joinToString() else ""
                }
            }) { Text(if (target == null) "Отправить всем" else "Отправить") }
        }
        if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodyMedium)
        Block("Подключения") {
            if (items.isEmpty()) Muted("Пока никто не подключился")
            items.forEachIndexed { k, it ->
                if (k > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val u = it.o("user")
                Item(who(u) + (it.s("username").takeIf { n -> n.isNotBlank() }?.let { n -> "  @$n" } ?: ""),
                    "подключён ${whenStr(it.l("linked"))} · писал ${whenStr(it.l("last_in"))} · ${it.i("msgs_in")}/${it.i("msgs_out")} сообщ.",
                    right = { TextButton(onClick = { target = u.i("id") to who(u) }) { Text("Написать") } })
            }
        }
        val hist = j.a("history")
        if (hist.isNotEmpty()) Block("Отправленные письма") {
            hist.forEach { h -> Item(h.s("text"), "${whenStr(h.l("at"))} · доставлено ${h.i("ok")} из ${h.i("to")}") }
        }
    }
}

// ---------- Рассылка: новости и благодарности в приложение (и в Telegram) ----------

@Composable
private fun NewsAdmin(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var thanks by remember { mutableStateOf(false) }
    var alsoTg by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    Block("Новое сообщение пользователям") {
        Muted("Появится у всех в приложении окном при запуске и в «Сообщениях».")
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Заголовок") })
        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), minLines = 4, label = { Text("Текст") })
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { thanks = !thanks }) {
            Checkbox(thanks, { thanks = it }); Text("Окно «Благодарность» (с номером для перевода)", style = MaterialTheme.typography.bodyMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { alsoTg = !alsoTg }) {
            Checkbox(alsoTg, { alsoTg = it }); Text("Также отправить в Telegram", style = MaterialTheme.typography.bodyMedium)
        }
        Button(enabled = !busy && title.isNotBlank() && body.isNotBlank(), onClick = {
            busy = true; note = "Отправляю…"
            scope.launch {
                note = runCatching {
                    api(ctx, "news_admin", buildJsonObject { put("title", title.trim()); put("body", body.trim()); put("kind", if (thanks) "thanks" else "news") })
                    var m = "Опубликовано"
                    if (alsoTg) m += runCatching { api(ctx, "tg_broadcast", buildJsonObject { put("text", title.trim() + "\n\n" + body.trim()) }).let { r -> " · в Telegram доставлено ${r.i("sent")} из ${r.i("total")}" } }
                        .getOrElse { e -> " · Telegram: ${e.message}" }
                    title = ""; body = ""; m
                }.getOrElse { it.message ?: "Ошибка" }
                busy = false; tick++
            }
        }) { Text("Отправить") }
        if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodyMedium)
    }
    Loaded(load("news_admin", tick)) { j ->
        Block("Отправленные") {
            val items = j.a("items")
            if (items.isEmpty()) Muted("Пока ничего не отправляли")
            items.forEachIndexed { k, n ->
                if (k > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Item((if (n.s("kind") == "thanks") "Благодарность · " else "") + n.s("title"), "${whenStr(n.l("at"))} · прочитали ${n.i("read")} из ${j.i("users")}\n${n.s("body").take(160)}",
                    right = { TextButton(onClick = { scope.launch { runCatching { api(ctx, "news_admin", buildJsonObject { put("delete", n.i("id")) }) }; tick++ } }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } })
            }
        }
    }
}

// ---------- Обращения: чат обратной связи ----------

@Composable
private fun ChatsAdmin(vm: MainViewModel) {
    var open by remember { mutableStateOf<Pair<Int, String>?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val cur = open
    if (cur != null) { ChatThread(cur.first, cur.second) { open = null; tick++ }; return }
    Loaded(load("chats", tick)) { j ->
        Block("Обращения пользователей") {
            val items = j.a("items")
            if (items.isEmpty()) Muted("Пока никто не писал")
            items.forEachIndexed { k, c ->
                if (k > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val u = c.o("user")
                val unread = c.i("unread")
                val badge: (@Composable () -> Unit)? = if (unread > 0) { { Badge(unread) } } else null
                Item(who(u), "${whenStr(c.l("last"))} · ${c.s("text")}", right = badge) { open = u.i("id") to who(u) }
            }
        }
    }
}

@Composable
private fun Badge(n: Int) = Box(Modifier.clip12().background(MaterialTheme.colorScheme.error).padding(horizontal = 8.dp, vertical = 2.dp)) {
    Text(n.toString(), color = MaterialTheme.colorScheme.onError, style = MaterialTheme.typography.labelMedium)
}

@Composable
private fun ChatThread(uid: Int, name: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }
    TextButton(onClick = back) { Text("← Все обращения") }
    Loaded(load("chat&user=$uid", tick)) { j ->
        Block(name) {
            val items = j.a("items")
            if (items.isEmpty()) Muted("Сообщений нет")
            items.forEach { m ->
                val mine = m.i("admin") == 1 || (m["admin"] as? JsonPrimitive)?.booleanOrNull == true
                Column(Modifier.fillMaxWidth(), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    Box(Modifier.clip12().background(if (mine) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh).padding(10.dp)) {
                        Text(m.s("text"), style = MaterialTheme.typography.bodyMedium)
                    }
                    Muted((if (mine) "Вы · " else "") + whenStr(m.l("at")))
                }
            }
        }
    }
    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 2, label = { Text("Ответ") })
    Button(enabled = text.isNotBlank(), onClick = {
        val t = text.trim()
        scope.launch { runCatching { api(ctx, "chat", buildJsonObject { put("user", uid); put("text", t) }) }.onSuccess { text = ""; err = "" }.onFailure { err = it.message ?: "Ошибка" }; tick++ }
    }) { Text("Ответить") }
    if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
}

// ---------- Статистика установок ----------

@Composable
private fun StatsAdmin() {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { InstallStatsCard(0) }
    }
    Loaded(load("stats", 0)) { j ->
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
            Stat("Установок всего", j.i("installs").toString(), Modifier.weight(1f))
            Stat("Аккаунтов", j.i("users").toString(), Modifier.weight(1f))
            Stat("Активны за сутки", j.i("active1").toString(), Modifier.weight(1f))
            Stat("За 7 дней", j.i("active7").toString(), Modifier.weight(1f))
            Stat("За 30 дней", j.i("active30").toString(), Modifier.weight(1f))
            Stat("Новых за неделю", "${j.i("new7")}  (сутки: ${j.i("new1")})", Modifier.weight(1f))
        }
        Block("Версии") {
            j.a("versions").forEach { v -> Item("Сборка ${v.i("ver")}", "", right = { Text(v.i("count").toString(), fontWeight = FontWeight.SemiBold) }) }
        }
        Block("Последние установки") {
            j.a("latest").take(30).forEach { r ->
                Item(r.s("model").ifBlank { "Телефон" }, "${whenStr(r.l("first"))} · сборка ${r.i("ver")} · Android SDK ${r.i("sdk")}" + if ((r["account"] as? JsonPrimitive)?.booleanOrNull == true) " · с аккаунтом" else "")
            }
        }
    }
}

// ---------- Доступы: роли, где хранятся данные, лимиты ----------

@Composable
private fun AccessAdmin(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var err by remember { mutableStateOf("") }
    var quotaFor by remember { mutableStateOf<JsonObject?>(null) }
    Loaded(load("users", tick)) { j ->
        val roles = j.o("roles").mapValues { (it.value as? JsonPrimitive)?.contentOrNull.orEmpty() }
        val me = j.i("me")
        var def by remember(j) { mutableStateOf(j.i("default_quota_mb").toString()) }
        Block("Лимит хранения по умолчанию") {
            Muted("Для пользователей, которые хранят данные в облаке. У администратора лимита нет.")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(def, { def = it.filter(Char::isDigit).take(7) }, Modifier.weight(1f), singleLine = true, label = { Text("МБ") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedButton(onClick = { scope.launch { runCatching { api(ctx, "quota", buildJsonObject { put("default", def.toIntOrNull() ?: 100) }) }.onFailure { err = it.message ?: "" }; tick++ } }) { Text("Сохранить") }
            }
        }
        if (err.isNotBlank()) Text(err, color = MaterialTheme.colorScheme.error)
        val users = j.a("users")
        Block("Пользователи · ${users.size}") {
            users.forEachIndexed { k, u ->
                if (k > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val cloud = u.s("storage") == "cloud"
                val admin = u.s("role") == "admin"
                val q = u.n("quota_mb") ?: j.i("default_quota_mb")
                val sub = buildString {
                    if (u.s("name").isNotBlank()) append(u.s("email")).append('\n')
                    append(if (cloud) "В облаке · ${mb(u.l("used"))}" + (if (admin) "" else " из $q МБ") else "Только на телефоне")
                    append(" · был ${whenStr(u.l("seen"))}")
                    if (u.i("thanks") > 0) append(" · благодарностей: ${u.i("thanks")}")
                }
                Column {
                    Item(who(u) + if (u.i("id") == me) " (вы)" else "", sub)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        var menu by remember { mutableStateOf(false) }
                        Box {
                            OutlinedButton(onClick = { menu = true }) { Text(roles[u.s("role")] ?: u.s("role")) }
                            DropdownMenu(menu, { menu = false }) {
                                roles.forEach { (key, title) ->
                                    DropdownMenuItem(text = { Text(title) }, onClick = {
                                        menu = false
                                        scope.launch { runCatching { api(ctx, "role", buildJsonObject { put("id", u.i("id")); put("role", key) }) }.onSuccess { err = "" }.onFailure { err = it.message ?: "" }; tick++ }
                                    })
                                }
                            }
                        }
                        if (cloud && !admin) TextButton(onClick = { quotaFor = u }) { Text("Лимит") }
                    }
                }
            }
        }
    }
    quotaFor?.let { u ->
        var v by remember(u) { mutableStateOf(u.n("quota_mb")?.toString().orEmpty()) }
        AlertDialog(
            onDismissRequest = { quotaFor = null },
            title = { Text("Лимит: ${who(u)}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Muted("Сейчас занято ${mb(u.l("used"))}. Пусто — лимит по умолчанию.")
                    OutlinedTextField(v, { v = it.filter(Char::isDigit).take(7) }, singleLine = true, label = { Text("МБ") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    quotaFor = null
                    scope.launch { runCatching { api(ctx, "quota", buildJsonObject { put("id", u.i("id")); if (v.isBlank()) put("mb", JsonNull) else put("mb", v.toInt()) }) }.onFailure { err = it.message ?: "" }; tick++ }
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { quotaFor = null }) { Text("Отмена") } },
        )
    }
}

// ---------- Благодарности и общие ключи ----------

@Composable
private fun ThanksAdmin(vm: MainViewModel) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var tick by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf("") }
    Loaded(load("info", tick)) { info ->
        var phone by remember(info) { mutableStateOf(info.s("phone")) }
        var text by remember(info) { mutableStateOf(info.s("text")) }
        var kp by remember { mutableStateOf("") }
        val save = { body: JsonObject, ok: String -> scope.launch { note = runCatching { api(ctx, "settings", body); ok }.getOrElse { it.message ?: "Ошибка" }; tick++ }; Unit }
        Block("Окно благодарности") {
            Muted("Показывается в приложении: оно бесплатное, но можно поблагодарить переводом по номеру.")
            OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Номер для перевода") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3, label = { Text("Текст окна") })
            OutlinedButton(onClick = { save(buildJsonObject { put("thanks_phone", phone.trim()); put("thanks_text", text.trim()) }, "Сохранено") }) { Text("Сохранить") }
        }
        Block("Ключ Кинопоиска для всех") {
            Muted(if ((info["kp"] as? JsonPrimitive)?.booleanOrNull == true) "Ключ задан — поиск фильмов работает у всех через сервер. Ключ хранится только на сервере." else "Ключ не задан.")
            OutlinedTextField(kp, { kp = it.trim() }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Новый ключ") })
            OutlinedButton(enabled = kp.isNotBlank(), onClick = { save(buildJsonObject { put("kp_key", kp) }, "Ключ сохранён"); kp = "" }) { Text("Сохранить ключ") }
        }
        if (note.isNotBlank()) Text(note, style = MaterialTheme.typography.bodyMedium)
    }
    Loaded(load("thanks", tick)) { j ->
        val items = j.a("items")
        Block("Кто поблагодарил · ${items.size}") {
            if (items.isEmpty()) Muted("Пока никого")
            items.forEachIndexed { k, t ->
                if (k > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val amount = t.n("amount")
                val right: (@Composable () -> Unit)? = if (amount != null) { { Text("$amount ₽", fontWeight = FontWeight.SemiBold) } } else null
                Item(who(t.o("user")), whenStr(t.l("at")) + (t.s("note").takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), right = right)
            }
        }
    }
}
