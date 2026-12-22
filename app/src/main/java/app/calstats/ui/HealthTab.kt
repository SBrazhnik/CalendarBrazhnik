@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.calstats.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.Tab
import app.calstats.health.FoodSearch
import app.calstats.health.HealthLink
import app.calstats.work.Activity
import app.calstats.work.Advice
import app.calstats.work.BodyMeasure
import app.calstats.work.FOOD_BASE
import app.calstats.work.FoodItem
import app.calstats.work.HealthMath
import app.calstats.work.HealthOps
import app.calstats.work.HealthStats
import app.calstats.work.HealthProfile
import app.calstats.work.Meal
import app.calstats.work.MeasureOps
import app.calstats.work.Sex
import app.calstats.work.WeightGoal
import app.calstats.work.newId
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

internal enum class HView(val title: String) { TODAY("День"), HABITS("Привычки"), FOOD("Питание"), MENU("Меню"), BODY("Шаги"), SLEEPV("Сон"), TRAIN("Тренировки"), WEIGHT("Вес"), MEASURE("Замеры"), VITALS("Давление и анализы"), MEDS("Лекарства"), BREATH("Дыхание"), CYCLE("Цикл"), STATS("Статистика"), PROFILE("Профиль") }

private val PROT = Color(0xFF4A6A8A)
private val FAT = Color(0xFFC9A46A)
private val CARB = Color(0xFF6E8B3D)
private val WATER = Color(0xFF3F7C9A)
private val SLEEP = Color(0xFF6C4F7A)

/** Модуль «Здоровье и питание». */
@Composable
fun HealthTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    var view by navView(vm, "health", HView.TODAY)
    var foodFor by remember { mutableStateOf<Pair<LocalDate, Meal>?>(null) }
    var weightDialog by remember { mutableStateOf<LocalDate?>(null) }
    var day by remember { mutableStateOf(vm.today) }
    LaunchedEffect(Unit) {
        vm.refreshHealth()
        // Пока раздел открыт, подтягиваем свежие записи Health Connect примерно раз в минуту.
        while (true) {
            delay(61_000)
            vm.refreshHealth()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Здоровье", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                actions = {
                    if (vm.healthGranted > 0) {
                        IconButton(onClick = { vm.refreshHealth(true) }) {
                            if (vm.healthLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_refresh), "Обновить")
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            val female = vm.work.healthProfile?.sex == app.calstats.work.Sex.FEMALE || vm.work.cycles.isNotEmpty()
            SubTabs("health", HView.entries.filter { it != HView.CYCLE || female }.map { it.name to it.title }, view.name, Modifier.padding(horizontal = 16.dp)) { view = HView.valueOf(it) }
            when (view) {
                HView.TODAY -> TodayView(vm, day, { day = it }, onFood = { foodFor = day to it }, onProfile = { view = HView.PROFILE }, onWeight = { weightDialog = day }, onView = { view = it })
                HView.FOOD -> FoodView(vm, day, { day = it }) { foodFor = day to it }
                HView.HABITS -> HabitsBody(vm)
                // Меню на неделю и рецепты (бывший модуль «Меню»)
                HView.MENU -> androidx.compose.runtime.CompositionLocalProvider(LocalEmbedded provides true, LocalGroupTitle provides null, LocalModuleHeader provides null) { MealsTab(vm, snackbar) }
                HView.BODY, HView.SLEEPV, HView.WEIGHT -> BodyView(vm, view, day, { day = it }) { weightDialog = day }
                HView.MEASURE -> MeasureView(vm)
                // Тренировки: модуль «Тренировки» целиком (программы, подходы, веса, рекорды) + сводка Samsung Health сверху
                HView.TRAIN -> androidx.compose.runtime.CompositionLocalProvider(
                    LocalEmbedded provides true,
                    LocalGroupTitle provides null,
                    LocalModuleHeader provides { TrainHeader(vm) },
                ) { WorkoutsTab(vm, snackbar) }
                HView.STATS -> StatsView(vm) { d -> day = d; view = HView.TODAY }
                HView.MEDS -> MedsView(vm)
                HView.BREATH -> BreathView(vm)
                HView.VITALS -> VitalsView(vm)
                HView.CYCLE -> CycleView(vm)
                HView.PROFILE -> ProfileView(vm)
            }
        }
    }

    foodFor?.let { (d, m) -> FoodSheet(vm, d, m) { foodFor = null } }
    weightDialog?.let { d -> WeightDialog(vm, d) { weightDialog = null } }
}

// ======================= СЕГОДНЯ =======================

