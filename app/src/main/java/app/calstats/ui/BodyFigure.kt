package app.calstats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import app.calstats.work.PersonSize

data class BodyZone(val key: String, val label: String, val x: Float, val y: Float)

/** Точки на силуэте: координаты — доли ширины/высоты рисунка. */
val BODY_ZONES = listOf(
    BodyZone("neck", "Шея", 0.50f, 0.205f),
    BodyZone("chest", "Грудь", 0.50f, 0.31f),
    BodyZone("waist", "Талия", 0.50f, 0.405f),
    BodyZone("hips", "Бёдра", 0.50f, 0.49f),
    BodyZone("back", "Спина", 0.36f, 0.33f),
    BodyZone("sleeve", "Рукав", 0.68f, 0.36f),
    BodyZone("inseam", "Шаг. шов", 0.59f, 0.73f),
    BodyZone("foot", "Стопа", 0.59f, 0.93f),
)

fun PersonSize.measure(key: String): String = when (key) {
    "neck" -> neck
    "chest" -> chest
    "waist" -> waist
    "hips" -> hips
    "back" -> back
    "sleeve" -> sleeve
    "inseam" -> inseam
    "foot" -> foot
    else -> ""
}

/** Нейтральный контур человека для мерок; рисуется вектором, без картинок. */
@Composable
fun BodyFigure(
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    highlight: BodyZone? = null,
    highlightColor: Color = Color.Unspecified,
) {
    val line = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color
    val accent = if (highlightColor == Color.Unspecified) MaterialTheme.colorScheme.primary else highlightColor
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val stroke = 4.5.dp.toPx()
        fun seg(a: Offset, b: Offset) = drawLine(line, a, b, strokeWidth = stroke, cap = StrokeCap.Round)
        // голова и шея
        drawCircle(line, h * 0.062f, Offset(cx, h * 0.12f), style = Stroke(stroke))
        seg(Offset(cx, h * 0.185f), Offset(cx, h * 0.235f))
        // корпус
        drawRoundRect(
            line,
            topLeft = Offset(cx - w * 0.19f, h * 0.23f),
            size = Size(w * 0.38f, h * 0.325f),
            cornerRadius = CornerRadius(w * 0.12f, w * 0.12f),
            style = Stroke(stroke),
        )
        // руки
        seg(Offset(cx - w * 0.19f, h * 0.27f), Offset(cx - w * 0.33f, h * 0.57f))
        seg(Offset(cx + w * 0.19f, h * 0.27f), Offset(cx + w * 0.33f, h * 0.57f))
        // ноги и стопы
        seg(Offset(cx - w * 0.09f, h * 0.555f), Offset(cx - w * 0.11f, h * 0.89f))
        seg(Offset(cx + w * 0.09f, h * 0.555f), Offset(cx + w * 0.11f, h * 0.89f))
        seg(Offset(cx - w * 0.11f, h * 0.89f), Offset(cx - w * 0.16f, h * 0.94f))
        seg(Offset(cx + w * 0.11f, h * 0.89f), Offset(cx + w * 0.16f, h * 0.94f))
        highlight?.let { z ->
            val c = Offset(w * z.x, h * z.y)
            drawCircle(accent.copy(alpha = 0.16f), radius = h * 0.055f, center = c)
            drawCircle(accent, radius = h * 0.055f, center = c, style = Stroke(2.dp.toPx()))
        }
    }
}

/** Карточка «Мой силуэт» в гардеробе: тап по точке показывает мерку. */
@Composable
fun WardrobeSilhouetteCard(
    person: PersonSize,
    selectedKey: String,
    onSelect: (String) -> Unit,
    onEdit: () -> Unit,
) {
    val selected = BODY_ZONES.firstOrNull { it.key == selectedKey } ?: BODY_ZONES.first()
    val value = person.measure(selected.key)
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(person.name, style = MaterialTheme.typography.titleMedium)
                    Text("Нажмите на точку на силуэте — покажу мерку", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = onEdit) { Text("Изменить") }
            }
            Box(Modifier.fillMaxWidth().height(350.dp), contentAlignment = Alignment.Center) {
                BoxWithConstraints(Modifier.width(180.dp).height(340.dp)) {
                    BodyFigure(Modifier.fillMaxSize(), highlight = selected)
                    BODY_ZONES.forEach { z ->
                        Box(
                            Modifier
                                .offset(x = maxWidth * z.x - 18.dp, y = maxHeight * z.y - 18.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .clickable { onSelect(z.key) },
                            contentAlignment = Alignment.Center,
                        ) {
                            val active = z.key == selected.key
                            Box(
                                Modifier
                                    .size(if (active) 15.dp else 10.dp)
                                    .clip(CircleShape)
                                    .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface)
                                    .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f), CircleShape),
                            )
                        }
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .clickable(onClick = onEdit).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(selected.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(value.ifBlank { "не указано" }, style = MaterialTheme.typography.titleMedium)
                }
                Text("изменить →", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SizeBadge("Одежда", person.clothing, Modifier.weight(1f))
                SizeBadge("Обувь", person.shoes, Modifier.weight(1f))
                SizeBadge("Рост", person.height, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun SizeBadge(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value.ifBlank { "—" }, style = MaterialTheme.typography.bodyMedium)
    }
}
