@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)

package app.calstats.ui

import android.content.Intent
import androidx.compose.ui.graphics.asImageBitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import app.calstats.work.ShopPrice
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.AtRestFiles
import app.calstats.Fmt
import kotlin.math.roundToInt
import app.calstats.MainViewModel
import app.calstats.Tab
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import app.calstats.work.progressIn
import app.calstats.work.BankImport
import app.calstats.work.foodDaysLeft
import app.calstats.work.Car
import app.calstats.work.CarEvent
import app.calstats.work.CarEventType
import app.calstats.work.carEventTypeList
import app.calstats.work.carEventTitle
import app.calstats.work.carEventIcon
import app.calstats.work.CarMath
import app.calstats.work.GOAL_AREAS
import app.calstats.work.GoalStep
import app.calstats.work.Home
import app.calstats.work.Homes
import app.calstats.work.homeKindList
import app.calstats.work.Journal
import app.calstats.work.JournalEntry
import app.calstats.work.LifeGoal
import app.calstats.work.METER_TEMPLATES
import app.calstats.work.Meter
import app.calstats.work.MeterReading
import app.calstats.work.Meters
import app.calstats.work.Pet
import app.calstats.work.PetEvent
import app.calstats.work.PetEventType
import app.calstats.work.petEventIcon
import app.calstats.work.petEventTitle
import app.calstats.work.Pets
import app.calstats.work.Shop
import app.calstats.work.ShopItem
import app.calstats.work.ShopList
import app.calstats.work.SplitMath
import app.calstats.work.newId
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// ---------- общий каркас ----------

@Composable
internal fun ModuleScaffold(
    title: String,
    snackbar: SnackbarHostState,
    fab: Pair<String, () -> Unit>? = null,
    actions: @Composable () -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val header = LocalModuleHeader.current
    val fullContent: LazyListScope.() -> Unit = {
        if (header != null) item(key = "_group_header") { header() }
        content()
    }
    // Внутри другого модуля («Тренировки» в «Здоровье»): без своей шапки, кнопка добавления — сверху списка
    if (LocalEmbedded.current) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (header != null) item(key = "_group_header") { header() }
            fab?.let { (t, a) -> item(key = "_fab") { androidx.compose.material3.OutlinedButton(onClick = a, modifier = Modifier.fillMaxWidth()) { Text("+ $t") } } }
            item(key = "_actions") { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) { actions() } }
            content()
        }
        return
    }
    val shownTitle = LocalGroupTitle.current ?: title
    val scroll = TopAppBarDefaults.enterAlwaysScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scroll.nestedScrollConnection),
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // Компактный заголовок (вы просили помельче); при прокрутке шапка уезжает и освобождает место
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
                title = { Text(shownTitle, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                actions = { actions() },
                scrollBehavior = scroll,
            )
        },
        floatingActionButton = { fab?.let { (t, a) -> ExtendedFloatingActionButton(onClick = a, icon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), null) }, text = { Text(t) }) } },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 4.dp, bottom = 104.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = fullContent,
        )
    }
}

@Composable
internal fun Flat(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    if (onClick != null) Card(onClick = onClick, modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) { content() }
    else Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) { content() }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

// ======================= ПОКУПКИ =======================

