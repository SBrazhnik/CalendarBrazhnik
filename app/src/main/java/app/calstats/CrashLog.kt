package app.calstats

import android.content.Context
import android.os.Build
import java.io.File

/** Локальный журнал последнего необработанного сбоя: без отправки куда-либо. */
object CrashLog {
    private const val FILE = "last_crash.txt"
    @Volatile private var installed = false

    fun install(context: Context) {
        if (installed) return
        installed = true
        val app = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val info = buildString {
                    appendLine("Экран: ${currentScreen(app)}")
                    appendLine("Устройство: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})")
                    appendLine("Приложение: ${version(app)}")
                    appendLine("Поток: ${thread.name}")
                    appendLine(error.stackTraceToString().take(12000))
                }
                File(app.filesDir, FILE).writeText(info.take(20000))
            }
            if (previous != null) previous.uncaughtException(thread, error)
        }
    }

    fun read(context: Context): String? = runCatching {
        File(context.applicationContext.filesDir, FILE).takeIf { it.exists() }?.readText()?.takeIf { it.isNotBlank() }
    }.getOrNull()

    fun clear(context: Context) {
        runCatching { File(context.applicationContext.filesDir, FILE).delete() }
    }

    private fun version(app: Context): String = runCatching {
        val p = app.packageManager.getPackageInfo(app.packageName, 0)
        "${p.versionName} (${if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else @Suppress("DEPRECATION") p.versionCode})"
    }.getOrDefault("неизвестно")

    private fun currentScreen(app: Context): String {
        val p = app.getSharedPreferences("crash_state", Context.MODE_PRIVATE)
        return p.getString("screen", "неизвестно") ?: "неизвестно"
    }

    /** Запомнить последний экран/вкладку, чтобы журнал был полезнее. */
    fun note(context: Context, screen: String) {
        runCatching { context.applicationContext.getSharedPreferences("crash_state", Context.MODE_PRIVATE).edit().putString("screen", screen).apply() }
    }
}
