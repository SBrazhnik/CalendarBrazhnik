package app.calstats.work

import java.time.LocalDate

/** QR-код кассового чека (ФНС): t=20261124T1530&s=1250.00&fn=…&i=…&fp=…&n=1 */
object Receipt {
    data class Info(val date: LocalDate, val amount: Long, val refund: Boolean, val key: String)

    fun parse(raw: String): Info? {
        if (!raw.contains("t=") || !raw.contains("s=")) return null
        val m = raw.trim().split('&').mapNotNull { p -> p.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0].lowercase() to it[1] } }.toMap()
        val t = m["t"] ?: return null
        val date = runCatching { LocalDate.of(t.take(4).toInt(), t.substring(4, 6).toInt(), t.substring(6, 8).toInt()) }.getOrNull() ?: return null
        val s = m["s"]?.replace(',', '.')?.toDoubleOrNull() ?: return null
        val amount = Math.round(s * 100)
        if (amount <= 0) return null
        val key = "qr:" + listOf(m["fn"], m["i"], m["fp"]).joinToString(":") { it.orEmpty() }
        return Info(date, amount, m["n"] == "2" || m["n"] == "4", key)
    }

    /** Разбор текста чека, распознанного на устройстве (фото): дата и сумма итога. */
    fun fromText(text: String, today: LocalDate): Info? {
        if (text.isBlank()) return null
        val t = text.replace('\u00A0', ' ').replace('\u202F', ' ')
        val dateRx = Regex("""(\d{1,2})[.\-/](\d{1,2})[.\-/](\d{2,4})""")
        val date = dateRx.find(t)?.let {
            val y = it.groupValues[3].toInt().let { v -> if (v < 100) 2000 + v else v }
            runCatching { LocalDate.of(y, it.groupValues[2].toInt(), it.groupValues[1].toInt()) }.getOrNull()
        } ?: today
        val noDates = dateRx.replace(t, " ")
        val numRx = Regex("""(?<!\d)(\d{1,3}(?: \d{3})+|\d{1,7})(?:[.,](\d{1,2}))?(?!\d)""")
        fun nums(line: String): List<Long> = numRx.findAll(line).mapNotNull { m ->
            val whole = m.groupValues[1].replace(" ", "").toLongOrNull() ?: return@mapNotNull null
            if (whole !in 1..1_000_000) return@mapNotNull null
            val frac = m.groupValues[2].padEnd(2, '0').toLongOrNull() ?: 0
            whole * 100 + frac
        }.toList()
        val keyRx = Regex("(?i)(итог|итого|всего|сумма|к оплате|total)")
        val keyLines = noDates.lines().filter { keyRx.containsMatchIn(it) }
        val amount = (keyLines.flatMap(::nums).maxOrNull() ?: noDates.lines().flatMap(::nums).maxOrNull()) ?: return null
        if (amount <= 0) return null
        val refund = Regex("(?i)(возврат|refund)").containsMatchIn(t)
        return Info(date, amount, refund, "ocr:" + t.hashCode() + ":" + amount + ":" + date)
    }
}
