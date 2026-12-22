package app.calstats.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.FinanceMath
import app.calstats.work.SplitMath
import app.calstats.work.Transaction
import app.calstats.work.TxType
import java.time.YearMonth
import java.time.LocalDate

private data class MapPart(val id: String, val name: String, val emoji: String, val color: Color, val amount: Long)
private data class MapTile(val part: MapPart, val rect: Rect)

private fun splitRect(rect: Rect, fraction: Float, vertical: Boolean): Pair<Rect, Rect> =
    if (vertical) {
        val cut = rect.left + rect.width * fraction
        Rect(rect.left, rect.top, cut, rect.bottom) to Rect(cut, rect.top, rect.right, rect.bottom)
    } else {
        val cut = rect.top + rect.height * fraction
        Rect(rect.left, rect.top, rect.right, cut) to Rect(rect.left, cut, rect.right, rect.bottom)
    }

/** Разбиение прямоугольника на плитки по суммам: простой slice-and-dice, без тяжёлых библиотек. */
private fun treemap(parts: List<MapPart>, width: Float, height: Float): List<MapTile> {
    if (parts.isEmpty() || width <= 0f || height <= 0f) return emptyList()
    val out = ArrayList<MapTile>()
    fun place(items: List<MapPart>, rect: Rect) {
        if (items.isEmpty()) return
        if (items.size == 1) {
            out += MapTile(items[0], rect)
            return
        }
        val total = items.sumOf { it.amount }.toDouble().coerceAtLeast(1.0)
        var sum = 0L
        var split = 1
        for (i in 0 until items.size - 1) {
            sum += items[i].amount
            split = i + 1
            if (sum / total >= 0.5) break
        }
        val first = items.take(split)
        val rest = items.drop(split)
        val frac = (first.sumOf { it.amount } / total).toFloat().coerceIn(0.02f, 0.98f)
        val vertical = rect.width >= rect.height
        val (a, b) = splitRect(rect, frac, vertical)
        place(first, a)
        place(rest, b)
    }
    place(parts, Rect(0f, 0f, width, height))
    return out
}

/** «Карта денег»: плитки категорий, нажатие показывает операции категории. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MoneyMapPanel(vm: MainViewModel, range: FinRange, onTx: (Transaction) -> Unit) {
    val w = vm.work
    var income by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<String?>(null) }
    var categoryMenu by remember { mutableStateOf(false) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    val type = if (income) TxType.INCOME else TxType.EXPENSE
    val txs = remember(w.transactions, range.from, range.to, income) {
        FinanceMath.inRange(w.transactions, range.from, range.to).filter { it.type == type }
    }
    val parts = remember(txs, w.finCategories) {
        txs.groupBy { it.categoryId }
            .map { (id, list) ->
                val c = id?.let { w.category(it) }
                MapPart(
                    id = id.orEmpty(), name = c?.name ?: "Без категории", emoji = c?.emoji ?: "🏷",
                    color = c?.color?.let { Color(it) } ?: Color.Gray, amount = list.sumOf { it.amount },
                )
            }
            .filter { it.amount > 0 }
            .sortedByDescending { it.amount }
    }
    val total = parts.sumOf { it.amount }
    val tiles = remember(parts, size) { treemap(parts, size.width.toFloat(), size.height.toFloat()) }
    val selectedPart = parts.firstOrNull { it.id == selected }

    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Карта денег", style = MaterialTheme.typography.titleMedium)
                    Text(
                        range.label + " · " + (if (income) "доходы" else "расходы") + " " + SplitMath.money(total),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                FilterChip(selected = !income, onClick = { income = false; selected = null }, label = { Text("Расходы") })
                FilterChip(selected = income, onClick = { income = true; selected = null }, label = { Text("Доходы") })
            }
            if (parts.isEmpty()) {
                Text("За выбранный период операций нет.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Box(Modifier.fillMaxWidth().height(210.dp)) {
                    Canvas(
                        Modifier.fillMaxWidth().height(210.dp)
                            .onSizeChanged { size = it }
                            .pointerInput(parts, size) {
                                detectTapGestures { p ->
                                    val hit = tiles.firstOrNull { it.rect.contains(p) }?.part?.id
                                    if (hit != null) selected = if (selected == hit) null else hit
                                }
                            },
                    ) {
                        tiles.forEach { tile ->
                            val r = tile.rect
                            val gap = 2.dp.toPx()
                            val inset = Rect(r.left + gap, r.top + gap, r.right - gap, r.bottom - gap)
                            val active = selected == tile.part.id
                            drawRect(
                                color = if (selected == null || active) tile.part.color else tile.part.color.copy(alpha = 0.35f),
                                topLeft = Offset(inset.left, inset.top),
                                size = androidx.compose.ui.geometry.Size(inset.width, inset.height),
                            )
                            if (active) drawRect(
                                color = Color.White.copy(alpha = 0.9f),
                                topLeft = Offset(inset.left, inset.top),
                                size = androidx.compose.ui.geometry.Size(inset.width, inset.height),
                                style = Stroke(2.dp.toPx()),
                            )
                        }
                    }
                }
                Box {
                    androidx.compose.material3.OutlinedButton(onClick = { categoryMenu = true }) {
                        Text((selectedPart?.let { "${it.emoji} ${it.name}" } ?: "Выберите категорию") + "  ▾")
                    }
                    androidx.compose.material3.DropdownMenu(expanded = categoryMenu, onDismissRequest = { categoryMenu = false }) {
                        parts.forEach { part ->
                            androidx.compose.material3.DropdownMenuItem(
                                text = { Text("${part.emoji} ${part.name} · ${SplitMath.money(part.amount)} · ${part.amount * 100 / total.coerceAtLeast(1)}%") },
                                onClick = { categoryMenu = false; selected = part.id },
                            )
                        }
                    }
                }
                if (selectedPart != null) {
                    Column(Modifier.fillMaxWidth().padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "${selectedPart.emoji} ${selectedPart.name} · ${SplitMath.money(selectedPart.amount)} · " +
                                "${(selectedPart.amount * 100 / total.coerceAtLeast(1))}%",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text("Нажмите на категорию в списке или на плитку на карте.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        txs.filter { it.categoryId.orEmpty() == selectedPart.id }.sortedByDescending { it.amount }.take(12).forEach { tx ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { onTx(tx) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(tx.note.ifBlank { "Без описания" }, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                                Text(tx.date.take(10), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("  " + SplitMath.money(tx.amount), style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Text("Выберите категорию в списке или нажмите на плитку карты — покажу операции.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
