package app.calstats

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Трёхстороннее слияние данных: что было при прошлой синхронизации (base), что изменилось на телефоне (local)
 * и что изменили на сайте или другом телефоне (remote). Списки сливаются по id записей, поля — по отдельности:
 * если запись поменяли в разных местах, берутся изменения обеих сторон; при споре об одном поле побеждает local.
 * Тот же алгоритм — в веб-кабинете (merge3 в app/index.html).
 */
object JsonMerge {
    fun merge(base: JsonElement?, local: JsonElement?, remote: JsonElement?): JsonElement? {
        if (local == remote) return local
        if (base == local) return remote
        if (base == remote) return local
        if (local is JsonObject && remote is JsonObject) return mergeObj(base as? JsonObject, local, remote)
        if (local is JsonArray && remote is JsonArray) return mergeArr(base as? JsonArray, local, remote)
        return local ?: remote
    }

    private fun mergeObj(b: JsonObject?, l: JsonObject, r: JsonObject): JsonObject {
        val keys = LinkedHashSet<String>().apply { addAll(l.keys); addAll(r.keys) }
        val out = LinkedHashMap<String, JsonElement>()
        keys.forEach { k ->
            val bv = b?.get(k); val lv = l[k]; val rv = r[k]
            // ключ убран с одной стороны, а с другой не менялся — убираем
            val m = when {
                lv == null && rv != null -> if (rv == bv) null else rv
                rv == null && lv != null -> if (lv == bv) null else lv
                else -> merge(bv, lv, rv)
            }
            if (m != null) out[k] = m
        }
        return JsonObject(out)
    }

    /** Ключ записи: id, иначе само значение + номер повтора (чтобы два одинаковых «250 мл» не слиплись). */
    private fun keys(a: JsonArray?): List<Pair<String, JsonElement>> {
        if (a == null) return emptyList()
        val seen = HashMap<String, Int>()
        return a.map { e ->
            val id = ((e as? JsonObject)?.get("id") as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content
            val k = if (id != null) "id:$id" else {
                val s = e.toString(); val n = seen.getOrDefault(s, 0); seen[s] = n + 1; "v:$s#$n"
            }
            k to e
        }
    }

    private fun mergeArr(b: JsonArray?, l: JsonArray, r: JsonArray): JsonArray {
        val bm = keys(b).toMap(); val lk = keys(l); val rk = keys(r)
        val lm = lk.toMap(); val rm = rk.toMap()
        val order = LinkedHashSet<String>().apply { lk.forEach { add(it.first) }; rk.forEach { add(it.first) } }
        val out = ArrayList<JsonElement>()
        order.forEach { k ->
            val bv = bm[k]; val lv = lm[k]; val rv = rm[k]
            val m = when {
                lv == null && rv == null -> null
                lv == null -> if (bv != null && rv == bv) null else rv      // удалено на телефоне (или добавлено на сайте)
                rv == null -> if (bv != null && lv == bv) null else lv      // удалено на сайте (или добавлено на телефоне)
                else -> merge(bv, lv, rv)
            }
            if (m != null) out += m
        }
        return JsonArray(out)
    }
}
