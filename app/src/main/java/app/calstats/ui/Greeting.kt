package app.calstats.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import java.io.File

/** Поздравления: текст по событию, открытка-картинка и отправка в мессенджер. */
object Greeting {
    /** Похоже на день рождения / праздник — показываем кнопку «Поздравить». */
    fun suits(title: String, allDay: Boolean): Boolean =
        Regex("(?iu)день рожд|\\bдр\\b|birthday|юбилей|годовщин|именин|свадьб|праздник|с новым годом|8 марта|23 февраля").containsMatchIn(title) || allDay

    /** «День рождения Ивана Петрова», «Иван — ДР», «Ivan's birthday» → «Иван». */
    fun name(title: String): String {
        var t = title.replace(Regex("(?iu)день рождения|\\bдр\\b|'s birthday|birthday|🎂|🎁|🎉|—|–|-|:"), " ").replace(Regex("\\s+"), " ").trim()
        if (t.isBlank()) return ""
        return t.split(' ').first().replaceFirstChar { it.uppercase() }
    }

    fun texts(title: String): List<String> {
        val n = name(title)
        val to = if (n.isNotBlank()) "$n, " else ""
        val bday = Regex("(?iu)день рожд|\\bдр\\b|birthday|юбилей").containsMatchIn(title)
        return if (bday) listOf(
            "${to}с днём рождения! 🎉 Пусть этот год будет лёгким и щедрым на радость, рядом будут любимые люди, а всё задуманное получается с первого раза.",
            "${to}поздравляю с днём рождения! Здоровья, спокойствия и вдохновения. Пусть каждый день приносит что-то хорошее 🎂",
            "${to}с днём рождения! Желаю, чтобы работа радовала, дом был полной чашей, а путешествия — частыми ✈️",
            "${to}от всей души поздравляю! Пусть мечты сбываются, а поводы для улыбки находятся каждый день 😊",
            "${to}с праздником! Тепла, удачи и людей, с которыми хорошо 💛",
        ) else listOf(
            "${to}поздравляю с праздником! Пусть этот день запомнится только хорошим 🎉",
            "${to}с праздником! Здоровья, радости и тёплых встреч 💛",
            "${to}от души поздравляю! Пусть всё задуманное получается ✨",
        )
    }

    data class Style(val title: String, val c1: Int, val c2: Int, val emoji: String)
    val STYLES = listOf(
        Style("Праздник", 0xFFFF7A59.toInt(), 0xFFFFC371.toInt(), "🎉"),
        Style("Нежный", 0xFFB993D6.toInt(), 0xFF8CA6DB.toInt(), "🌸"),
        Style("Зелёный ритм", 0xFF1F3A2B.toInt(), 0xFF4E8A5E.toInt(), "🎂"),
        Style("Ночь", 0xFF141E30.toInt(), 0xFF243B55.toInt(), "✨"),
    )

