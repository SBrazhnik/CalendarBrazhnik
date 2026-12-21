package app.calstats.work

import kotlinx.serialization.Serializable

/** Дом или квартира, к которому относятся счётчики. */
@Serializable
data class Home(
    val id: String,
    val name: String,
    val created: Long = System.currentTimeMillis(),
)

object Homes {
    /** У старых данных дома ещё нет — создаём основной и привязываем к нему счётчики. */
    fun ensureDefaults(w: Workspace): Workspace {
        val homes = w.homes.ifEmpty { listOf(Home(newId(), "Основное жильё")) }
        val ids = homes.map { it.id }.toSet()
        val fallback = homes.first().id
        val meters = w.meters.map { if (it.homeId in ids) it else it.copy(homeId = fallback) }
        return if (homes == w.homes && meters == w.meters) w else w.copy(homes = homes, meters = meters)
    }

    fun name(w: Workspace, homeId: String): String =
        w.homes.firstOrNull { it.id == homeId }?.name ?: "Без дома"
}
