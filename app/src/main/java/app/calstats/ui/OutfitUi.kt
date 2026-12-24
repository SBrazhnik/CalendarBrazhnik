package app.calstats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.MainViewModel
import app.calstats.work.GARMENT_CATEGORIES
import app.calstats.work.garmentCategoryList
import app.calstats.work.Garment
import app.calstats.work.Outfit
import app.calstats.work.PALETTE
import app.calstats.work.newId

/** Цвет вещи по названию («чёрный», «синий», #RRGGBB); если не распознан — из палитры. */
fun garmentColor(text: String, seed: String = ""): Color {
    val low = text.lowercase().trim()
    val named = listOf(
        "чёрн" to 0xFF2B2B2B, "черн" to 0xFF2B2B2B, "бел" to 0xFFE8E4D9, "сер" to 0xFF8A8A8A,
        "син" to 0xFF3F5F8A, "голуб" to 0xFF79A8C9, "красн" to 0xFFB34A4A, "бордов" to 0xFF7A3040,
        "зелен" to 0xFF4F7A5A, "зелён" to 0xFF4F7A5A, "беж" to 0xFFC9B79A, "корич" to 0xFF7A5A3F,
        "жёлт" to 0xFFD6B54A, "желт" to 0xFFD6B54A, "розов" to 0xFFD49AA8, "фиолет" to 0xFF7A5A9A,
        "оранж" to 0xFFD18A4A, "хаки" to 0xFF7A805A, "джинс" to 0xFF4F6A8A,
    )
    named.firstOrNull { low.contains(it.first) }?.let { return Color(it.second) }
    Regex("(?:#|0x)?([0-9a-f]{6})").find(low)?.let { m ->
        runCatching { return Color(("ff" + m.groupValues[1]).toLong(16).toInt()) }
    }
    val idx = (seed.ifBlank { text }.ifBlank { "одежда" }.hashCode() and 0x7fffffff) % PALETTE.size
    return Color(PALETTE[idx])
}

