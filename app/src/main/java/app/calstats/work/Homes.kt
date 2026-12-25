package app.calstats.work

import kotlinx.serialization.Serializable

/** Дом или квартира, к которому относятся счётчики. */
@Serializable
data class Home(
    val id: String,
    val name: String,
    val created: Long = System.currentTimeMillis(),
    /** Квартира, дом, дача или другое. */
    val kind: String = "Квартира",
    val address: String = "",
)

object Homes {
    val KINDS = listOf("Квартира", "Дом", "Дача", "Другое")

    /** У старых данных дома ещё нет — создаём основной и привязываем к нему счётчики. */
    fun ensureDefaults(w: Workspace): Workspace {
        val homes = w.homes.ifEmpty { listOf(Home(newId(), "Основное жильё")) }
        val ids = homes.map { it.id }.toSet()
        val fallback = homes.first().id
        val meters = w.meters.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        val property = w.property.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        val services = w.services.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        val chores = w.chores.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        val plants = w.plants.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        val pets = w.pets.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        val stock = w.stock.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        val shopLists = w.shopLists.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        return if (homes == w.homes && meters == w.meters && property == w.property && services == w.services &&
            chores == w.chores && plants == w.plants && pets == w.pets && stock == w.stock && shopLists == w.shopLists) w
        else w.copy(homes = homes, meters = meters, property = property, services = services, chores = chores,
            plants = plants, pets = pets, stock = stock, shopLists = shopLists)
    }

    fun name(w: Workspace, homeId: String): String =
        w.homes.firstOrNull { it.id == homeId }?.name ?: "Без дома"

    fun linked(w: Workspace, homeId: String): Int =
        w.meters.count { it.homeId == homeId } + w.property.count { it.homeId == homeId } + w.services.count { it.homeId == homeId } +
            w.chores.count { it.homeId == homeId } + w.plants.count { it.homeId == homeId } + w.pets.count { it.homeId == homeId } +
            w.stock.count { it.homeId == homeId } + w.shopLists.count { it.homeId == homeId }
}

fun Workspace.homeKindList(): List<String> =
    homeKindNames.map { it.trim() }.filter { it.isNotBlank() }.distinct().ifEmpty { Homes.KINDS }
