package app.calstats

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Дорога до события: адрес → координаты через Nominatim (OpenStreetMap), маршрут — через OSRM (FOSSGIS).
 * Бесплатно, без API-ключей. Без реальных пробок: для машины добавляется настраиваемый запас.
 */
object Routes {
    enum class Mode(val key: String, val title: String, val about: String, val profilePath: String) {
        CAR("car", "Машина", "на машине", "routed-car/route/v1/driving"),
        BIKE("bike", "Велосипед", "на велосипеде", "routed-bike/route/v1/bike"),
        FOOT("foot", "Пешком", "пешком", "routed-foot/route/v1/foot"),
    }

    data class Place(val name: String, val lat: Double, val lon: Double)
    data class Trip(val minutes: Int, val km: Double, val mode: Mode, val live: Boolean = false, val source: String = "osrm")

    private const val UA = "ZelenyiRitm/1.0 (zritm.ru)"
    /** Публичный токен Mapbox (пробки) приходит из секрета сборки; пустой — работает только OSRM. */
    private val defaultMapbox: String get() = BuildConfig.MAPBOX_TOKEN

    private fun sp(ctx: Context) = ctx.getSharedPreferences("routes", Context.MODE_PRIVATE)

    /** Свой ключ Mapbox (пусто — используется общий). */
    fun mapboxCustom(ctx: Context): String = sp(ctx).getString("mapbox", "") ?: ""
    fun mapboxToken(ctx: Context): String = mapboxCustom(ctx).trim().ifBlank { defaultMapbox }
    fun saveMapbox(ctx: Context, token: String) {
        if (token.trim().isBlank()) sp(ctx).edit().remove("mapbox").apply() else sp(ctx).edit().putString("mapbox", token.trim()).apply()
    }

    fun home(ctx: Context): String = sp(ctx).getString("home", "") ?: ""
    fun mode(ctx: Context): Mode =
        runCatching { Mode.valueOf(sp(ctx).getString("mode", Mode.CAR.name)!!) }.getOrDefault(Mode.CAR)
    fun buffer(ctx: Context): Int = sp(ctx).getInt("buffer", 20).coerceIn(0, 100)

    fun saveHome(ctx: Context, home: String, mode: Mode, buffer: Int) {
        val p = sp(ctx)
        val changed = (p.getString("home", "") ?: "") != home.trim()
        val e = p.edit().putString("home", home.trim()).putString("mode", mode.name).putInt("buffer", buffer.coerceIn(0, 100))
        if (changed) e.remove("home_lat").remove("home_lon").remove("home_name")
        e.apply()
    }

    fun durationText(minutes: Int): String {
        if (minutes < 60) return "$minutes мин"
        val h = minutes / 60
        val m = minutes % 60
        return if (m == 0) "$h ч" else "$h ч $m мин"
    }

    fun kmText(km: Double): String = String.format(Locale.US, "%.1f", km).replace('.', ',') + " км"

    @Volatile private var lastGeo = 0L

    /** Пауза между запросами к Nominatim: их правила — не чаще одного запроса в секунду. */
    private fun geoThrottle() {
        synchronized(this) {
            val wait = 1100 - (System.currentTimeMillis() - lastGeo)
            if (wait > 0) Thread.sleep(wait)
            lastGeo = System.currentTimeMillis()
        }
    }

    private fun geoCache(ctx: Context): JSONObject {
        val p = sp(ctx)
        return runCatching { JSONObject(p.getString("geo", "{}") ?: "{}") }.getOrDefault(JSONObject())
    }

