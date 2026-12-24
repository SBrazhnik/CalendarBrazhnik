package app.calstats.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.calstats.AtRestFiles
import app.calstats.MainViewModel
import app.calstats.work.Car
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private fun carPhotoFile(ctx: Context): File =
    File(ctx.filesDir, "cars/${newId()}.jpg").apply { parentFile?.mkdirs() }

fun carCameraFile(ctx: Context): File =
    File(ctx.cacheDir, "camera/car_${newId()}.jpg").apply { parentFile?.mkdirs() }

fun carCameraUri(ctx: Context, file: File): Uri =
    FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)

suspend fun copyCarPhoto(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dest = carPhotoFile(ctx)
        val ok = ctx.contentResolver.openInputStream(uri)?.use { input ->
            AtRestFiles.writeFromStream(ctx, dest, input, 10L * 1024 * 1024)
        } != null
        if (!ok) { dest.delete(); null } else dest.relativeTo(ctx.filesDir).path
    }.getOrNull()
}

suspend fun downloadCarPhoto(ctx: Context, url: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(url.trim()).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 25_000
        c.setRequestProperty("User-Agent", "Zritm/Android")
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val dest = carPhotoFile(ctx)
            val ok = c.inputStream.use { input -> AtRestFiles.writeFromStream(ctx, dest, input, 10L * 1024 * 1024) } > 0
            if (!ok) { dest.delete(); null } else dest.relativeTo(ctx.filesDir).path
        } finally { c.disconnect() }
    }.getOrNull()
}

suspend fun loadCarBitmap(ctx: Context, path: String, sample: Int = 2): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val file = AtRestFiles.materialize(ctx, File(ctx.filesDir, path))
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })?.let { fixExifOrientation(file, it) }
    }.getOrNull()
}

suspend fun saveCarBitmap(ctx: Context, bmp: Bitmap): String? = withContext(Dispatchers.IO) {
    runCatching {
        val bytes = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 95, bytes)
        val dest = carPhotoFile(ctx)
        AtRestFiles.writeFromStream(ctx, dest, bytes.toByteArray().inputStream(), 10L * 1024 * 1024)
        dest.relativeTo(ctx.filesDir).path
    }.getOrNull()
}

@Composable
fun CarPhoto(path: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, path) { value = loadCarBitmap(ctx, path) }
    bmp?.let { Image(it.asImageBitmap(), "Фото автомобиля", modifier, contentScale = ContentScale.Crop) }
}

@Composable
fun CarPhotoDialog(vm: MainViewModel, car: Car, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var photo by remember(car.id) { mutableStateOf(car.photo) }
    var url by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var aiOpen by remember { mutableStateOf(false) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            busy = true; error = null
            scope.launch {
                val p = copyCarPhoto(ctx, uri)
                if (p != null) photo = p else error = "Не удалось сохранить фото"
                busy = false
            }
        }
    }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    val take = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val f = cameraFile; cameraFile = null
        if (ok && f != null) {
            busy = true; error = null
            scope.launch {
                val p = copyCarPhoto(ctx, Uri.fromFile(f))
                f.delete()
                if (p != null) photo = p else error = "Не удалось сохранить фото"
                busy = false
            }
        } else f?.delete()
    }
    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("Фото автомобиля") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (photo.isNotBlank()) CarPhoto(photo, Modifier.fillMaxWidth().heightIn(max = 220.dp).clip(RoundedCornerShape(12.dp)))
                OutlinedButton(enabled = !busy, onClick = { pick.launch("image/*") }, modifier = Modifier.fillMaxWidth()) { Text("Выбрать фото из галереи") }
                OutlinedButton(enabled = !busy, onClick = {
                    val f = carCameraFile(ctx); cameraFile = f; take.launch(carCameraUri(ctx, f))
                }, modifier = Modifier.fillMaxWidth()) { Text("Сфотографировать") }
                OutlinedTextField(url, { url = it }, label = { Text("Ссылка на фото из интернета") }, singleLine = true)
                OutlinedButton(enabled = !busy && url.isNotBlank(), onClick = {
                    busy = true; error = null
                    scope.launch {
                        val p = downloadCarPhoto(ctx, url)
                        if (p != null) { photo = p; url = "" } else error = "Не удалось скачать фото по ссылке"
                        busy = false
                    }
                }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Загрузка…" else "Скачать по ссылке") }
                if (photo.isNotBlank()) TextButton(enabled = !busy, onClick = { photo = "" }) { Text("Убрать фото") }
                if (photo.isNotBlank()) OutlinedButton(enabled = !busy, onClick = { aiOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("✨ ИИ-обработать фото") }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text("Фото хранится зашифрованно на телефоне.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(enabled = !busy, onClick = {
                vm.updateWork { ws -> ws.copy(cars = ws.cars.map { if (it.id == car.id) it.copy(photo = photo) else it }) }
                vm.message = if (photo.isBlank()) "Фото автомобиля убрано" else "Фото автомобиля сохранено"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("Отмена") } },
    )
    if (aiOpen && photo.isNotBlank()) {
        AiPhotoEditDialog(
            vm = vm,
            path = photo,
            onDismiss = { aiOpen = false },
            save = { bmp -> saveCarBitmap(ctx, bmp) },
            onSaved = { newPath -> photo = newPath; aiOpen = false },
        )
    }
}
