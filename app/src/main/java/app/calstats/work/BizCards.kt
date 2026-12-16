package app.calstats.work

import kotlinx.serialization.Serializable

/** Личная визитка: контакт для QR-кода и отправки в мессенджеры. */
@Serializable
data class BizCard(
    val id: String,
    val label: String = "",
    val firstName: String = "",
    val lastName: String = "",
    val org: String = "",
    val position: String = "",
    val phone: String = "",
    val phone2: String = "",
    val email: String = "",
    val site: String = "",
    val telegram: String = "",
    val address: String = "",
    val note: String = "",
) {
    val fullName: String get() = listOf(firstName.trim(), lastName.trim()).filter { it.isNotBlank() }.joinToString(" ")
    val title: String get() = label.ifBlank { fullName.ifBlank { org.ifBlank { "Визитка" } } }
    val hasContact: Boolean get() = fullName.isNotBlank() || org.isNotBlank() || phone.isNotBlank() || email.isNotBlank()
}

/** Сборка vCard 3.0 без интернета: этот текст кодируется в QR и отдаётся контактным приложениям. */
object BizCards {
    private fun esc(s: String): String = s.trim()
        .replace("\\", "\\\\")
        .replace(";", "\\;")
        .replace(",", "\\,")
        .replace("\n", "\\n")
        .replace("\r", "")

    private fun siteUrl(s: String): String {
        val t = s.trim()
        if (t.isEmpty()) return ""
        return if (t.startsWith("http://", true) || t.startsWith("https://", true)) t else "https://$t"
    }

    private fun tgUrl(s: String): String {
        val t = s.trim().removePrefix("@")
            .replace(Regex("^https?://t\\.me/", RegexOption.IGNORE_CASE), "")
            .removePrefix("t.me/")
        return if (t.isBlank()) "" else "https://t.me/$t"
    }

    fun vcard(c: BizCard): String = buildString {
        append("BEGIN:VCARD\r\nVERSION:3.0\r\n")
        append("N:").append(esc(c.lastName)).append(';').append(esc(c.firstName)).append(";;;\r\n")
        append("FN:").append(esc(c.fullName.ifBlank { c.org.ifBlank { "Контакт" } })).append("\r\n")
        if (c.org.isNotBlank()) append("ORG:").append(esc(c.org)).append("\r\n")
        if (c.position.isNotBlank()) append("TITLE:").append(esc(c.position)).append("\r\n")
        if (c.phone.isNotBlank()) append("TEL;TYPE=CELL:").append(c.phone.trim()).append("\r\n")
        if (c.phone2.isNotBlank()) append("TEL;TYPE=WORK:").append(c.phone2.trim()).append("\r\n")
        if (c.email.isNotBlank()) append("EMAIL;TYPE=INTERNET:").append(c.email.trim()).append("\r\n")
        siteUrl(c.site).takeIf { it.isNotBlank() }?.let { append("URL:").append(it).append("\r\n") }
        tgUrl(c.telegram).takeIf { it.isNotBlank() }?.let { append("URL;TYPE=Telegram:").append(it).append("\r\n") }
        if (c.address.isNotBlank()) append("ADR;TYPE=WORK:;;").append(esc(c.address)).append(";;;;\r\n")
        if (c.note.isNotBlank()) append("NOTE:").append(esc(c.note)).append("\r\n")
        append("END:VCARD\r\n")
    }
}
