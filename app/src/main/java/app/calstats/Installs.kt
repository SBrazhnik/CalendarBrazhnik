package app.calstats

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

/**
 * Учёт установок.
 *  • Каждое приложение раз в 12 часов отмечается на zritm.ru: анонимный номер установки, версия, модель телефона.
 *    Никаких личных данных — ни email, ни контактов, ни содержимого.
 *  • У администратора (первый аккаунт на zritm.ru) приложение раз в час смотрит статистику и присылает уведомление
 *    о новых установках и скачиваниях APK.
 */
object Installs {
    const val ACTION_CHECK = "app.calstats.N_INSTALLS"
    private const val CH = "installs"
    private const val CH_DEV = "dev_messages"
    private const val HOST = "zritm.ru"
    private val json = Json { ignoreUnknownKeys = true }

    /** Номер установки не переносится в резервной копии: новый телефон — новая установка. */
    private fun sp(ctx: Context) = ctx.getSharedPreferences("install", Context.MODE_PRIVATE)

    fun iid(ctx: Context): String = sp(ctx).getString("iid", null) ?: UUID.randomUUID().toString().also { sp(ctx).edit().putString("iid", it).apply() }

    // ---------- отметка установки ----------

    fun helloIfDue(ctx: Context) {
        val app = ctx.applicationContext
        val p = sp(app)
        val ver = Updater.currentVersion(app)
        if (System.currentTimeMillis() - p.getLong("hello_at", 0) < 12 * 3600_000L && p.getLong("hello_ver", 0) == ver) return
        CoroutineScope(Dispatchers.IO).launch {
            val body = buildJsonObject {
                put("iid", iid(app)); put("ver", ver); put("sdk", Build.VERSION.SDK_INT)
                put("model", (Build.MANUFACTURER + " " + Build.MODEL).trim())
            }.toString()
            val ok = post("https://$HOST/api/index.php?r=hello", body, Cloud.token(app))
            if (ok) p.edit().putLong("hello_at", System.currentTimeMillis()).putLong("hello_ver", ver).apply()
        }
    }

