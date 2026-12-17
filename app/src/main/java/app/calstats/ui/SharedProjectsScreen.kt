@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Cloud
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.Screen
import app.calstats.Tab
import app.calstats.work.Status
import kotlinx.coroutines.delay

/** Раздел «Общие проекты»: обычные проекты, которые лежат в облаке и доступны участникам. */
@Composable
fun SharedProjectsScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val logged = remember(vm.cloudVer) { Cloud.loggedIn(ctx) }
    val projects = vm.work.projects.filter { it.sharedId != null }.sortedBy { it.name.lowercase() }

    LaunchedEffect(Unit) {
        vm.sharedSync(quiet = false)
        while (true) {
            delay(15_000)
            vm.sharedSync(quiet = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { vm.pop() }) {
                        Icon(painterResource(R.drawable.ic_x_back), "Назад")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Общие проекты", style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(enabled = logged, onClick = { vm.sharedSync(quiet = false) }) {
                        Icon(painterResource(R.drawable.ic_x_refresh), "Обновить")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.25f))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Совместная работа — это обычные проекты", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Проект, его задачи, доска, бэклог, спринты, сроки и время хранятся в облаке zritm.ru и доступны всем участникам. Создайте проект с галочкой «Общий» или откройте обычный проект и включите её — функционал тот же.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (!logged) {
                            Text(
                                "Чтобы создавать и видеть общие проекты, войдите в аккаунт zritm.ru.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error,
                            )
                            OutlinedButton(onClick = { vm.push(Screen.Settings(1)) }) { Text("Открыть аккаунт") }
                        } else if (vm.sharedBusy) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Синхронизация…", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
            if (logged) item {
                Button(onClick = { vm.push(Screen.ProjectEdit(null, sharedDefault = true)) }) {
                    Icon(painterResource(R.drawable.ic_x_add), null)
                    Spacer(Modifier.width(6.dp))
                    Text("Новый общий проект")
                }
            }
            if (projects.isEmpty()) item {
                Text(
                    "Пока нет общих проектов. Создайте новый или откройте обычный проект → «Общий проект» и пригласите участников по номеру телефона или из контактов.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(projects, key = { it.id }) { p ->
                val total = vm.work.issues.count { it.projectId == p.id }
                val done = vm.work.issues.count { it.projectId == p.id && it.status == Status.DONE }
                Card(
                    onClick = {
                        vm.selectProject(p.id)
                        vm.tab = Tab.TASKS
                        vm.pop()
                    },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(Color(p.color)))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "Задач: $done/$total · участников: ${p.sharedMembers.size}" + (if (p.sharedOwner) " · вы владелец" else ""),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val names = p.sharedMembers.joinToString(", ") { it.name }.take(120)
                            if (names.isNotBlank()) Text(names, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        TextButton(onClick = { vm.push(Screen.ProjectEdit(p.id)) }) { Text("Участники") }
                    }
                }
            }
        }
    }
}
