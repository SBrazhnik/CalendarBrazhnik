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
    /** Объект (квартира, дом, дача), к которому относится имущество. */
    val homeId: String = "",
)

val PROPERTY_CATEGORIES = listOf("Техника", "Электроника", "Мебель", "Быт", "Другое")

fun app.calstats.work.Workspace.propertyCategoryList(): List<String> =
    propertyCategoryNames.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { PROPERTY_CATEGORIES }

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
    /** Осмотр, ремонт, замена расходника или другое. */
    val kind: String = "Другое",
    /** К какой вещи относится обслуживание; пусто — общее по дому. */
    val propertyId: String = "",
    /** Явная следующая дата; пусто — считается от периодичности и последнего выполнения. */
    val nextDate: String? = null,
    /** Даты выполненных работ. */
    val history: List<String> = emptyList(),
    /** Объект, к которому относится обслуживание. */
    val homeId: String = "",
) {
    /** Следующее обслуживание: от последнего выполнения или от даты создания карточки. */
    fun nextDue(today: java.time.LocalDate): java.time.LocalDate {
        nextDate?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }?.let { return it }
        val last = lastDone?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
        val base = last ?: java.time.Instant.ofEpochMilli(created).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        return base.plusDays(everyDays.toLong())
    }

    fun overdue(today: java.time.LocalDate): Boolean = nextDue(today).isBefore(today)

    /** Отметить выполнение сегодня: дата попадёт в историю, следующая посчитается заново. */
    fun done(today: java.time.LocalDate): ServiceItem {
        val d = today.toString()
        return copy(
            lastDone = d,
            nextDate = null,
            history = (history + listOfNotNull(lastDone) + d).distinct().sorted(),
        )
    }
}

val SERVICE_KINDS = listOf("Осмотр", "Ремонт", "Расходник", "Другое")

fun app.calstats.work.Workspace.serviceKindList(): List<String> =
    serviceKindNames.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { SERVICE_KINDS }