/** Мини-фигурка в одежде: цвета выбранных вещей на силуэте. */
@Composable
fun OutfitPreview(items: List<Garment>, modifier: Modifier = Modifier) {
    val byCat = items.groupBy { it.category }
    val outer = byCat["Верхняя одежда"]?.firstOrNull()
    val top = outer ?: byCat["Верх"]?.firstOrNull()
    val bottom = byCat["Низ"]?.firstOrNull()
    val shoes = byCat["Обувь"]?.firstOrNull()
    val topColor = top?.let { garmentColor(it.color, it.name) } ?: MaterialTheme.colorScheme.surfaceVariant
    val bottomColor = bottom?.let { garmentColor(it.color, it.name) } ?: MaterialTheme.colorScheme.surfaceVariant
    val shoesColor = shoes?.let { garmentColor(it.color, it.name) } ?: MaterialTheme.colorScheme.surfaceVariant
    val line = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.primary
    val neutral = MaterialTheme.colorScheme.surfaceVariant
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val cx = w / 2f
        val stroke = 2.2.dp.toPx()
        fun capsule(a: Offset, b: Offset, width: Float, fill: Color) {
            drawLine(line, a, b, strokeWidth = width + stroke * 1.6f, cap = StrokeCap.Round)
            drawLine(fill, a, b, strokeWidth = width, cap = StrokeCap.Round)
        }
        drawOval(accent.copy(alpha = 0.055f), Offset(cx - w * 0.43f, h * 0.03f), Size(w * 0.86f, h * 0.90f))
        drawOval(line.copy(alpha = 0.10f), Offset(cx - w * 0.25f, h * 0.955f), Size(w * 0.50f, h * 0.028f))

        // ноги в цвете низа
        val hipL = Offset(cx - w * 0.075f, h * 0.515f)
        val kneeL = Offset(cx - w * 0.10f, h * 0.705f)
        val ankleL = Offset(cx - w * 0.102f, h * 0.885f)
        val hipR = Offset(cx + w * 0.075f, h * 0.515f)
        val kneeR = Offset(cx + w * 0.10f, h * 0.705f)
        val ankleR = Offset(cx + w * 0.102f, h * 0.885f)
        capsule(hipL, kneeL, w * 0.095f, bottomColor)
        capsule(kneeL, ankleL, w * 0.074f, bottomColor)
        capsule(hipR, kneeR, w * 0.095f, bottomColor)
        capsule(kneeR, ankleR, w * 0.074f, bottomColor)
        listOf(cx - w * 0.115f, cx + w * 0.115f).forEach { x ->
            val top = Offset(x - w * 0.075f, h * 0.895f)
            val sz = Size(w * 0.15f, h * 0.036f)
            drawOval(shoesColor, top, sz)
            drawOval(line, top, sz, style = Stroke(stroke))
        }

        // руки в цвете верха/куртки
        val shoulderL = Offset(cx - w * 0.18f, h * 0.272f)
        val elbowL = Offset(cx - w * 0.255f, h * 0.405f)
        val wristL = Offset(cx - w * 0.235f, h * 0.545f)
        val shoulderR = Offset(cx + w * 0.18f, h * 0.272f)
        val elbowR = Offset(cx + w * 0.255f, h * 0.405f)
        val wristR = Offset(cx + w * 0.235f, h * 0.545f)
        capsule(shoulderL, elbowL, w * 0.064f, topColor)
        capsule(elbowL, wristL, w * 0.054f, topColor)
        capsule(shoulderR, elbowR, w * 0.064f, topColor)
        capsule(elbowR, wristR, w * 0.054f, topColor)
        listOf(wristL, wristR).forEach { c ->
            drawCircle(neutral, w * 0.034f, c)
            drawCircle(line, w * 0.034f, c, style = Stroke(stroke))
        }

        // шея и голова нейтральные
        drawRoundRect(
            neutral,
            topLeft = Offset(cx - w * 0.052f, h * 0.178f),
            size = Size(w * 0.104f, h * 0.09f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.045f, w * 0.045f),
        )
        drawRoundRect(
            line,
            topLeft = Offset(cx - w * 0.052f, h * 0.178f),
            size = Size(w * 0.104f, h * 0.09f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.045f, w * 0.045f),
            style = Stroke(stroke),
        )
        val head = Offset(cx, h * 0.118f)
        val headR = h * 0.064f
        drawCircle(neutral, headR, head)
        drawCircle(line, headR, head, style = Stroke(stroke))
        drawArc(
            line.copy(alpha = 0.35f), 205f, 130f, false,
            topLeft = Offset(head.x - headR, head.y - headR), size = Size(headR * 2, headR * 2),
            style = Stroke(stroke, cap = StrokeCap.Round),
        )

        // корпус в цвете верха/куртки
        val torso = Path().apply {
            moveTo(cx - w * 0.18f, h * 0.252f)
            cubicTo(cx - w * 0.245f, h * 0.252f, cx - w * 0.245f, h * 0.33f, cx - w * 0.165f, h * 0.385f)
            cubicTo(cx - w * 0.13f, h * 0.415f, cx - w * 0.12f, h * 0.47f, cx - w * 0.145f, h * 0.52f)
            lineTo(cx + w * 0.145f, h * 0.52f)
            cubicTo(cx + w * 0.12f, h * 0.47f, cx + w * 0.13f, h * 0.415f, cx + w * 0.165f, h * 0.385f)
            cubicTo(cx + w * 0.245f, h * 0.33f, cx + w * 0.245f, h * 0.252f, cx + w * 0.18f, h * 0.252f)
            close()
        }
        drawPath(torso, topColor)
        drawPath(torso, line, style = Stroke(stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}

@Composable
fun OutfitCard(
    outfit: Outfit,
    items: List<Garment>,
    today: String,
    onOpen: () -> Unit,
    onWear: () -> Unit,
) {
    Card(onClick = onOpen, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            OutfitPreview(items, Modifier.width(72.dp).height(126.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(outfit.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    items.joinToString(" · ") { it.name }.ifBlank { "Вещи не выбраны" },
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items.take(8).forEach { g ->
                        Box(Modifier.size(12.dp).clip(CircleShape).background(garmentColor(g.color, g.name)))
                    }
                }
                if (outfit.lastWorn == today) Text("Надет сегодня", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                else if (outfit.wears > 0) Text("Ношено раз: ${outfit.wears}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(8.dp))
            Button(onClick = onWear, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 6.dp)) { Text("Надеть") }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OutfitDialog(vm: MainViewModel, outfit: Outfit, onDismiss: () -> Unit) {
    val w = vm.work
    val exists = w.outfits.any { it.id == outfit.id }
    var name by remember { mutableStateOf(outfit.name) }
    var note by remember { mutableStateOf(outfit.note) }
    var selected by remember { mutableStateOf(outfit.itemIds.toSet()) }
    val selectedItems = w.wardrobe.filter { it.id in selected }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Образ" else "Новый образ") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name, { name = it }, label = { Text("Название: работа, прогулка, свидание…") }, singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutfitPreview(selectedItems, Modifier.width(96.dp).height(168.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("На силуэте", style = MaterialTheme.typography.labelLarge)
                        Text(
                            "Верх, низ и обувь окрашиваются в цвета выбранных вещей.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text("Выбрано: ${selectedItems.size}", style = MaterialTheme.typography.bodySmall)
                    }
                }
                Text("Вещи", style = MaterialTheme.typography.labelLarge)
                if (w.wardrobe.isEmpty()) Text("Сначала добавьте вещи гардероба.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                w.garmentCategoryList().forEach { cat ->
                    val list = w.wardrobe.filter { it.category == cat }
                    if (list.isNotEmpty()) {
                        Text(cat, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            list.forEach { g ->
                                FilterChip(
                                    selected = g.id in selected,
                                    onClick = { selected = if (g.id in selected) selected - g.id else selected + g.id },
                                    label = { Text(g.name + if (g.size.isNotBlank()) " · ${g.size}" else "") },
                                    leadingIcon = { Box(Modifier.size(10.dp).clip(CircleShape).background(garmentColor(g.color, g.name))) },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Заметка: куда надеть, с чем сочетать…") })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && selected.isNotEmpty(), onClick = {
                vm.updateWork { ws ->
                    val item = outfit.copy(name = name.trim(), note = note.trim(), itemIds = selected.toList())
                    if (ws.outfits.any { it.id == item.id }) ws.copy(outfits = ws.outfits.map { if (it.id == item.id) item else it })
                    else ws.copy(outfits = ws.outfits + item)
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { ws -> ws.copy(outfits = ws.outfits.filter { it.id != outfit.id }) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

/** Заготовка образа для вызова из гардероба. */
fun newOutfit() = Outfit(newId(), "")
