package app.calstats.work

import kotlinx.serialization.Serializable

/** Домашний запас: продукт или бытовая химия со сроком годности. */
@Serializable
data class StockItem(
    val id: String,
    val name: String,
    val qty: String = "",
    val category: String = "Продукты",
    val expires: String? = null,
    val created: Long = System.currentTimeMillis(),
    /** Состав (для продуктов). */
    val composition: String = "",
    /** КБЖУ на 100 г. */
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val fat: Double = 0.0,
    val carbs: Double = 0.0,
    val link: String = "",
    /** Объект: квартира, дом, дача. */
    val homeId: String = "",
)

val STOCK_CATEGORIES = listOf("Продукты", "Бытовая химия", "Аптека", "Другое")

fun app.calstats.work.Workspace.stockCategoryList(): List<String> =
    stockCategoryNames.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { STOCK_CATEGORIES }
