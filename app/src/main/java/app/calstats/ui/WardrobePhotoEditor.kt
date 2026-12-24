@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.min

private fun transformWardrobePhoto(src: Bitmap, rotation: Int, brightness: Float, square: Boolean): Bitmap {
    var bmp = src
    if (rotation % 360 != 0) {
        val m = Matrix().apply { postRotate(rotation.toFloat()) }
        bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
    }
    if (brightness != 0f) {
        val out = Bitmap.createBitmap(bmp.width, bmp.height, Bitmap.Config.ARGB_8888)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix(
                    floatArrayOf(
                        1f, 0f, 0f, 0f, brightness,
                        0f, 1f, 0f, 0f, brightness,
                        0f, 0f, 1f, 0f, brightness,
                        0f, 0f, 0f, 1f, 0f,
                    ),
                ),
            )
        }
        Canvas(out).drawBitmap(bmp, 0f, 0f, paint)
        bmp = out
    }
    if (square) {
        val side = min(bmp.width, bmp.height)
        bmp = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
    }
    return bmp
}

@Composable
fun WardrobePhotoEditorDialog(vm: app.calstats.MainViewModel, path: String, onDismiss: () -> Unit, onSaved: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember(path) { mutableStateOf<Bitmap?>(null) }
    var rotation by remember(path) { mutableStateOf(0) }
    var brightness by remember(path) { mutableStateOf(0f) }
    var square by remember(path) { mutableStateOf(false) }
    var removeBg by remember(path) { mutableStateOf(false) }
    var cutout by remember(path) { mutableStateOf<Bitmap?>(null) }
    var cutBusy by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var aiOpen by remember { mutableStateOf(false) }
    LaunchedEffect(path) { source = loadWardrobeBitmap(ctx, path, 1) }
    LaunchedEffect(removeBg, source) {
        val current = source
        if (removeBg && current != null) {
            cutBusy = true
            cutout = withContext(Dispatchers.Default) { runCatching { removePlainBackground(current) }.getOrNull() }
            cutBusy = false
        } else {
            cutout = null
        }
    }
    val preview = remember(source, cutout, rotation, brightness, square) {
        (cutout ?: source)?.let { transformWardrobePhoto(it, rotation, brightness, square) }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Обработка фото") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (preview == null) Text("Загрузка фото…", color = MaterialTheme.colorScheme.onSurfaceVariant)
                else Image(preview.asImageBitmap(), "Превью", Modifier.fillMaxWidth().heightIn(max = 260.dp).background(Color.Black), contentScale = ContentScale.Fit)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(onClick = { rotation = (rotation + 90) % 360 }) { Text("Повернуть 90°") }
                    FilterChip(square, { square = !square }, label = { Text("Квадрат") })
                    FilterChip(removeBg, { removeBg = !removeBg }, label = { Text(if (cutBusy) "Удаляю фон…" else "Удалить фон") })
                }
                Text("Яркость: ${brightness.toInt()}", style = MaterialTheme.typography.labelLarge)
                Slider(value = brightness, onValueChange = { brightness = it }, valueRange = -80f..80f)
                Text("Обработка выполняется локально на телефоне. Удаление фона — по однотонному цвету от краёв (без сети и ML-модели); лучше работает на простом фоне. Исходное фото не меняется — сохраняется новая копия.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                OutlinedButton(enabled = !busy && source != null, onClick = { aiOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("✨ ИИ-обработать фото") }
            }
        },
        confirmButton = {
            TextButton(enabled = preview != null && !busy, onClick = {
                val bmp = preview ?: return@TextButton
                busy = true
                error = null
                scope.launch {
                    val saved = saveWardrobeBitmap(ctx, bmp, png = removeBg && cutout != null)
                    if (saved != null) onSaved(saved) else error = "Не удалось сохранить фото"
                    busy = false
                    if (saved != null) onDismiss()
                }
            }) { Text(if (busy) "Сохранение…" else "Сохранить фото") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Отмена") } },
    )
    if (aiOpen) {
        AiPhotoEditDialog(
            vm = vm,
            path = path,
            onDismiss = { aiOpen = false },
            save = { bmp -> saveWardrobeBitmap(ctx, bmp) },
            onSaved = { newPath -> aiOpen = false; onSaved(newPath); onDismiss() },
        )
    }
}
