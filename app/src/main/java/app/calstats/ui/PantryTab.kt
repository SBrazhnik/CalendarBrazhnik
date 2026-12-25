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
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.sp
import app.calstats.Fmt
import kotlin.math.roundToInt
import app.calstats.MainViewModel
import app.calstats.R
import app.calstats.work.ShopItem
import app.calstats.work.ShopList
import app.calstats.work.STOCK_CATEGORIES
import app.calstats.work.stockCategoryList
import app.calstats.work.StockItem
import app.calstats.work.newId
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** «Запасы»: что есть дома, сроки годности и быстрое пополнение списка покупок. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PantryTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work.forHome(vm.homeScope)
    val today = vm.today
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<StockItem?>(null) }
    var logFood by remember { mutableStateOf<StockItem?>(null) }
    var shelf by remember { mutableStateOf(false) }
    var foldedShelves by remember { mutableStateOf(setOf<String>()) }
    fun exp(item: StockItem): LocalDate? = item.expires?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun daysLeft(item: StockItem): Long? = exp(item)?.let { ChronoUnit.DAYS.between(today, it) }

    fun addToShopping(item: StockItem): Int {
        var added = 0
        vm.updateWork { ws ->
            val list = ws.shopLists.firstOrNull { !it.archived && it.homeId == vm.homeScope } ?: ShopList(newId(), "Покупки", homeId = vm.homeScope)
            val lists = if (ws.shopLists.any { it.id == list.id }) ws.shopLists else ws.shopLists + list
            if (ws.shopItems.any { it.listId == list.id && it.name.equals(item.name, ignoreCase = true) && !it.done }) ws.copy(shopLists = lists)
            else { added = 1; ws.copy(shopLists = lists, shopItems = ws.shopItems + ShopItem(newId(), list.id, item.name, item.qty)) }
        }
        return added
    }

    ModuleScaffold("Запасы", snackbar, fab = "Запас" to { add = true }) {
        run {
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
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                            FilterChip(selected = !shelf, onClick = { shelf = false }, label = { Text("Список") })
                            FilterChip(selected = shelf, onClick = { shelf = true }, label = { Text("Полка") })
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
            if (!shelf) {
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
                                        s.kcal.takeIf { it > 0 }?.let { k -> "ккал ${k.roundToInt()} / 100 г" },
                                    ).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = when { d == null -> MaterialTheme.colorScheme.onSurfaceVariant; d < 0 -> MaterialTheme.colorScheme.error; d <= 3 -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.onSurfaceVariant },
                                )
                            }
                            if (s.kcal > 0) TextButton(onClick = { logFood = s }) { Text("🍽") }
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
            } else {
                val cats = (vm.work.stockCategoryList() + w.stock.map { it.category }).distinct().filter { c -> w.stock.any { it.category == c } }
                cats.forEach { cat ->
                    val items = w.stock.filter { it.category == cat }.sortedBy { exp(it) ?: LocalDate.MAX }
                    if (items.isNotEmpty()) item(key = "shelf_$cat") {
                        PantryShelf(cat, items, today, cat in foldedShelves, onFold = {
                            foldedShelves = if (cat in foldedShelves) foldedShelves - cat else foldedShelves + cat
                        }) { edit = it }
                    }
                }
            }
        }
    }
        if (add) StockDialog(vm, StockItem(newId(), "", homeId = vm.homeScope)) { add = false }
    edit?.let { s -> StockDialog(vm, s) { edit = null } }
    logFood?.let { s -> LogStockDialog(vm, s) { logFood = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PantryShelf(
    category: String,
    items: List<StockItem>,
    today: LocalDate,
    folded: Boolean,
    onFold: () -> Unit,
    onClick: (StockItem) -> Unit,
) {
    val emoji = when (category) {
        "Продукты" -> "🥫"
        "Бытовая химия" -> "🧴"
        "Аптека" -> "💊"
        else -> "📦"
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth().clickable(onClick = onFold).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(emoji, fontSize = 20.sp)
                Text(category, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(items.size.toString(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Icon(painterResource(if (folded) R.drawable.ic_x_chev_r else R.drawable.ic_x_chev_d), if (folded) "Развернуть полку" else "Свернуть полку")
            }
            if (!folded) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items.forEach { s ->
                        val d = s.expires?.let { e -> runCatching { ChronoUnit.DAYS.between(today, LocalDate.parse(e)) }.getOrNull() }
                        val bg = when {
                            d != null && d < 0 -> MaterialTheme.colorScheme.errorContainer
                            d != null && d <= 3 -> MaterialTheme.colorScheme.tertiaryContainer
                            else -> MaterialTheme.colorScheme.surface
                        }
                        Card(onClick = { onClick(s) }, colors = CardDefaults.cardColors(containerColor = bg), modifier = Modifier.width(124.dp)) {
                            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(s.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                if (s.qty.isNotBlank()) Text(s.qty, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                if (d != null) Text(
                                    when {
                                        d < 0 -> "просрочено"
                                        d <= 3 -> "осталось $d ${plural(d.toInt())}"
                                        else -> "годен до " + Fmt.dateNoYear(LocalDate.parse(s.expires!!))
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = when { d < 0 -> MaterialTheme.colorScheme.error; d <= 3 -> MaterialTheme.colorScheme.tertiary; else -> MaterialTheme.colorScheme.onSurfaceVariant },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogStockDialog(vm: MainViewModel, s: StockItem, onDismiss: () -> Unit) {
    var grams by remember { mutableStateOf("100") }
    var meal by remember { mutableStateOf(app.calstats.work.Meal.SNACK) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Съедено: ${s.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    grams, { v -> grams = v.filter { it.isDigit() } }, label = { Text("Граммы") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                )
                Text("Приём пищи", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    app.calstats.work.Meal.entries.forEach { m ->
                        FilterChip(selected = meal == m, onClick = { meal = m }, label = { Text(m.emoji + " " + m.title) })
                    }
                }
                Text(
                    "В дневник питания: ${(s.kcal * (grams.toIntOrNull() ?: 100) / 100).roundToInt()} ккал",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val g = grams.toIntOrNull()?.takeIf { it > 0 } ?: 100
                val f = app.calstats.work.FoodItem(s.name, s.kcal, s.protein, s.fat, s.carbs)
                vm.updateWork { ws -> app.calstats.work.HealthOps.addFood(ws, app.calstats.work.HealthMath.portion(f, g, vm.today, meal), f) }
                vm.message = "🍽 ${s.name}: $g г записано в дневник питания"
                onDismiss()
            }) { Text("Записать") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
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
    var composition by remember { mutableStateOf(s.composition) }
    var link by remember { mutableStateOf(s.link) }
    var kcal by remember { mutableStateOf(numText(s.kcal)) }
    var protein by remember { mutableStateOf(numText(s.protein)) }
    var fat by remember { mutableStateOf(numText(s.fat)) }
    var carbs by remember { mutableStateOf(numText(s.carbs)) }
    var lookup by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Запас" else "Что есть дома") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название: молоко, стиральный порошок…") }, singleLine = true)
                OutlinedTextField(qty, { qty = it }, label = { Text("Сколько: 2 шт, 1 л…") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.work.stockCategoryList().forEach { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Text(c) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val d = expires ?: vm.today.plusDays(7)
                        android.app.DatePickerDialog(ctx, { _, y, m, dd -> expires = LocalDate.of(y, m + 1, dd) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text(expires?.let { "Годен до " + Fmt.dateNoYear(it) } ?: "Срок годности…") }
                    if (expires != null) TextButton(onClick = { expires = null }) { Text("✕") }
                }
                Text("КБЖУ на 100 г (для дневника питания)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        kcal, { v -> kcal = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                        label = { Text("Ккал") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        protein, { v -> protein = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                        label = { Text("Белки") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        fat, { v -> fat = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                        label = { Text("Жиры") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    )
                    OutlinedTextField(
                        carbs, { v -> carbs = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                        label = { Text("Углеводы") }, singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                    )
                }
                OutlinedTextField(composition, { composition = it }, label = { Text("Состав (по желанию)") })
                OutlinedTextField(link, { link = it }, label = { Text("Ссылка на товар") }, singleLine = true)
                TextButton(onClick = { lookup = true }, enabled = name.isNotBlank()) { Text("🔍 Найти состав и КБЖУ в базе продуктов") }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { w ->
                    val item = s.copy(
                        name = name.trim(), qty = qty.trim(), category = category, expires = expires?.toString(),
                        composition = composition.trim(), link = link.trim(),
                        kcal = parseNum(kcal), protein = parseNum(protein), fat = parseNum(fat), carbs = parseNum(carbs),
                    )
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
    if (lookup) LookupFoodDialog(vm, name, onDismiss = { lookup = false }) { f ->
        composition = f.composition
        kcal = numText(f.kcal)
        protein = numText(f.protein)
        fat = numText(f.fat)
        carbs = numText(f.carbs)
        lookup = false
    }
}

@Composable
private fun LookupFoodDialog(vm: MainViewModel, query: String, onDismiss: () -> Unit, onPick: (app.calstats.work.FoodItem) -> Unit) {
    var results by remember(query) { mutableStateOf<List<app.calstats.work.FoodItem>?>(null) }
    var error by remember(query) { mutableStateOf<String?>(null) }
    androidx.compose.runtime.LaunchedEffect(query) {
        try {
            val r = app.calstats.health.FoodSearch.search(query)
            results = r
            if (r.isEmpty()) error = "Ничего не нашлось — заполните состав вручную"
        } catch (e: Exception) { error = e.message ?: "Нет связи с базой продуктов" }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Состав и КБЖУ: $query") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    "Данные из открытой базы Open Food Facts (на 100 г).",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (results == null) Text("Ищу…", style = MaterialTheme.typography.bodySmall)
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                results?.take(8)?.forEach { f ->
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(f.name, style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "${f.kcal.roundToInt()} ккал · Б${f.protein.roundToInt()} Ж${f.fat.roundToInt()} У${f.carbs.roundToInt()} на 100 г" +
                                if (f.composition.isNotBlank()) " · ${f.composition.take(80)}" else "",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { onPick(f) }) { Text("Заполнить") }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

private fun numText(v: Double): String = when {
    v <= 0.0 -> ""
    v == Math.floor(v) -> v.toInt().toString()
    else -> v.toString().replace('.', ',')
}

private fun parseNum(s: String): Double = s.trim().replace(',', '.').toDoubleOrNull() ?: 0.0

private fun plural(n: Int): String {
    val a = Math.abs(n) % 100
    if (a in 11..14) return "дней"
    return when (a % 10) { 1 -> "день"; 2, 3, 4 -> "дня"; else -> "дней" }
}
