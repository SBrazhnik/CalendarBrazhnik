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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.calstats.work.PersonSize
import app.calstats.R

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
    BodyZone("foot", "Стопа", 0.59f, 0.915f),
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
    gender: String = "",
) {
    val line = if (color == Color.Unspecified) MaterialTheme.colorScheme.onSurfaceVariant else color
    val accent = if (highlightColor == Color.Unspecified) MaterialTheme.colorScheme.primary else highlightColor
    val bodyFill = MaterialTheme.colorScheme.primary.copy(alpha = 0.17f)
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val stroke = 2.4.dp.toPx()

        fun capsule(a: Offset, b: Offset, width: Float, fill: Color = bodyFill) {
            drawLine(line, a, b, strokeWidth = width + stroke * 1.7f, cap = StrokeCap.Round)
            drawLine(fill, a, b, strokeWidth = width, cap = StrokeCap.Round)
        }

        // мягкий фон и тень под ногами
        drawOval(accent.copy(alpha = 0.055f), Offset(cx - w * 0.43f, h * 0.03f), Size(w * 0.86f, h * 0.90f))
        drawOval(line.copy(alpha = 0.10f), Offset(cx - w * 0.25f, h * 0.955f), Size(w * 0.50f, h * 0.028f))

        // ноги: два объёмных сегмента с коленом
        val hipL = Offset(cx - w * 0.075f, h * 0.515f)
        val kneeL = Offset(cx - w * 0.10f, h * 0.705f)
        val ankleL = Offset(cx - w * 0.102f, h * 0.885f)
        val hipR = Offset(cx + w * 0.075f, h * 0.515f)
        val kneeR = Offset(cx + w * 0.10f, h * 0.705f)
        val ankleR = Offset(cx + w * 0.102f, h * 0.885f)
        capsule(hipL, kneeL, w * 0.095f)
        capsule(kneeL, ankleL, w * 0.074f)
        capsule(hipR, kneeR, w * 0.095f)
        capsule(kneeR, ankleR, w * 0.074f)

        fun foot(centerX: Float) {
            val top = Offset(centerX - w * 0.075f, h * 0.895f)
            val sz = Size(w * 0.15f, h * 0.036f)
            drawOval(bodyFill, top, sz)
            drawOval(line, top, sz, style = Stroke(stroke))
        }
        foot(cx - w * 0.115f)
        foot(cx + w * 0.115f)

        // руки: плечо → локоть → кисть
        val shoulderL = Offset(cx - w * 0.18f, h * 0.272f)
        val elbowL = Offset(cx - w * 0.255f, h * 0.405f)
        val wristL = Offset(cx - w * 0.235f, h * 0.545f)
        val shoulderR = Offset(cx + w * 0.18f, h * 0.272f)
        val elbowR = Offset(cx + w * 0.255f, h * 0.405f)
        val wristR = Offset(cx + w * 0.235f, h * 0.545f)
        capsule(shoulderL, elbowL, w * 0.064f)
        capsule(elbowL, wristL, w * 0.054f)
        capsule(shoulderR, elbowR, w * 0.064f)
        capsule(elbowR, wristR, w * 0.054f)
        listOf(wristL, wristR).forEach { c ->
            drawCircle(bodyFill, w * 0.034f, c)
            drawCircle(line, w * 0.034f, c, style = Stroke(stroke))
        }

        // шея
        drawRoundRect(
            bodyFill,
            topLeft = Offset(cx - w * 0.052f, h * 0.178f),
            size = Size(w * 0.104f, h * 0.09f),
            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f),
        )
        drawRoundRect(
            line,
            topLeft = Offset(cx - w * 0.052f, h * 0.178f),
            size = Size(w * 0.104f, h * 0.09f),
            cornerRadius = CornerRadius(w * 0.045f, w * 0.045f),
            style = Stroke(stroke),
        )

        // плавный корпус с плечами, талией и бёдрами; пропорции зависят от выбранного пола
        val female = gender.startsWith("Жен", ignoreCase = true)
        val shoulder = if (female) w * 0.155f else w * 0.18f
        val shoulderOuter = if (female) w * 0.215f else w * 0.245f
        val shoulderMid = if (female) w * 0.145f else w * 0.165f
        val waistCtl = if (female) w * 0.115f else w * 0.13f
        val waistHalf = if (female) w * 0.105f else w * 0.12f
        val hipHalf = if (female) w * 0.17f else w * 0.145f
        val torso = Path().apply {
            moveTo(cx - shoulder, h * 0.252f)
            cubicTo(cx - shoulderOuter, h * 0.252f, cx - shoulderOuter, h * 0.33f, cx - shoulderMid, h * 0.385f)
            cubicTo(cx - waistCtl, h * 0.415f, cx - waistHalf, h * 0.47f, cx - hipHalf, h * 0.52f)
            lineTo(cx + hipHalf, h * 0.52f)
            cubicTo(cx + waistHalf, h * 0.47f, cx + waistCtl, h * 0.415f, cx + shoulderMid, h * 0.385f)
            cubicTo(cx + shoulderOuter, h * 0.33f, cx + shoulderOuter, h * 0.252f, cx + shoulder, h * 0.252f)
            close()
        }
        drawPath(torso, bodyFill)
        drawPath(torso, line, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // голова
        val head = Offset(cx, h * 0.118f)
        val headR = h * 0.064f
        drawCircle(bodyFill, headR, head)
        drawCircle(line, headR, head, style = Stroke(stroke))
        if (female) {
            // Длинные волосы: два мягких сегмента за головой и плечами.
            capsule(Offset(cx - w * 0.062f, h * 0.105f), Offset(cx - w * 0.085f, h * 0.245f), w * 0.035f, line.copy(alpha = 0.22f))
            capsule(Offset(cx + w * 0.062f, h * 0.105f), Offset(cx + w * 0.085f, h * 0.245f), w * 0.035f, line.copy(alpha = 0.22f))
        }
        drawArc(
            line.copy(alpha = 0.35f), 205f, 130f, false,
            topLeft = Offset(head.x - headR, head.y - headR), size = Size(headR * 2, headR * 2),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )

        highlight?.let { z ->
            val c = Offset(w * z.x, h * z.y)
            drawCircle(accent.copy(alpha = 0.18f), radius = h * 0.055f, center = c)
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
                    Text(person.name + if (person.gender.isNotBlank()) " · ${person.gender}" else "", style = MaterialTheme.typography.titleMedium)
                    Text(if (person.gender.isNotBlank()) "Силуэт: ${person.gender.lowercase()} · нажмите на точку — покажу мерку" else "Нажмите на точку на силуэте — покажу мерку", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                OutlinedButton(onClick = onEdit) { Text("Изменить") }
            }
            Box(Modifier.fillMaxWidth().height(350.dp), contentAlignment = Alignment.Center) {
                BoxWithConstraints(Modifier.width(180.dp).height(340.dp)) {
                    Image(
                        painterResource(if (person.gender.startsWith("Жен", ignoreCase = true)) R.drawable.body_female else R.drawable.body_male),
                        contentDescription = "Растровый силуэт для мерок",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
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
                    BODY_ZONES.forEach { z ->
                        val shown = person.measure(z.key)
                        if (shown.isNotBlank()) {
                            androidx.compose.material3.Text(
                                shown,
                                modifier = Modifier
                                    .offset(x = maxWidth * z.x + 8.dp, y = maxHeight * z.y - 14.dp)
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.86f), RoundedCornerShape(4.dp))
                                    .padding(horizontal = 2.dp, vertical = 1.dp),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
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
