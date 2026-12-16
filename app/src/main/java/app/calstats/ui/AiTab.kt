@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.R

/** ИИ-помощник: спрашивает у выбранной модели о своих данных (сводка уходит только по согласию). */
@Composable
fun AiTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val cloudIn = remember { app.calstats.Cloud.loggedIn(ctx) }
    var config by remember { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(vm.aiMessages.size) {
        if (vm.aiMessages.isNotEmpty()) runCatching { listState.animateScrollToItem(vm.aiMessages.size - 1) }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Помощник", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { config = true }) { Icon(painterResource(R.drawable.ic_x_settings), "Настройки помощника") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    input, { input = it }, Modifier.weight(1f),
                    placeholder = { Text("Спросите о своей жизни…") }, maxLines = 3,
                )
                FilledIconButton(
                    onClick = { if (input.isNotBlank()) { vm.aiAsk(input); input = "" } },
                    enabled = !vm.aiBusy && input.isNotBlank(),
                ) { Icon(painterResource(R.drawable.ic_x_chev_u), "Отправить") }
            }
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (vm.aiKey.isBlank() && !cloudIn) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Нужен ключ API или вход в аккаунт", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Войдите в аккаунт zritm.ru — помощник заработает на общем ключе без настроек. Или вставьте свой ключ OpenAI-совместимого сервиса в настройках.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Button(onClick = { config = true }, modifier = Modifier.fillMaxWidth()) { Text("Настроить") }
                    }
                }
            }
            if (vm.aiKey.isBlank() && cloudIn) item {
                Text(
                    "Работает общий ключ zritm.ru — свой ключ вводить не нужно. При желании его можно вставить в настройках помощника.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (vm.aiMessages.isEmpty()) item {
                Text("О чём спросить", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Куда ушли деньги за месяц?", "Что у меня сегодня?", "Что просрочено?", "Как идут привычки?",
                        "Запиши трату 450 на такси", "Добавь задачу купить подарок жене",
                        "Что приготовить из того, что есть дома?", "Что докупить по рецепту?",
                        "Составь меню на завтра", "Придумай рецепт из курицы и риса",
                    ).forEach { q ->
                        FilterChip(selected = false, onClick = { vm.aiAsk(q) }, label = { Text(q) })
                    }
                }
            }
            items(vm.aiMessages) { m ->
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start,
                ) {
                    Card(
                        modifier = Modifier.widthIn(max = 320.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (m.fromUser) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        ),
                    ) { Text(m.text, Modifier.padding(10.dp), style = MaterialTheme.typography.bodyMedium) }
                }
            }
            if (vm.aiActions.isNotEmpty()) item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Предлагаю добавить", style = MaterialTheme.typography.titleSmall)
                        val labels = mapOf(
                            "task" to "Задача", "expense" to "Расход", "income" to "Доход",
                            "shopping" to "Покупки", "note" to "Заметка", "event" to "Событие",
                            "menu" to "Блюдо в меню", "recipe" to "Рецепт",
                        )
                        vm.aiActions.forEach { a ->
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text((labels[a.type] ?: a.type) + ": " + a.text, style = MaterialTheme.typography.bodyMedium)
                                    val sub = listOfNotNull(
                                        if (a.amount > 0) (if (a.type == "recipe") "${a.amount} ккал" else app.calstats.work.SplitMath.money(a.amount)) else null,
                                        a.category?.takeIf { it.isNotBlank() },
                                        a.slot?.takeIf { it.isNotBlank() },
                                        listOfNotNull(a.date, a.time).joinToString(" ").takeIf { it.isNotBlank() },
                                        if (a.items.isNotEmpty()) a.items.joinToString(", ") else null,
                                        a.steps?.takeIf { it.isNotBlank() }?.let { "как готовить: " + it.take(60) },
                                    ).joinToString(" · ")
                                    if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                                }
                                TextButton(onClick = { vm.aiApply(a) }) { Text("Добавить") }
                            }
                        }
                        TextButton(onClick = { vm.aiActions = emptyList() }) { Text("Отклонить всё") }
                    }
                }
            }
            if (vm.aiBusy) item { Text("Думаю…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            vm.aiError?.let { item { Text("Ошибка: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) } }
            if (vm.aiMessages.isNotEmpty()) item { TextButton(onClick = { vm.aiClear() }) { Text("Очистить диалог") } }
        }
    }
    if (config) AiConfigDialog(vm) { config = false }
}

