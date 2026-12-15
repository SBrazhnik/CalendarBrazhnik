@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.Tab

/** Мастер первоначальной настройки: имя и набор модулей. Показывается один раз. */
@Composable
fun OnboardingScreen(vm: MainViewModel) {
    val minTabs = setOf(Tab.CALENDAR, Tab.TASKS, Tab.FINANCE, Tab.HABITS, Tab.HEALTH, Tab.NOTES)
    var step by remember { mutableStateOf(0) }
    var name by remember { mutableStateOf(vm.work.meName.takeIf { it.isNotBlank() && it != "Я" }.orEmpty()) }
    var selected by remember { mutableStateOf(minTabs) }
    var demo by remember { mutableStateOf(false) }
    if (demo) DemoDialog { demo = false }
    val snack = remember { SnackbarHostState() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Настройка «Зелёного ритма»") },
                navigationIcon = {
                    IconButton(onClick = { vm.finishOnboarding(name, selected) }) {
                        Icon(painterResource(R.drawable.ic_x_back), "Пропустить")
                    }
                },
                actions = {
                    TextButton(onClick = { vm.finishOnboarding(name, selected) }) { Text("Пропустить") }
                },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
    ) { pad ->
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (step == 0) {
                Text("Добро пожаловать", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "«Зелёный ритм» — календарь, задачи, деньги и здоровье в одном месте. Выберем, что показывать и как к вам обращаться.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    name, { name = it }, label = { Text("Как к вам обращаться (необязательно)") },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Button(onClick = { step = 1 }, modifier = Modifier.fillMaxWidth()) { Text("Далее") }
                TextButton(onClick = { demo = true }, modifier = Modifier.fillMaxWidth()) { Text("Посмотреть демо-режим") }
            } else {
                Text("Что вам нужно?", style = MaterialTheme.typography.headlineSmall)
                Text("Можно изменить в любой момент: «Настройки» → «Модули».", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = selected == minTabs, onClick = { selected = minTabs }, label = { Text("Минимум") })
                    FilterChip(selected = selected == Tab.modules.toSet(), onClick = { selected = Tab.modules.toSet() }, label = { Text("Всё") })
                }
                Text("Модули", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Tab.modules.forEach { t ->
                        FilterChip(
                            selected = t in selected,
                            onClick = { selected = if (t in selected) selected - t else selected + t },
                            label = { Text(t.title) },
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { step = 0 }) { Text("Назад") }
                    Button(onClick = { vm.finishOnboarding(name, selected) }, modifier = Modifier.weight(1f)) { Text("Начать") }
                }
                TextButton(onClick = { demo = true }, modifier = Modifier.fillMaxWidth()) { Text("Посмотреть демо-режим") }
            }
        }
    }
}

@Composable
private fun DemoDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Демо-режим") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Так выглядит «Зелёный ритм» на примере условных данных. Ваши данные не меняются.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                DemoCard("📅 События", listOf("Сегодня 10:00 — Встреча с врачом", "Сегодня 19:00 — Тренировка", "Завтра — День рождения мамы"))
                DemoCard("✅ Задачи", listOf("Оплатить интернет — до пятницы", "Купить продукты", "Позвонить родителям"))
                DemoCard("💸 Финансы", listOf("Потрачено за неделю: 12 400 ₽", "Осталось до зарплаты: 58 300 ₽", "Платёж «Интернет» — 5 числа"))
                DemoCard("🔁 Привычки", listOf("Вода — 5 из 8 стаканов", "Зарядка — серия 12 дней"))
                DemoCard("❤ Здоровье", listOf("Шаги: 7 420 из 8 000", "Сон: 7 ч 10 мин", "Пульс в покое: 62"))
                DemoCard("👨‍👩‍👧 Семья", listOf("Задание: вынести мусор", "Очередь уборки: Иван"))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Понятно") } },
    )
}

@Composable
private fun DemoCard(title: String, lines: List<String>) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            lines.forEach { Text("• $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}
