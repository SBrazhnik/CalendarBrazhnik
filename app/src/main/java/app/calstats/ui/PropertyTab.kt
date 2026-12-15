package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.work.PROPERTY_CATEGORIES
import app.calstats.work.PropertyItem
import app.calstats.work.SplitMath
import app.calstats.work.newId
import java.time.LocalDate

/** «Имущество»: техника, мебель и гаджеты — стоимость, покупка, гарантия, серийник. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PropertyTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<PropertyItem?>(null) }
    var renamePlace by remember { mutableStateOf<String?>(null) }
    ModuleScaffold("Имущество", snackbar, fab = "Вещь" to { add = true }) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Всего имущества", style = MaterialTheme.typography.labelLarge)
                        Text(SplitMath.money(w.property.sumOf { it.price }), style = MaterialTheme.typography.headlineSmall)
                        Text(
                            "Вещей: ${w.property.size}" + (if (w.property.any { it.warrantyUntil != null }) " · с гарантией: ${w.property.count { it.warrantyUntil != null }}" else ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(onClick = { add = true }) { Text("+ Добавить") }
                    }
                }
            }
            if (w.property.isEmpty()) item {
                Text(
                    "Добавляйте технику, мебель и гаджеты — стоимость, дата покупки, гарантия и серийный номер будут под рукой.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val groups = w.property.groupBy { it.place.trim() }.toList()
                .sortedWith(compareBy({ it.first.isBlank() }, { it.first.lowercase() }))
            groups.forEach { (place, list) ->
                item(key = "g:$place") {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(place.ifBlank { "Без места" }, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(
                            SplitMath.money(list.sumOf { it.price }),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (place.isNotBlank()) TextButton(onClick = { renamePlace = place }) { Text("⋯") }
                    }
                }
                items(list.sortedByDescending { it.created }, key = { it.id }) { p ->
                    Card(onClick = { edit = p }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(p.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                                Text(SplitMath.money(p.price), style = MaterialTheme.typography.titleSmall)
                            }
                            Text(
                                listOfNotNull(
                                    p.category,
                                    p.bought?.let { "куплено " + Fmt.dateNoYear(LocalDate.parse(it)) },
                                    p.warrantyUntil?.let { "гарантия до " + Fmt.dateNoYear(LocalDate.parse(it)) },
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (p.serial.isNotBlank()) Text("Серийный: ${p.serial}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    if (add) PropertyDialog(vm, PropertyItem(newId(), "")) { add = false }
    edit?.let { p -> PropertyDialog(vm, p) { edit = null } }
    renamePlace?.let { place -> RenamePlaceDialog(vm, place) { renamePlace = null } }
}

@Composable
private fun RenamePlaceDialog(vm: MainViewModel, place: String, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(place) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Папка «$place»") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Новое название") }, singleLine = true)
                Text(
                    "В папке вещей: ${vm.work.property.count { it.place.trim() == place }}. Переименование применится ко всем вещам этой папки.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && name.trim() != place, onClick = {
                val nn = name.trim()
                vm.updateWork { ws -> ws.copy(property = ws.property.map { if (it.place.trim() == place) it.copy(place = nn) else it }) }
                onDismiss()
            }) { Text("Переименовать") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = {
                    vm.updateWork { ws -> ws.copy(property = ws.property.map { if (it.place.trim() == place) it.copy(place = "") else it }) }
                    onDismiss()
                }) { Text("Убрать папку", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PropertyDialog(vm: MainViewModel, p: PropertyItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exists = vm.work.property.any { it.id == p.id }
    var name by remember { mutableStateOf(p.name) }
    var category by remember { mutableStateOf(p.category) }
    var price by remember { mutableStateOf(if (p.price > 0) SplitMath.plain(p.price) else "") }
    var bought by remember { mutableStateOf(p.bought?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var warranty by remember { mutableStateOf(p.warrantyUntil?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var serial by remember { mutableStateOf(p.serial) }
    var place by remember { mutableStateOf(p.place) }
    var note by remember { mutableStateOf(p.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Вещь" else "Новая вещь") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название: холодильник, ноутбук…") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PROPERTY_CATEGORIES.forEach { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) }) }
                }
                OutlinedTextField(place, { place = it }, label = { Text("Папка: квартира, дача…") }, singleLine = true)
                val places = remember(vm.work.property) {
                    vm.work.property.map { it.place.trim() }.filter { it.isNotBlank() }.distinct()
                }
                if (places.isNotEmpty()) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = place.trim().isEmpty(), onClick = { place = "" }, label = { Text("Без папки") })
                        places.forEach { pl ->
                            FilterChip(selected = place.trim() == pl, onClick = { place = pl }, label = { Text(pl) })
                        }
                    }
                }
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
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val d = warranty ?: (bought ?: vm.today).plusYears(1)
                        android.app.DatePickerDialog(ctx, { _, y, m, dd -> warranty = LocalDate.of(y, m + 1, dd) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text(warranty?.let { "Гарантия до " + Fmt.dateNoYear(it) } ?: "Гарантия до…") }
                    if (warranty != null) TextButton(onClick = { warranty = null }) { Text("✕") }
                }
                OutlinedTextField(serial, { serial = it }, label = { Text("Серийный номер") }, singleLine = true)
                OutlinedTextField(note, { note = it }, label = { Text("Заметка: где куплен, чек…") })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { w ->
                    val item = p.copy(
                        name = name.trim(), category = category, price = SplitMath.parse(price) ?: 0,
                        bought = bought?.toString(), warrantyUntil = warranty?.toString(),
                        serial = serial.trim(), place = place.trim(), note = note.trim(),
                    )
                    if (w.property.any { it.id == item.id }) w.copy(property = w.property.map { if (it.id == item.id) item else it })
                    else w.copy(property = w.property + item)
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { w -> w.copy(property = w.property.filter { it.id != p.id }) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
