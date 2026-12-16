package app.calstats

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import java.net.URLEncoder

/** Погода на сегодня: Open-Meteo, без ключа API и без регистрации. Город хранится только на телефоне. */
object Weather {
    data class Day(val date: String, val tMin: Int, val tMax: Int, val code: Int, val rain: Int)

    data class Info(
        val temp: Int, val tMin: Int, val tMax: Int, val code: Int, val rain: Int,
        val tomorrowMin: Int? = null, val tomorrowMax: Int? = null,
        val tomorrowCode: Int? = null, val tomorrowRain: Int? = null,
        val week: List<Day> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun codeText(code: Int): String = when (code) {
        0 -> "ясно"; 1, 2 -> "малооблачно"; 3 -> "облачно"; 45, 48 -> "туман"
        in 51..57 -> "морось"; in 61..67 -> "дождь"; in 71..77 -> "снег"
        in 80..82 -> "ливни"; in 85..86 -> "снегопад"; in 95..99 -> "гроза"; else -> ""
    }

    /** Короткая подсказка, что надеть. */
    fun clothes(tMin: Int, code: Int): String {
        val base = when {
            tMin >= 22 -> "футболка"
            tMin >= 15 -> "лёгкая куртка"
            tMin >= 8 -> "куртка"
            tMin >= 0 -> "тёплая куртка"
            tMin >= -10 -> "зимняя куртка"
            else -> "очень тепло"
        }
        val wet = code in 51..67 || code in 80..82 || code in 95..99
        return base + if (wet) ", зонт" else ""
    }

    /** Найти город: название, широта, долгота. */
    fun geocode(city: String): Triple<String, Double, Double>? {
        val q = URLEncoder.encode(city.trim(), "UTF-8")
        val root = json.parseToJsonElement(
            Net.get("https://geocoding-api.open-meteo.com/v1/search?name=$q&count=1&language=ru&format=json"),
        ).jsonObject
        val o = (root["results"] as? JsonArray)?.firstOrNull() as? JsonObject ?: return null
        val name = (o["name"] as? JsonPrimitive)?.content?.trim().orEmpty().ifBlank { city.trim() }
        val lat = (o["latitude"] as? JsonPrimitive)?.doubleOrNull ?: return null
        val lon = (o["longitude"] as? JsonPrimitive)?.doubleOrNull ?: return null
        return Triple(name, lat, lon)
    }

    fun fetch(lat: Double, lon: Double): Info? {
        val url = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
            "&current=temperature_2m,weather_code" +
            "&daily=temperature_2m_max,temperature_2m_min,precipitation_probability_max,weather_code" +
            "&timezone=auto&forecast_days=7"
        val root = json.parseToJsonElement(Net.get(url)).jsonObject
        fun arrNum(arr: JsonArray?, i: Int = 0): Double? = (arr?.getOrNull(i) as? JsonPrimitive)?.doubleOrNull
        val cur = root["current"] as? JsonObject
        val daily = root["daily"] as? JsonObject
        val temp = (cur?.get("temperature_2m") as? JsonPrimitive)?.doubleOrNull ?: return null
        val code = (cur?.get("weather_code") as? JsonPrimitive)?.intOrNull ?: 0
        val tMax = arrNum(daily?.get("temperature_2m_max") as? JsonArray) ?: temp
        val tMin = arrNum(daily?.get("temperature_2m_min") as? JsonArray) ?: temp
        val rain = arrNum(daily?.get("precipitation_probability_max") as? JsonArray)?.toInt() ?: 0
        val tMin2 = arrNum(daily?.get("temperature_2m_min") as? JsonArray, 1)
        val tMax2 = arrNum(daily?.get("temperature_2m_max") as? JsonArray, 1)
        val code2 = arrNum(daily?.get("weather_code") as? JsonArray, 1)?.toInt()
        val rain2 = arrNum(daily?.get("precipitation_probability_max") as? JsonArray, 1)?.toInt()
        val times = daily?.get("time") as? JsonArray
        val week = (0 until (times?.size ?: 0)).mapNotNull { i ->
            val date = (times?.getOrNull(i) as? JsonPrimitive)?.content ?: return@mapNotNull null
            val mn = arrNum(daily?.get("temperature_2m_min") as? JsonArray, i) ?: return@mapNotNull null
            val mx = arrNum(daily?.get("temperature_2m_max") as? JsonArray, i) ?: return@mapNotNull null
            Day(
                date,
                Math.round(mn).toInt(), Math.round(mx).toInt(),
                arrNum(daily?.get("weather_code") as? JsonArray, i)?.toInt() ?: 0,
                arrNum(daily?.get("precipitation_probability_max") as? JsonArray, i)?.toInt() ?: 0,
            )
        }
        return Info(
            Math.round(temp).toInt(), Math.round(tMin).toInt(), Math.round(tMax).toInt(), code, rain,
            tMin2?.let { Math.round(it).toInt() }, tMax2?.let { Math.round(it).toInt() },
            code2, rain2, week,
        )
    }
}
