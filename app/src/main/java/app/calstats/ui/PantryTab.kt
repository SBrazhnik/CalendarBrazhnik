package app.calstats.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.work.ShopItem
import app.calstats.work.ShopList
import app.calstats.work.STOCK_CATEGORIES
import app.calstats.work.StockItem
import app.calstats.work.newId
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** «Запасы»: что есть дома, сроки годности и быстрое пополнение списка покупок. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantryTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    val today = vm.today
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<StockItem?>(null) }
    fun exp(item: StockItem): LocalDate? = item.expires?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun daysLeft(item: StockItem): Long? = exp(item)?.let { ChronoUnit.DAYS.between(today, it) }

    fun addToShopping(item: StockItem): Int {
        var added = 0
        vm.updateWork { ws ->
            val list = ws.shopLists.firstOrNull { !it.archived } ?: ShopList(newId(), "Покупки")
            val lists = if (ws.shopLists.any { it.id == list.id }) ws.shopLists else ws.shopLists + list
            if (ws.shopItems.any { it.listId == list.id && it.name.equals(item.name, ignoreCase = true) && !it.done }) ws.copy(shopLists = lists)
            else { added = 1; ws.copy(shopLists = lists, shopItems = ws.shopItems + ShopItem(newId(), list.id, item.name, item.qty)) }
        }
        return added
    }

    Scaffold(
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Запасы", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = { IconButton(onClick = { vm.pop() }) { Icon(painterResource(R.drawable.ic_x_back), "Назад") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            val expired = w.stock.count { (daysLeft(it) ?: 1) < 0 }
            val soon = w.stock.count { (daysLeft(it) ?: 1) in 0..3 }
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text("Дома", style = MaterialTheme.typography.labelLarge)
                        Text("Позиций: ${w.stock.size}", style = MaterialTheme.typography.headlineSmall)
                        if (expired > 0) Text("Просрочено: $expired", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        if (soon > 0) Text("Скоро закончится срок: $soon", color = MaterialTheme.colorScheme.tertiary, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = { add = true }) { Text("+ Добавить") }
                            if (expired + soon > 0) OutlinedButton(onClick = {
                                var n = 0
                                w.stock.forEach { s -> val d = daysLeft(s) ?: 1; if (d <= 3) n += addToShopping(s) }
                                vm.message = if (n > 0) "В список покупок добавлено: $n" else "Всё уже есть в списке покупок"
                            }) { Text("В покупки") }
                        }
                    }
                }
            }
            if (w.stock.isEmpty()) item {
                Text(
                    "Записывайте продукты и бытовую химию — приложение напомнит, когда кончается срок, и добавит в список покупок.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            w.stock.sortedWith(compareBy<StockItem> { it.category }.thenBy { exp(it) ?: LocalDate.MAX }).forEach { s ->
                item(key = s.id) {
                    val d = daysLeft(s)
                    Card(onClick = { edit = s }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.name + if (s.qty.isNotBlank()) " · ${s.qty}" else "", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    listOfNotNull(
                                        s.category,
                                        s.expires?.let { e ->
                                            when {
                                                d != null && d < 0 -> "просрочено ${-d} ${plural((-d).toInt())} назад"
                                                d != null && d <= 3 -> "осталось $d ${plural(d.toInt())}"
                                                else -> "годен до " + Fmt.dateNoYear(LocalDate.parse(e))
                                            }
                                        },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when { d == null -> MaterialTheme.colorScheme.onSurfaceVariant; d < 0 -> MaterialTheme.colorScheme.error; d <= 3 -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.onSurfaceVariant },
                                )
                            }
                            if (d != null && d <= 3) TextButton(onClick = {
                                val n = addToShopping(s)
                                vm.message = if (n > 0) "«${s.name}» добавлено в покупки" else "«${s.name}» уже есть в списке покупок"
                            }) { Text("🛒") }
                            Text("✕", Modifier.padding(start = 4.dp).clickable {
                                vm.updateWork { x -> x.copy(stock = x.stock.filter { it.id != s.id }) }
                            }, color = MaterialTheme.colorScheme.outline)
                        }
                    }
                }
            }
        }
    }
    if (add) StockDialog(vm, StockItem(newId(), "")) { add = false }
    edit?.let { s -> StockDialog(vm, s) { edit = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StockDialog(vm: MainViewModel, s: StockItem, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exists = vm.work.stock.any { it.id == s.id }
    var name by remember { mutableStateOf(s.name) }
    var qty by remember { mutableStateOf(s.qty) }
    var category by remember { mutableStateOf(s.category) }
    var expires by remember { mutableStateOf(s.expires?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Запас" else "Что есть дома") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название: молоко, стиральный порошок…") }, singleLine = true)
                OutlinedTextField(qty, { qty = it }, label = { Text("Сколько: 2 шт, 1 л…") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    STOCK_CATEGORIES.forEach { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val d = expires ?: vm.today.plusDays(7)
                        android.app.DatePickerDialog(ctx, { _, y, m, dd -> expires = LocalDate.of(y, m + 1, dd) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text(expires?.let { "Годен до " + Fmt.dateNoYear(it) } ?: "Срок годности…") }
                    if (expires != null) TextButton(onClick = { expires = null }) { Text("✕") }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { w ->
                    val item = s.copy(name = name.trim(), qty = qty.trim(), category = category, expires = expires?.toString())
                    if (w.stock.any { it.id == item.id }) w.copy(stock = w.stock.map { if (it.id == item.id) item else it })
                    else w.copy(stock = w.stock + item)
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { w -> w.copy(stock = w.stock.filter { it.id != s.id }) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

private fun plural(n: Int): String {
    val a = Math.abs(n) % 100
    if (a in 11..14) return "дней"
    return when (a % 10) { 1 -> "день"; 2, 3, 4 -> "дня"; else -> "дней" }
}
