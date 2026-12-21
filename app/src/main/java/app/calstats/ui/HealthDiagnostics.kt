package app.calstats.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.health.HealthLink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.ZoneId

/** Диагностика Health Connect: последние записи, источник и устройство по каждому типу. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HealthDiagnosticsScreen(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var diags by remember { mutableStateOf<List<HealthLink.Diagnostics>?>(null) }
    var status by remember { mutableStateOf(HealthLink.status(ctx)) }
    val permissionLauncher = rememberLauncherForActivityResult(HealthLink.permissionContract()) {
        tick++
        vm.refreshHealth(true)
    }
    @Suppress("DEPRECATION")
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) tick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(tick) {
        status = HealthLink.status(ctx)
        diags = null
        diags = withContext(Dispatchers.IO) {
            runCatching { HealthLink.diagnostics(ctx) }.getOrDefault(emptyList())
        }
    }

    fun requestPermissions() {
        runCatching { permissionLauncher.launch(HealthLink.permissions) }
            .onFailure { vm.message = "Не удалось открыть Health Connect" }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Диагностика здоровья", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = { vm.pop() }) {
                        Icon(painterResource(R.drawable.ic_x_back), "Назад")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Последние записи Health Connect за 365 дней. Если тип пустой — проверьте разрешение и передачу из Samsung Health.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    when (status) {
                        HealthLink.Status.NEEDS_UPDATE -> {
                            Text("Health Connect нужно обновить.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = { runCatching { ctx.startActivity(HealthLink.installIntent()) } }) { Text("Обновить Health Connect") }
                        }
                        HealthLink.Status.UNAVAILABLE -> {
                            Text("Health Connect не установлен на этом устройстве.", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(onClick = { runCatching { ctx.startActivity(HealthLink.installIntent()) } }) { Text("Установить Health Connect") }
                        }
                        HealthLink.Status.AVAILABLE -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { requestPermissions() }) { Text("Разрешить доступ") }
                                TextButton(onClick = { runCatching { ctx.startActivity(HealthLink.settingsIntent()) } }) { Text("Открыть Health Connect") }
                                TextButton(onClick = { tick++ }) { Text("Обновить") }
                            }
                        }
                    }
                }
            }
            if (diags == null) {
                item { Text("Читаю Health Connect…", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else {
                items(diags.orEmpty()) { d ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(d.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    when {
                                        !d.permissionGranted -> "Нет разрешения"
                                        d.lastAt == null -> "Нет записей"
                                        else -> "Есть данные"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (d.permissionGranted && d.lastAt != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                )
                            }
                            if (!d.permissionGranted) {
                                Text("Разрешите чтение этого типа в Health Connect.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            } else {
                                val at = d.lastAt
                                if (at != null) {
                                    val z = at.atZone(ZoneId.systemDefault())
                                    Text("Последняя запись: ${Fmt.date(z.toLocalDate())} · ${Fmt.time(z.toLocalTime())}", style = MaterialTheme.typography.bodySmall)
                                } else {
                                    Text("За последние 365 дней записей нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (d.source != null) Text("Источник: ${d.source}", style = MaterialTheme.typography.bodySmall)
                                if (d.device != null) Text("Устройство: ${d.device}", style = MaterialTheme.typography.bodySmall)
                                d.packageName?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
        }
    }
}
