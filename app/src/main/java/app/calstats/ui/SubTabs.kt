@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import app.calstats.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip

/** Порядок и скрытые разделы модуля — у каждого пользователя свои. */
object SubTabsPrefs {
    private fun sp(ctx: Context) = ctx.getSharedPreferences("subtabs", Context.MODE_PRIVATE)
    fun order(ctx: Context, key: String): List<String> = sp(ctx).getString("o_$key", "")!!.split(',').filter { it.isNotBlank() }
    fun hidden(ctx: Context, key: String): Set<String> = sp(ctx).getString("h_$key", "")!!.split(',').filter { it.isNotBlank() }.toSet()
    fun save(ctx: Context, key: String, order: List<String>, hidden: Set<String>) =
        sp(ctx).edit().putString("o_$key", order.joinToString(",")).putString("h_$key", hidden.joinToString(",")).apply()
}

/** Компактный выбор раздела выпадающим списком вместо сетки плиток. */
@Composable
fun DropdownTabs(items: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val current = items.firstOrNull { it.first == selected }?.second ?: items.firstOrNull()?.second.orEmpty()
    androidx.compose.foundation.layout.Box(modifier) {
        androidx.compose.material3.OutlinedButton(onClick = { open = true }) { Text("$current  ▾", maxLines = 1) }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            items.forEach { (id, title) ->
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(title) },
                    onClick = { open = false; onSelect(id) },
                )
            }
        }
    }
}

/**
 * Разделы модуля чипами в несколько строк (без прокрутки вбок).
 * Последний чип «✎» — расставить порядок и скрыть ненужное.
 */
@Composable
fun SubTabs(key: String, items: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    var edit by remember { mutableStateOf(false) }
    val ids = items.map { it.first }
    val saved = remember(tick, key) { SubTabsPrefs.order(ctx, key) }
    val hidden = remember(tick, key) { SubTabsPrefs.hidden(ctx, key) }
    val ordered = (saved.filter { it in ids } + ids.filter { it !in saved })
    val visible = ordered.filter { it !in hidden }.ifEmpty { ordered }
    val title = items.toMap()
    // Текущий раздел скрыли — переходим на первый видимый
    LaunchedEffect(visible, selected) { if (selected !in visible && visible.isNotEmpty() && selected in ids) onSelect(visible.first()) }
    PillGrid(visible.map { it to title[it].orEmpty() }, selected, modifier, onEdit = { edit = true }, onSelect = onSelect)
    if (edit) {
        var order by remember { mutableStateOf(ordered) }
        var hid by remember { mutableStateOf(hidden) }
        AlertDialog(
            onDismissRequest = { edit = false },
            title = { Text("Разделы") },
            text = {
                Column {
                    Text("Порядок — стрелками, галочка — показывать.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    order.forEachIndexed { i, id ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(id !in hid, { on -> hid = if (on) hid - id else if (order.count { it !in hid } > 1) hid + id else hid })
                            Text(title[id].orEmpty(), Modifier.weight(1f))
                            TextButton(enabled = i > 0, onClick = { order = order.toMutableList().apply { add(i - 1, removeAt(i)) } }) { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_u), "Выше") }
                            TextButton(enabled = i < order.lastIndex, onClick = { order = order.toMutableList().apply { add(i + 1, removeAt(i)) } }) { androidx.compose.material3.Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_d), "Ниже") }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { SubTabsPrefs.save(ctx, key, order, hid); tick++; edit = false }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { SubTabsPrefs.save(ctx, key, emptyList(), emptySet()); tick++; edit = false }) { Text("Сбросить") } },
        )
    }
}


/**
 * Разделы сеткой ровных «пилюль» по 3 в ряд и черта под ними — как в «Профиль и настройки».
 * Последняя строка добивается пустыми ячейками, чтобы всё стояло по одной сетке.
 */
@Composable
fun PillGrid(items: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, columns: Int = 3, onEdit: (() -> Unit)? = null, onSelect: (String) -> Unit) {
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp)
    val cells: List<Pair<String, String>?> = items + (if (onEdit != null) listOf("__edit" to "✎") else emptyList())
    val rows = cells.chunked(columns)
    Column(modifier.fillMaxWidth().padding(top = 4.dp)) {
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                (row + List(columns - row.size) { null }).forEach { cell ->
                    if (cell == null) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    else {
                        val (id, t) = cell
                        val sel = id == selected
                        androidx.compose.foundation.layout.Box(
                            Modifier.weight(1f).height(40.dp)
                                .clip(shape)
                                .background(if (sel) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                                .clickable { if (id == "__edit") onEdit?.invoke() else onSelect(id) }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(t, style = MaterialTheme.typography.labelMedium, maxLines = 2, lineHeight = 13.sp,
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                color = if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
        }
        androidx.compose.material3.HorizontalDivider(Modifier.padding(top = 2.dp, bottom = 4.dp))
    }
}