    /** Открытка 1080×1350 с текстом поздравления. */
    fun card(text: String, st: Style): Bitmap {
        val w = 1080; val h = 1350
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), st.c1, st.c2, Shader.TileMode.CLAMP) })
        // мягкие круги для объёма
        val soft = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x22FFFFFF }
        c.drawCircle(w * 0.85f, h * 0.12f, 260f, soft); c.drawCircle(w * 0.1f, h * 0.9f, 320f, soft)
        val emoji = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 200f; textAlign = Paint.Align.CENTER }
        c.drawText(st.emoji, w / 2f, 330f, emoji)
        val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD) }
        // подбираем размер, чтобы текст поместился
        var size = 74f
        var l: StaticLayout
        while (true) {
            tp.textSize = size
            l = StaticLayout.Builder.obtain(text, 0, text.length, tp, w - 160).setAlignment(Layout.Alignment.ALIGN_CENTER).setLineSpacing(0f, 1.15f).build()
            if (l.height <= h - 560 || size <= 34f) break
            size -= 4f
        }
        c.save(); c.translate(80f, 430f + ((h - 560) - l.height) / 2f); l.draw(c); c.restore()
        val sig = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 34f; textAlign = Paint.Align.CENTER }
        c.drawText("с любовью 💛", w / 2f, h - 70f, sig)
        return b
    }

    private fun saveCard(ctx: Context, bmp: Bitmap): android.net.Uri {
        val dir = File(ctx.cacheDir, "reports").apply { mkdirs() }
        val f = File(dir, "greeting.png")
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
    }

    /** Мессенджеры: название → пакеты (первый установленный). */
    val APPS = listOf(
        "Telegram" to listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram"),
        "WhatsApp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
        "MAX" to listOf("ru.oneme.app"),
        "VK" to listOf("com.vkontakte.android"),
        "SMS" to listOf("com.samsung.android.messaging", "com.google.android.apps.messaging"),
    )

    /** Полное имя из названия события: «День рождения Ивана Петрова» → «Ивана Петрова». */
    fun fullName(title: String): String =
        title.replace(Regex("(?iu)день рождения|\\bдр\\b|'s birthday|birthday|🎂|🎁|🎉|—|–|:"), " ").replace(Regex("\\s+"), " ").trim()

    /** Найти телефон человека в контактах по имени из события (разрешение на контакты уже есть — для дней рождения). */
    fun findContact(ctx: Context, title: String, contactId: Long = 0): Pair<String, String>? {
        if (!app.calstats.Birthdays.allowed(ctx)) return null
        val full = fullName(title).ifBlank { return null }
        // 1) Точно: тот самый контакт, из которого день рождения
        val bd = if (contactId > 0) null else app.calstats.Birthdays.load(ctx).firstOrNull { it.name.equals(full, true) }
        val id = if (contactId > 0) contactId else bd?.contactId ?: 0
        app.calstats.Birthdays.phone(ctx, id)?.let { return full to it }
        val words = full.split(' ').filter { it.length >= 2 }
        // Родительный падеж («Ивана») → основа («Иван»)
        fun stem(w: String) = if (w.length > 4) w.dropLast(1) else w
        val cand = ArrayList<Pair<String, String>>()
        runCatching {
            ctx.contentResolver.query(
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%" + stem(words.first()) + "%"), null,
            )?.use { cur -> while (cur.moveToNext()) cand += cur.getString(0).orEmpty() to cur.getString(1).orEmpty() }
        }
        // 2) По имени — только с начала слова: «Аня» не должна находить «Таню»
        fun hasWord(n: String, w: String) = Regex("(?iu)(^|[\\s.,-])" + Regex.escape(stem(w))).containsMatchIn(n)
        val ok = cand.filter { (n, _) -> words.all { w -> hasWord(n, w) } }.ifEmpty { cand.filter { (n, _) -> hasWord(n, words.first()) } }
        return ok.firstOrNull { it.first.equals(full, true) } ?: ok.maxByOrNull { (n, _) -> words.count { w -> hasWord(n, w) } }
    }

    /** Отправить человеку: WhatsApp — сразу в его чат (и с открыткой); остальные — открыть чат, текст в буфере. */
    fun sendTo(ctx: Context, f: app.calstats.work.Friend, text: String, bmp: Bitmap?, pkg: String?) {
        val digits = f.phone.filter { it.isDigit() }.let { if (it.length == 11 && it.startsWith("8")) "7" + it.drop(1) else it }
        if (bmp != null && f.messenger == "wa" && pkg != null && digits.isNotBlank()) {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"; setPackage(pkg)
                putExtra(Intent.EXTRA_STREAM, saveCard(ctx, bmp)); putExtra(Intent.EXTRA_TEXT, text)
                putExtra("jid", "$digits@s.whatsapp.net")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (runCatching { ctx.startActivity(i) }.isSuccess) return
        }
        if (bmp != null && f.messenger != "sms") { send(ctx, text, bmp, pkg); return }
        openChat(ctx, f, text)
    }

    fun installed(ctx: Context, pkgs: List<String>): String? =
        pkgs.firstOrNull { p -> runCatching { ctx.packageManager.getPackageInfo(p, 0) }.isSuccess }

    fun send(ctx: Context, text: String, bmp: Bitmap?, pkg: String?) {
        val i = Intent(Intent.ACTION_SEND).apply {
            if (bmp != null) {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, saveCard(ctx, bmp))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            if (pkg != null) setPackage(pkg)
        }
        runCatching {
            ctx.startActivity(if (pkg != null) i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) else Intent.createChooser(i, "Отправить поздравление").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.onFailure { ctx.startActivity(Intent.createChooser(i.setPackage(null), "Отправить поздравление").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }
}

@Composable
fun GreetingDialog(title: String, friend: app.calstats.work.Friend? = null, contactId: Long = 0, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val variants = remember(title) { Greeting.texts(title) }
    var idx by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf(variants[0]) }
    var withCard by remember { mutableStateOf(true) }
    var style by remember { mutableIntStateOf(0) }
    val bmp = remember(text, style, withCard) { if (withCard) Greeting.card(text, Greeting.STYLES[style]) else null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Поздравить") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Текст — можно изменить") }, minLines = 3)
                TextButton(onClick = { idx = (idx + 1) % variants.size; text = variants[idx] }) { Text("↻ Другой вариант") }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Открытка-картинка", Modifier.weight(1f))
                    Switch(withCard, { withCard = it })
                }
                if (withCard) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Greeting.STYLES.forEachIndexed { i, s -> FilterChip(selected = style == i, onClick = { style = i }, label = { Text(s.emoji + " " + s.title) }) }
                    }
                    bmp?.let { Image(it.asImageBitmap(), "Открытка", Modifier.fillMaxWidth().heightIn(max = 320.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Fit) }
                }
                Text("Отправить в", style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    // Сразу в чат с этим человеком: из «Близких», иначе — найденный в контактах телефона по имени
                    val fr = friend ?: remember(title) { app.calstats.work.Friends.byTitle(ctx, title) }
                    val contact = remember(title, fr) { if (fr == null || fr.phone.isBlank()) Greeting.findContact(ctx, title, contactId) else null }
                    val person = fr?.takeIf { it.phone.isNotBlank() || it.handle.isNotBlank() } ?: contact?.let { (n, ph) -> app.calstats.work.Friend("c", n, phone = ph) }
                    if (person != null) {
                        val first = person.name.split(' ').first()
                        listOf("wa" to Greeting.APPS[1].second, "tg" to Greeting.APPS[0].second, "max" to Greeting.APPS[2].second, "sms" to Greeting.APPS[4].second).forEach { (k, pkgs) ->
                            val pkg = remember(k) { Greeting.installed(ctx, pkgs) }
                            val preferred = fr != null && fr.messenger == k
                            if (pkg != null || k == "sms") AssistChip(onClick = {
                                Greeting.sendTo(ctx, person.copy(messenger = k), text, bmp, pkg)
                                onDismiss()
                            }, label = { Text((if (preferred) "★ " else "") + when (k) { "wa" -> "WhatsApp"; "tg" -> "Telegram"; "max" -> "MAX"; else -> "SMS" } + " · $first") })
                        }
                    }
                    Greeting.APPS.forEach { (name, pkgs) ->
                        val pkg = remember { Greeting.installed(ctx, pkgs) }
                        if (pkg != null) AssistChip(onClick = { Greeting.send(ctx, text, bmp, pkg); onDismiss() }, label = { Text(name) })
                    }
                    AssistChip(onClick = { Greeting.send(ctx, text, bmp, null); onDismiss() }, label = { Text("Другое…") })
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}
