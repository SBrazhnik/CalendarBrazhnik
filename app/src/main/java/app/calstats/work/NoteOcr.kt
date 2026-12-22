package app.calstats.work

import android.content.Context
import android.net.Uri
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.calstats.AtRestFiles
import java.io.File

/** Распознавание текста фото заметки; используется и при открытии заметок, и фоновым Worker. */
object NoteOcr {
    suspend fun extract(ctx: Context, f: NoteFile): String {
        if (!f.isImage) return ""
        val mat = AtRestFiles.materialize(ctx, File(ctx.filesDir, f.path))
        val img = com.google.mlkit.vision.common.InputImage.fromFilePath(ctx, Uri.fromFile(mat))
        val task = com.google.mlkit.vision.text.TextRecognition
            .getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS).process(img)
        return com.google.android.gms.tasks.Tasks.await(task).text.trim().take(6000)
    }
}

class NoteOcrWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val store = WorkStore(app)
        val original = store.load()
        var w = original
        original.notes.forEach { n ->
            n.files.filter { it.isImage && it.ocr.isBlank() }.forEach { f ->
                val text = runCatching { NoteOcr.extract(app, f) }.getOrDefault("")
                if (text.isNotBlank()) w = w.copy(notes = w.notes.map { note ->
                    note.copy(files = note.files.map { x -> if (x.id == f.id) x.copy(ocr = text) else x })
                })
            }
        }
        if (w !== original) store.save(w)
        return Result.success()
    }
}

object NoteOcrScheduler {
    fun schedule(ctx: Context) {
        runCatching {
            val request = OneTimeWorkRequestBuilder<NoteOcrWorker>()
                .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                .build()
            WorkManager.getInstance(ctx.applicationContext)
                .enqueueUniqueWork("notes_ocr", ExistingWorkPolicy.KEEP, request)
        }
    }
}
