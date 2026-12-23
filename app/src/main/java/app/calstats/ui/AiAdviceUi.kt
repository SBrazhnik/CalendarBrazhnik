package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel

/** Кнопка и карточка совета ИИ для любого модуля, подключённого в AiModule.contextFor. */
@Composable
fun AiAdviceCard(vm: MainViewModel, module: String, title: String) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(
            enabled = vm.moduleAiBusy != module,
            onClick = { vm.askModuleAdvice(module) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(if (vm.moduleAiBusy == module) "ИИ анализирует…" else "✨ $title") }
        vm.moduleAiError?.let { Text("ИИ: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
        vm.moduleAiAdvice[module]?.let { answer ->
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    Text(answer, style = MaterialTheme.typography.bodySmall)
                    Text("Совет ИИ ориентировочный: проверяйте по своим данным и документам.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
