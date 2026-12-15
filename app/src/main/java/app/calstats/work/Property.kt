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
