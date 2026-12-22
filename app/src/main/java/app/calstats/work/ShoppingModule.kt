package app.calstats.work

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject

/** Пилотный снимок модуля «Покупки» для общих прав разделов. */
@Serializable
data class ShoppingModuleData(val lists: List<ShopList> = emptyList(), val items: List<ShopItem> = emptyList())

object ShoppingModule {
    fun snapshot(w: Workspace): ShoppingModuleData {
        val lists = w.shopLists.filter { !it.archived }
        val ids = lists.map { it.id }.toSet()
        return ShoppingModuleData(lists, w.shopItems.filter { it.listId in ids })
    }

    fun encode(data: ShoppingModuleData): JsonObject =
        WorkStore.json.encodeToJsonElement(ShoppingModuleData.serializer(), data).jsonObject

    fun decode(data: JsonObject): ShoppingModuleData? =
        runCatching { WorkStore.json.decodeFromJsonElement(ShoppingModuleData.serializer(), data) }.getOrNull()
}
