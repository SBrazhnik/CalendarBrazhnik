package app.calstats

import android.content.Context
import app.calstats.ui.VECTOR_CAT_ICONS
import app.calstats.work.BookKind
import app.calstats.work.CarEventType
import app.calstats.work.DocKind
import app.calstats.work.PetEventType
import app.calstats.work.bookKindTitle
import app.calstats.work.carEventTitle
import app.calstats.work.docKindTitle
import app.calstats.work.garmentCategoryList
import app.calstats.work.petEventTitle
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Применяет серверные переименования/иконки категорий один раз для каждой версии. */
fun applyRemoteCategoryStyles(vm: MainViewModel, ctx: Context) {
    val styles = RemoteConfig.categoryStyles(ctx) ?: return
    val version = (styles["version"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: styles.toString().hashCode().toString()
    if (version == RemoteConfig.appliedCategoryStyleVersion(ctx)) return
    val validIcons = VECTOR_CAT_ICONS.map { it.key }.toSet()
    fun rows(section: String): List<JsonObject> = (styles[section] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
    fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    vm.updateWork { w ->
        var n = w
        rows("finance").forEach { r ->
            val match = r.str("match") ?: return@forEach
            val newName = r.str("name")
            val icon = r.str("icon")?.takeIf { it in validIcons }
            n = n.copy(finCategories = n.finCategories.map { c ->
                if (c.name.equals(match, true)) c.copy(name = newName ?: c.name, vector = icon ?: c.vector, vectorMapped = true) else c
            })
        }
        rows("car").forEach { r ->
            val match = r.str("match") ?: return@forEach
            val t = CarEventType.entries.firstOrNull { it.name.equals(match, true) || carEventTitle(n, it).equals(match, true) } ?: return@forEach
            val newName = r.str("name")
            val icon = r.str("icon")?.takeIf { it in validIcons }
            if (newName != null) n = n.copy(carTypeNames = n.carTypeNames + (t.name to newName))
            if (icon != null) n = n.copy(carTypeIcons = n.carTypeIcons + (t.name to icon))
        }
        rows("pets").forEach { r ->
            val match = r.str("match") ?: return@forEach
            val t = PetEventType.entries.firstOrNull { it.name.equals(match, true) || petEventTitle(n, it).equals(match, true) } ?: return@forEach
            val newName = r.str("name")
            val icon = r.str("icon")?.takeIf { it in validIcons }
            if (newName != null) n = n.copy(petTypeNames = n.petTypeNames + (t.name to newName))
            if (icon != null) n = n.copy(petTypeIcons = n.petTypeIcons + (t.name to icon))
        }
        rows("wardrobe").forEach { r ->
            val match = r.str("match") ?: return@forEach
            val old = n.garmentCategoryList().firstOrNull { it.equals(match, true) } ?: return@forEach
            val newName = r.str("name") ?: old
            val icon = r.str("icon")?.takeIf { it in validIcons } ?: n.garmentCategoryIcons[old]
            n = n.copy(
                garmentCategories = n.garmentCategoryList().map { if (it == old) newName else it },
                garmentCategoryIcons = (n.garmentCategoryIcons - old) + (newName to icon.orEmpty()),
            )
        }
        rows("docs").forEach { r ->
            val match = r.str("match") ?: return@forEach
            val t = DocKind.entries.firstOrNull { it.name.equals(match, true) || n.docKindTitle(it).equals(match, true) } ?: return@forEach
            val newName = r.str("name")
            val icon = r.str("icon")?.takeIf { it in validIcons }
            if (newName != null) n = n.copy(docTypeNames = n.docTypeNames + (t.name to newName))
            if (icon != null) n = n.copy(docTypeIcons = n.docTypeIcons + (t.name to icon))
        }
        rows("books").forEach { r ->
            val match = r.str("match") ?: return@forEach
            val t = BookKind.entries.firstOrNull { it.name.equals(match, true) || n.bookKindTitle(it).equals(match, true) } ?: return@forEach
            val newName = r.str("name")
            val icon = r.str("icon")?.takeIf { it in validIcons }
            if (newName != null) n = n.copy(bookTypeNames = n.bookTypeNames + (t.name to newName))
            if (icon != null) n = n.copy(bookTypeIcons = n.bookTypeIcons + (t.name to icon))
        }
        n
    }
    RemoteConfig.markCategoryStyleApplied(ctx, version)
    vm.message = "Серверные настройки категорий применены"
}
