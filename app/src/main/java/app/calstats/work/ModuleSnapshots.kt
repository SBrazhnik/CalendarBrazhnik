package app.calstats.work

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

@Serializable
data class ChoresSnapshot(val items: List<Chore> = emptyList())
@Serializable
data class PlantsSnapshot(val items: List<Plant> = emptyList())
@Serializable
data class PetsSnapshot(val pets: List<Pet> = emptyList(), val events: List<PetEvent> = emptyList())
@Serializable
data class PropertySnapshot(val items: List<PropertyItem> = emptyList(), val services: List<ServiceItem> = emptyList())
@Serializable
data class PantrySnapshot(val items: List<StockItem> = emptyList())
@Serializable
data class HomeUtilSnapshot(val meters: List<Meter> = emptyList(), val readings: List<MeterReading> = emptyList())

/** Снимки разделов для общих прав ModuleAccess (кроме item-level заметок, документов, календарей). */
object ModuleSnapshots {
    val SUPPORTED = listOf("shopping", "chores", "plants", "pets", "property", "pantry", "home_util")

    fun snapshot(w: Workspace, module: String): JsonObject? = when (module) {
        "shopping" -> ShoppingModule.encode(ShoppingModule.snapshot(w))
        "chores" -> WorkStore.json.encodeToJsonElement(ChoresSnapshot.serializer(), ChoresSnapshot(w.chores)).jsonObject
        "plants" -> WorkStore.json.encodeToJsonElement(PlantsSnapshot.serializer(), PlantsSnapshot(w.plants)).jsonObject
        "pets" -> WorkStore.json.encodeToJsonElement(PetsSnapshot.serializer(), PetsSnapshot(w.pets, w.petEvents)).jsonObject
        "property" -> WorkStore.json.encodeToJsonElement(PropertySnapshot.serializer(), PropertySnapshot(w.property, w.services)).jsonObject
        "pantry" -> WorkStore.json.encodeToJsonElement(PantrySnapshot.serializer(), PantrySnapshot(w.stock)).jsonObject
        "home_util" -> WorkStore.json.encodeToJsonElement(HomeUtilSnapshot.serializer(), HomeUtilSnapshot(w.meters, w.meterReadings)).jsonObject
        else -> null
    }

    /** Короткие строки для предпросмотра снимка в окне прав. */
    fun lines(data: JsonObject, module: String): List<String> {
        val j = WorkStore.json
        return when (module) {
            "chores" -> runCatching { j.decodeFromJsonElement(ChoresSnapshot.serializer(), data) }.getOrNull()
                ?.items?.map { "${it.title} · раз в ${it.everyDays} дн." + (it.lastDone?.let { d -> " · сделано $d" } ?: "") } ?: emptyList()
            "plants" -> runCatching { j.decodeFromJsonElement(PlantsSnapshot.serializer(), data) }.getOrNull()
                ?.items?.map { "${it.emoji} ${it.name} · полив раз в ${it.waterDays} дн." } ?: emptyList()
            "pets" -> runCatching { j.decodeFromJsonElement(PetsSnapshot.serializer(), data) }.getOrNull()
                ?.let { s -> s.pets.map { "${it.kind} ${it.name} · событий: ${s.events.count { e -> e.petId == it.id }}" } } ?: emptyList()
            "property" -> runCatching { j.decodeFromJsonElement(PropertySnapshot.serializer(), data) }.getOrNull()
                ?.let { s -> s.items.map { it.name } + s.services.map { "Обслуживание: ${it.title}" } } ?: emptyList()
            "pantry" -> runCatching { j.decodeFromJsonElement(PantrySnapshot.serializer(), data) }.getOrNull()
                ?.items?.map { "${it.name}${if (it.qty.isNotBlank()) " · ${it.qty}" else ""}${it.expires?.let { e -> " · до $e" } ?: ""}" } ?: emptyList()
            "home_util" -> runCatching { j.decodeFromJsonElement(HomeUtilSnapshot.serializer(), data) }.getOrNull()
                ?.let { s -> s.meters.map { m -> "${m.emoji} ${m.name} · показаний: ${s.readings.count { it.meterId == m.id }}" } } ?: emptyList()
            else -> emptyList()
        }
    }
}