@Composable
private fun AiConfigDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var endpoint by remember { mutableStateOf(vm.aiEndpoint) }
    var key by remember { mutableStateOf(vm.aiKey) }
    var model by remember { mutableStateOf(vm.aiModel) }
    var mods by remember { mutableStateOf(vm.aiModules) }
    var showGuide by remember { mutableStateOf(false) }
    val uri = androidx.compose.ui.platform.LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройки помощника") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Адрес API (…/v1)") }, singleLine = true)
                OutlinedTextField(
                    key, { key = it }, label = { Text("Ключ API (необязательно)") }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    supportingText = { Text("Пусто — общий ключ zritm.ru для вошедших в аккаунт. Свой ключ важнее общего.") },
                )
                OutlinedTextField(model, { model = it }, label = { Text("Модель") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "DeepSeek" to ("https://api.deepseek.com/v1" to "deepseek-chat"),
                        "OpenAI" to ("https://api.openai.com/v1" to "gpt-4o-mini"),
                        "OpenRouter" to ("https://openrouter.ai/api/v1" to "deepseek/deepseek-chat"),
                    ).forEach { (name, cfg) ->
                        FilterChip(
                            selected = endpoint.trim() == cfg.first && model.trim() == cfg.second,
                            onClick = { endpoint = cfg.first; model = cfg.second },
                            label = { Text(name) },
                        )
                    }
                }
                TextButton(onClick = { showGuide = !showGuide }) { Text(if (showGuide) "Скрыть инструкцию" else "Как получить ключ API?") }
                if (showGuide) {
                    Text(
                        "Если поле «Ключ API» пустое и вы вошли в аккаунт zritm.ru — работает общий ключ на сервере. Свой ключ (DeepSeek, OpenAI, OpenRouter) имеет приоритет и хранится только на телефоне. Регистрация и создание ключа занимают несколько минут.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    val providers = listOf(
                        Triple("DeepSeek — самый дешёвый", "https://platform.deepseek.com", listOf(
                            "1. Откройте platform.deepseek.com и войдите (почта или Google).",
                            "2. Слева «API keys» → «Create new API key» → скопируйте ключ (начинается с sk-). Он показывается один раз.",
                            "3. В «Billing» пополните баланс — без этого запросы не работают.",
                            "4. Выберите пресет «DeepSeek» выше (адрес https://api.deepseek.com/v1, модель deepseek-chat), вставьте ключ в поле «Ключ API» и нажмите «Сохранить».",
                        )),
                        Triple("OpenAI (ChatGPT)", "https://platform.openai.com", listOf(
                            "1. platform.openai.com → войдите или зарегистрируйтесь.",
                            "2. «API keys» → «Create new secret key» → скопируйте ключ (sk-…).",
                            "3. В «Billing» добавьте способ оплаты или кредиты.",
                            "4. Пресет «OpenAI» (адрес https://api.openai.com/v1, модель gpt-4o-mini), вставьте ключ, «Сохранить».",
                        )),
                        Triple("OpenRouter — много моделей в одном месте", "https://openrouter.ai", listOf(
                            "1. openrouter.ai → войдите через Google или GitHub.",
                            "2. «Keys» → «Create key» → скопируйте ключ (sk-or-…).",
                            "3. В «Credits» пополните баланс.",
                            "4. Пресет «OpenRouter» (адрес https://openrouter.ai/api/v1, модель deepseek/deepseek-chat), вставьте ключ, «Сохранить».",
                        )),
                    )
                    providers.forEach { (title, url, steps) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                            TextButton(onClick = { runCatching { uri.openUri(url) } }) { Text("Открыть") }
                        }
                        steps.forEach { s -> Text(s, style = MaterialTheme.typography.bodySmall) }
                    }
                    Text(
                        "Ключ хранится только на телефоне, не попадает в облако и резервные копии; отозвать его можно на сайте провайдера в любой момент.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Что помощник может читать", style = MaterialTheme.typography.titleSmall)
                listOf(
                    "finance" to "Финансы (сводка за месяц)", "tasks" to "Задачи", "calendar" to "Календарь (сегодня)",
                    "habits" to "Привычки", "health" to "Здоровье", "notes" to "Заметки (количество)", "family" to "Семья",
                    "food" to "Еда: запасы дома, рецепты, дневник питания и норма",
                ).forEach { (k, label) ->
                    Row(
                        Modifier.fillMaxWidth().clickable { mods = if (k in mods) mods - k else mods + k },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(k in mods, { mods = if (k in mods) mods - k else mods + k })
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text(
                    "В модель уходит только сводка выбранных модулей и ваш вопрос — не все записи. Свой ключ и настройки хранятся на телефоне и не попадают в облако и резервные копии; с общим ключом запрос идёт через zritm.ru.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.setAiConfig(endpoint, key, model); vm.saveAiModules(mods); onDismiss() }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}
