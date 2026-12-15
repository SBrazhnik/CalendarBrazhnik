@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.GARMENT_CATEGORIES
import app.calstats.work.GARMENT_SEASONS
import app.calstats.work.Garment
import app.calstats.work.SplitMath
import app.calstats.work.newId
import java.time.LocalDate

/** «Гардероб»: одежда и обувь — стоимость, сезон, сколько раз носили и цена одной носки. */
@Composable
fun WardrobeTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    val today = vm.today
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Garment?>(null) }
    ModuleScaffold("Гардероб", snackbar, fab = "Вещь" to { add = true }) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Вещей: ${w.wardrobe.size}", style = MaterialTheme.typography.labelLarge)
                    Text(SplitMath.money(w.wardrobe.sumOf { it.price }), style = MaterialTheme.typography.headlineSmall)
                    val wears = w.wardrobe.sumOf { it.wears }
                    if (wears > 0) {
                        Text(
                            "Всего носок: $wears · в среднем ${SplitMath.money(w.wardrobe.sumOf { it.price } / wears)} за одну",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (w.wardrobe.isEmpty()) item {
            Text(
                "Добавляйте одежду и обувь — приложение посчитает, сколько раз вы их носили и сколько стоила одна носка. Нажимайте «Надел» каждый раз, когда надели.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        w.wardrobe.sortedByDescending { it.created }.forEach { g ->
            item(key = g.id) {
                Card(
                    onClick = { edit = g },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                g.name + if (g.color.isNotBlank()) " · ${g.color}" else "",
                                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOfNotNull(
                                    g.category, g.season,
                                    g.bought?.let { "куплено " + Fmt.dateNoYear(LocalDate.parse(it)) },
                                    g.price.takeIf { it > 0 }?.let { SplitMath.money(it) },
                                    if (g.wears > 0) "ношено раз: ${g.wears}" else null,
                                    if (g.wears > 0 && g.price > 0) "цена носки " + SplitMath.money(g.price / g.wears) else null,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = {
                            vm.updateWork { x ->
                                x.copy(wardrobe = x.wardrobe.map {
                                    if (it.id == g.id) it.copy(wears = it.wears + 1, lastWorn = today.toString()) else it
                                })
                            }
                        }) { Text("Надел") }
                    }
                }
            }
        }
    }
    if (add) GarmentDialog(vm, Garment(newId(), "")) { add = false }
    edit?.let { g -> GarmentDialog(vm, g) { edit = null } }
}

@Composable
private fun GarmentDialog(vm: MainViewModel, g: Garment, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exists = vm.work.wardrobe.any { it.id == g.id }
    var name by remember { mutableStateOf(g.name) }
    var category by remember { mutableStateOf(g.category) }
    var season by remember { mutableStateOf(g.season) }
    var color by remember { mutableStateOf(g.color) }
    var price by remember { mutableStateOf(if (g.price > 0) SplitMath.plain(g.price) else "") }
    var bought by remember { mutableStateOf(g.bought?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var note by remember { mutableStateOf(g.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Вещь" else "Новая вещь") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название: куртка, кроссовки…") }, singleLine = true)
                Text("Категория", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GARMENT_CATEGORIES.forEach { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) }) }
                }
                Text("Сезон", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GARMENT_SEASONS.forEach { s -> FilterChip(selected = season == s, onClick = { season = s }, label = { Text(s) }) }
                }
                OutlinedTextField(color, { color = it }, label = { Text("Цвет") }, singleLine = true)
                OutlinedTextField(
                    price, { v -> price = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text("Стоимость, ₽") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val d = bought ?: vm.today
                        android.app.DatePickerDialog(ctx, { _, y, m, dd -> bought = LocalDate.of(y, m + 1, dd) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text(bought?.let { "Куплено " + Fmt.dateNoYear(it) } ?: "Дата покупки") }
                    if (bought != null) TextButton(onClick = { bought = null }) { Text("✕") }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Заметка: размер, где куплено…") })
                if (exists && g.wears > 0) {
                    Text("Ношено раз: ${g.wears} · цена одной носки: ${SplitMath.money(g.price / g.wears)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    val item = g.copy(
                        name = name.trim(), category = category, season = season, color = color.trim(),
                        price = SplitMath.parse(price) ?: 0, bought = bought?.toString(), note = note.trim(),
                    )
                    if (ws.wardrobe.any { it.id == item.id }) ws.copy(wardrobe = ws.wardrobe.map { if (it.id == item.id) item else it })
                    else ws.copy(wardrobe = ws.wardrobe + item)
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { ws -> ws.copy(wardrobe = ws.wardrobe.filter { it.id != g.id }) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