@Composable
fun ShoppingTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val w = vm.work.forHome(vm.homeScope)
    val lists = w.shopLists.filter { !it.archived }
    var sel by rememberSaveable { mutableStateOf<String?>(null) }
    val cur = lists.firstOrNull { it.id == sel } ?: lists.firstOrNull()
    var input by remember { mutableStateOf("") }
    var newList by remember { mutableStateOf(false) }
    var priceFor by remember { mutableStateOf<ShopItem?>(null) }
    var lookupFor by remember { mutableStateOf<ShopItem?>(null) }
    if (lists.isEmpty()) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            vm.updateWork { it.copy(shopLists = listOf(ShopList(newId(), "Продукты", "🛒", homeId = vm.homeScope), ShopList(newId(), "Аптека", "💊", homeId = vm.homeScope), ShopList(newId(), "Для дома", "🧴", homeId = vm.homeScope))) }
        }
    }
    fun add() {
        val l = cur ?: return
        val items = Shop.parse(input).map { (n, q) -> ShopItem(newId(), l.id, n, q) }
        if (items.isNotEmpty()) vm.updateWork { it.copy(shopItems = it.shopItems + items) }
        input = ""
    }
    ModuleScaffold(
        "Покупки", snackbar,
        actions = {
            if (cur != null) IconButton(onClick = {
                val t = Shop.shareText(cur, w.shopItems.filter { it.listId == cur.id })
                ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, t), "Отправить список"))
            }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_share), "Поделиться") }
        },
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                lists.forEach { l ->
                    val left = w.shopItems.count { it.listId == l.id && !it.done }
                    FilterChip(selected = cur?.id == l.id, onClick = { sel = l.id }, label = { Text("${l.emoji} ${l.name}" + if (left > 0) " · $left" else "") })
                }
                FilterChip(selected = false, onClick = { newList = true }, label = { Text("+ список") })
            }
        }
        if (cur != null) {
            item {
                OutlinedTextField(
                    input, { input = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("молоко 2, хлеб, яйца 10 шт") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { add() }),
                    trailingIcon = { if (input.isNotBlank()) IconButton(onClick = { add() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), "Добавить") } },
                )
            }
            val all = w.shopItems.filter { it.listId == cur.id }
            // Не купленное — по отделам магазина в порядке обхода, купленное — внизу
            val open = all.filter { !it.done }.sortedWith(compareBy({ Shop.aisleOrder(Shop.aisle(it.name)) }, { -it.created }))
            val items = open + all.filter { it.done }.sortedByDescending { it.created }
            val byAisle = open.size >= 5
            if (all.isEmpty()) item { Hint("Пишите через запятую — каждая позиция добавится отдельно. Список сам разложится по отделам магазина. Долгое нажатие на товар — цена и магазин: приложение подскажет, где дешевле.") }
            val total = open.mapNotNull { it.price }.sum()
            if (total > 0) item { Hint("Примерно на ${SplitMath.money(total)} по известным ценам") }
            val knownKcal = open.sumOf { i -> if (i.kcal > 0) i.kcal * (i.grams ?: 100) / 100 else 0.0 }
            if (knownKcal > 0) item {
                Hint("В корзине: ~${knownKcal.roundToInt()} ккал по продуктам с заполненным КБЖУ" + if (open.any { it.kcal <= 0 }) " · у части продуктов состав не заполнен" else "")
            }
            items(items, key = { it.id }) { i -> Column {
                if (byAisle && !i.done) {
                    val a = Shop.aisle(i.name)
                    val idx = open.indexOf(i)
                    if (idx == 0 || Shop.aisle(open[idx - 1].name) != a) Text(a, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceContainer)
                        .combinedClickable(
                            onClick = { vm.updateWork { w0 -> w0.copy(shopItems = w0.shopItems.map { if (it.id == i.id) it.copy(done = !it.done) else it }) } },
                            onLongClick = { priceFor = i },
                        )
                        .padding(end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(i.done, { vm.updateWork { w0 -> w0.copy(shopItems = w0.shopItems.map { if (it.id == i.id) it.copy(done = !it.done) else it }) } })
                    Column(Modifier.weight(1f)) {
                        Text(
                            i.name, style = MaterialTheme.typography.bodyLarge,
                            textDecoration = if (i.done) TextDecoration.LineThrough else null,
                            color = if (i.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        )
                        val info = listOfNotNull(
                            i.composition.takeIf { it.isNotBlank() }?.let { c -> "Состав: " + c.take(90) },
                            if (i.kcal > 0) "${i.kcal.roundToInt()} ккал · Б${i.protein.roundToInt()} Ж${i.fat.roundToInt()} У${i.carbs.roundToInt()} на 100 г" else null,
                        ).joinToString(" · ")
                        if (info.isNotBlank() && !i.done) Text(
                            info, style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        if (i.qty.isNotBlank() || i.price != null) Text(listOfNotNull(i.qty.takeIf { it.isNotBlank() }, i.price?.let { SplitMath.money(it) }).joinToString(" · "),
                            style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (!i.done) Shop.cheaper(w.shopPrices, i.name, i.store, i.price)?.let { c ->
                            Text("дешевле: ${c.store} ${SplitMath.money(c.price)}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF3F8A5A))
                        }
                    }
                }
            } }
            if (items.any { it.done }) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { vm.updateWork { w0 -> w0.copy(shopItems = w0.shopItems.filter { !(it.listId == cur.id && it.done) }) } }) { Text("Убрать купленное") }
                        TextButton(onClick = { vm.updateWork { w0 -> w0.copy(shopItems = w0.shopItems.map { if (it.listId == cur.id) it.copy(done = false) else it }) } }) { Text("Купить снова") }
                    }
                }
            }
        }
    }
    priceFor?.let { i ->
        var qty by remember { mutableStateOf(i.qty) }
        var price by remember { mutableStateOf(i.price?.let { SplitMath.plain(it) } ?: "") }
        val stores = w.shopPrices.map { it.store }.distinct().take(8)
        var store by remember { mutableStateOf(i.store.ifBlank { stores.firstOrNull().orEmpty() }) }
        var grams by remember { mutableStateOf(i.grams?.toString() ?: "") }
        var kcal by remember { mutableStateOf(numText(i.kcal)) }
        var protein by remember { mutableStateOf(numText(i.protein)) }
        var fat by remember { mutableStateOf(numText(i.fat)) }
        var carbs by remember { mutableStateOf(numText(i.carbs)) }
        var composition by remember { mutableStateOf(i.composition) }
        AlertDialog(
            onDismissRequest = { priceFor = null },
            title = { Text(i.name) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(qty, { qty = it }, label = { Text("Количество") }, singleLine = true)
                    OutlinedTextField(price, { price = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Цена, ₽") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                    OutlinedTextField(store, { store = it }, label = { Text("Магазин") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (stores + listOf("Пятёрочка", "Магнит", "Перекрёсток", "Лента", "Ашан", "ВкусВилл")).distinct().take(10).forEach { s -> FilterChip(store == s, { store = s }, label = { Text(s) }) }
                    }
                    OutlinedTextField(
                        grams, { v -> grams = v.filter { it.isDigit() } }, label = { Text("Вес упаковки, г") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number),
                    )
                    Text("КБЖУ на 100 г (для питания и корзины)", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            kcal, { v -> kcal = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                            label = { Text("Ккал") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        )
                        OutlinedTextField(
                            protein, { v -> protein = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                            label = { Text("Белки") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            fat, { v -> fat = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                            label = { Text("Жиры") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        )
                        OutlinedTextField(
                            carbs, { v -> carbs = v.filter { c -> c.isDigit() || c == ',' || c == '.' } }, Modifier.weight(1f),
                            label = { Text("Углеводы") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal),
                        )
                    }
                    OutlinedTextField(composition, { composition = it }, label = { Text("Состав продукта") })
                    val hist = w.shopPrices.filter { it.name == i.name.trim().lowercase() }.sortedByDescending { it.date }.take(5)
                    if (hist.isNotEmpty()) Hint("Раньше: " + hist.joinToString { "${it.store} ${SplitMath.money(it.price)}" })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val p = price.replace(',', '.').toDoubleOrNull()?.let { Math.round(it * 100) }
                    vm.updateWork { w0 ->
                        w0.copy(
                            shopItems = w0.shopItems.map { if (it.id == i.id) it.copy(qty = qty.trim(), price = p, store = store.trim(), grams = grams.toIntOrNull(), kcal = parseNum(kcal), protein = parseNum(protein), fat = parseNum(fat), carbs = parseNum(carbs), composition = composition.trim()) else it },
                            shopPrices = if (p != null && store.isNotBlank()) (w0.shopPrices + ShopPrice(i.name.trim().lowercase(), store.trim(), p, vm.today.toString())).takeLast(1000) else w0.shopPrices,
                        )
                    }
                    priceFor = null
                }) { Text("Сохранить") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { priceFor = null; lookupFor = i }) { Text("Найти состав") }
                    TextButton(onClick = {
                        vm.updateWork { w0 ->
                            val st = app.calstats.work.StockItem(
                                id = app.calstats.work.newId(), name = i.name, qty = qty.trim(), category = "Продукты",
                                composition = composition.trim(), kcal = parseNum(kcal), protein = parseNum(protein),
                                fat = parseNum(fat), carbs = parseNum(carbs), link = i.link,
                            )
                            w0.copy(stock = w0.stock + st)
                        }
                        vm.message = "«${i.name}» добавлено в запасы"
                        priceFor = null
                    }) { Text("В запасы") }
                    TextButton(onClick = { priceFor = null }) { Text("Отмена") }
                }
            },
        )
    }
    lookupFor?.let { look ->
        var results by remember(look.id) { mutableStateOf<List<app.calstats.work.FoodItem>?>(null) }
        var error by remember(look.id) { mutableStateOf<String?>(null) }
        var searching by remember(look.id) { mutableStateOf(true) }
        androidx.compose.runtime.LaunchedEffect(look.id) {
            try {
                val r = app.calstats.health.FoodSearch.search(look.name)
                results = r
                if (r.isEmpty()) error = "Ничего не нашлось — заполните состав вручную в карточке товара"
            } catch (e: Exception) { error = e.message ?: "Нет связи с базой продуктов" }
            searching = false
        }
        AlertDialog(
            onDismissRequest = { lookupFor = null },
            title = { Text("Состав и КБЖУ: ${look.name}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Данные из открытой базы Open Food Facts. После заполнения их можно поправить в карточке товара.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (searching) Text("Ищу…", style = MaterialTheme.typography.bodySmall)
                    error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                    results?.take(8)?.forEach { f ->
                        Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Text(f.name, style = MaterialTheme.typography.bodyMedium)
                            Text(
                                "${f.kcal.roundToInt()} ккал · Б${f.protein.roundToInt()} Ж${f.fat.roundToInt()} У${f.carbs.roundToInt()} на 100 г" +
                                    if (f.composition.isNotBlank()) " · состав: ${f.composition.take(90)}" else "",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = {
                                vm.updateWork { w0 ->
                                    w0.copy(shopItems = w0.shopItems.map {
                                        if (it.id == look.id) it.copy(
                                            kcal = f.kcal, protein = f.protein, fat = f.fat, carbs = f.carbs,
                                            composition = f.composition,
                                        ) else it
                                    })
                                }
                                vm.message = "«${look.name}»: состав и КБЖУ заполнены"
                                lookupFor = null
                            }) { Text("Заполнить") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { lookupFor = null }) { Text("Закрыть") } },
            dismissButton = {
                TextButton(onClick = {
                    val u = android.net.Uri.parse("https://vkusvill.ru/search/?q=" + android.net.Uri.encode(look.name))
                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u)) }
                }) { Text("Открыть во ВкусВилл") }
            },
        )
    }
    if (newList) {
        var name by remember { mutableStateOf("") }
        var emoji by remember { mutableStateOf("🛒") }
        AlertDialog(
            onDismissRequest = { newList = false },
            title = { Text("Новый список") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("🛒", "💊", "🧴", "🎁", "🏠", "👕", "🐾", "🧒", "🔧", "🌱").forEach { e ->
                            FilterChip(selected = emoji == e, onClick = { emoji = e }, label = { Text(e) })
                        }
                    }
                    if (cur != null) TextButton(onClick = {
                        vm.updateWork { w0 -> w0.copy(shopLists = w0.shopLists.map { if (it.id == cur.id) it.copy(archived = true) else it }) }
                        newList = false
                    }) { Text("Удалить список «${cur.name}»", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                val l = ShopList(newId(), name.trim(), emoji, homeId = vm.homeScope)
                    vm.updateWork { it.copy(shopLists = it.shopLists + l) }
                    sel = l.id
                    newList = false
                }) { Text("Создать") }
            },
            dismissButton = { TextButton(onClick = { newList = false }) { Text("Отмена") } },
        )
    }
}

// ======================= ЦЕЛИ =======================

