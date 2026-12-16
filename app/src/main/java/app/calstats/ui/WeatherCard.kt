package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import java.time.LocalDate

/** Погода на сегодня, завтра и неделю. Нажатие — подробности и выбор города. */
@Composable
fun WeatherCard(vm: MainViewModel) {
    var edit by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf(false) }
    val info = vm.weather
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(
            Modifier.fillMaxWidth().clickable { if (vm.weather != null) details = true else edit = true }
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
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
    if (details) WeatherDetailsDialog(vm, onDismiss = { details = false }, onCity = { details = false; edit = true })
}

@Composable
private fun WeatherDetailsDialog(vm: MainViewModel, onDismiss: () -> Unit, onCity: () -> Unit) {
    val info = vm.weather
    val dayNames = listOf("пн", "вт", "ср", "чт", "пт", "сб", "вс")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Погода · ${vm.weatherCity}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (info == null) {
                    Text("Данных нет — выберите город и откройте приложение с интернетом.", style = MaterialTheme.typography.bodySmall)
                } else {
                    Text(
                        "Сейчас ${info.temp}°, днём ${info.tMax}° · ${app.calstats.Weather.codeText(info.code)}" +
                            (if (info.rain >= 40) " · дождь ${info.rain}%" else "") + "\n" +
                            app.calstats.Weather.clothes(info.tMin, info.code),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (info.week.isNotEmpty()) {
                        Text("На неделю", style = MaterialTheme.typography.titleSmall)
                        info.week.forEachIndexed { i, d ->
                            val date = runCatching { LocalDate.parse(d.date) }.getOrNull()
                            val label = when (i) {
                                0 -> "Сегодня"
                                1 -> "Завтра"
                                else -> date?.let { dayNames[it.dayOfWeek.value - 1] + ", " + it.dayOfMonth + "." + it.monthValue } ?: d.date
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                                Text("${d.tMin}…${d.tMax}°", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    app.calstats.Weather.codeText(d.code) + if (d.rain >= 40) " · дождь ${d.rain}%" else "",
                                    Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCity) { Text("Сменить город") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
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
