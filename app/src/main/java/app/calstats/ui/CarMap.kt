package app.calstats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.Fmt
import app.calstats.R
import app.calstats.MainViewModel
import app.calstats.work.Car
import app.calstats.work.CarEventType
import app.calstats.work.CarHints
import app.calstats.work.CarMath
import app.calstats.work.carEventIcon
import app.calstats.work.SplitMath
import app.calstats.work.newId
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private data class CarSpot(val key: String, val label: String, val emoji: String, val x: Float, val y: Float, val type: CarEventType? = null)

private val CAR_SPOTS = listOf(
    CarSpot("service", "ТО", "🔧", 0.79f, 0.48f, CarEventType.SERVICE),
    CarSpot("tires", "Шины", "🛞", 0.70f, 0.77f, CarEventType.TIRES),
    CarSpot("insurance", "Страховка", "🛡", 0.50f, 0.25f, CarEventType.INSURANCE),
    CarSpot("fuel", "Топливо", "⛽", 0.18f, 0.55f, CarEventType.FUEL),
    CarSpot("fines", "Штрафы", "🚓", 0.50f, 0.65f, CarEventType.FINE),
)

/** Схема обслуживания авто: нажмите на метку на машине — покажу сроки и суммы. */
@Composable
fun CarServiceCard(vm: MainViewModel, car: Car) {
    val w = vm.work
    val today = vm.today
    val events = remember(w.carEvents, car.id) { w.carEvents.filter { it.carId == car.id } }
    var selected by remember { mutableStateOf("service") }
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val active = CAR_SPOTS.firstOrNull { it.key == selected } ?: CAR_SPOTS.first()
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Схема обслуживания", style = MaterialTheme.typography.titleMedium)
            Text("Нажмите на метку на машине", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Box(Modifier.fillMaxWidth().height(188.dp), contentAlignment = Alignment.Center) {
                BoxWithConstraints(Modifier.width(320.dp).height(178.dp)) {
                    Canvas(Modifier.fillMaxSize().alpha(0f)) {
                        val ww = size.width
                        val hh = size.height
                        val stroke = 3.dp.toPx()
                        // Кузов в духе современного shooting brake: длинная крыша, низкий клиренс.
                        val body = Path().apply {
                            moveTo(ww * 0.05f, hh * 0.62f)
                            quadraticBezierTo(ww * 0.07f, hh * 0.55f, ww * 0.13f, hh * 0.49f)
                            lineTo(ww * 0.24f, hh * 0.45f)
                            lineTo(ww * 0.36f, hh * 0.33f)
                            quadraticBezierTo(ww * 0.41f, hh * 0.27f, ww * 0.49f, hh * 0.27f)
                            lineTo(ww * 0.69f, hh * 0.27f)
                            quadraticBezierTo(ww * 0.80f, hh * 0.28f, ww * 0.87f, hh * 0.37f)
                            lineTo(ww * 0.94f, hh * 0.42f)
                            quadraticBezierTo(ww * 0.98f, hh * 0.45f, ww * 0.98f, hh * 0.57f)
                            lineTo(ww * 0.95f, hh * 0.64f)
                            lineTo(ww * 0.06f, hh * 0.64f)
                            close()
                        }
                        drawPath(body, Brush.verticalGradient(listOf(accent.copy(alpha = 0.30f), accent.copy(alpha = 0.08f))))
                        drawPath(body, line, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        // Стеклянная линия крыши.
                        val glass = Path().apply {
                            moveTo(ww * 0.40f, hh * 0.44f)
                            lineTo(ww * 0.46f, hh * 0.32f)
                            lineTo(ww * 0.71f, hh * 0.32f)
                            lineTo(ww * 0.82f, hh * 0.44f)
                            close()
                        }
                        drawPath(glass, accent.copy(alpha = 0.35f))
                        drawPath(glass, line, style = Stroke(stroke * 0.7f, join = StrokeJoin.Round))
                        drawLine(line, Offset(ww * 0.56f, hh * 0.32f), Offset(ww * 0.56f, hh * 0.44f), strokeWidth = stroke * 0.6f)
                        // Дверные ручки и свет.
                        drawLine(line.copy(alpha = 0.55f), Offset(ww * 0.52f, hh * 0.50f), Offset(ww * 0.60f, hh * 0.50f), strokeWidth = stroke * 0.6f, cap = StrokeCap.Round)
                        drawLine(accent, Offset(ww * 0.89f, hh * 0.46f), Offset(ww * 0.94f, hh * 0.48f), strokeWidth = stroke * 1.3f, cap = StrokeCap.Round)
                        drawLine(accent, Offset(ww * 0.07f, hh * 0.56f), Offset(ww * 0.10f, hh * 0.56f), strokeWidth = stroke * 1.3f, cap = StrokeCap.Round)
                        // Колёса с дисками.
                        listOf(ww * 0.26f, ww * 0.76f).forEach { wheelX ->
                            drawCircle(accent.copy(alpha = 0.15f), hh * 0.095f, Offset(wheelX, hh * 0.70f))
                            drawCircle(line, hh * 0.095f, Offset(wheelX, hh * 0.70f), style = Stroke(stroke))
                            drawCircle(accent.copy(alpha = 0.7f), hh * 0.045f, Offset(wheelX, hh * 0.70f))
                            drawCircle(line.copy(alpha = 0.6f), hh * 0.028f, Offset(wheelX, hh * 0.70f), style = Stroke(stroke * 0.55f))
                        }
                        // Дорога и тень.
                        drawLine(line.copy(alpha = 0.22f), Offset(ww * 0.04f, hh * 0.82f), Offset(ww * 0.96f, hh * 0.82f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(line.copy(alpha = 0.10f), Offset(ww * 0.12f, hh * 0.87f), Offset(ww * 0.88f, hh * 0.87f), strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
                    }
                    Image(
                        painterResource(R.drawable.car_hero),
                        contentDescription = "Иллюстрация автомобиля",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                    CAR_SPOTS.forEach { spot ->
                        val isActive = spot.key == selected
                        Box(
                            Modifier.offset(x = maxWidth * spot.x - 18.dp, y = maxHeight * spot.y - 18.dp).size(36.dp)
                                .clip(CircleShape)
                                .background(if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                .border(1.dp, if (isActive) accent else accent.copy(alpha = 0.45f), CircleShape)
                                .clickable { selected = spot.key },
                            contentAlignment = Alignment.Center,
                        ) { CatGlyph(spot.type?.let { carEventIcon(w, it) }.orEmpty(), spot.emoji) }
                    }
                }
            }
            val lines = when (selected) {
                "service" -> {
                    val n = CarMath.nextService(car, events, today)
                    listOf(
                        "Следующее ТО: " + (n?.let {
                            listOfNotNull(
                                it.km?.let { km -> "на $km км" + (it.kmLeft?.let { left -> " (осталось $left)" } ?: "") },
                                it.date?.let { d -> "до ${Fmt.date(d)}" },
                            ).joinToString(" или ")
                        } ?: "не рассчитано — запишите последнее ТО"),
                    )
                }
                "tires" -> {
                    val hint = CarHints.tires(events, car.id, today)
                    val last = events.filter { it.type == CarEventType.TIRES }.maxByOrNull { it.date }
                    listOf(hint ?: "Сейчас сезонная подсказка не требуется", last?.let { "Последняя запись по шинам: ${Fmt.date(LocalDate.parse(it.date))}" } ?: "Записей по шинам пока нет")
                }
                "insurance" -> listOf(
                    car.osagoUntil?.let { d -> "ОСАГО до ${Fmt.date(LocalDate.parse(d))}" + daysSuffix(today, d) } ?: "ОСАГО не указана",
                    car.kaskoUntil?.let { d -> "КАСКО до ${Fmt.date(LocalDate.parse(d))}" + daysSuffix(today, d) } ?: "КАСКО не указана",
                )
                "fuel" -> listOf(
                    "Расход: " + (CarMath.consumption(events, car.id)?.let { "%.1f л/100 км".format(it) } ?: "—"),
                    "Пробег: " + (CarMath.lastKm(events, car.id)?.let { "%,d км".format(it).replace(',', ' ') } ?: "—") +
                        " · за месяц: " + SplitMath.money(CarMath.monthCost(events, car.id, YearMonth.from(today))),
                )
                "fines" -> {
                    val fines = events.filter { it.type == CarEventType.FINE && it.unpaid }.sortedByDescending { it.date }
                    if (fines.isEmpty()) listOf("Неоплаченных штрафов нет")
                    else listOf("Неоплаченных штрафов: ${fines.size} на ${SplitMath.money(fines.sumOf { it.cost })}") +
                        fines.take(2).map { f ->
                            val left = ChronoUnit.DAYS.between(today, CarHints.discountUntil(f))
                            "🚓 ${Fmt.date(LocalDate.parse(f.date))} · ${SplitMath.money(f.cost)}" +
                                if (left >= 0) " — со скидкой до ${Fmt.dateNoYear(CarHints.discountUntil(f))}" else " — скидка истекла"
                        }
                }
                else -> emptyList()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CatGlyph(active.type?.let { carEventIcon(w, it) }.orEmpty(), active.emoji)
                Spacer(Modifier.width(6.dp))
                Text(active.label, style = MaterialTheme.typography.titleSmall)
            }
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface) }
        }
    }
}

private fun daysSuffix(today: LocalDate, date: String): String = runCatching {
    val d = LocalDate.parse(date)
    val left = ChronoUnit.DAYS.between(today, d)
    when {
        left < 0 -> " — просрочено"
        left <= 30 -> " — осталось $left дн."
        else -> ""
    }
}.getOrDefault("")
