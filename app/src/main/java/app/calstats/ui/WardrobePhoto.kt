package app.calstats.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import app.calstats.AtRestFiles
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private fun wardrobePhotoFile(ctx: Context): File =
    File(ctx.filesDir, "wardrobe/${newId()}.jpg").apply { parentFile?.mkdirs() }

suspend fun loadWardrobeBitmap(ctx: Context, path: String, sample: Int = 4): Bitmap? = withContext(Dispatchers.IO) {
    fun decode(s: Int): Bitmap? = runCatching {
        val file = AtRestFiles.materialize(ctx, File(ctx.filesDir, path))
        BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = s })?.let { fixExifOrientation(file, it) }
    }.getOrNull()
    decode(sample) ?: if (sample == 1) decode(2) else null
}

suspend fun saveWardrobeBitmap(ctx: Context, bmp: Bitmap, png: Boolean = false): String? = withContext(Dispatchers.IO) {
    runCatching {
        val bytes = java.io.ByteArrayOutputStream()
        bmp.compress(if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG, if (png) 100 else 95, bytes)
        val dest = wardrobePhotoFile(ctx)
        AtRestFiles.writeFromStream(ctx, dest, bytes.toByteArray().inputStream(), 10L * 1024 * 1024)
        dest.relativeTo(ctx.filesDir).path
    }.getOrNull()
}

fun wardrobeCameraFile(ctx: Context): File =
    File(ctx.cacheDir, "camera/wardrobe_${newId()}.jpg").apply { parentFile?.mkdirs() }

fun wardrobeCameraUri(ctx: Context, file: File): Uri =
    FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)

/** Сохраняет выбранное из галереи фото вещи в зашифрованную папку приложения. */
suspend fun copyWardrobePhoto(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val dest = wardrobePhotoFile(ctx)
        val ok = ctx.contentResolver.openInputStream(uri)?.use { input ->
            AtRestFiles.writeFromStream(ctx, dest, input, 10L * 1024 * 1024)
        } != null
        if (!ok) { dest.delete(); null } else dest.relativeTo(ctx.filesDir).path
    }.getOrNull()
}

/** Скачивает фото по ссылке и сохраняет локальной зашифрованной копией. */
suspend fun downloadWardrobePhoto(ctx: Context, url: String): String? = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(url.trim()).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 25_000
        c.setRequestProperty("User-Agent", "Zritm/Android")
        try {
            if (c.responseCode !in 200..299) error("HTTP ${c.responseCode}")
            val dest = wardrobePhotoFile(ctx)
            val ok = c.inputStream.use { input -> AtRestFiles.writeFromStream(ctx, dest, input, 10L * 1024 * 1024) } > 0
            if (!ok) { dest.delete(); null } else dest.relativeTo(ctx.filesDir).path
        } finally {
            c.disconnect()
        }
    }.getOrNull()
}

@Composable
fun WardrobePhoto(path: String, modifier: Modifier) {
    val ctx = LocalContext.current
    val bmp by produceState<Bitmap?>(null, path) { value = loadWardrobeBitmap(ctx, path) }
    bmp?.let { Image(it.asImageBitmap(), "Фото вещи", modifier, contentScale = ContentScale.Crop) }
}
