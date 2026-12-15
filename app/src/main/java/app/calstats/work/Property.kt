package app.calstats.work

import kotlinx.serialization.Serializable

/** Имущество: техника, мебель, гаджеты — стоимость, покупка, гарантия, серийный номер. */
@Serializable
data class PropertyItem(
    val id: String,
    val name: String,
    val category: String = "Техника",
    val price: Long = 0,
    val bought: String? = null,
    val warrantyUntil: String? = null,
    val serial: String = "",
    /** Папка-место: «Квартира», «Дача» и т. п.; пусто — без папки. */
    val place: String = "",
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
)

val PROPERTY_CATEGORIES = listOf("Техника", "Электроника", "Мебель", "Быт", "Другое")

/** Обслуживание имущества и дома: фильтр воды, ТО техники, замена батарей и т. п. */
@Serializable
data class ServiceItem(
    val id: String,
    val title: String,
    val everyDays: Int = 180,
    val lastDone: String? = null,
    val place: String = "",
    val cost: Long = 0,
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
) {
    /** Следующее обслуживание: от последнего выполнения или от даты создания карточки. */
    fun nextDue(today: java.time.LocalDate): java.time.LocalDate {
        val last = lastDone?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
        val base = last ?: java.time.Instant.ofEpochMilli(created).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return base.plusDays(everyDays.toLong())
    }

    fun overdue(today: java.time.LocalDate): Boolean = nextDue(today).isBefore(today)
}

