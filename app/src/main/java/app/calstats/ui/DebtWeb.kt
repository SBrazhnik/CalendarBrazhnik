package app.calstats.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.work.ME
import app.calstats.work.SplitMath
import app.calstats.work.Workspace
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/**
 * «Паутина долгов»: люди по кругу, стрелки — минимальные переводы, чтобы рассчитаться.
 * Нажатие на человека подсвечивает только его долги.
 */
@Composable
fun DebtWebCard(
    w: Workspace,
    bookMembers: List<String>,
    transfers: List<SplitMath.Transfer>,
    net: Map<String, Long>,
    selected: String?,
    onSelect: (String?) -> Unit,
) {
    val ids = bookMembers.distinct()
    if (ids.size < 2) return
    val nodeColor = MaterialTheme.colorScheme.primary
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Схема долгов", style = MaterialTheme.typography.titleMedium)
            Text(
                if (selected == null) "Нажмите на человека, чтобы увидеть только его долги"
                else "Нажмите ещё раз, чтобы показать всех",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            BoxWithConstraints(Modifier.fillMaxWidth().height(300.dp)) {
                val maxW = maxWidth
                val maxH = maxHeight
                val pos = ids.mapIndexed { i, _ ->
                    val a = (2 * Math.PI * i / ids.size) - Math.PI / 2
                    (0.5f + 0.34f * cos(a)).toFloat() to (0.50f + 0.32f * sin(a)).toFloat()
                }
                Canvas(Modifier.fillMaxSize()) {
                    fun point(i: Int) = Offset(size.width * pos[i].first, size.height * pos[i].second)
                    fun arrow(a: Offset, b: Offset, dim: Boolean) {
                        val dx = b.x - a.x
                        val dy = b.y - a.y
                        val len = kotlin.math.hypot(dx.toDouble(), dy.toDouble()).toFloat().coerceAtLeast(1f)
                        val nx = -dy / len
                        val ny = dx / len
                        val mid = Offset((a.x + b.x) / 2f, (a.y + b.y) / 2f)
                        val ctrl = Offset(mid.x + nx * len * 0.18f, mid.y + ny * len * 0.18f)
                        val path = Path().apply {
                            moveTo(a.x, a.y)
                            quadraticTo(ctrl.x, ctrl.y, b.x, b.y)
                        }
                        val alpha = if (dim) 0.18f else 0.95f
                        drawPath(path, nodeColor.copy(alpha = alpha), style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
                        val ang = atan2((b.y - ctrl.y).toDouble(), (b.x - ctrl.x).toDouble())
                        val head = 10.dp.toPx()
                        val left = Offset(
                            b.x - head * cos(ang - 0.45).toFloat(),
                            b.y - head * sin(ang - 0.45).toFloat(),
                        )
                        val right = Offset(
                            b.x - head * cos(ang + 0.45).toFloat(),
                            b.y - head * sin(ang + 0.45).toFloat(),
                        )
                        drawLine(nodeColor.copy(alpha = alpha), b, left, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                        drawLine(nodeColor.copy(alpha = alpha), b, right, strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    }
                    transfers.forEach { t ->
                        val i = ids.indexOf(t.from)
                        val j = ids.indexOf(t.to)
                        if (i >= 0 && j >= 0 && i != j) {
                            val dim = selected != null && selected != t.from && selected != t.to
                            arrow(point(i), point(j), dim)
                        }
                    }
                }
                ids.forEachIndexed { i, id ->
                    val x = maxW * pos[i].first - 40.dp
                    val y = maxH * pos[i].second - 30.dp
                    Column(
                        Modifier.offset(x = x, y = y).width(80.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(if (selected == id) null else id) }
                            .padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Avatar(w.person(id), 32.dp)
                        Text(
                            w.person(id)?.name ?: "?",
                            fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (selected == id) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
            if (selected != null) {
                val p = w.person(selected)
                val n = net[selected] ?: 0L
                val text = when {
                    n > 0 -> "Вам должны ${SplitMath.money(n)}"
                    n < 0 -> "Вы должны ${SplitMath.money(-n)}"
                    else -> "В расчёте"
                }
                Text("${p?.name ?: "?"}: $text", style = MaterialTheme.typography.bodyMedium, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
            }
        }
    }
}
