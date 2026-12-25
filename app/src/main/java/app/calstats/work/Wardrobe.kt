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
    /** Размер вещи: S, M, 48, 42… */
    val size: String = "",
    val personId: String = "",
    /** Производитель или бренд вещи. */
    val brand: String = "",
    /** Фото вещи: путь относительно filesDir (зашифрованная копия). */
    val photo: String = "",
)

/** Человек и его размеры: одежда/обувь, объёмы и длины для покупок и пошива. */
@Serializable
data class PersonSize(
    val id: String,
    val name: String,
    /** «Мужской» или «Женский» — для силуэта. */
    val gender: String = "",
    val clothing: String = "",
    val shoes: String = "",
    val height: String = "",
    val chest: String = "",
    val waist: String = "",
    val hips: String = "",
    val neck: String = "",
    val sleeve: String = "",
    val back: String = "",
    val inseam: String = "",
    val foot: String = "",
    /** Ладони и пальцы: обхват ладони и обхват пальца (для перчаток/колец), длина пальца. */
    val leftPalm: String = "",
    val rightPalm: String = "",
    val leftFinger: String = "",
    val rightFinger: String = "",
    val leftFingerLength: String = "",
    val rightFingerLength: String = "",
    val note: String = "",
    val updated: Long = System.currentTimeMillis(),
)

/** Готовый образ: набор вещей, который можно надеть одним нажатием. */
@Serializable
data class Outfit(
    val id: String,
    val name: String,
    val itemIds: List<String> = emptyList(),
    val note: String = "",
    val wears: Int = 0,
    val lastWorn: String? = null,
    val created: Long = System.currentTimeMillis(),
    val personId: String = "",
)

val GARMENT_CATEGORIES = listOf("Верх", "Низ", "Обувь", "Верхняя одежда", "Аксессуар", "Другое")
val GARMENT_SEASONS = listOf("Круглый год", "Лето", "Зима", "Демисезон")

fun Workspace.garmentCategoryList(): List<String> =
    garmentCategories.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { GARMENT_CATEGORIES }

fun Workspace.garmentSeasonList(): List<String> =
    garmentSeasons.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { GARMENT_SEASONS }

val GARMENT_DEFAULT_ICONS = mapOf(
    "Верх" to "wardrobe", "Низ" to "x_scale", "Обувь" to "x_steps",
    "Верхняя одежда" to "x_snow", "Аксессуар" to "x_star", "Другое" to "x_tag",
)

fun Workspace.garmentCategoryIcon(name: String): String =
    garmentCategoryIcons[name]?.takeIf { it.isNotBlank() } ?: GARMENT_DEFAULT_ICONS[name] ?: "x_tag"
