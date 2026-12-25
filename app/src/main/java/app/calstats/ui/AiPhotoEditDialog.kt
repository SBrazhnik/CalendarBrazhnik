package app.calstats.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Bitmap.CompressFormat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.calstats.AiImage
import app.calstats.AtRestFiles
import app.calstats.MainViewModel
import app.calstats.RemoteConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File

@Composable
fun AiPhotoEditDialog(
    vm: MainViewModel,
    path: String,
    onDismiss: () -> Unit,
    save: suspend (Bitmap) -> String?,
    onSaved: (String) -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var source by remember(path) { mutableStateOf<Bitmap?>(null) }
    var prompt by remember { mutableStateOf(RemoteConfig.imagePrompt(ctx).ifBlank { "Аккуратно подкорректируй фото: выровняй освещение и цвет, убери мелкие дефекты, сделай фон аккуратным. Сохрани объект и его форму без изменений." }) }
    var imageModel by remember { mutableStateOf(RemoteConfig.imageModel(ctx)) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(path) {
        source = withContext(Dispatchers.IO) {
            runCatching {
                val file = AtRestFiles.materialize(ctx, File(ctx.filesDir, path))
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(file.path, opts)?.let { fixExifOrientation(file, it) }
            }.getOrNull()
        }
    }
    LaunchedEffect(Unit) {
        if (RemoteConfig.refresh(ctx)) {
            RemoteConfig.imagePrompt(ctx).takeIf { it.isNotBlank() }?.let { prompt = it }
            imageModel = RemoteConfig.imageModel(ctx)
        }
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("ИИ-обработка фото") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                source?.let { Image(it.asImageBitmap(), "Фото для ИИ", Modifier.fillMaxWidth().heightIn(max = 180.dp).background(Color.Black), contentScale = ContentScale.Fit) }
                OutlinedTextField(prompt, { prompt = it }, label = { Text("Что сделать с фото") }, minLines = 3, enabled = !busy)
                Text("Фото отправится в OpenAI Images API. Если вы вошли в zritm.ru — работает общий серверный ключ; иначе нужен ключ OpenAI в настройках помощника.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(enabled = source != null && prompt.isNotBlank() && !busy, onClick = {
                val bmp = source ?: return@TextButton
                busy = true; error = null
                scope.launch {
                    try {
                        val scale = (1280f / maxOf(bmp.width, bmp.height)).coerceAtMost(1f)
                        val sendBmp = if (scale < 0.999f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
                        val bytes = ByteArrayOutputStream().also { sendBmp.compress(CompressFormat.JPEG, 88, it) }.toByteArray()
                        val size = when {
                            bmp.width > bmp.height * 1.15 -> "1536x1024"
                            bmp.height > bmp.width * 1.15 -> "1024x1536"
                            else -> "1024x1024"
                        }
                        val result = withContext(Dispatchers.IO) { AiImage.edit(vm.aiEndpoint, vm.aiKey, prompt.trim(), bytes, size, filename = "photo.jpg", mime = "image/jpeg", ctx = ctx, model = imageModel) }
                        val edited = BitmapFactory.decodeByteArray(result, 0, result.size) ?: throw IllegalStateException("Не удалось прочитать ответ ИИ")
                        val saved = save(edited)
                        if (saved != null) onSaved(saved) else error = "Не удалось сохранить обработанное фото"
                    } catch (e: Exception) {
                        error = e.message ?: "Ошибка ИИ"
                    } finally { busy = false }
                }
            }) { Text(if (busy) "ИИ обрабатывает…" else "Обработать ИИ") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Отмена") } },
    )
}