    /** Найти адрес. Результаты кешируются на телефоне (до 60 адресов). */
    fun geocode(ctx: Context, query: String): Place? {
        val q = query.trim()
        if (q.isEmpty()) return null
        val cache = geoCache(ctx)
        cache.optJSONObject(q.lowercase())?.let { o ->
            return Place(o.optString("name", q), o.optDouble("lat"), o.optDouble("lon"))
        }
        geoThrottle()
        val url = "https://nominatim.openstreetmap.org/search?format=jsonv2&limit=1&accept-language=ru&q=" +
            URLEncoder.encode(q, "UTF-8")
        val arr = JSONArray(Net.get(url, ua = UA))
        val o = arr.optJSONObject(0) ?: return null
        val lat = o.optString("lat").toDoubleOrNull() ?: return null
        val lon = o.optString("lon").toDoubleOrNull() ?: return null
        val name = o.optString("display_name").substringBefore(',').trim().ifBlank { q }
        cache.put(q.lowercase(), JSONObject().put("name", name).put("lat", lat).put("lon", lon))
        while (cache.length() > 60) cache.remove(cache.keys().next())
        sp(ctx).edit().putString("geo", cache.toString()).apply()
        return Place(name, lat, lon)
    }

    /** Координаты домашнего адреса (геокодируются один раз и запоминаются). */
    fun homePoint(ctx: Context): Place? {
        val address = home(ctx)
        if (address.isBlank()) return null
        val p = sp(ctx)
        val lat = p.getString("home_lat", null)?.toDoubleOrNull()
        val lon = p.getString("home_lon", null)?.toDoubleOrNull()
        if (lat != null && lon != null) return Place(p.getString("home_name", address) ?: address, lat, lon)
        val g = geocode(ctx, address) ?: return null
        p.edit().putString("home_lat", g.lat.toString()).putString("home_lon", g.lon.toString()).putString("home_name", g.name).apply()
        return g
    }

    /** Время и расстояние от дома до адреса события: Mapbox (пробки для машины), иначе OSRM. */
    fun travel(ctx: Context, destination: String): Trip? {
        val dest = destination.trim()
        if (dest.isEmpty()) return null
        val from = homePoint(ctx) ?: return null
        val to = geocode(ctx, dest) ?: return null
        val m = mode(ctx)
        // Mapbox: для машины — с учётом пробок (driving-traffic), пешком/велосипед — walking/cycling
        val mbToken = mapboxToken(ctx)
        if (mbToken.isNotBlank()) {
            val viaMb = runCatching { mapbox(mbToken, m, from, to) }.getOrNull()
            if (viaMb != null) return viaMb
        }
        // Запасной вариант — бесплатный OSRM (FOSSGIS): без пробок, с настраиваемым запасом
        val url = "https://routing.openstreetmap.de/${m.profilePath}/${from.lon},${from.lat};${to.lon},${to.lat}?overview=false"
        val root = JSONObject(Net.get(url, ua = UA))
        if (root.optString("code") != "Ok") return null
        val route = root.optJSONArray("routes")?.optJSONObject(0) ?: return null
        val rawMinutes = route.optDouble("duration", 0.0) / 60.0
        if (rawMinutes <= 0.0) return null
        val extra = if (m == Mode.CAR) buffer(ctx) else 0
        val minutes = (rawMinutes * (1 + extra / 100.0)).roundToInt().coerceAtLeast(1)
        val km = route.optDouble("distance", 0.0) / 1000.0
        return Trip(minutes, km, m, live = false, source = "osrm")
    }

    private fun mapbox(token: String, mode: Mode, from: Place, to: Place): Trip? {
        val profile = when (mode) {
            Mode.CAR -> "driving-traffic"
            Mode.BIKE -> "cycling"
            Mode.FOOT -> "walking"
        }
        val url = "https://api.mapbox.com/directions/v5/mapbox/$profile/${from.lon},${from.lat};${to.lon},${to.lat}" +
            "?access_token=" + URLEncoder.encode(token, "UTF-8") + "&overview=false"
        val root = JSONObject(Net.get(url, ua = UA))
        if (root.optString("code") != "Ok") return null
        val route = root.optJSONArray("routes")?.optJSONObject(0) ?: return null
        val rawMinutes = route.optDouble("duration", 0.0) / 60.0
        if (rawMinutes <= 0.0) return null
        val km = route.optDouble("distance", 0.0) / 1000.0
        return Trip(rawMinutes.roundToInt().coerceAtLeast(1), km, mode, live = mode == Mode.CAR, source = "mapbox")
    }
}
