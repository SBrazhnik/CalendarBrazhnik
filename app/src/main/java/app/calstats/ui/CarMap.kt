package app.calstats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.Car
import app.calstats.work.CarEventType
import app.calstats.work.CarHints
import app.calstats.work.CarMath
import app.calstats.work.SplitMath
import app.calstats.work.newId
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private data class CarSpot(val key: String, val label: String, val emoji: String, val x: Float, val y: Float)

private val CAR_SPOTS = listOf(
    CarSpot("service", "ТО", "🔧", 0.79f, 0.48f),
    CarSpot("tires", "Шины", "🛞", 0.70f, 0.77f),
    CarSpot("insurance", "Страховка", "🛡", 0.50f, 0.25f),
    CarSpot("fuel", "Топливо", "⛽", 0.18f, 0.55f),
    CarSpot("fines", "Штрафы", "🚓", 0.50f, 0.65f),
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
                    Canvas(Modifier.fillMaxSize()) {
                        val ww = size.width
                        val hh = size.height
                        val stroke = 3.dp.toPx()
                        // кузов
                        val body = Path().apply {
                            moveTo(ww * 0.07f, hh * 0.60f)
                            lineTo(ww * 0.14f, hh * 0.45f)
                            lineTo(ww * 0.32f, hh * 0.42f)
                            lineTo(ww * 0.44f, hh * 0.28f)
                            lineTo(ww * 0.66f, hh * 0.28f)
                            lineTo(ww * 0.80f, hh * 0.43f)
                            lineTo(ww * 0.92f, hh * 0.46f)
                            lineTo(ww * 0.94f, hh * 0.60f)
                            close()
                        }
                        drawPath(body, line, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
                        // окна
                        drawLine(line, Offset(ww * 0.36f, hh * 0.42f), Offset(ww * 0.47f, hh * 0.31f), strokeWidth = stroke, cap = StrokeCap.Round)
                        drawLine(line, Offset(ww * 0.53f, hh * 0.31f), Offset(ww * 0.76f, hh * 0.43f), strokeWidth = stroke, cap = StrokeCap.Round)
                        // колёса
                        drawCircle(line, hh * 0.085f, Offset(ww * 0.27f, hh * 0.69f), style = Stroke(stroke))
                        drawCircle(line, hh * 0.038f, Offset(ww * 0.27f, hh * 0.69f), style = Stroke(stroke))
                        drawCircle(line, hh * 0.085f, Offset(ww * 0.73f, hh * 0.69f), style = Stroke(stroke))
                        drawCircle(line, hh * 0.038f, Offset(ww * 0.73f, hh * 0.69f), style = Stroke(stroke))
                        // дорога
                        drawLine(line.copy(alpha = 0.35f), Offset(ww * 0.03f, hh * 0.80f), Offset(ww * 0.97f, hh * 0.80f), strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
                    }
                    CAR_SPOTS.forEach { spot ->
                        val isActive = spot.key == selected
                        Box(
                            Modifier.offset(x = maxWidth * spot.x - 18.dp, y = maxHeight * spot.y - 18.dp).size(36.dp)
                                .clip(CircleShape)
                                .background(if (isActive) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                                .border(1.dp, if (isActive) accent else accent.copy(alpha = 0.45f), CircleShape)
                                .clickable { selected = spot.key },
                            contentAlignment = Alignment.Center,
                        ) { Text(spot.emoji, fontSize = 15.sp) }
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
            Text("${active.emoji} ${active.label}", style = MaterialTheme.typography.titleSmall)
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
