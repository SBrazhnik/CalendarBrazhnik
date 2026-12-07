package app.calstats

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import java.time.LocalDate
import java.time.MonthDay

/** Дни рождения из контактов телефона. */
data class Birthday(val name: String, val day: MonthDay, val year: Int?, val contactId: Long = 0, val lookup: String = "") {
    fun ageOn(d: LocalDate): Int? = year?.let { d.year - it }
    fun next(from: LocalDate): LocalDate {
        var d = day.atYear(from.year)
        if (d.isBefore(from)) d = day.atYear(from.year + 1)
        return d
    }
}

object Birthdays {
    fun allowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** Даты в контактах бывают «1990-05-12» и «--05-12» (без года). */
    fun parse(raw: String): Pair<MonthDay, Int?>? {
        val t = raw.trim()
        Regex("^(\\d{4})-(\\d{2})-(\\d{2})").find(t)?.let { m ->
            return runCatching { MonthDay.of(m.groupValues[2].toInt(), m.groupValues[3].toInt()) to m.groupValues[1].toInt() }.getOrNull()
        }
        Regex("^--(\\d{2})-?(\\d{2})").find(t)?.let { m ->
            return runCatching { MonthDay.of(m.groupValues[1].toInt(), m.groupValues[2].toInt()) to null }.getOrNull()
        }
        Regex("^(\\d{1,2})\\.(\\d{1,2})(?:\\.(\\d{4}))?").find(t)?.let { m ->
            return runCatching { MonthDay.of(m.groupValues[2].toInt(), m.groupValues[1].toInt()) to m.groupValues[3].toIntOrNull() }.getOrNull()
        }
        return null
    }

    fun load(ctx: Context): List<Birthday> {
        if (!allowed(ctx)) return emptyList()
        val out = ArrayList<Birthday>()
        runCatching {
            ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(ContactsContract.Data.DISPLAY_NAME, ContactsContract.CommonDataKinds.Event.START_DATE, ContactsContract.Data.CONTACT_ID, ContactsContract.Data.LOOKUP_KEY),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    val (md, y) = parse(c.getString(1) ?: continue) ?: continue
                    out += Birthday(name, md, y?.takeIf { it in 1900..2100 }, c.getLong(2), c.getString(3).orEmpty())
                }
            }
        }
        return out.distinctBy { it.name to it.day }
    }

    /**
     * Событие календаря «Елена Пронина – день рождения» дублирует день рождения из контактов —
     * его не показываем, раз уже есть строка 🎂 (с кнопкой «Поздравить»).
     */
    fun isDuplicate(title: String, names: Collection<String>): Boolean {
        if (names.isEmpty() || !Regex("(?iu)день рожд|birthday|\\bдр\\b").containsMatchIn(title)) return false
        val t = title.lowercase()
        return names.any { n -> n.isNotBlank() && t.contains(n.trim().lowercase()) }
    }

    /** Телефон контакта (основной, иначе первый). */
    fun phone(ctx: Context, contactId: Long): String? = if (contactId <= 0) null else runCatching {
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.IS_PRIMARY),
            "${ContactsContract.CommonDataKinds.Phone.CONTACT_ID} = ?", arrayOf(contactId.toString()),
            "${ContactsContract.CommonDataKinds.Phone.IS_PRIMARY} DESC",
        )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }.getOrNull()

    /** Открыть карточку человека в «Контактах» телефона. */
    fun open(ctx: Context, b: Birthday) {
        if (b.contactId <= 0) return
        val uri = ContactsContract.Contacts.getLookupUri(b.contactId, b.lookup)
            ?: android.content.ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, b.contactId)
        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, uri).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun text(b: Birthday, on: LocalDate): String = b.name + (b.ageOn(on)?.let { " — исполняется $it" } ?: "")
}