@Composable
private fun TodayView(vm: MainViewModel, today: LocalDate, onDay: (LocalDate) -> Unit, onFood: (Meal) -> Unit, onProfile: () -> Unit, onWeight: () -> Unit, onView: (HView) -> Unit) {
    val w = vm.work
    val p = w.healthProfile
    val norms = p?.let { HealthMath.norms(it, today) }
    val entries = w.foodLog.filter { it.date == today.toString() }
    val tot = HealthMath.totals(entries)
    val water = HealthOps.water(w, today)
    val isToday = today == vm.today
    val tips = if (isToday) Advice.tips(p, norms, tot, water, vm.health, LocalTime.now().hour) else emptyList()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { DayPicker(vm, today, onDay) }
        item { BodyRhythmCard(vm, today, onWeight = onWeight, onView = onView) }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
                Column(Modifier.fillMaxWidth().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val goal = norms?.kcal ?: 2000
                        Box(contentAlignment = Alignment.Center) {
                            RingProgress((tot.kcal / goal).toFloat(), MaterialTheme.colorScheme.primary, 96)
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("${tot.kcal.roundToInt()}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                                Text("ккал", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                        Spacer(Modifier.width(18.dp))
                        Column(Modifier.weight(1f)) {
                            Text(if (isToday) "Питание сегодня" else "Питание за день", style = MaterialTheme.typography.labelLarge)
                            if (norms != null) {
                                val left = norms.kcal - tot.kcal.roundToInt()
                                Text(
                                    if (left >= 0) "Осталось $left ккал" else "Сверх нормы ${-left} ккал",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text("Норма ${norms.kcal} ккал", style = MaterialTheme.typography.bodySmall)
                            } else {
                                Text("Норма не рассчитана", style = MaterialTheme.typography.titleMedium)
                                TextButton(onClick = onProfile, contentPadding = PaddingValues(0.dp)) {
                                    Text("Заполнить профиль →", color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        MacroBar("Белки", tot.protein, norms?.protein, PROT, Modifier.weight(1f))
                        MacroBar("Жиры", tot.fat, norms?.fat, FAT, Modifier.weight(1f))
                        MacroBar("Углеводы", tot.carbs, norms?.carbs, CARB, Modifier.weight(1f))
                    }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Meal.entries.forEach { m ->
                    val kc = entries.filter { it.meal == m }.sumOf { it.kcal }.roundToInt()
                    OutlinedButton(onClick = { onFood(m) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                        Text("${m.emoji} ${m.title}" + if (kc > 0) " · $kc" else "  +")
                    }
                }
            }
        }
        item { WaterCard(vm, norms?.waterMl ?: 2000, today) }
        item { ActivityCard(vm, p, today, onWeight) }
        item { SourcesCard(vm) }
        item { MoodCard(vm, today) }
        if (isToday) item { FastingCard(vm) }
        if (tips.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Советы", style = MaterialTheme.typography.titleMedium)
                        tips.forEach { t ->
                            Row {
                                Text(t.emoji, fontSize = 20.sp)
                                Spacer(Modifier.width(10.dp))
                                Column {
                                    Text(t.title, style = MaterialTheme.typography.labelLarge)
                                    Text(t.text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                        Text(
                            "Советы общие и не заменяют консультацию врача.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/** «Тело и ритм»: силуэт с весом и быстрые кольца воды, шагов, сна и калорий. */
@Composable
private fun BodyRhythmCard(vm: MainViewModel, today: LocalDate, onWeight: () -> Unit, onView: (HView) -> Unit) {
    val w = vm.work
    val p = w.healthProfile ?: return
    val norms = HealthMath.norms(p, today)
    val total = HealthMath.totals(w.foodLog.filter { it.date == today.toString() })
    val water = HealthOps.water(w, today)
    val h = vm.health
    val idx = h?.days?.indexOf(today) ?: -1
    val steps = if (idx >= 0) h?.steps?.getOrNull(idx) ?: 0 else 0
    val sleepMin = if (idx >= 0) h?.sleepMin?.getOrNull(idx) ?: 0 else 0
    val bmi = HealthMath.bmi(p)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Тело и ритм", style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(
                    Modifier.width(96.dp).clip(RoundedCornerShape(12.dp)).clickable(onClick = onWeight).padding(4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    BodyFigure(Modifier.width(92.dp).height(176.dp))
                    Text("%.1f кг".format(p.weightKg), style = MaterialTheme.typography.labelLarge)
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RhythmRing(
                            "Вода", "$water", water.toFloat() / norms.waterMl.coerceAtLeast(1), WATER, Modifier.weight(1f),
                        ) {
                            vm.updateWork { HealthOps.addWater(it, today, 250) }
                            vm.message = "💧 Вода +250 мл"
                        }
                        RhythmRing(
                            "Шаги", "$steps", steps.toFloat() / (p.stepsGoal.coerceAtLeast(1)), CARB, Modifier.weight(1f),
                        ) { onView(HView.BODY) }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        RhythmRing(
                            "Сон", if (sleepMin > 0) "${sleepMin / 60}ч" + if (sleepMin % 60 > 0) " ${sleepMin % 60}м" else "" else "—",
                            sleepMin.toFloat() / (p.sleepGoalMin.coerceAtLeast(1)), SLEEP, Modifier.weight(1f),
                        ) { onView(HView.SLEEPV) }
                        RhythmRing(
                            "Калории", "${total.kcal.roundToInt()}", total.kcal.toFloat() / norms.kcal.coerceAtLeast(1), PROT, Modifier.weight(1f),
                        ) { onView(HView.FOOD) }
                    }
                }
            }
            Text(
                "ИМТ %.1f — %s · рост %d см".format(bmi, HealthMath.bmiText(bmi), p.heightCm),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "Нажмите на силуэт, чтобы записать вес; на кольцо — открыть раздел или добавить воду.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RhythmRing(
    label: String,
    value: String,
    fraction: Float,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(1.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            RingProgress(fraction.coerceIn(0f, 1f), color, 52)
            Text(value, fontSize = 10.sp, maxLines = 1)
        }
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun BodyMeasure.value(key: String): String = when (key) {
    "chest" -> chest
    "waist" -> waist
    "hips" -> hips
    "neck" -> neck
    "sleeve" -> sleeve
    "back" -> back
    "inseam" -> inseam
    "foot" -> foot
    else -> ""
}

private fun BodyMeasure.number(key: String): Double? = value(key).replace(',', '.').toDoubleOrNull()

/** «Замеры»: обхваты и длины, график выбранной мерки; новые замеры попадают и в гардероб. */
@Composable
private fun MeasureView(vm: MainViewModel) {
    val w = vm.work
    var metric by rememberSaveable { mutableStateOf("waist") }
    var add by remember { mutableStateOf(false) }
    val sorted = w.bodyMeasures.sortedBy { it.date }
    val latest = sorted.lastOrNull()
    val zone = BODY_ZONES.firstOrNull { it.key == metric } ?: BODY_ZONES.first()
    val values = sorted.mapNotNull { it.number(metric) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        BodyFigure(Modifier.width(96.dp).height(184.dp), highlight = zone)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Замеры тела", style = MaterialTheme.typography.titleMedium)
                            Text(zone.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                latest?.value(zone.key)?.ifBlank { "—" } ?: "—",
                                style = MaterialTheme.typography.headlineMedium,
                            )
                            Text(
                                latest?.let { runCatching { "от " + Fmt.dateNoYear(LocalDate.parse(it.date)) }.getOrDefault(it.date) } ?: "Добавьте первый замер",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = { add = true }) { Text("Добавить замер") }
                        }
                    }
                    Text(
                        "Замеры сохраняются в истории и обновляют человека «Я» в гардеробе, поэтому силуэт и образы сразу видят новые мерки.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BODY_ZONES.forEach { z ->
                    FilterChip(selected = metric == z.key, onClick = { metric = z.key }, label = { Text(z.label) })
                }
            }
        }
        if (latest == null) item {
            Text("Замеров пока нет. Нажмите «Добавить замер» — появятся график и история.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (values.isNotEmpty()) item {
            ChartCard(
                "Динамика: ${zone.label}",
                if (values.size < 2) "Добавьте ещё один замер — появится график" else "Измерений: ${values.size} · ${Fmt.dateNoYear(LocalDate.parse(sorted.first { it.number(metric) != null }.date))} — ${Fmt.dateNoYear(LocalDate.parse(latest!!.date))}",
            ) { WeightLine(values) }
        }
        if (latest != null) item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Последний замер", style = MaterialTheme.typography.titleMedium)
                    BODY_ZONES.forEach { z ->
                        Row(Modifier.fillMaxWidth()) {
                            Text(z.label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(latest.value(z.key).ifBlank { "—" } + " см", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    if (latest.note.isNotBlank()) Text(latest.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
    if (add) MeasureDialog(vm) { add = false }
}

@Composable
private fun MeasureDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val last = vm.work.bodyMeasures.maxByOrNull { it.date }
    var date by remember { mutableStateOf(vm.today) }
    var chest by remember { mutableStateOf(last?.chest.orEmpty()) }
    var waist by remember { mutableStateOf(last?.waist.orEmpty()) }
    var hips by remember { mutableStateOf(last?.hips.orEmpty()) }
    var neck by remember { mutableStateOf(last?.neck.orEmpty()) }
    var sleeve by remember { mutableStateOf(last?.sleeve.orEmpty()) }
    var back by remember { mutableStateOf(last?.back.orEmpty()) }
    var inseam by remember { mutableStateOf(last?.inseam.orEmpty()) }
    var foot by remember { mutableStateOf(last?.foot.orEmpty()) }
    var note by remember { mutableStateOf("") }
    fun num(v: String) = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' || it == '+' || it == ' ' }
    val anyValue = listOf(chest, waist, hips, neck, sleeve, back, inseam, foot).any { it.isNotBlank() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Замер тела") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickDate(ctx, date) { date = it } }) { Text("Дата: " + Fmt.date(date)) }
                Text("Обхваты, см", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(chest, { chest = num(it) }, Modifier.weight(1f), label = { Text("Грудь") }, singleLine = true)
                    OutlinedTextField(waist, { waist = num(it) }, Modifier.weight(1f), label = { Text("Талия") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(hips, { hips = num(it) }, Modifier.weight(1f), label = { Text("Бёдра") }, singleLine = true)
                    OutlinedTextField(neck, { neck = num(it) }, Modifier.weight(1f), label = { Text("Шея") }, singleLine = true)
                }
                Text("Длины, см", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(sleeve, { sleeve = num(it) }, Modifier.weight(1f), label = { Text("Рукав") }, singleLine = true)
                    OutlinedTextField(back, { back = num(it) }, Modifier.weight(1f), label = { Text("Спина") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(inseam, { inseam = num(it) }, Modifier.weight(1f), label = { Text("Шаг. шов") }, singleLine = true)
                    OutlinedTextField(foot, { foot = num(it) }, Modifier.weight(1f), label = { Text("Стопа") }, singleLine = true)
                }
                OutlinedTextField(note, { note = it }, label = { Text("Заметка") })
            }
        },
        confirmButton = {
            TextButton(enabled = anyValue, onClick = {
                vm.updateWork { ws ->
                    MeasureOps.add(
                        ws,
                        BodyMeasure(
                            newId(), date.toString(), chest.trim(), waist.trim(), hips.trim(), neck.trim(),
                            sleeve.trim(), back.trim(), inseam.trim(), foot.trim(), note.trim(),
                        ),
                    )
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun WaterCard(vm: MainViewModel, goal: Int, today: LocalDate) {
    val ml = HealthOps.water(vm.work, today)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("💧", fontSize = 22.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Вода", style = MaterialTheme.typography.titleMedium)
                    Text("$ml из $goal мл", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { vm.updateWork { HealthOps.addWater(it, today, -250) } }, enabled = ml > 0) { Text("−", fontSize = 22.sp) }
                Button(onClick = { vm.updateWork { HealthOps.addWater(it, today, 250) } }) { Text("+ стакан") }
            }
            Spacer(Modifier.height(10.dp))
            val cups = (goal / 250).coerceIn(4, 16)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0 until cups).forEach { i ->
                    Box(
                        Modifier.weight(1f).height(10.dp).clip(RoundedCornerShape(5.dp))
                            .background(if (ml >= (i + 1) * 250) WATER else WATER.copy(alpha = 0.18f)),
                    )
                }
            }
        }
    }
}

/** Шаги, сон, пульс, вес — из Samsung Health через Health Connect. */
@Composable
private fun ActivityCard(vm: MainViewModel, p: HealthProfile?, day: LocalDate, onWeight: () -> Unit) {
    val h = vm.health
    if (vm.healthGranted == 0 || h == null) {
        ConnectCard(vm)
        return
    }
    val stepsGoal = p?.stepsGoal ?: 8000
    val idx = h.days.indexOf(day)
    if (idx < 0) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Text(
                "Шаги и сон за этот день не загружены — Samsung Health показывается за последние ${h.days.size} дней.",
                Modifier.padding(16.dp), style = MaterialTheme.typography.bodySmall,
            )
        }
        return
    }
    val steps = h.steps.getOrElse(idx) { 0 }
    val sleep = h.sleepMin.getOrElse(idx) { 0 }
    val isToday = day == vm.today
    val dayWorkouts = h.workouts.filter { it.date == day }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Активность и сон", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    vm.healthSources.joinToString(", ") { it.label }.ifBlank { "Health Connect" },
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("🚶", "$steps", "шагов из $stepsGoal", Modifier.weight(1f))
                Metric("😴", if (sleep > 0) Fmt.duration(sleep) else "—", "сон ночью", Modifier.weight(1f))
            }
            LinearProgressIndicator(
                progress = { (steps.toFloat() / stepsGoal).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                color = CARB,
                trackColor = CARB.copy(alpha = 0.18f),
                drawStopIndicator = {},
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isToday) Metric("❤", (h.restingHr ?: h.avgHr)?.let { "$it" } ?: "—", if (h.restingHr != null) "пульс в покое" else "пульс сегодня", Modifier.weight(1f))
                else Metric("🏋", "${dayWorkouts.size}", "тренировок", Modifier.weight(1f))
                val kg = vm.work.weightLog.lastOrNull { it.date <= day.toString() }?.kg ?: h.weightKg
                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onWeight)) {
                    Metric("⚖", kg?.let { "%.1f".format(it) } ?: "—", "вес, кг · записать", Modifier)
                }
            }
            val act = h.activeKcal.getOrElse(idx) { 0.0 }
            if (act > 0) Text("🔥 Активные калории: ${act.roundToInt()} ккал", style = MaterialTheme.typography.bodySmall)
            dayWorkouts.forEach { Text("🏋 ${it.title} · ${Fmt.duration(it.minutes)}", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun Metric(emoji: String, value: String, label: String, modifier: Modifier) {
    Row(modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(emoji, fontSize = 20.sp)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Откуда данные: Samsung Health, Google Fit, Garmin Connect — через Health Connect. */
@Composable
private fun SourcesCard(vm: MainViewModel) {
    if (vm.healthGranted == 0) return
    val ctx = LocalContext.current
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Источники данных", style = MaterialTheme.typography.titleMedium)
            Text(
                "Health Connect — общий мост: в него пишут Samsung Health, Google Fit, Garmin Connect и другие приложения, а «Зелёный ритм» читает данные оттуда. " +
                    "Напрямую в аккаунт Samsung Health приложение зайти не может: Android не даёт сторонним приложениям такой доступ.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (vm.healthSources.isEmpty()) {
                Text("Данных пока нет — разрешите обмен в приложениях-источниках.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val phoneSteps = vm.healthSources.any {
                (it.packageName.startsWith("com.android.healthconnect.phone") || it.packageName == "android") && "Шаги" in it.kinds
            }
            val samsungSteps = vm.healthSources.any { it.packageName.contains("shealth", true) && "Шаги" in it.kinds }
            vm.healthSources.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("• ${s.label}", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.kinds.joinToString(", "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (phoneSteps && !samsungSteps) {
                Text(
                    "Шаги сейчас приходят из встроенного счётчика Health Connect, а не из Samsung Health. Samsung Health должен сам получить данные с часов и передать их в Health Connect: " +
                        "Samsung Health → Настройки → Health Connect и Health Connect → Доступ к данным → Samsung Health → шаги, сон, тренировки. " +
                        "В Health Connect → Данные → Шаги видно, какие устройства реально прислали записи; если там только телефон, часы в Health Connect ещё не попали.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary,
                )
            } else if (samsungSteps) {
                Text(
                    "Samsung Health передаёт шаги в Health Connect с задержкой. Приложение читает то, что уже записано в Health Connect; нажмите «Обновить» позже.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val sleepKinds = vm.healthSources.filter { "Сон" in it.kinds }
            val samsungPresent = vm.healthSources.any { it.packageName.contains("shealth", true) }
            if (vm.healthGranted > 0 && sleepKinds.isEmpty()) {
                Text(
                    "Сон пока не пришёл ни из одного источника. Проверьте разрешение на сон: Health Connect → Доступ к данным → Samsung Health → сон, " +
                        "и что Samsung Health → Настройки → Health Connect включён. Часы должны сначала передать сон в Samsung Health, а Samsung Health — в Health Connect.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary,
                )
            } else if (samsungPresent && sleepKinds.none { it.packageName.contains("shealth", true) }) {
                Text(
                    "Samsung Health в Health Connect есть, но сна от него нет. Проверьте разрешение на сон в Samsung Health и Health Connect; данные с часов должны сначала попасть в Samsung Health.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary,
                )
            }
            val loaded = vm.health?.loadedAt?.let {
                java.text.SimpleDateFormat("HH:mm", java.util.Locale("ru")).format(java.util.Date(it))
            }
            if (loaded != null) {
                Text("Прочитано из Health Connect: $loaded. Обновляется при открытии раздела, при возврате в приложение и примерно раз в минуту, пока раздел открыт.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.HorizontalDivider()
            Text(
                "Google Fit: Настройки → Health Connect → разрешить обмен. Garmin Connect: Настройки → Health Connect → включить синхронизацию.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { vm.refreshHealth(true) }) { Text("Обновить") }
                TextButton(onClick = {
                    try { ctx.startActivity(HealthLink.settingsIntent()) } catch (_: Exception) { vm.message = "Health Connect не найден" }
                }) { Text("Открыть Health Connect") }
            }
            val sh = remember { ctx.packageManager.getLaunchIntentForPackage("com.sec.android.app.shealth") }
            if (sh != null) TextButton(onClick = {
                runCatching { ctx.startActivity(sh.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("Открыть Samsung Health") }
            TextButton(onClick = { vm.push(app.calstats.Screen.HealthDiag) }) { Text("Диагностика данных →") }
        }
    }
}

@Composable
private fun ConnectCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(HealthLink.permissionContract()) { vm.refreshHealth(true) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Шаги, сон, пульс и вес", style = MaterialTheme.typography.titleMedium)
            when (vm.healthStatus) {
                HealthLink.Status.AVAILABLE -> {
                    Text(
                        "Подключите Health Connect — туда Samsung Health передаёт данные с телефона и часов. " +
                            "В Samsung Health включите: Настройки → Health Connect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = {
                            runCatching { launcher.launch(HealthLink.permissions) }.onFailure { vm.message = "Не удалось открыть Health Connect" }
                        }) { Text("Подключить") }
                        TextButton(onClick = {
                            try { ctx.startActivity(HealthLink.settingsIntent()) } catch (_: ActivityNotFoundException) { vm.message = "Health Connect не найден" }
                        }) { Text("Настройки") }
                    }
                }
                HealthLink.Status.NEEDS_UPDATE, HealthLink.Status.UNAVAILABLE -> {
                    Text(
                        if (vm.healthStatus == HealthLink.Status.NEEDS_UPDATE) "Нужно обновить Health Connect."
                        else "На телефоне нет Health Connect. На Android 14 и новее он встроен в систему, на более старых — ставится из магазина приложений.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = {
                        try { ctx.startActivity(HealthLink.installIntent()) } catch (_: ActivityNotFoundException) { vm.message = "Не найден магазин приложений" }
                    }) { Text("Установить Health Connect") }
                }
            }
        }
    }
}

@Composable
private fun MacroBar(label: String, value: Double, goal: Int?, color: Color, modifier: Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall)
        Text(
            "${value.roundToInt()}" + (goal?.let { " / $it г" } ?: " г"),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(color.copy(alpha = 0.25f))) {
            val f = if (goal == null || goal == 0) 0f else (value / goal).toFloat().coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth(f).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(color))
        }
    }
}

@Composable
private fun RingProgress(f: Float, color: Color, size: Int) {
    val track = color.copy(alpha = 0.22f)
    val over = f > 1f
    Canvas(Modifier.size(size.dp)) {
        val sw = 9.dp.toPx()
        val inset = sw / 2
        val s = Size(this.size.width - sw, this.size.height - sw)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), s, style = Stroke(sw))
        drawArc(
            if (over) Color(0xFFC0583F) else color, -90f, 360f * f.coerceIn(0f, 1f), false, Offset(inset, inset), s,
            style = Stroke(sw, cap = StrokeCap.Round),
        )
    }
}

// ======================= ПИТАНИЕ =======================

@Composable
private fun FoodView(vm: MainViewModel, day: LocalDate, onDay: (LocalDate) -> Unit, onAdd: (Meal) -> Unit) {
    val w = vm.work
    val entries = w.foodLog.filter { it.date == day.toString() }
    val tot = HealthMath.totals(entries)
    val repeatable = HealthOps.repeatableFoodCount(w, day)
    var report by remember { mutableStateOf(false) }
    val norms = w.healthProfile?.let { HealthMath.norms(it, vm.today) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            DayPicker(vm, day, onDay)
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text("Калории", style = MaterialTheme.typography.labelSmall)
                            Text("${tot.kcal.roundToInt()}" + (norms?.let { " / ${it.kcal}" } ?: ""), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        }
                        MacroBar("Б", tot.protein, norms?.protein, PROT, Modifier.weight(1f))
                        MacroBar("Ж", tot.fat, norms?.fat, FAT, Modifier.weight(1f))
                        MacroBar("У", tot.carbs, norms?.carbs, CARB, Modifier.weight(1f))
                    }
                    norms?.let { n ->
                        val leftKcal = n.kcal - tot.kcal
                        val leftP = n.protein - tot.protein
                        val leftF = n.fat - tot.fat
                        val leftC = n.carbs - tot.carbs
                        val over = leftKcal < 0 || leftP < 0 || leftF < 0 || leftC < 0
                        Text(
                            if (over) "Норма дня превышена: ${(-leftKcal).coerceAtLeast(0.0).roundToInt()} ккал сверх цели"
                            else "Осталось до нормы: ${leftKcal.roundToInt()} ккал · Б ${leftP.roundToInt()} г · Ж ${leftF.roundToInt()} г · У ${leftC.roundToInt()} г",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                        )
                    }
                }
            }
        }
        if (repeatable > 0) item {
            OutlinedButton(
                onClick = {
                    vm.updateWork { HealthOps.repeatYesterdayFood(it, day) }
                    vm.message = "Повторил вчерашние записи: $repeatable"
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("↩ Повторить вчера · $repeatable") }
        }
        item {
            OutlinedButton(onClick = { report = true }, modifier = Modifier.fillMaxWidth()) { Text("📊 Отчёт по питанию за 7 дней") }
        }
        Meal.entries.forEach { m ->
            val list = entries.filter { it.meal == m }
            item(key = m.name) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                        Row(Modifier.padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text("${m.emoji} ${m.title}", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            if (list.isNotEmpty()) Text("${list.sumOf { it.kcal }.roundToInt()} ккал", style = MaterialTheme.typography.labelLarge)
                            IconButton(onClick = { onAdd(m) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_add), "Добавить") }
                        }
                        list.forEach { e ->
                            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                            Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(e.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        "${e.grams} г · Б ${e.protein.roundToInt()} · Ж ${e.fat.roundToInt()} · У ${e.carbs.roundToInt()}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("${e.kcal.roundToInt()}", style = MaterialTheme.typography.labelLarge)
                                IconButton(onClick = { vm.updateWork { HealthOps.deleteFood(it, e.id) } }) {
                                    Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_close), "Удалить", Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (report) NutritionReportDialog(vm, day) { report = false }
}

@Composable
private fun NutritionReportDialog(vm: MainViewModel, day: LocalDate, onDismiss: () -> Unit) {
    val w = vm.work
    val days = (0..6).map { day.minusDays((6 - it).toLong()) }
    val rows = days.map { d ->
        val entries = w.foodLog.filter { it.date == d.toString() }
        d to HealthMath.totals(entries)
    }
    val logged = rows.filter { r -> w.foodLog.any { it.date == r.first.toString() } }
    val avgKcal = if (logged.isEmpty()) null else logged.sumOf { it.second.kcal.roundToInt() } / logged.size
    val avgWater = days.sumOf { HealthOps.water(w, it) } / 7
    val weights = w.weightLog.filter { it.date in days.map { d -> d.toString() } }.sortedBy { it.date }
    val norms = w.healthProfile?.let { HealthMath.norms(it, day) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Питание за 7 дней") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Средний калораж: ${avgKcal?.let { "$it ккал" } ?: "нет данных"} · вода: $avgWater мл/день", style = MaterialTheme.typography.bodyMedium)
                if (weights.isNotEmpty()) Text("Вес: ${weights.first().kg} → ${weights.last().kg} кг", style = MaterialTheme.typography.bodyMedium)
                if (norms != null && avgKcal != null) Text("Цель по калориям: ${norms.kcal} ккал/день", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                HorizontalDivider(Modifier.padding(vertical = 4.dp))
                rows.forEach { (d, t) ->
                    Text(
                        "${Fmt.weekdayShort(d.dayOfWeek.value - 1)} ${Fmt.dateNoYear(d)} · ${t.kcal.roundToInt()} ккал · Б ${t.protein.roundToInt()} · Ж ${t.fat.roundToInt()} · У ${t.carbs.roundToInt()} · 💧 ${HealthOps.water(w, d)} мл",
                        style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

/** Добавление еды: свои и недавние продукты, встроенная база, Open Food Facts, штрихкод. */
@Composable
private fun FoodSheet(vm: MainViewModel, date: LocalDate, meal0: Meal, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var meal by remember { mutableStateOf(meal0) }
    var query by remember { mutableStateOf("") }
    var online by remember { mutableStateOf<List<FoodItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var pick by remember { mutableStateOf<FoodItem?>(null) }
    var custom by remember { mutableStateOf(false) }
    var recipe by remember { mutableStateOf(false) }
    val w = vm.work

    val local = remember(query, w.recentFoods, w.customFoods) {
        val q = query.trim().lowercase()
        val all = (w.recentFoods + w.customFoods + FOOD_BASE).distinctBy { it.name.lowercase() }
        if (q.isEmpty()) all.take(30) else all.filter { it.name.lowercase().contains(q) }
    }

    fun searchOnline() {
        if (query.isBlank()) return
        loading = true
        error = null
        scope.launch {
            runCatching { FoodSearch.search(query) }
                .onSuccess { online = it; if (it.isEmpty()) error = "В Open Food Facts ничего не нашлось" }
                .onFailure { error = "Open Food Facts: " + app.calstats.Net.why(it) }
            loading = false
        }
    }

    fun scan() {
        val opts = GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8, Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E)
            .build()
        GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { b ->
                val code = b.rawValue ?: return@addOnSuccessListener
                val known = (w.customFoods + w.recentFoods).firstOrNull { it.barcode == code }
                if (known != null) { pick = known; return@addOnSuccessListener }
                loading = true
                error = null
                scope.launch {
                    runCatching { FoodSearch.byBarcode(code) }
                        .onSuccess { f -> if (f != null) pick = f else error = "Штрихкод $code не найден — добавьте продукт вручную" }
                        .onFailure { error = "Open Food Facts: " + app.calstats.Net.why(it) }
                    loading = false
                }
            }
            .addOnFailureListener { error = "Сканер недоступен: нужны сервисы Google Play" }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 16.dp)) {
            Text("Добавить еду · ${Fmt.dayTitle(date, vm.today)}", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Meal.entries.forEach { m -> FilterChip(selected = meal == m, onClick = { meal = m }, label = { Text("${m.emoji} ${m.title}") }) }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; online = emptyList(); error = null },
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                placeholder = { Text("Продукт или блюдо") },
                singleLine = true,
                leadingIcon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_search), null) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            )
            Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { searchOnline() }, enabled = query.isNotBlank() && !loading, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("В интернете") }
                OutlinedButton(onClick = { scan() }, enabled = !loading, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Штрихкод") }
                OutlinedButton(onClick = { custom = true }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Свой") }
                OutlinedButton(onClick = { recipe = true }, contentPadding = PaddingValues(horizontal = 12.dp)) { Text("Рецепт") }
            }
            if (loading) LinearProgressIndicator(Modifier.fillMaxWidth())
            error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
            LazyColumn(Modifier.fillMaxWidth().height(420.dp)) {
                if (online.isNotEmpty()) {
                    item { SectionLabel("Open Food Facts") }
                    items(online) { f -> FoodRow(f) { pick = f } }
                }
                item { SectionLabel(if (query.isBlank()) "Недавние и частые" else "Найдено у вас") }
                items(local) { f -> FoodRow(f) { pick = f } }
                if (local.isEmpty() && online.isEmpty() && query.isNotBlank()) {
                    item {
                        TextButton(onClick = { searchOnline() }) { Text("Искать «${query.trim()}» в Open Food Facts") }
                    }
                }
            }
        }
    }

    pick?.let { f ->
        PortionDialog(f, onDismiss = { pick = null }) { grams ->
            vm.updateWork { HealthOps.addFood(it, HealthMath.portion(f, grams, date, meal), f) }
            vm.message = "${f.name} — ${(f.kcal * grams / 100).roundToInt()} ккал"
            pick = null
        }
    }
    if (recipe) RecipeDialog(vm, onDismiss = { recipe = false }) { f -> recipe = false; pick = f }
    if (custom) {
        CustomFoodDialog(query, onDismiss = { custom = false }) { f ->
            vm.updateWork { HealthOps.saveCustomFood(it, f) }
            custom = false
            pick = f
        }
    }
}

@Composable
private fun SectionLabel(t: String) {
    Text(t, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
}

@Composable
private fun FoodRow(f: FoodItem, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(f.name, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                "на 100 г · Б ${f.protein.roundToInt()} · Ж ${f.fat.roundToInt()} · У ${f.carbs.roundToInt()}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text("${f.kcal.roundToInt()} ккал", style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun PortionDialog(f: FoodItem, onDismiss: () -> Unit, onAdd: (Int) -> Unit) {
    var grams by remember { mutableStateOf(f.portion.toString()) }
    val g = grams.toIntOrNull() ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(f.name, maxLines = 3, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = grams,
                    onValueChange = { grams = it.filter(Char::isDigit).take(4) },
                    label = { Text("Вес порции, г") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(f.portion, 50, 100, 150, 200, 300).distinct().forEach { v ->
                        FilterChip(selected = g == v, onClick = { grams = v.toString() }, label = { Text("$v г") })
                    }
                }
                Text(
                    "${(f.kcal * g / 100).roundToInt()} ккал · Б ${(f.protein * g / 100).roundToInt()} · Ж ${(f.fat * g / 100).roundToInt()} · У ${(f.carbs * g / 100).roundToInt()}",
                    style = MaterialTheme.typography.titleSmall,
                )
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(g) }, enabled = g > 0) { Text("Добавить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun CustomFoodDialog(name0: String, onDismiss: () -> Unit, onSave: (FoodItem) -> Unit) {
    var name by remember { mutableStateOf(name0.trim().replaceFirstChar { it.uppercase() }) }
    var kcal by remember { mutableStateOf("") }
    var p by remember { mutableStateOf("") }
    var fat by remember { mutableStateOf("") }
    var c by remember { mutableStateOf("") }
    fun num(s: String) = s.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Свой продукт") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Text("На 100 г — смотрите на упаковке", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val kb = KeyboardOptions(keyboardType = KeyboardType.Decimal)
                OutlinedTextField(kcal, { kcal = it }, label = { Text("Калории, ккал") }, singleLine = true, keyboardOptions = kb)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(p, { p = it }, label = { Text("Б") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
                    OutlinedTextField(fat, { fat = it }, label = { Text("Ж") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
                    OutlinedTextField(c, { c = it }, label = { Text("У") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(FoodItem(name.trim(), num(kcal) ?: 0.0, num(p) ?: 0.0, num(fat) ?: 0.0, num(c) ?: 0.0)) },
                enabled = name.isNotBlank() && num(kcal) != null,
            ) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

// ======================= АКТИВНОСТЬ =======================

@Composable
private fun BodyView(vm: MainViewModel, part: HView, day: LocalDate, onDay: (LocalDate) -> Unit, onWeight: () -> Unit) {
    val h = vm.health
    val p = vm.work.healthProfile
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { DayPicker(vm, day, onDay) }
        if (part != HView.WEIGHT && (vm.healthGranted == 0 || h == null)) {
            item { ConnectCard(vm) }
        } else if (h != null && part != HView.WEIGHT) {
            if (part == HView.BODY) item {
                val i = h.days.indexOf(day)
                val st = if (i >= 0) h.steps.getOrElse(i) { 0 } else 0
                val goal = p?.stepsGoal ?: 8000
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (day == vm.today) "Сегодня" else Fmt.dayTitle(day, vm.today), style = MaterialTheme.typography.titleMedium)
                        Metric("🚶", "$st", "шагов из $goal", Modifier.fillMaxWidth())
                        LinearProgressIndicator(progress = { (st.toFloat() / goal).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = CARB, trackColor = CARB.copy(alpha = 0.18f), drawStopIndicator = {})
                        if (i < 0) Text("За этот день Health Connect не вернул шаги — данные загружены за последние ${h.days.size} дней.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else Text("За 2 недели: " + h.steps.takeLast(14).sum() + " шагов · дней с целью: " + h.steps.takeLast(14).count { it >= goal },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (part == HView.BODY || part == HView.TRAIN) item { AutoHabitCard(vm, if (part == HView.BODY) "STEPS" else "WORKOUT") }
            if (part == HView.BODY) item {
                ChartCard("Шаги за 2 недели", "в среднем ${h.steps.dropLast(1).takeLast(7).let { if (it.isEmpty()) 0 else it.average().toLong() }} за неделю") {
                    Bars(h.steps.takeLast(14).map { it.toDouble() }, h.days.takeLast(14), CARB, (p?.stepsGoal ?: 8000).toDouble())
                }
            }
            if (part == HView.SLEEPV) item {
                val i = h.days.indexOf(day)
                val sleep = if (i >= 0) h.sleepMin.getOrElse(i) { 0 } else 0
                val goal = p?.sleepGoalMin ?: 480
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (day == vm.today) "Сегодня" else Fmt.dayTitle(day, vm.today), style = MaterialTheme.typography.titleMedium)
                        Metric("😴", if (sleep > 0) Fmt.duration(sleep) else "—", "сон за ночь · цель ${Fmt.duration(goal.toLong())}", Modifier.fillMaxWidth())
                        if (i >= 0) LinearProgressIndicator(
                            progress = { (sleep.toFloat() / goal.coerceAtLeast(1)).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = SLEEP, trackColor = SLEEP.copy(alpha = 0.18f), drawStopIndicator = {},
                        )
                        if (i < 0) Text("За этот день Health Connect не вернул сон — данные загружены за последние ${h.days.size} дней.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else if (sleep == 0L) Text("Health Connect не вернул сон за эту дату. Проверьте, что Samsung Health передаёт сон в Health Connect.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            if (part == HView.SLEEPV) item {
                val sl = h.sleepMin.takeLast(14).filter { it > 0 }
                ChartCard("Сон", if (sl.isEmpty()) "нет данных" else "в среднем ${Fmt.duration(sl.average().toLong())}") {
                    Bars(h.sleepMin.takeLast(14).map { it / 60.0 }, h.days.takeLast(14), SLEEP, (p?.sleepGoalMin ?: 480) / 60.0)
                }
            }
            if (part == HView.TRAIN) {
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val wk = h.workouts.filter { !it.date.isBefore(vm.today.minusDays(6)) }
                            Text("Тренировки", style = MaterialTheme.typography.titleMedium)
                            Text("За 7 дней: ${wk.size}, ${Fmt.duration(wk.sumOf { it.minutes })} · из Samsung Health", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (h.workouts.isEmpty()) Text("Тренировок пока нет — они появятся, когда Samsung Health их запишет.", style = MaterialTheme.typography.bodySmall)
                            h.workouts.take(30).forEach { t ->
                                Row {
                                    Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                                    Text("${Fmt.dateNoYear(t.date)} · ${Fmt.duration(t.minutes)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        }
        if (part == HView.WEIGHT) item {
            val logged = vm.work.weightLog.lastOrNull { it.date == day.toString() }
            val kg = logged?.kg ?: if (day == vm.today) h?.weightKg else null
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (day == vm.today) "Сегодня" else Fmt.dayTitle(day, vm.today), style = MaterialTheme.typography.titleMedium)
                    Metric("⚖", kg?.let { "%.1f".format(it) } ?: "—", "вес, кг", Modifier.fillMaxWidth())
                    when {
                        logged != null -> Text("Запись за этот день", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        kg != null -> Text("Последнее значение из Health Connect", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else -> Text("На этот день запись о весе не найдена. Кнопка «Записать» добавит вес за выбранный день.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        if (part == HView.WEIGHT) item {
            val log = vm.work.weightLog.takeLast(30)
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Вес", style = MaterialTheme.typography.titleMedium)
                            val last = log.lastOrNull()?.kg ?: h?.weightKg
                            val first = log.firstOrNull()?.kg
                            Text(
                                when {
                                    last == null -> "Записей нет"
                                    first != null && log.size > 1 -> "%.1f кг · %+.1f с %s".format(last, last - first, Fmt.dateNoYear(LocalDate.parse(log.first().date)))
                                    else -> "%.1f кг".format(last)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Button(onClick = onWeight) { Text("Записать") }
                    }
                    if (log.size > 1) {
                        Spacer(Modifier.height(10.dp))
                        WeightLine(log.map { it.kg })
                    }
                }
            }
        }
    }
}

/** Сводка тренировок из Samsung Health и привычка «Тренировка» — над модулем «Тренировки» в «Здоровье». */
@Composable
private fun TrainHeader(vm: MainViewModel) {
    val h = vm.health
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (h != null && vm.healthGranted != 0) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val wk = h.workouts.filter { !it.date.isBefore(vm.today.minusDays(6)) }
                    Text("Samsung Health", style = MaterialTheme.typography.titleMedium)
                    Text("За 7 дней: ${wk.size} тренировок, ${Fmt.duration(wk.sumOf { it.minutes })}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    h.workouts.take(5).forEach { t ->
                        Row {
                            Text(t.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text("${Fmt.dateNoYear(t.date)} · ${Fmt.duration(t.minutes)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            AutoHabitCard(vm, "WORKOUT")
        }
        Text("Мои тренировки", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Связка «Здоровье» ↔ «Привычки»: привычка, которая отмечается сама по шагам или тренировкам. */
@Composable
private fun AutoHabitCard(vm: MainViewModel, kind: String) {
    val w = vm.work
    val h = w.habits.firstOrNull { !it.archived && it.auto == kind }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Привычка", style = MaterialTheme.typography.titleMedium)
            if (h != null) {
                val v = app.calstats.work.HabitMath.values(w.habitLogs, h.id)
                val streak = app.calstats.work.HabitMath.streak(h, v, vm.today)
                val week = app.calstats.work.HabitMath.weekCount(h, v, vm.today)
                Text("${h.emoji} ${h.name} — отмечается сама. На этой неделе: $week" + if (streak > 0) " · 🔥 $streak подряд" else "", style = MaterialTheme.typography.bodyMedium)
            } else {
                Text(if (kind == "STEPS") "Сделайте шаги привычкой: день отметится сам, когда Samsung Health насчитает 10 000 шагов, — с серией и наградами."
                    else "Сделайте тренировки привычкой: день отметится сам, когда в Samsung Health будет тренировка от 20 минут.", style = MaterialTheme.typography.bodySmall)
                androidx.compose.material3.OutlinedButton(onClick = {
                    val t = app.calstats.work.HABIT_TEMPLATES.first { it.auto == kind }
                    vm.updateWork { app.calstats.work.HabitOps.upsert(it, t.copy(id = app.calstats.work.newId(), created = vm.today.toString())) }
                    vm.health?.let { s -> vm.updateWork { app.calstats.work.HabitOps.applyAuto(it, s) } }
                    vm.message = "Привычка «${t.name}» добавлена"
                }) { Text(if (kind == "STEPS") "+ Привычка «10 000 шагов»" else "+ Привычка «Тренировка»") }
            }
        }
    }
}

@Composable
private fun ChartCard(title: String, sub: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun Bars(values: List<Double>, days: List<LocalDate>, color: Color, goal: Double) {
    val max = maxOf(values.maxOrNull() ?: 0.0, goal) * 1.1
    val grid = MaterialTheme.colorScheme.outline
    Column {
        Canvas(Modifier.fillMaxWidth().height(110.dp)) {
            if (values.isEmpty() || max <= 0) return@Canvas
            val slot = size.width / values.size
            val bw = slot * 0.62f
            values.forEachIndexed { i, v ->
                val bh = (v / max * size.height).toFloat()
                drawRoundRect(
                    if (v >= goal) color else color.copy(alpha = 0.5f),
                    Offset(i * slot + (slot - bw) / 2, size.height - bh),
                    Size(bw, bh),
                    CornerRadius(bw / 4),
                )
            }
            val gy = (size.height - goal / max * size.height).toFloat()
            drawLine(grid, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(8f, 8f)))
        }
        Row(Modifier.fillMaxWidth()) {
            days.forEachIndexed { i, d ->
                Text(
                    if (i % 2 == days.size % 2 || i == days.lastIndex) "${d.dayOfMonth}" else "",
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 9.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WeightLine(values: List<Double>) {
    if (values.isEmpty()) return
    val c = MaterialTheme.colorScheme.primary
    Canvas(Modifier.fillMaxWidth().height(70.dp)) {
        if (values.size == 1) {
            drawCircle(c, 4.dp.toPx(), Offset(size.width / 2f, size.height / 2f))
        } else {
            val mn = values.min() - 0.5
            val mx = values.max() + 0.5
            val step = size.width / (values.size - 1)
            val pts = values.mapIndexed { i, v -> Offset(i * step, (size.height - (v - mn) / (mx - mn) * size.height).toFloat()) }
            pts.zipWithNext().forEach { (a, b) -> drawLine(c, a, b, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round) }
            pts.forEach { drawCircle(c, 3.dp.toPx(), it) }
        }
    }
}

@Composable
private fun WeightDialog(vm: MainViewModel, date: LocalDate, onDismiss: () -> Unit) {
    val last = vm.work.weightLog.lastOrNull { it.date <= date.toString() }?.kg ?: vm.health?.weightKg ?: vm.work.healthProfile?.weightKg
    var text by remember(date) { mutableStateOf(last?.let { "%.1f".format(it) } ?: "") }
    val kg = text.replace(',', '.').toDoubleOrNull()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (date == vm.today) "Вес сегодня" else "Вес за ${Fmt.dayTitle(date, vm.today)}") },
        text = {
            OutlinedTextField(
                text, { text = it }, label = { Text("кг") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                vm.updateWork { HealthOps.addWeight(it, date, kg!!) }
                onDismiss()
            }, enabled = kg != null && kg in 25.0..350.0) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/** Выбор дня: стрелки и календарь. */
@Composable
private fun DayPicker(vm: MainViewModel, day: LocalDate, onDay: (LocalDate) -> Unit) {
    val ctx = LocalContext.current
    Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { onDay(day.minusDays(1)) }) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_l), "Раньше") }
        Box(
            Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable {
                pickDate(ctx, day) { if (!it.isAfter(vm.today)) onDay(it) }
            }.padding(vertical = 6.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("📅 " + Fmt.dayTitle(day, vm.today), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
        IconButton(onClick = { onDay(day.plusDays(1)) }, enabled = day < vm.today) { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_r), "Позже") }
    }
    if (day != vm.today) {
        TextButton(onClick = { onDay(vm.today) }, modifier = Modifier.fillMaxWidth()) { Text("Вернуться к сегодня") }
    }
}
}

// ======================= СТАТИСТИКА =======================

@Composable
private fun StatsView(vm: MainViewModel, onDay: (LocalDate) -> Unit) {
    var days by rememberSaveable { mutableStateOf(7) }
    val r = remember(vm.work, vm.health, days, vm.today) { HealthStats.compute(vm.work, vm.health, vm.today, days) }
    val w = vm.work
    val norms = w.healthProfile?.let { HealthMath.norms(it, vm.today) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = days == 7, onClick = { days = 7 }, label = { Text("Неделя") })
                FilterChip(selected = days == 30, onClick = { days = 30 }, label = { Text("Месяц") })
            }
            Text(
                "Среднее за день и сравнение с прошлым${if (days == 7) "и 7 днями" else "и 30 днями"}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            }
        }
        r.metrics.chunked(2).forEach { pair ->
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    pair.forEach { m -> StatTile(m, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        item {
            // Калории по дням: нажмите на столбик — откроется этот день.
            val ds = (days - 1 downTo 0).map { vm.today.minusDays(it.toLong()) }
            val kc = ds.map { d -> w.foodLog.filter { it.date == d.toString() }.sumOf { it.kcal } }
            ChartCard("Калории по дням", "нажмите на день, чтобы открыть его") {
                Bars(kc, ds, PROT, (norms?.kcal ?: 2000).toDouble())
                Row(Modifier.fillMaxWidth().padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    ds.reversed().take(14).forEach { d ->
                        FilterChip(selected = false, onClick = { onDay(d) }, label = { Text(Fmt.dateNoYear(d), fontSize = 11.sp) })
                    }
                }
            }
        }
        if (r.conclusions.isNotEmpty()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Выводы", style = MaterialTheme.typography.titleMedium)
                        r.conclusions.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        Text("Выводы общие и не заменяют консультацию врача.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatTile(m: HealthStats.Metric, modifier: Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp)) {
            Text(m.title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val v = m.cur
            Text(
                when {
                    v == null -> "—"
                    m.key == "sleep" || m.key == "weight" || m.key == "mood" -> "%.1f".format(v)
                    else -> "${v.roundToInt()}"
                } + if (v != null && m.unit.isNotEmpty()) " ${m.unit}" else "",
                style = MaterialTheme.typography.displaySmall.copy(fontSize = 26.sp, lineHeight = 30.sp),
                maxLines = 1,
            )
            val d = m.deltaPct
            val delta = if (m.key == "weight" && m.cur != null && m.prev != null) "%+.1f кг".format(m.cur - m.prev) else d?.let { "%+d%%".format(it.roundToInt()) }
            if (delta != null) {
                val up = (d ?: (m.cur!! - m.prev!!)) > 0
                val good = m.goodUp?.let { it == up }
                Text(
                    "$delta к прошлому периоду",
                    style = MaterialTheme.typography.labelSmall,
                    color = when (good) { true -> Color(0xFF3F8A5A); false -> Color(0xFFC0583F); null -> MaterialTheme.colorScheme.onSurfaceVariant },
                )
            } else {
                Text(if (m.cur == null) "нет данных" else "нет данных для сравнения", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ======================= ПРОФИЛЬ =======================

@Composable
private fun ProfileView(vm: MainViewModel) {
    val saved = vm.work.healthProfile
    var p by remember(saved) { mutableStateOf(saved ?: HealthProfile(weightKg = vm.health?.weightKg ?: 75.0)) }
    var year by remember(saved) { mutableStateOf(p.birthYear.toString()) }
    var height by remember(saved) { mutableStateOf(p.heightCm.toString()) }
    var weight by remember(saved) { mutableStateOf("%.1f".format(p.weightKg)) }
    var steps by remember(saved) { mutableStateOf(p.stepsGoal.toString()) }
    val cur = p.copy(
        birthYear = year.toIntOrNull()?.takeIf { it in 1920..2015 } ?: p.birthYear,
        heightCm = height.toIntOrNull()?.takeIf { it in 100..250 } ?: p.heightCm,
        weightKg = weight.replace(',', '.').toDoubleOrNull()?.takeIf { it in 25.0..350.0 } ?: p.weightKg,
        stepsGoal = steps.toIntOrNull()?.takeIf { it in 1000..50000 } ?: p.stepsGoal,
    )
    val n = HealthMath.norms(cur, vm.today)
    val bmi = HealthMath.bmi(cur)

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Пол", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Sex.entries.forEach { s -> FilterChip(selected = p.sex == s, onClick = { p = p.copy(sex = s) }, label = { Text(s.title) }) }
        }
        val kb = KeyboardOptions(keyboardType = KeyboardType.Number)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(year, { year = it.filter(Char::isDigit).take(4) }, label = { Text("Год рождения") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
            OutlinedTextField(height, { height = it.filter(Char::isDigit).take(3) }, label = { Text("Рост, см") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(weight, { weight = it }, label = { Text("Вес, кг") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.weight(1f))
            OutlinedTextField(steps, { steps = it.filter(Char::isDigit).take(5) }, label = { Text("Цель, шагов") }, singleLine = true, keyboardOptions = kb, modifier = Modifier.weight(1f))
        }
        Text("Активность", style = MaterialTheme.typography.labelLarge)
        Activity.entries.forEach { a ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { p = p.copy(activity = a) }.padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.RadioButton(selected = p.activity == a, onClick = { p = p.copy(activity = a) })
                Text(a.title, style = MaterialTheme.typography.bodyMedium)
            }
        }
        Text("Цель", style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WeightGoal.entries.forEach { g -> FilterChip(selected = p.goal == g, onClick = { p = p.copy(goal = g) }, label = { Text(g.title) }) }
        }
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Норма на день", style = MaterialTheme.typography.labelLarge)
                Text("${n.kcal} ккал", style = MaterialTheme.typography.headlineSmall)
                Text("Белки ${n.protein} г · Жиры ${n.fat} г · Углеводы ${n.carbs} г", style = MaterialTheme.typography.bodyMedium)
                Text("Вода ${n.waterMl} мл · ИМТ %.1f — %s".format(bmi, HealthMath.bmiText(bmi)), style = MaterialTheme.typography.bodyMedium)
                Text(
                    "Формула Миффлина — Сан Жеора с учётом активности. Это ориентир, а не назначение врача.",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        Button(
            onClick = {
                vm.updateWork { it.copy(healthProfile = cur) }
                vm.message = "Профиль сохранён"
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Сохранить") }
        Spacer(Modifier.height(24.dp))
    }
}

// ======================= НА ГЛАВНОЙ =======================

@Composable
fun HealthSummary(vm: MainViewModel) {
    val w = vm.work
    val today = vm.today
    val norms = w.healthProfile?.let { HealthMath.norms(it, today) }
    val tot = HealthMath.totals(w.foodLog.filter { it.date == today.toString() })
    val water = HealthOps.water(w, today)
    val h = vm.health
    Card(onClick = { vm.tab = Tab.HEALTH }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CardIcon(Tab.HEALTH)
                Spacer(Modifier.width(8.dp))
                Text("Здоровье", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "${tot.kcal.roundToInt()}" + (norms?.let { " / ${it.kcal}" } ?: "") + " ккал",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("💧", "$water", "мл воды", Modifier.weight(1f))
                if (h != null && vm.healthGranted > 0) {
                    Metric("🚶", "${h.todaySteps}", "шагов", Modifier.weight(1f))
                    Metric("😴", if (h.lastSleep > 0) Fmt.hours(h.lastSleep) else "—", "сон", Modifier.weight(1f))
                } else {
                    Box(Modifier.weight(2f).clip(RoundedCornerShape(10.dp)).clickable { vm.updateWork { HealthOps.addWater(it, today, 250) } }.padding(6.dp)) {
                        Text("+ стакан воды", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
