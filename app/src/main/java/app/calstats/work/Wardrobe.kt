package app.calstats.work

import kotlinx.serialization.Serializable

/** Вещь гардероба: одежда, обувь, аксессуар — стоимость, сезон, сколько раз носили. */
@Serializable
data class Garment(
    val id: String,
    val name: String,
    val category: String = "Верх",
    val season: String = "Круглый год",
    val color: String = "",
    val price: Long = 0,
    val bought: String? = null,
    val wears: Int = 0,
    val lastWorn: String? = null,
    val note: String = "",
    val created: Long = System.currentTimeMillis(),
)

val GARMENT_CATEGORIES = listOf("Верх", "Низ", "Обувь", "Верхняя одежда", "Аксессуар", "Другое")
val GARMENT_SEASONS = listOf("Круглый год", "Лето", "Зима", "Демисезон")
