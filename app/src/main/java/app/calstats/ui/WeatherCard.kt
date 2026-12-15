package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel

/** Погода на сегодня и подсказка, что надеть. Нажатие — выбрать город. */
@Composable
fun WeatherCard(vm: MainViewModel) {
    var edit by remember { mutableStateOf(false) }
    val info = vm.weather
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().clickable { edit = true }.padding(horizontal = 16.dp, vertical = 10.dp)) {
            val line = when {
                info != null -> vm.weatherCity + ": " + info.temp + "°, днём " + info.tMax + "° · " +
                    app.calstats.Weather.codeText(info.code) + (if (info.rain >= 40) " · дождь " + info.rain + "%" else "")
                vm.weatherCity.isBlank() -> "Погода: нажмите, чтобы выбрать город"
                else -> vm.weatherCity + ": загружаем…"
            }
            Text(line, style = MaterialTheme.typography.bodyMedium)
            if (info != null) {
                Text(
                    app.calstats.Weather.clothes(info.tMin, info.code),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (info.tomorrowMax != null) {
                    val code = info.tomorrowCode ?: 0
                    val rain = info.tomorrowRain ?: 0
                    Text(
                        "Завтра: " + (info.tomorrowMin ?: info.tomorrowMax) + "…" + info.tomorrowMax + "°, " +
                            app.calstats.Weather.codeText(code) + (if (rain >= 50) ", дождь " + rain + "%" else ""),
                        style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            vm.weatherError?.takeIf { vm.weatherCity.isNotBlank() && info == null }?.let {
                Text("Погода недоступна: $it", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (edit) WeatherCityDialog(vm) { edit = false }
}

@Composable
private fun WeatherCityDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var city by remember { mutableStateOf(vm.weatherCity) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Город для погоды") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(city, { city = it }, label = { Text("Например: Москва, Казань, Сочи") }, singleLine = true)
                Text(
                    "Погода берётся из Open-Meteo (без ключа и регистрации). Наружу уходят только название города и его координаты; город хранится на телефоне.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = city.isNotBlank(), onClick = { vm.saveWeatherCity(city); onDismiss() }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.saveWeatherCity(""); onDismiss() }) { Text("Без города") }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
