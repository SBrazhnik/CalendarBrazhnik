package app.calstats

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Фоновые уведомления о новых личных сообщениях (проверка примерно раз в 15 минут). */
object ChatNotify {
    const val CHANNEL = "chat"
    const val WORK = "chat_notify"
    const val NOTIFY_ID = 4801
    @Volatile var chatVisible = false

    fun schedule(ctx: Context) {
        runCatching {
            val request = PeriodicWorkRequestBuilder<ChatNotifyWorker>(15, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    fun notify(ctx: Context, count: Int) {
        if (count <= 0 || chatVisible || !Cloud.loggedIn(ctx)) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Чат", NotificationManager.IMPORTANCE_HIGH))
        }
        val launch = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName) ?: Intent().setPackage(ctx.packageName)
        val pi = PendingIntent.getActivity(ctx, 4801, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle("Новое сообщение в чате")
            .setContentText(if (count == 1) "Вам написали в «Зелёном ритме»" else "Новых сообщений: $count")
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIFY_ID, n) }
    }
}

class ChatNotifyWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        if (!Cloud.loggedIn(app)) return Result.success()
        val inbox = runCatching { Messenger.inbox(app) }.getOrNull() ?: return Result.success()
        val pref = app.getSharedPreferences("chat_notify", Context.MODE_PRIVATE)
        val last = pref.getLong("last_id", -1L)
        val maxId = inbox.items.maxOfOrNull { it.id } ?: 0L
        if (last < 0L) {
            pref.edit().putLong("last_id", maxId).apply()
            return Result.success()
        }
        val fresh = inbox.items.count { it.to == inbox.meId && it.from != inbox.meId && it.readAt == null && it.id > last }
        if (fresh > 0) ChatNotify.notify(app, fresh)
        if (maxId > last) pref.edit().putLong("last_id", maxId).apply()
        return Result.success()
    }
}