@Composable
fun GoalsTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    var year by rememberSaveable { mutableStateOf(vm.today.year) }
    var edit by remember { mutableStateOf<LifeGoal?>(null) }
    var review by remember { mutableStateOf(false) }
    val goals = vm.work.lifeGoals.filter { it.year == year }
    ModuleScaffold("Цели", snackbar, fab = "Цель" to { edit = LifeGoal(newId(), "", year = year) }) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { year-- }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_l), null) }
                Text("$year", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(onClick = { year++ }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_r), null) }
            }
        }
        item(key = "goals_cal") { CalendarExportCard(vm, app.calstats.CalendarExport.Source.GOALS) }
        if (goals.isNotEmpty()) {
            item {
                val avg = goals.map { it.progressIn(vm.work, vm.today) }.average().toFloat()
                Flat {
                    Column(Modifier.fillMaxWidth().padding(18.dp)) {
                        Text("Прогресс года", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${(avg * 100).toInt()}%", style = MaterialTheme.typography.displaySmall)
                        Text("Выполнено целей: ${goals.count { it.done }} из ${goals.size}", style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(8.dp))
                        Bar(avg, moduleColor(Tab.GOALS))
                    }
                }
            }
            item {
                val ym = vm.today.toString().take(7)
                val done = goals.count { ym in it.reviews }
                Flat(onClick = { review = true }) {
                    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("📝 Разбор месяца", style = MaterialTheme.typography.titleSmall)
                            Hint(if (done == goals.count { !it.done }) "Готово за ${Fmt.monthName(vm.today.monthValue).lowercase()}" else "5 минут: что сделано по каждой цели и какой следующий шаг")
                        }
                        Text("$done/${goals.count { !it.done }}", style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
        } else {
            item { Hint("Поставьте 3–7 целей на год по разным сферам: здоровье, финансы, семья, карьера. Разбейте каждую на шаги — прогресс посчитается сам.") }
        }
        goals.groupBy { it.area }.forEach { (area, list) ->
            item { Text((GOAL_AREAS.firstOrNull { it.first == area }?.second ?: "🎯") + " " + area, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp)) }
            items(list, key = { it.id }) { g ->
                Flat(onClick = { edit = g }) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${g.emoji} ${g.title}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f),
                                textDecoration = if (g.done) TextDecoration.LineThrough else null)
                            Text("${(g.progressIn(vm.work, vm.today) * 100).toInt()}%", style = MaterialTheme.typography.labelLarge)
                        }
                        Bar(g.progressIn(vm.work, vm.today), moduleColor(Tab.GOALS))
                        app.calstats.work.GoalAuto.progress(g, vm.work, vm.today)?.let {
                            Text("🔗 " + it.label + if (it.value >= 1f && !g.done) " · 🎉 цель достигнута!" else "",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        g.steps.forEach { s ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    vm.updateWork { w -> w.copy(lifeGoals = w.lifeGoals.map { x -> if (x.id == g.id) x.copy(steps = x.steps.map { if (it.id == s.id) it.copy(done = !it.done) else it }) else x }) }
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(if (s.done) "☑" else "☐", fontSize = 18.sp)
                                Spacer(Modifier.width(8.dp))
                                Text(s.title, style = MaterialTheme.typography.bodyMedium, textDecoration = if (s.done) TextDecoration.LineThrough else null)
                            }
                        }
                        g.deadline?.let { Text("до ${Fmt.date(LocalDate.parse(it))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
    }
    if (review) {
        val ym = vm.today.toString().take(7)
        val active = goals.filter { !it.done }
        val texts = remember { androidx.compose.runtime.mutableStateMapOf<String, String>().apply { active.forEach { put(it.id, it.reviews[ym].orEmpty()) } } }
        AlertDialog(
            onDismissRequest = { review = false },
            title = { Text("Разбор: ${Fmt.monthName(vm.today.monthValue).lowercase()}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    active.forEach { g ->
                        Text("${g.emoji} ${g.title} · ${(g.progressIn(vm.work, vm.today) * 100).toInt()}%", style = MaterialTheme.typography.titleSmall)
                        g.reviews.entries.filter { it.key != ym }.maxByOrNull { it.key }?.let { Hint("Прошлый раз: ${it.value}") }
                        OutlinedTextField(texts[g.id].orEmpty(), { texts[g.id] = it }, Modifier.fillMaxWidth(), placeholder = { Text("Что сделал · что дальше") },
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                        TextButton(onClick = { vm.push(app.calstats.Screen.Edit(presetDate = vm.today.plusDays(1), presetTitle = "🎯 ${g.title}")) }) { Text("📅 Запланировать время на цель") }
                    }
                }
            },
            confirmButton = { TextButton(onClick = {
                vm.updateWork { w -> w.copy(lifeGoals = w.lifeGoals.map { g -> texts[g.id]?.takeIf { it.isNotBlank() }?.let { g.copy(reviews = g.reviews + (ym to it.trim())) } ?: g }) }
                review = false; vm.message = "Разбор сохранён"
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { review = false }) { Text("Отмена") } },
        )
    }
    edit?.let { g -> GoalDialog(vm, g) { edit = null } }
}

@Composable
internal fun Bar(f: Float, c: Color) {
    Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(c.copy(alpha = 0.16f))) {
        Box(Modifier.fillMaxWidth(f.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(c))
    }
}

@Composable
private fun GoalDialog(vm: MainViewModel, g: LifeGoal, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exists = vm.work.lifeGoals.any { it.id == g.id }
    var title by remember { mutableStateOf(g.title) }
    var area by remember { mutableStateOf(g.area) }
    var why by remember { mutableStateOf(g.why) }
    var steps by remember { mutableStateOf(g.steps) }
    var step by remember { mutableStateOf("") }
    var deadline by remember { mutableStateOf(g.deadline?.let { LocalDate.parse(it) }) }
    var done by remember { mutableStateOf(g.done) }
    var link by remember { mutableStateOf(g.link) }
    var target by remember { mutableStateOf(g.target?.let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() } ?: "") }
    var linkMenu by remember { mutableStateOf(false) }
    val options = remember(vm.work) { app.calstats.work.GoalAuto.options(vm.work) }
    val opt = options.firstOrNull { it.link == link }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Цель" else "Новая цель") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("Цель") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GOAL_AREAS.forEach { (a, e) -> FilterChip(selected = area == a, onClick = { area = a }, label = { Text("$e $a") }) }
                }
                OutlinedTextField(why, { why = it }, label = { Text("Зачем мне это") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Text("Прогресс из данных", style = MaterialTheme.typography.labelLarge)
                Box {
                    OutlinedButton(onClick = { linkMenu = true }) { Text(opt?.title ?: "🔗 Не привязана — считать по шагам", maxLines = 1) }
                    DropdownMenu(linkMenu, { linkMenu = false }) {
                        DropdownMenuItem(text = { Text("Не привязывать — по шагам") }, onClick = { link = null; linkMenu = false })
                        options.forEach { o -> DropdownMenuItem(text = { Text(o.title) }, onClick = { link = o.link; linkMenu = false }) }
                    }
                }
                opt?.needsTarget?.let { hint ->
                    OutlinedTextField(target, { target = it.filter { c -> c.isDigit() || c == '.' || c == ',' } }, label = { Text(hint) }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal))
                }
                Text("Шаги", style = MaterialTheme.typography.labelLarge)
                steps.forEach { s ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("• ${s.title}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { steps = steps - s }) { Text("✕") }
                    }
                }
                OutlinedTextField(
                    step, { step = it }, label = { Text("+ шаг") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (step.isNotBlank()) { steps = steps + GoalStep(newId(), step.trim()); step = "" } }),
                    trailingIcon = { if (step.isNotBlank()) IconButton(onClick = { steps = steps + GoalStep(newId(), step.trim()); step = "" }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), null) } },
                )
                OutlinedButton(onClick = { pickDate(ctx, deadline ?: LocalDate.of(g.year, 12, 31)) { deadline = it } }) { Text(deadline?.let { "Срок: ${Fmt.date(it)}" } ?: "Срок") }
                if (exists) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(done, { done = it }); Text("Цель достигнута") }
                    TextButton(onClick = { vm.updateWork { w -> w.copy(lifeGoals = w.lifeGoals.filter { it.id != g.id }) }; onDismiss() }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = title.isNotBlank(), onClick = {
                val ng = g.copy(title = title.trim(), area = area, why = why.trim(), emoji = GOAL_AREAS.firstOrNull { it.first == area }?.second ?: "🎯",
                    steps = steps + listOfNotNull(step.takeIf { it.isNotBlank() }?.let { GoalStep(newId(), it.trim()) }), deadline = deadline?.toString(), done = done,
                    link = link, target = if (opt?.needsTarget != null) target.replace(',', '.').toDoubleOrNull() else null,
                    start = if (link == g.link && g.start != null) g.start else link?.let { app.calstats.work.GoalAuto.startValue(it, vm.work, vm.today) })
                vm.updateWork { w -> w.copy(lifeGoals = if (exists) w.lifeGoals.map { if (it.id == g.id) ng else it } else w.lifeGoals + ng) }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

// ======================= ДНЕВНИК =======================

@Composable
fun JournalTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    var day by rememberSaveable { mutableStateOf(vm.today.toString()) }
    val d = LocalDate.parse(day)
    val e = vm.work.journal.firstOrNull { it.date == day }
    var text by remember(day, e?.updated) { mutableStateOf(e?.text.orEmpty()) }
    var g by remember(day, e?.updated) { mutableStateOf((e?.gratitude.orEmpty() + listOf("", "", "")).take(3)) }
    var best by remember(day, e?.updated) { mutableStateOf(e?.best.orEmpty()) }
    val changed = text != e?.text.orEmpty() || g.filter { it.isNotBlank() } != e?.gratitude.orEmpty() || best != e?.best.orEmpty()
    var promptShift by remember(day) { mutableStateOf(0) }
    fun save() = vm.updateWork { w ->
        val old = w.journal.firstOrNull { it.date == day }
        val ne = JournalEntry(day, text.trim(), g.map { it.trim() }.filter { it.isNotEmpty() }, best.trim(), photos = old?.photos.orEmpty(), tags = old?.tags.orEmpty())
        w.copy(journal = w.journal.filter { it.date != day } + ne)
    }
    fun updEntry(f: (JournalEntry) -> JournalEntry) = vm.updateWork { w ->
        val old = w.journal.firstOrNull { it.date == day } ?: JournalEntry(day)
        w.copy(journal = w.journal.filter { it.date != day } + f(old).copy(updated = System.currentTimeMillis()))
    }
    val pickPhoto = rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(5)) { uris ->
        val names = uris.mapNotNull { u -> runCatching {
            val dir = java.io.File(ctx.filesDir, "journal").apply { mkdirs() }
            val f = java.io.File(dir, "$day-${newId()}.jpg")
            val o = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            ctx.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it, null, o) }
            var s = 1; while (maxOf(o.outWidth, o.outHeight) / s > 1600) s *= 2
            val bmp = ctx.contentResolver.openInputStream(u)?.use { android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = s }) } ?: return@runCatching null
            val bytes = java.io.ByteArrayOutputStream().also { bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
            AtRestFiles.writeBytes(ctx, f, bytes)
            "journal/" + f.name
        }.getOrNull() }
        if (names.isNotEmpty()) { if (changed) save(); updEntry { it.copy(photos = it.photos + names) } }
    }
    val streak = Journal.streak(vm.work.journal, vm.today)
    ModuleScaffold("Дневник", snackbar) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { if (changed) save(); day = d.minusDays(1).toString() }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_l), null) }
                Text(
                    "📅 " + Fmt.dayTitle(d, vm.today),
                    Modifier.weight(1f).clickable { pickDate(ctx, d) { if (changed) save(); day = it.toString() } },
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
                IconButton(onClick = { if (changed) save(); day = d.plusDays(1).toString() }, enabled = d < vm.today) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_r), null) }
            }
        }
        if (streak > 0) item { Hint("✍ Записи $streak ${Fmt.plural(streak.toLong(), "день", "дня", "дней")} подряд") }
        item {
            Flat {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(Journal.PROMPTS[(d.dayOfYear + promptShift) % Journal.PROMPTS.size], Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, color = moduleColor(Tab.JOURNAL))
                        TextButton(onClick = { promptShift++ }) { Text("🎲") }
                    }
                    OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 5, placeholder = { Text("Что было сегодня…") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                }
            }
        }
        item {
            Flat {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("🙏 Три благодарности", style = MaterialTheme.typography.titleSmall)
                    g.forEachIndexed { i, s ->
                        OutlinedTextField(s, { v -> g = g.toMutableList().also { it[i] = v } }, Modifier.fillMaxWidth(), singleLine = true,
                            placeholder = { Text("${i + 1}.") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                    }
                    Text("✨ Лучший момент дня", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                    OutlinedTextField(best, { best = it }, Modifier.fillMaxWidth(), singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                }
            }
        }
        // Метки и фото дня
        item {
            Flat {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Метки дня", style = MaterialTheme.typography.titleSmall)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (Journal.TAGS + vm.work.journal.flatMap { it.tags }).distinct().forEach { t ->
                            val on = t in e?.tags.orEmpty()
                            FilterChip(on, { if (changed) save(); updEntry { x -> x.copy(tags = if (on) x.tags - t else x.tags + t) } }, label = { Text(t) })
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("📷 Фото дня", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        TextButton(onClick = { pickPhoto.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("+ фото") }
                    }
                    if (e?.photos.orEmpty().isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        e!!.photos.forEach { p -> JournalPhoto(p, Modifier.size(110.dp).clip(RoundedCornerShape(12.dp))) { updEntry { x -> x.copy(photos = x.photos - p) }; AtRestFiles.delete(ctx, java.io.File(ctx.filesDir, p)) } }
                    }
                }
            }
        }
        if (changed) item { Button(onClick = { save(); vm.message = "Сохранено" }, modifier = Modifier.fillMaxWidth()) { Text("Сохранить") } }
        // Год назад и месяц назад в этот день
        listOf(1L to "Год назад", 0L to "Месяц назад").forEach { (yrs, label) ->
            val ago = if (yrs == 1L) d.minusYears(1) else d.minusMonths(1)
            vm.work.journal.firstOrNull { it.date == ago.toString() && (it.text.isNotBlank() || it.best.isNotBlank() || it.photos.isNotEmpty()) }?.let { old ->
                item(key = "ago$label") {
                    Flat(onClick = { if (changed) save(); day = old.date }) {
                        Column(Modifier.fillMaxWidth().padding(14.dp)) {
                            Text("🕰 $label · ${Fmt.date(ago)}", style = MaterialTheme.typography.labelLarge, color = moduleColor(Tab.JOURNAL))
                            Text(old.best.ifBlank { old.text }, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        }
        val past = vm.work.journal.filter { it.date != day && (it.text.isNotBlank() || it.gratitude.isNotEmpty()) }.sortedByDescending { it.date }.take(20)
        if (past.isNotEmpty()) item { Text("Прошлые записи", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp)) }
        items(past, key = { it.date }) { p ->
            Flat(onClick = { if (changed) save(); day = p.date }) {
                Column(Modifier.fillMaxWidth().padding(14.dp)) {
                    Text(Fmt.dayTitle(LocalDate.parse(p.date), vm.today) + (if (p.tags.isNotEmpty()) " · " + p.tags.joinToString(", ") else "") + if (p.photos.isNotEmpty()) " · 📷${p.photos.size}" else "",
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(p.text.ifBlank { "🙏 " + p.gratitude.joinToString(", ") }, maxLines = 3, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

// ======================= АВТО =======================

private fun groupDigits(value: String): String =
    value.filter(Char::isDigit).reversed().chunked(3).joinToString(" ").reversed()

private val RU_PLATE_REGEX = Regex("^[АВЕКМНОРСТУХ]\\d{3}[АВЕКМНОРСТУХ]{2}\\d{2,3}$")

@Composable
fun CarTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    var sel by rememberSaveable { mutableStateOf<String?>(null) }
    val car = w.cars.firstOrNull { it.id == sel } ?: w.cars.firstOrNull()
    var carDialog by remember { mutableStateOf<Car?>(null) }
    var photoDialog by remember { mutableStateOf(false) }
    var namesDialog by remember { mutableStateOf(false) }
    var event by remember { mutableStateOf<CarEvent?>(null) }
    ModuleScaffold("Авто", snackbar, fab = if (car != null) "Запись" to { event = CarEvent(newId(), car.id, CarEventType.FUEL, vm.today.toString(), km = CarMath.lastKm(w.carEvents, car.id)) } else null) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                w.cars.forEach { c -> FilterChip(selected = car?.id == c.id, onClick = { sel = c.id }, label = { Text("🚗 ${c.name}") }) }
                FilterChip(selected = false, onClick = { carDialog = Car(newId(), "") }, label = { Text("+ машина") })
                TextButton(onClick = { namesDialog = true }) { Text("⚙ Названия") }
            }
        }
        item(key = "car_cal") { CalendarExportCard(vm, app.calstats.CalendarExport.Source.CAR) }
        if (car == null) {
            item { Hint("Добавьте машину: приложение будет считать расход топлива, траты в месяц и напомнит о ТО по пробегу или дате.") }
            return@ModuleScaffold
        }
        val ev = w.carEvents.filter { it.carId == car.id }.sortedByDescending { it.date }
        item {
            Flat(onClick = { carDialog = car }) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (car.photo.isNotBlank()) {
                        CarPhoto(car.photo, Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            car.name + if (car.fuel.isNotBlank()) " · ${car.fuel}" else "",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { photoDialog = true }) { Text(if (car.photo.isBlank()) "📷 Фото" else "Изменить фото") }
                    }
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text("Пробег", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(CarMath.currentKm(car, w.carEvents, vm.today)?.let { "%,d км".format(it).replace(',', ' ') } ?: "—", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("Расход", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(CarMath.consumption(w.carEvents, car.id)?.let { "%.1f л/100".format(it) } ?: "—", style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                        }
                        Column(Modifier.weight(1f)) {
                            Text("За месяц", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(SplitMath.money(CarMath.monthCost(w.carEvents, car.id, YearMonth.from(vm.today))), style = MaterialTheme.typography.titleMedium, maxLines = 1, softWrap = false)
                        }
                    }
                    val boughtDate = car.bought?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                    if (boughtDate != null && !boughtDate.isAfter(vm.today)) {
                        val days = java.time.temporal.ChronoUnit.DAYS.between(boughtDate, vm.today)
                        val p = java.time.Period.between(boughtDate, vm.today)
                        Text("Куплена ${Fmt.date(boughtDate)} · срок владения: $days дн. (${p.years} г ${p.months} мес ${p.days} дн.)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val kmNow = CarMath.currentKm(car, w.carEvents, vm.today) ?: 0
                    val carTips = listOfNotNull(
                        when (car.fuel) {
                            "Дизель" -> "Дизель: следите за фильтром и свечами накала"
                            "Электро" -> "Электро: проверьте состояние шин и тормозной жидкости"
                            "Гибрид" -> "Гибрид: обслуживайте и ДВС, и высоковольтную батарею"
                            else -> null
                        },
                        if (kmNow >= 100_000) "Пробег больше 100 000 км — проверьте ремень/цепь ГРМ, подвеску и тормоза" else null,
                        if (kmNow >= 60_000 && kmNow < 100_000) "После 60 000 км проверьте жидкость АКПП и состояние тормозных дисков" else null,
                    )
                    if (carTips.isNotEmpty()) Text("💡 " + carTips.joinToString("; "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    CarMath.nextService(car, w.carEvents, vm.today)?.let { n ->
                        val warn = (n.kmLeft ?: Int.MAX_VALUE) < 1000 || (n.daysLeft ?: Long.MAX_VALUE) < 30
                        Text(
                            "🔧 Следующее ТО: " + listOfNotNull(n.km?.let { "на ${it} км" + (n.kmLeft?.let { l -> " (осталось $l)" } ?: "") }, n.date?.let { "до ${Fmt.date(it)}" }).joinToString(" или "),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    } ?: Hint("Запишите последнее ТО — напомню о следующем.")
                    car.osagoUntil?.let { LocalDate.parse(it) }?.let { d ->
                        val left = java.time.temporal.ChronoUnit.DAYS.between(vm.today, d)
                        Text("🛡 ОСАГО до ${Fmt.date(d)}" + if (left in 0..30) " — осталось $left дн." else if (left < 0) " — просрочено!" else "",
                            style = MaterialTheme.typography.bodySmall, color = if (left <= 30) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                    car.kaskoUntil?.let { LocalDate.parse(it) }?.let { d -> Text("🛡 КАСКО до ${Fmt.date(d)}", style = MaterialTheme.typography.bodySmall) }
                    app.calstats.work.CarHints.tires(w.carEvents, car.id, vm.today)?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = moduleColor(Tab.CAR)) }
                    w.carEvents.filter { it.carId == car.id && it.type == CarEventType.FINE && it.unpaid }.forEach { f ->
                        val until = app.calstats.work.CarHints.discountUntil(f)
                        val left = java.time.temporal.ChronoUnit.DAYS.between(vm.today, until)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("🚓 Штраф ${SplitMath.money(f.cost)}" + if (left >= 0) " — со скидкой 50% (${SplitMath.money(f.cost / 2)}) до ${Fmt.dateNoYear(until)}" else " — не оплачен",
                                Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            TextButton(onClick = { vm.updateWork { w0 -> w0.copy(carEvents = w0.carEvents.map { if (it.id == f.id) it.copy(unpaid = false) else it }) } }) { Text("Оплачен") }
                        }
                    }
                    val st = app.calstats.work.CarHints.stations(w.carEvents, car.id)
                    if (st.size >= 2) Text("⛽ Дешевле всего: " + st.take(3).joinToString { "${it.first} ${"%.2f".format(it.second).replace('.', ',')} ₽/л" },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val carSpent = ev.sumOf { it.cost }
                    val ownership = car.price + carSpent
                    if (ownership > 0) {
                        Text(
                            "Стоимость владения: ${SplitMath.money(ownership)}" +
                                (if (car.price > 0) " (покупка ${SplitMath.money(car.price)}" + (if (carSpent > 0) " + расходы ${SplitMath.money(carSpent)}" else "") + ")" else " (расходы: топливо, ТО, страховка, штрафы)"),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        item(key = "car_ai") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(enabled = vm.carAiBusyId != car.id, onClick = { vm.askCarAdvice(car.id) }, modifier = Modifier.fillMaxWidth()) {
                    Text(if (vm.carAiBusyId == car.id) "ИИ анализирует…" else "✨ Спросить ИИ о машине")
                }
                vm.carAiError?.let { Text("ИИ: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                vm.carAiAdvice[car.id]?.let { answer ->
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Совет ИИ", style = MaterialTheme.typography.titleSmall)
                            Text(answer, style = MaterialTheme.typography.bodySmall)
                            Text("Рекомендации ориентировочные: сверяйтесь с сервисной книжкой и очным осмотром.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item(key = "car_scheme") { CarServiceCard(vm, car) }
        items(ev, key = { it.id }) { e ->
            Flat(onClick = { event = e }) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    CatGlyph(carEventIcon(w, e), e.type.emoji)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(carEventTitle(w, e) + (e.liters?.let { " · %.1f л".format(it) } ?: "") + if (e.note.isNotBlank()) " · ${e.note}" else "", style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(Fmt.date(LocalDate.parse(e.date)) + (e.km?.let { " · ${groupDigits(it.toString())} км" } ?: ""), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (e.cost > 0) Text(SplitMath.money(e.cost), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
    carDialog?.let { c ->
        val makes = app.calstats.work.CarCatalog.makes
        val startBrand = c.brand.ifBlank { makes.keys.firstOrNull { c.name.startsWith(it, ignoreCase = true) } ?: makes.keys.first() }
        var brand by remember { mutableStateOf(startBrand) }
        var model by remember { mutableStateOf(c.model.ifBlank { makes[startBrand]?.firstOrNull { c.name.contains(it, ignoreCase = true) } ?: makes[startBrand]?.firstOrNull().orEmpty() }) }
        var name by remember { mutableStateOf(c.name) }
        var plate by remember { mutableStateOf(c.plate) }
        var fuel by remember { mutableStateOf(c.fuel.ifBlank { "Бензин" }) }
        var startKm by remember { mutableStateOf(CarMath.currentKm(c, w.carEvents, vm.today)?.takeIf { it > 0 }?.let { groupDigits(it.toString()) }.orEmpty()) }
        var km by remember { mutableStateOf(c.serviceKm.toString()) }
        var months by remember { mutableStateOf(c.serviceMonths.toString()) }
        var osago by remember { mutableStateOf(c.osagoUntil?.let { LocalDate.parse(it) }) }
        var kasko by remember { mutableStateOf(c.kaskoUntil?.let { LocalDate.parse(it) }) }
        var price by remember { mutableStateOf(if (c.price > 0) groupDigits((c.price / 100).toString()) else "") }
        var bought by remember { mutableStateOf(c.bought?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
        val cctx = LocalContext.current
        val exists = w.cars.any { it.id == c.id }
        val plateNorm = plate.trim().uppercase().replace(" ", "")
        val plateOk = plateNorm.isBlank() || RU_PLATE_REGEX.matches(plateNorm)
        AlertDialog(
            onDismissRequest = { carDialog = null },
            title = { Text(if (exists) "Машина" else "Новая машина") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DropdownTabs(makes.keys.map { it to it }, brand, Modifier.weight(1f)) { b ->
                            brand = b
                            model = makes[b]?.firstOrNull().orEmpty()
                            name = "$b $model".trim()
                        }
                        DropdownTabs((makes[brand] ?: emptyList()).map { it to it }, model, Modifier.weight(1f)) {
                            model = it
                            name = "$brand $it".trim()
                        }
                    }
                    OutlinedTextField(name, { name = it }, label = { Text("Название в списке (необязательно)") }, singleLine = true)
                    OutlinedTextField(plate, { plate = it.uppercase() }, label = { Text("Госномер: А123ВС77") }, singleLine = true, isError = !plateOk)
                    if (!plateOk) Text("Госномер по ГОСТ: буква, 3 цифры, 2 буквы, регион 2–3 цифры. Например, А123ВС77.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("Бензин", "Дизель", "Гибрид", "Электро").forEach { f -> FilterChip(fuel == f, { fuel = f }, label = { Text(f) }) }
                    }
                    OutlinedTextField(startKm, { startKm = groupDigits(it) }, label = { Text("Пробег сейчас, км") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(price, { price = groupDigits(it) }, Modifier.weight(1f), label = { Text("Цена покупки, ₽") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedButton(onClick = { pickDate(cctx, bought ?: vm.today) { bought = it } }) { Text(bought?.let { "Куплена " + Fmt.date(it) } ?: "Дата покупки") }
                    }
                    bought?.takeIf { !it.isAfter(vm.today) }?.let { bd ->
                        val p = java.time.Period.between(bd, vm.today)
                        Text("Срок владения: ${java.time.temporal.ChronoUnit.DAYS.between(bd, vm.today)} дн. · ${p.years} г ${p.months} мес ${p.days} дн.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text("ТО каждые", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(km, { km = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("км") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        OutlinedTextField(months, { months = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("месяцев") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { pickDate(cctx, osago ?: vm.today.plusYears(1)) { osago = it } }) { Text("ОСАГО " + (osago?.let { "до " + Fmt.dateNoYear(it) } ?: "—")) }
                        OutlinedButton(onClick = { pickDate(cctx, kasko ?: vm.today.plusYears(1)) { kasko = it } }) { Text("КАСКО " + (kasko?.let { "до " + Fmt.dateNoYear(it) } ?: "—")) }
                    }
                    if (exists) TextButton(onClick = { vm.updateWork { w0 -> w0.copy(cars = w0.cars.filter { it.id != c.id }, carEvents = w0.carEvents.filter { it.carId != c.id }) }; carDialog = null }) {
                        Text("Удалить машину и записи", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = plateOk && (name.isNotBlank() || "$brand $model".isNotBlank()), onClick = {
                    val nc = c.copy(name = name.trim().ifBlank { "$brand $model".trim() }, brand = brand, model = model,
                        plate = plateNorm, fuel = fuel,
                        startKm = startKm.filter(Char::isDigit).toIntOrNull() ?: 0,
                        serviceKm = km.toIntOrNull() ?: 10_000, serviceMonths = months.toIntOrNull() ?: 12,
                        osagoUntil = osago?.toString(), kaskoUntil = kasko?.toString(),
                        price = (price.filter(Char::isDigit).toLongOrNull() ?: 0L) * 100, bought = bought?.toString())
                    vm.updateWork { w0 -> w0.copy(cars = if (exists) w0.cars.map { if (it.id == c.id) nc else it } else w0.cars + nc) }
                    sel = nc.id
                    carDialog = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { carDialog = null }) { Text("Отмена") } },
        )
    }
    if (photoDialog) {
        w.cars.firstOrNull { it.id == car?.id }?.let { c -> CarPhotoDialog(vm, c) { photoDialog = false } }
    }
    if (namesDialog) CarEventNamesDialog(vm) { namesDialog = false }
    event?.let { e ->
        val ctx = LocalContext.current
        val exists = w.carEvents.any { it.id == e.id }
        var type by remember { mutableStateOf(e.type) }
        var customTypeId by remember { mutableStateOf(e.customTypeId) }
        var date by remember { mutableStateOf(LocalDate.parse(e.date)) }
        var km by remember { mutableStateOf(e.km?.toString().orEmpty()) }
        var cost by remember { mutableStateOf(if (e.cost > 0) (e.cost / 100).toString() else "") }
        var liters by remember { mutableStateOf(e.liters?.toString().orEmpty()) }
        var note by remember { mutableStateOf(e.note) }
        var toFinance by remember { mutableStateOf(!exists) }
        var unpaid by remember { mutableStateOf(e.unpaid) }
        val needsKm = type in setOf(CarEventType.SERVICE, CarEventType.REPAIR, CarEventType.TIRES, CarEventType.FUEL)
        AlertDialog(
            onDismissRequest = { event = null },
            title = { Text(if (exists) "Запись" else "Новая запись") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val carOptions = w.carEventTypeList().map { Triple("b:${it.name}", carEventTitle(w, it), carEventIcon(w, it)) } +
                        w.carCustomTypes.map { Triple("c:${it.id}", it.name, it.icon) }
                    val selectedCarKey = if (customTypeId.isNotBlank()) "c:$customTypeId" else "b:${type.name}"
                    val selectedCar = carOptions.firstOrNull { it.first == selectedCarKey }
                    CompactDropdown(
                        label = "Категория", selectedText = selectedCar?.second ?: "Выберите категорию",
                        items = carOptions, itemLabel = { it.second },
                        onPick = { opt ->
                            val key = opt.first
                            if (key.startsWith("c:")) { type = CarEventType.OTHER; customTypeId = key.removePrefix("c:") }
                            else { type = CarEventType.valueOf(key.removePrefix("b:")); customTypeId = "" }
                        },
                        leading = { CatGlyph(selectedCar?.third ?: "x_tag", "x_tag") },
                        itemLeading = { CatGlyph(it.third, "x_tag") },
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(cost, { cost = it }, Modifier.weight(1f), label = { Text("Сумма, ₽") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        if (needsKm) OutlinedTextField(km, { km = it.filter(Char::isDigit) }, Modifier.weight(1f), label = { Text("Пробег, км") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    if (type == CarEventType.FUEL) OutlinedTextField(liters, { liters = it }, label = { Text("Литров") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(note, { note = it }, label = { Text(if (type == CarEventType.FUEL) "АЗС (Лукойл, Газпром…)" else "Комментарий") }, singleLine = true)
                    if (type == CarEventType.FINE) Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(unpaid, { unpaid = it }); Text("Ещё не оплачен — напомнить о скидке 50%") }
                    OutlinedButton(onClick = { pickDate(ctx, date) { date = it } }) { Text(Fmt.date(date)) }
                    if (!exists && vm.isEnabled(Tab.FINANCE)) Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(toFinance, { toFinance = it }); Text("Записать расход в «Финансы»") }
                    if (exists) TextButton(onClick = { vm.updateWork { w0 -> w0.copy(carEvents = w0.carEvents.filter { it.id != e.id }) }; event = null }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ne = e.copy(type = type, customTypeId = customTypeId, date = date.toString(), km = if (needsKm) km.toIntOrNull() else null, cost = BankImport.parseAmount(cost) ?: 0,
                        liters = liters.replace(',', '.').toDoubleOrNull(), note = note.trim(), unpaid = type == CarEventType.FINE && unpaid)
                    vm.updateWork { w0 ->
                        var out = w0.copy(carEvents = if (exists) w0.carEvents.map { if (it.id == e.id) ne else it } else w0.carEvents + ne)
                        if (toFinance && !exists && ne.cost > 0) {
                            val acc = out.accounts.firstOrNull { !it.archived }
                            val cat = out.finCategories.firstOrNull { !it.income && (it.name.contains("Транспорт") || it.name.contains("Авто")) }
                            if (acc != null) out = out.copy(transactions = out.transactions + app.calstats.work.Transaction(newId(), app.calstats.work.TxType.EXPENSE, ne.cost, acc.id,
                                categoryId = cat?.id, date = ne.date, note = "${type.title}" + (ne.note.takeIf { it.isNotBlank() }?.let { ": $it" } ?: ""), source = "Авто"))
                        }
                        out
                    }
                    event = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { event = null }) { Text("Отмена") } },
        )
    }
}

// ======================= ДОМ =======================

@Composable
fun HomeUtilTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    if (vm.homeScope.isBlank()) {
        HomeOverview(vm, snackbar)
        return
    }
    var reading by remember { mutableStateOf<Meter?>(null) }
    var addMeter by remember { mutableStateOf(false) }
    var addHome by remember { mutableStateOf(false) }
    var editHome by remember { mutableStateOf<Home?>(null) }

    LaunchedEffect(w.homes, w.meters) {
        val fixed = Homes.ensureDefaults(w)
        if (fixed != w) vm.updateWork { Homes.ensureDefaults(it) }
    }
    LaunchedEffect(vm.quickMeterId, w.meters) {
        val id = vm.quickMeterId ?: return@LaunchedEffect
        reading = w.meters.firstOrNull { it.id == id }
        vm.quickMeterId = null
    }

    val homes = w.homes
    val selectedHomeId = homes.firstOrNull { it.id == vm.homeScope }?.id.orEmpty()
    val currentHome = homes.firstOrNull { it.id == selectedHomeId }
    val targetHomeId = selectedHomeId.ifBlank { homes.firstOrNull()?.id.orEmpty() }
    val targetHomeName = homes.firstOrNull { it.id == targetHomeId }?.name ?: "дом"
    val visibleMeters = if (selectedHomeId.isBlank()) w.meters else w.meters.filter { it.homeId == selectedHomeId }
    val homeIndex = homes.mapIndexed { i, h -> h.id to i }.toMap()
    val sortedMeters = visibleMeters.sortedWith(
        compareBy({ homeIndex[it.homeId] ?: Int.MAX_VALUE }, { it.name.lowercase() }),
    )

    ModuleScaffold("Объекты и счётчики", snackbar, fab = "Счётчик" to {
        if (homes.isEmpty()) addHome = true else addMeter = true
    }) {
        item {
            Hint("Дома, квартиры, дачи и другие объекты. Счётчики и остальные домашние разделы привязаны к объекту. Расход считается между последними показаниями.")
        }
        item(key = "home_stats") {
            fun m(homeId: String) = selectedHomeId.isBlank() || homeId == selectedHomeId
            Flat {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(if (selectedHomeId.isBlank()) "Обзор по всем объектам" else "Обзор: ${currentHome?.name ?: ""}", style = MaterialTheme.typography.titleSmall)
                    if (selectedHomeId.isBlank()) {
                        val counts = homes.map { h ->
                            h to (w.meters.count { it.homeId == h.id } + w.property.count { it.homeId == h.id } +
                                w.plants.count { it.homeId == h.id } + w.chores.count { it.homeId == h.id } +
                                w.pets.count { it.homeId == h.id } + w.stock.count { it.homeId == h.id } + w.shopLists.count { it.homeId == h.id })
                        }
                        val maxN = counts.maxOfOrNull { it.second }?.coerceAtLeast(1) ?: 1
                        Row(
                            Modifier.fillMaxWidth().height(96.dp).padding(vertical = 4.dp),
                            verticalAlignment = Alignment.Bottom,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            counts.forEach { (h, n) ->
                                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                    Text(n.toString(), style = MaterialTheme.typography.labelSmall)
                                    Box(Modifier.width(22.dp).height((12 + 46 * n / maxN).dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(4.dp)))
                                    Text(h.name, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                }
                            }
                        }
                        counts.forEach { (h, n) ->
                            Text("${homeKindEmoji(h.kind)} ${h.kind} «${h.name}»${if (h.address.isNotBlank()) " · ${h.address}" else ""} — $n записей", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val stats = listOf(
                        "⚡ Счётчики" to w.meters.count { m(it.homeId) },
                        "📦 Имущество" to w.property.count { m(it.homeId) },
                        "🌿 Растения" to w.plants.count { m(it.homeId) },
                        "🧹 Дела" to w.chores.count { m(it.homeId) },
                        "🐾 Питомцы" to w.pets.count { m(it.homeId) },
                        "🥫 Запасы" to w.stock.count { m(it.homeId) },
                        "🛒 Покупки" to w.shopLists.count { m(it.homeId) },
                    )
                    Text(stats.joinToString(" · ") { "${it.first}: ${it.second}" }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                currentHome?.let { h ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${h.kind}: ${h.name}" + if (h.address.isNotBlank()) " · ${h.address}" else "", Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { editHome = h }) { Text("Изменить") }
                    }
                }
            }
        }
        if (w.meters.isEmpty()) {
            item {
                OutlinedButton(onClick = {
                    val home = targetHomeId.ifBlank { newId() }
                    vm.updateWork { ws ->
                        val hs = if (ws.homes.any { it.id == home }) ws.homes else ws.homes + Home(home, "Основное жильё")
                        ws.copy(
                            homes = hs,
                            meters = ws.meters + METER_TEMPLATES.take(3).map { m -> m.copy(id = newId(), homeId = home) },
                        )
                    }
                }, modifier = Modifier.fillMaxWidth()) {
                    Text("Добавить воду и электричество")
                }
            }
        }
        if (w.meters.isNotEmpty() && sortedMeters.isEmpty()) item {
            Text(
                "В этом доме пока нет счётчиков — добавьте счётчик кнопкой «Счётчик».",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(sortedMeters, key = { it.id }) { m ->
            val rs = w.meterReadings.filter { it.meterId == m.id }.sortedByDescending { it.date }
            val use = Meters.lastUse(w.meterReadings, m.id)
            Flat(onClick = { reading = m }) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (selectedHomeId.isBlank()) {
                        Text("🏠 " + Homes.name(w, m.homeId), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${m.emoji} ${m.name}", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(rs.firstOrNull()?.let { "%.2f".format(it.value).trimEnd('0').trimEnd(',', '.') + " ${m.unit}" } ?: "нет показаний", style = MaterialTheme.typography.labelLarge)
                    }
                    rs.firstOrNull()?.let { Text("Последнее: ${Fmt.date(LocalDate.parse(it.date))}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    use?.let {
                        Text(
                            "Расход: %.2f %s".format(it, m.unit) + if (m.tariff > 0) " · ${SplitMath.money((it * m.tariff).toLong())}" else "",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val thisMonth = rs.firstOrNull()?.let { YearMonth.from(LocalDate.parse(it.date)) == YearMonth.from(vm.today) } == true
                    if (!thisMonth && vm.today.dayOfMonth >= 15) Text("Пора передать показания за ${Fmt.monthName(vm.today.monthValue).lowercase()}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    m.verifyUntil?.let { LocalDate.parse(it) }?.let { d ->
                        val left = java.time.temporal.ChronoUnit.DAYS.between(vm.today, d)
                        Text("🔍 Поверка до ${Fmt.date(d)}" + if (left in 0..60) " — осталось $left дн." else if (left < 0) " — просрочена" else "",
                            style = MaterialTheme.typography.bodySmall, color = if (left <= 60) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
    reading?.let { m ->
        var v by remember(m.id) { mutableStateOf("") }
        var tariff by remember(m.id) { mutableStateOf(if (m.tariff > 0) (m.tariff / 100.0).toString() else "") }
        var serial by remember(m.id) { mutableStateOf(m.serial) }
        var verify by remember(m.id) { mutableStateOf(m.verifyUntil?.let { LocalDate.parse(it) }) }
        var homeId by remember(m.id) { mutableStateOf(m.homeId.ifBlank { homes.firstOrNull()?.id.orEmpty() }) }
        var more by remember(m.id) { mutableStateOf(false) }
        val mctx = LocalContext.current
        AlertDialog(
            onDismissRequest = { reading = null },
            title = { Text("${m.emoji} ${m.name}") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (homes.isNotEmpty()) {
                        Text("Дом или квартира", style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            homes.forEach { h ->
                                FilterChip(selected = homeId == h.id, onClick = { homeId = h.id }, label = { Text(h.name) })
                            }
                        }
                    }
                    OutlinedTextField(v, { v = it }, label = { Text("Показание, ${m.unit}") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    TextButton(onClick = { more = !more }) { Text(if (more) "Скрыть реквизиты" else "Тариф, номер и поверка") }
                    if (more) {
                        OutlinedTextField(tariff, { tariff = it }, label = { Text("Тариф, ₽ за ${m.unit}") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                        OutlinedTextField(serial, { serial = it }, label = { Text("Номер счётчика") }, singleLine = true)
                        OutlinedButton(onClick = { pickDate(mctx, verify ?: vm.today.plusYears(4)) { verify = it } }) { Text("Поверка до: " + (verify?.let { Fmt.date(it) } ?: "не указано")) }
                    }
                    w.meterReadings.filter { it.meterId == m.id }.sortedByDescending { it.date }.take(6).forEach { r ->
                        Text("${Fmt.date(LocalDate.parse(r.date))} — ${r.value}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { vm.updateWork { w0 -> w0.copy(meters = w0.meters.filter { it.id != m.id }, meterReadings = w0.meterReadings.filter { it.meterId != m.id }) }; reading = null }) {
                        Text("Удалить счётчик", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val value = v.replace(',', '.').toDoubleOrNull()
                    val t = BankImport.parseAmount(tariff) ?: 0
                    vm.updateWork { w0 ->
                        w0.copy(
                            meters = w0.meters.map {
                                if (it.id == m.id) it.copy(
                                    tariff = t, serial = serial.trim(), verifyUntil = verify?.toString(), homeId = homeId,
                                ) else it
                            },
                            meterReadings = if (value != null) w0.meterReadings.filter { !(it.meterId == m.id && it.date == vm.today.toString()) } + MeterReading(m.id, vm.today.toString(), value) else w0.meterReadings,
                        )
                    }
                    reading = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { reading = null }) { Text("Отмена") } },
        )
    }
    if (addMeter) {
        AlertDialog(
            onDismissRequest = { addMeter = false },
            title = { Text("Какой счётчик") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Дом: $targetHomeName", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    METER_TEMPLATES.forEach { t ->
                        Text("${t.emoji} ${t.name}", Modifier.fillMaxWidth().clickable {
                            vm.updateWork { ws ->
                                val home = targetHomeId.ifBlank { ws.homes.firstOrNull()?.id ?: newId() }
                                val hs = if (ws.homes.any { it.id == home }) ws.homes else ws.homes + Home(home, "Основное жильё")
                                ws.copy(homes = hs, meters = ws.meters + t.copy(id = newId(), homeId = home))
                            }
                            addMeter = false
                        }.padding(vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            },
            confirmButton = { TextButton(onClick = { addMeter = false }) { Text("Закрыть") } },
        )
    }
    if (addHome) HomeDialog(vm, null) { addHome = false }
    editHome?.let { h -> HomeDialog(vm, h) { editHome = null } }
}

@Composable
internal fun HomeDialog(vm: MainViewModel, home: Home?, onDismiss: () -> Unit) {
    val exists = home != null && vm.work.homes.any { it.id == home.id }
    var name by remember { mutableStateOf(home?.name ?: "") }
    var kind by remember { mutableStateOf(home?.kind ?: "Квартира") }
    var address by remember { mutableStateOf(home?.address ?: "") }
    val linkedCount = if (home != null) Homes.linked(vm.work, home.id) else 0
    val canDelete = exists && vm.work.homes.size > 1
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Объект: дом, квартира, дача" else "Новый объект") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название: квартира, дача, дом…") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                vm.work.homeKindList().forEach { k -> FilterChip(kind == k, { kind = k }, label = { Text(k) }) }
                }
                OutlinedTextField(address, { address = it }, label = { Text("Адрес (необязательно)") }, singleLine = true)
                if (exists && linkedCount > 0) {
                    val other = vm.work.homes.firstOrNull { it.id != home?.id }?.name ?: "другой объект"
                    Text("К объекту привязано записей: $linkedCount. При удалении они перейдут в «$other».", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (exists && vm.work.homes.size == 1) {
                    Text("Это единственный дом — его нельзя удалить.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                val n = name.trim()
                vm.updateWork { ws ->
                    if (home != null && ws.homes.any { it.id == home.id }) ws.copy(homes = ws.homes.map { if (it.id == home.id) it.copy(name = n, kind = kind, address = address.trim()) else it })
                    else ws.copy(homes = ws.homes + Home(newId(), n, kind = kind, address = address.trim()))
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(enabled = canDelete, onClick = {
                    vm.updateWork { ws ->
                        val old = home?.id
                        val target = ws.homes.firstOrNull { it.id != old } ?: return@updateWork ws
                        ws.copy(
                            homes = ws.homes.filter { it.id != old },
                            meters = ws.meters.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                            property = ws.property.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                            services = ws.services.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                            chores = ws.chores.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                            plants = ws.plants.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                            pets = ws.pets.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                            stock = ws.stock.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                            shopLists = ws.shopLists.map { if (it.homeId == old) it.copy(homeId = target.id) else it },
                        )
                    }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

// ======================= ПИТОМЦЫ =======================

@Composable
fun PetsTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work.forHome(vm.homeScope)
    var petDialog by remember { mutableStateOf<Pet?>(null) }
    var event by remember { mutableStateOf<PetEvent?>(null) }
    var foodFor by remember { mutableStateOf<Pet?>(null) }
    val upcoming = Pets.upcoming(w.petEvents, vm.today, 30)
    ModuleScaffold("Питомцы", snackbar, fab = "Питомец" to { petDialog = Pet(newId(), "", homeId = vm.homeScope) }) {
        item(key = "pets_cal") { CalendarExportCard(vm, app.calstats.CalendarExport.Source.PETS) }
        if (w.pets.isEmpty()) item { Hint("Добавьте питомца — напомню о прививках, обработке от паразитов и визитах к ветеринару.") }
        if (upcoming.isNotEmpty()) {
            item {
                Flat {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Скоро", style = MaterialTheme.typography.titleSmall)
                        upcoming.forEach { e ->
                            val p = w.pets.firstOrNull { it.id == e.petId }
                            val d = ChronoUnit.DAYS.between(vm.today, LocalDate.parse(e.next))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CatGlyph(petEventIcon(w, e.type), e.type.emoji)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "${p?.name ?: ""}: ${petEventTitle(w, e.type).lowercase()} — " + when { d < 0 -> "просрочено на ${-d} дн."; d == 0L -> "сегодня"; else -> "через ${Fmt.days(d)}" },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (d < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }
        items(w.pets, key = { it.id }) { p ->
            val ev = w.petEvents.filter { it.petId == p.id }.sortedByDescending { it.date }
            Flat {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.clickable { petDialog = p }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(44.dp).clip(CircleShape).background(moduleColor(Tab.PETS).copy(alpha = 0.15f)), contentAlignment = Alignment.Center) { Text(p.kind, fontSize = 24.sp) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.titleMedium)
                            Text(listOfNotNull(p.breed.takeIf { it.isNotBlank() }, Pets.ageText(p.birth, vm.today),
                                ev.firstOrNull { it.weight != null }?.weight?.let { "%.1f кг".format(it) }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    // Вес на графике
                    val weights = w.petEvents.filter { it.petId == p.id && it.weight != null }.sortedBy { it.date }
                    if (weights.size >= 2) {
                        val c = moduleColor(Tab.PETS)
                        androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(60.dp)) {
                            val ws = weights.map { it.weight!! }
                            val lo = ws.min() - 0.5; val hi = ws.max() + 0.5
                            val step = size.width / (ws.size - 1)
                            for (k in 1 until ws.size) drawLine(c, androidx.compose.ui.geometry.Offset(step * (k - 1), (size.height * (1 - (ws[k - 1] - lo) / (hi - lo))).toFloat()),
                                androidx.compose.ui.geometry.Offset(step * k, (size.height * (1 - (ws[k] - lo) / (hi - lo))).toFloat()), 5f)
                        }
                        Text("Вес: " + weights.takeLast(4).joinToString(" → ") { "%.1f".format(it.weight) } + " кг", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    p.foodDaysLeft(vm.today)?.let { left ->
                        Text("🥫 Корма хватит на ${maxOf(0, left)} дн." + if (left <= 5) " — пора купить" else "", style = MaterialTheme.typography.bodySmall,
                            color = if (left <= 5) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                    }
                    ev.take(4).forEach { e ->
                        Row(Modifier.clickable { event = e }, verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(petEventIcon(w, e.type), e.type.emoji)
                            Spacer(Modifier.width(4.dp))
                            Text("${Fmt.dateNoYear(LocalDate.parse(e.date))} · ${petEventTitle(w, e.type)}" + (e.note.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "") +
                                (e.next?.let { " → след. ${Fmt.dateNoYear(LocalDate.parse(it))}" } ?: ""),
                                style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    val pctx = LocalContext.current
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { event = PetEvent(newId(), p.id, PetEventType.VACCINE, vm.today.toString()) }) { Text("+ Событие") }
                        OutlinedButton(onClick = { foodFor = p }) { Text("🥫") }
                        OutlinedButton(onClick = { runCatching { petPassport(pctx, w, p) }.onFailure { vm.message = "Не удалось собрать PDF" } }) { Text("📄 PDF") }
                    }
                }
            }
        }
    }
    foodFor?.let { p ->
        var bag by remember { mutableStateOf(p.foodBagKg?.toString() ?: "") }
        var per by remember { mutableStateOf(p.foodPerDayG?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { foodFor = null }, title = { Text("Корм: ${p.name}") },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Hint("Укажите вес упаковки и сколько съедает в день — напомню купить заранее.")
                OutlinedTextField(bag, { bag = it.filter { c -> c.isDigit() || c == ',' || c == '.' } }, label = { Text("Упаковка, кг") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(per, { per = it.filter(Char::isDigit) }, label = { Text("В день, г") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            } },
            confirmButton = { TextButton(onClick = {
                vm.updateWork { w0 -> w0.copy(pets = w0.pets.map { if (it.id == p.id) it.copy(foodBagKg = bag.replace(',', '.').toDoubleOrNull(), foodPerDayG = per.toIntOrNull(), foodOpened = vm.today.toString()) else it }) }
                vm.message = "Открыта новая упаковка — посчитаю, когда закончится"; foodFor = null
            }) { Text("Открыл новую упаковку") } },
            dismissButton = { TextButton(onClick = { foodFor = null }) { Text("Отмена") } },
        )
    }
    petDialog?.let { p ->
        val ctx = LocalContext.current
        val exists = w.pets.any { it.id == p.id }
        var name by remember { mutableStateOf(p.name) }
        var kind by remember { mutableStateOf(p.kind) }
        var breed by remember { mutableStateOf(p.breed) }
        var birth by remember { mutableStateOf(p.birth?.let { LocalDate.parse(it) }) }
        var chip by remember { mutableStateOf(p.chip) }
        AlertDialog(
            onDismissRequest = { petDialog = null },
            title = { Text(if (exists) "Питомец" else "Новый питомец") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf("🐶", "🐱", "🐰", "🦜", "🐹", "🐢", "🐠").forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k }, label = { Text(k) }) }
                    }
                    OutlinedTextField(name, { name = it }, label = { Text("Кличка") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                    OutlinedTextField(breed, { breed = it }, label = { Text("Порода") }, singleLine = true)
                    OutlinedTextField(chip, { chip = it }, label = { Text("Номер чипа") }, singleLine = true)
                    OutlinedButton(onClick = { pickDate(ctx, birth ?: vm.today.minusYears(1)) { birth = it } }) { Text(birth?.let { "Родился ${Fmt.date(it)}" } ?: "Дата рождения") }
                    if (exists) TextButton(onClick = { vm.updateWork { w0 -> w0.copy(pets = w0.pets.filter { it.id != p.id }, petEvents = w0.petEvents.filter { it.petId != p.id }) }; petDialog = null }) {
                        Text("Удалить", color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    val np = p.copy(name = name.trim(), kind = kind, breed = breed.trim(), birth = birth?.toString(), chip = chip.trim())
                    vm.updateWork { w0 -> w0.copy(pets = if (exists) w0.pets.map { if (it.id == p.id) np else it } else w0.pets + np) }
                    petDialog = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { petDialog = null }) { Text("Отмена") } },
        )
    }
    event?.let { e ->
        val ctx = LocalContext.current
        val exists = w.petEvents.any { it.id == e.id }
        var type by remember { mutableStateOf(e.type) }
        var date by remember { mutableStateOf(LocalDate.parse(e.date)) }
        var next by remember { mutableStateOf(e.next?.let { LocalDate.parse(it) } ?: e.type.repeatMonths?.let { LocalDate.parse(e.date).plusMonths(it.toLong()) }) }
        var weight by remember { mutableStateOf(e.weight?.toString().orEmpty()) }
        var note by remember { mutableStateOf(e.note) }
        AlertDialog(
            onDismissRequest = { event = null },
            title = { Text("Событие") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CompactDropdown(
                        label = "Тип события", selectedText = petEventTitle(w, type),
                        items = PetEventType.entries, itemLabel = { petEventTitle(w, it) },
                        onPick = { t -> type = t; next = t.repeatMonths?.let { date.plusMonths(it.toLong()) } },
                        leading = { CatGlyph(petEventIcon(w, type), type.emoji) },
                        itemLeading = { CatGlyph(petEventIcon(w, it), it.emoji) },
                    )
                    OutlinedButton(onClick = { pickDate(ctx, date) { date = it; next = type.repeatMonths?.let { m -> it.plusMonths(m.toLong()) } ?: next } }) { Text("Дата: ${Fmt.date(date)}") }
                    if (type == PetEventType.WEIGHT) OutlinedTextField(weight, { weight = it }, label = { Text("Вес, кг") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(note, { note = it }, label = { Text("Препарат, клиника, комментарий") })
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = { pickDate(ctx, next ?: date.plusMonths(1)) { next = it } }) { Text(next?.let { "Повторить ${Fmt.date(it)}" } ?: "Когда повторить") }
                        if (next != null) TextButton(onClick = { next = null }) { Text("✕") }
                    }
                    if (exists) TextButton(onClick = { vm.updateWork { w0 -> w0.copy(petEvents = w0.petEvents.filter { it.id != e.id }) }; event = null }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val ne = e.copy(type = type, date = date.toString(), next = next?.toString(), weight = weight.replace(',', '.').toDoubleOrNull(), note = note.trim())
                    vm.updateWork { w0 -> w0.copy(petEvents = if (exists) w0.petEvents.map { if (it.id == e.id) ne else it } else w0.petEvents + ne) }
                    event = null
                }) { Text("Сохранить") }
            },
            dismissButton = { TextButton(onClick = { event = null }) { Text("Отмена") } },
        )
    }
}


@Composable
private fun JournalPhoto(path: String, modifier: Modifier, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    val bmp by androidx.compose.runtime.produceState<android.graphics.Bitmap?>(null, path) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { android.graphics.BitmapFactory.decodeFile(AtRestFiles.materialize(ctx, java.io.File(ctx.filesDir, path)).path, android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }) }.getOrNull()
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant).combinedClickable(onClick = {
        val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", AtRestFiles.materialize(ctx, java.io.File(ctx.filesDir, path)))
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    }, onLongClick = { ask = true })) {
        bmp?.let { androidx.compose.foundation.Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop) }
    }
    if (ask) AlertDialog(onDismissRequest = { ask = false }, title = { Text("Удалить фото?") },
        confirmButton = { TextButton(onClick = { ask = false; onDelete() }) { Text("Удалить") } },
        dismissButton = { TextButton(onClick = { ask = false }) { Text("Отмена") } })
}


/** Паспорт питомца в PDF: данные, прививки и обработки. */
private fun petPassport(ctx: android.content.Context, w: app.calstats.work.Workspace, p: Pet) {
    val doc = android.graphics.pdf.PdfDocument()
    val page = doc.startPage(android.graphics.pdf.PdfDocument.PageInfo.Builder(595, 842, 1).create())
    val c = page.canvas
    val t = android.graphics.Paint().apply { textSize = 20f; isFakeBoldText = true; color = 0xFF2B2F35.toInt() }
    val h = android.graphics.Paint().apply { textSize = 13f; isFakeBoldText = true; color = 0xFF2B2F35.toInt() }
    val b = android.graphics.Paint().apply { textSize = 11f; color = 0xFF33373D.toInt() }
    var y = 60f
    fun line(s: String, pt: android.graphics.Paint = b, gap: Float = 16f) { if (y < 800) { c.drawText(s, 40f, y, pt); y += gap } }
    line("${p.kind} ${p.name}", t, 28f)
    line(listOfNotNull(p.breed.takeIf { it.isNotBlank() }, p.birth?.let { "родился ${Fmt.date(LocalDate.parse(it))}" }, p.chip.takeIf { it.isNotBlank() }?.let { "чип $it" }).joinToString(" · "))
    w.petEvents.filter { it.petId == p.id && it.weight != null }.maxByOrNull { it.date }?.let { line("Вес: %.1f кг (${Fmt.date(LocalDate.parse(it.date))})".format(it.weight)) }
    PetEventType.entries.forEach { type ->
        val l = w.petEvents.filter { it.petId == p.id && it.type == type }.sortedByDescending { it.date }
        if (l.isEmpty() || type == PetEventType.WEIGHT) return@forEach
        y += 8f; line(type.title, h, 18f)
        l.take(12).forEach { e -> line("  ${Fmt.date(LocalDate.parse(e.date))}" + (if (e.note.isNotBlank()) " — ${e.note}" else "") + (e.next?.let { "  · следующая ${Fmt.date(LocalDate.parse(it))}" } ?: "")) }
    }
    y += 10f; line("Подготовлено в «Зелёном ритме»", android.graphics.Paint(b).apply { color = 0xFF7A808B.toInt() })
    doc.finishPage(page)
    val dir = java.io.File(ctx.cacheDir, "reports").apply { mkdirs() }
    val f = java.io.File(dir, "pasport-${p.name}.pdf")
    f.outputStream().use { doc.writeTo(it) }
    doc.close()
    val uri = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    ctx.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Паспорт питомца"))
}


private fun numText(v: Double): String = when {
    v <= 0.0 -> ""
    v == Math.floor(v) -> v.toInt().toString()
    else -> v.toString().replace('.', ',')
}

private fun parseNum(s: String): Double = s.trim().replace(',', '.').toDoubleOrNull() ?: 0.0