    private fun post(url: String, body: String, token: String?): Boolean = runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000; c.readTimeout = 15_000
            c.instanceFollowRedirects = false
            c.requestMethod = "POST"; c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            c.setRequestProperty("User-Agent", Net.UA)
            token?.let { c.setRequestProperty("Authorization", "Bearer $it"); c.setRequestProperty("X-Auth-Token", it) }
            c.outputStream.use { it.write(body.toByteArray()) }
            c.responseCode in 200..299
        } finally { c.disconnect() }
    }.getOrDefault(false)

    // ---------- статистика для администратора ----------

    data class Item(val first: Long, val last: Long, val ver: Int, val model: String)
    data class Stats(
        val installs: Int, val active1: Int, val active7: Int, val active30: Int, val new1: Int, val new7: Int,
        val users: Int, val downloads: Int?, val latest: List<Item>, val at: Long,
    )

    /** null — не администратор (или ещё не проверено). */
    fun isAdmin(ctx: Context): Boolean = Cloud.loggedIn(ctx) && sp(ctx).getBoolean("admin", false)
    fun reset(ctx: Context) {
        sp(ctx).edit().remove("admin").remove("stats").remove("seen_installs").remove("seen_dl").apply()
        schedule(ctx)
    }
    fun notifyOn(ctx: Context) = sp(ctx).getBoolean("notify", true)
    fun setNotify(ctx: Context, v: Boolean) = sp(ctx).edit().putBoolean("notify", v).apply()

    fun cached(ctx: Context): Stats? = sp(ctx).getString("stats", null)?.let { runCatching { parse(json.parseToJsonElement(it).jsonObject, sp(ctx).getInt("dl", -1).takeIf { d -> d >= 0 }) }.getOrNull() }

    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()

    private fun parse(o: JsonObject, dl: Int?) = Stats(
        o.i("installs"), o.i("active1"), o.i("active7"), o.i("active30"), o.i("new1"), o.i("new7"), o.i("users"), dl,
        (o["latest"] as? JsonArray).orEmpty().map { it.jsonObject }.map { Item(it.l("first"), it.l("last"), it.i("ver"), it.s("model")) },
        o.l("now"),
    )

    /** Сумма скачиваний APK по всем сборкам на GitHub (включая обновления из приложения). */
    private fun downloads(): Int? = runCatching {
        var total = 0
        for (page in 1..5) {
            val c = URL("https://api.github.com/repos/${Updater.REPO}/releases?per_page=100&page=$page").openConnection() as HttpURLConnection
            c.setRequestProperty("Accept", "application/vnd.github+json"); c.setRequestProperty("User-Agent", "ZelenyiRitm")
            c.connectTimeout = 10_000; c.readTimeout = 20_000
            val a = try { if (c.responseCode != 200) return@runCatching null; json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonArray } finally { c.disconnect() }
            a.forEach { r -> (r.jsonObject["assets"] as? JsonArray).orEmpty().forEach { total += it.jsonObject.i("download_count") } }
            if (a.size < 100) break
        }
        total
    }.getOrNull()

    /** Загрузить статистику (в фоне). Возвращает null, если аккаунт не администратора или нет сети. */
    fun load(ctx: Context): Stats? {
        val token = Cloud.token(ctx) ?: return null
        val p = sp(ctx)
        val o = runCatching {
            val c = URL("https://$HOST/api/index.php?r=stats").openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000; c.readTimeout = 20_000
                c.setRequestProperty("User-Agent", Net.UA)
                c.setRequestProperty("Authorization", "Bearer $token"); c.setRequestProperty("X-Auth-Token", token)
                when (c.responseCode) {
                    200 -> json.parseToJsonElement(c.inputStream.bufferedReader().readText()).jsonObject
                    403 -> { p.edit().putBoolean("admin", false).putLong("admin_at", System.currentTimeMillis()).apply(); null }
                    else -> null
                }
            } finally { c.disconnect() }
        }.getOrNull() ?: return null
        if ((o["ok"] as? JsonPrimitive)?.booleanOrNull != true) return null
        val dl = downloads()
        p.edit().putBoolean("admin", true).putString("stats", o.toString()).also { e -> dl?.let { e.putInt("dl", it) } }.apply()
        return parse(o, dl ?: p.getInt("dl", -1).takeIf { it >= 0 })
    }

    /** Будильник раз в час — только для администратора (у остальных проверка раз в сутки, не админ ли). */
    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(ctx, 507, Intent(ctx, NotifyReceiver::class.java).setAction(ACTION_CHECK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        am.cancel(pi)
        if (!Cloud.loggedIn(ctx)) return
        val every = if (isAdmin(ctx)) 3600_000L else 3 * 3600_000L
        am.setInexactRepeating(AlarmManager.RTC, System.currentTimeMillis() + every, every, pi)
    }

    /** Фоновая проверка: новые установки и скачивания → уведомление (и в Telegram, если бот подключён). */
    fun check(ctx: Context) {
        val app = ctx.applicationContext
        if (!Cloud.loggedIn(app)) return
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { inboxCheck(app) }
            val p = sp(app)
            val prevInstalls = p.getInt("seen_installs", -1)
            val prevDl = p.getInt("seen_dl", -1)
            val wasAdmin = isAdmin(app)
            val s = load(app) ?: return@launch
            if (!wasAdmin) schedule(app)
            p.edit().putInt("seen_installs", s.installs).also { e -> s.downloads?.let { e.putInt("seen_dl", it) } }.apply()
            if (prevInstalls < 0 || !notifyOn(app)) return@launch // первый раз — только запоминаем
            val lines = ArrayList<String>()
            val newI = s.installs - prevInstalls
            if (newI > 0) {
                lines += "Новых установок: $newI · всего ${s.installs}"
                s.latest.take(minOf(newI, 5)).forEach { lines += "• ${it.model.ifBlank { "Телефон" }}, сборка ${it.ver}" }
            }
            val newD = if (s.downloads != null && prevDl >= 0) s.downloads - prevDl else 0
            if (newD > 0) lines += "Скачиваний APK: +$newD · всего ${s.downloads}"
            if (lines.isEmpty()) return@launch
            val title = if (newI > 0) "Приложение установили" else "Приложение скачали"
            post(app, title, lines)
            TelegramPush.send(app, "📲 $title\n\n" + lines.joinToString("\n"), "updates")
        }
    }

    /** Сообщения от разработчика и ответы в чате; администратору — новые обращения и благодарности. */
    private fun inboxCheck(app: Context) {
        val p = sp(app)
        val n = Account.inbox(app)
        val first = !p.contains("in_news")
        val prevNews = p.getInt("in_news", 0); val prevChat = p.getInt("in_chat", 0)
        val prevAdm = p.getInt("in_adm", 0); val prevThanks = p.getInt("in_thanks", 0)
        p.edit().putInt("in_news", n.news).putInt("in_chat", n.chat).putInt("in_adm", n.adminChat).putInt("in_thanks", n.thanks).apply()
        if (first) return
        if (n.news > prevNews) message(app, 4708, "Сообщение от разработчика", "Откройте приложение, чтобы прочитать", "inbox")
        if (n.chat > prevChat) message(app, 4709, "Ответ разработчика", "Новый ответ в «Обратной связи»", "feedback")
        if (n.adminChat > prevAdm) {
            message(app, 4710, "Новое обращение", "Непрочитанных в «Обратной связи»: ${n.adminChat}", null)
            TelegramPush.send(app, "💬 Новое обращение в «Обратной связи» — непрочитанных: ${n.adminChat}\nzritm.ru/app", "updates")
        }
        if (n.thanks > prevThanks) {
            message(app, 4711, "Вам отправили благодарность", "Всего отметок: ${n.thanks} — подробности в веб-кабинете", null)
            TelegramPush.send(app, "💛 Вам отправили благодарность за приложение (всего: ${n.thanks})\nzritm.ru/app", "updates")
        }
    }

    /** quick == null — открыть веб-кабинет (для администратора), иначе — экран приложения. */
    private fun message(ctx: Context, id: Int, title: String, text: String, quick: String?) {
        if (!DrinkReminder.canNotify(ctx)) return
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CH_DEV) == null) nm.createNotificationChannel(
                NotificationChannel(CH_DEV, "Сообщения разработчика", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Новости приложения и ответы в «Обратной связи»"
                })
        }
        val intent = if (quick == null) Intent(Intent.ACTION_VIEW, android.net.Uri.parse(Cloud.SITE + "/app/"))
        else Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP).putExtra(MainActivity.EXTRA_QUICK, quick)
        val pi = PendingIntent.getActivity(ctx, id, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val nb = NotificationCompat.Builder(ctx, CH_DEV).setSmallIcon(R.drawable.ic_notify).setColor(0xFF1F3A2B.toInt())
            .setContentTitle(title).setContentText(text).setContentIntent(pi).setAutoCancel(true).build()
        try {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(ctx).notify(id, nb)
        } catch (_: SecurityException) {
        }
    }

    private fun post(ctx: Context, title: String, lines: List<String>) {
        if (!DrinkReminder.canNotify(ctx)) return
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = ctx.getSystemService(NotificationManager::class.java)
            if (nm.getNotificationChannel(CH) == null) nm.createNotificationChannel(
                NotificationChannel(CH, "Установки приложения", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Для администратора: кто-то скачал или установил «Зелёный ритм»"
                })
        }
        val open = PendingIntent.getActivity(ctx, 707,
            Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_QUICK, "settings"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CH)
            .setSmallIcon(R.drawable.ic_notify).setColor(0xFF1F3A2B.toInt())
            .setContentTitle(title).setContentText(lines.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(lines.joinToString("\n")))
            .setContentIntent(open).setAutoCancel(true).build()
        try {
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(ctx).notify(4707, n)
        } catch (_: SecurityException) {
        }
    }
}
