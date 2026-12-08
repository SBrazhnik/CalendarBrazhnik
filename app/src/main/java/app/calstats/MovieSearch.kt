package app.calstats

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import app.calstats.work.Movie
import app.calstats.work.MovieKind
import app.calstats.work.Season
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * Поиск фильмов и сериалов в интернете.
 *  • С ключом Кинопоиска (бесплатный, kinopoiskapiunofficial.tech): названия по-русски, описание, оценки Кинопоиска и IMDb, сезоны и серии.
 *  • Без ключа: поиск IMDb, сезоны сериалов — TVmaze, описание — русская Википедия. Оценки тогда можно вписать вручную.
 */
object MovieSearch {
    data class Hit(val title: String, val original: String, val year: Int?, val kind: MovieKind, val poster: String,
                   val kpId: Long? = null, val imdbId: String? = null, val kpRating: Double? = null, val extra: String = "")

    private val json = Json { ignoreUnknownKeys = true }
    private fun sp(ctx: Context) = ctx.getSharedPreferences("movies", Context.MODE_PRIVATE)
    fun key(ctx: Context): String = sp(ctx).getString("kp_key", "").orEmpty()
    fun setKey(ctx: Context, k: String) = sp(ctx).edit().putString("kp_key", k.trim()).apply()

    private fun get(url: String, headers: Map<String, String> = emptyMap()): JsonElement {
        var u = URL(url)
        var hops = 0
        while (true) {
            val c = u.openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000; c.readTimeout = 20_000
                c.instanceFollowRedirects = false
                c.setRequestProperty("User-Agent", Net.UA)
                c.setRequestProperty("Accept", "application/json")
                headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
                val code = c.responseCode
                if (code in 300..399 && hops++ < 4) { u = URL(u, c.getHeaderField("Location")); continue }
                if (code !in 200..299) {
                    val msg = runCatching { (json.parseToJsonElement(c.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()).jsonObject["error"] as JsonPrimitive).content }.getOrNull()
                    if (code == 503 && url.contains("r=kp")) throw NoServerKey()
                    throw IllegalStateException(msg ?: when (code) {
                        401, 403 -> "Ключ Кинопоиска не подошёл — проверьте его в настройках модуля"
                        402, 429 -> "Лимит запросов к Кинопоиску на сегодня исчерпан — попробуйте завтра"
                        else -> "Сервис фильмов ответил $code"
                    })
                }
                return json.parseToJsonElement(c.inputStream.bufferedReader().use { it.readText() })
            } finally { c.disconnect() }
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private class NoServerKey : Exception()
    @Volatile private var serverNoKeyUntil = 0L

    /** Запрос к Кинопоиску: своим ключом напрямую или через zritm.ru (ключ на сервере, ответы кешируются). null — ключа нет нигде. */
    private fun kp(ctx: Context, path: String): JsonElement? {
        val k = key(ctx)
        if (k.isNotBlank()) return get("https://kinopoiskapiunofficial.tech$path", mapOf("X-API-KEY" to k))
        val t = Cloud.token(ctx) ?: return null
        if (System.currentTimeMillis() < serverNoKeyUntil) return null
        return try {
            get(Cloud.SITE + "/api/index.php?r=kp&path=" + enc(path), mapOf("Authorization" to "Bearer $t", "X-Auth-Token" to t))
        } catch (e: NoServerKey) { serverNoKeyUntil = System.currentTimeMillis() + 3600_000L; null }
    }

    /** Есть ли доступ к Кинопоиску (свой ключ или общий на сервере). */
    fun hasKp(ctx: Context) = key(ctx).isNotBlank() || (Cloud.loggedIn(ctx) && System.currentTimeMillis() >= serverNoKeyUntil)

    /** Отправить ключ на сервер — для всех пользователей (только администратор). */
    fun shareKey(ctx: Context, k: String) {
        Cloud.request(ctx, "settings", kotlinx.serialization.json.buildJsonObject { put("kp_key", JsonPrimitive(k)) }.toString())
        serverNoKeyUntil = 0L
    }

    // ---------- подборки Кинопоиска ----------
    val COLLECTIONS = listOf("TOP_POPULAR_ALL" to "Популярное", "TOP_POPULAR_MOVIES" to "Популярные фильмы", "TOP_250_MOVIES" to "Топ-250 фильмов", "TOP_250_TV_SHOWS" to "Топ-250 сериалов")
    /** Одна страница подборки (Кинопоиск отдаёт по 20) и сколько всего страниц. */
    class Page(val hits: List<Hit>, val pages: Int)
    fun collection(ctx: Context, type: String, page: Int = 1): List<Hit>? = collectionPage(ctx, type, page)?.hits
    fun collectionPage(ctx: Context, type: String, page: Int = 1): Page? {
        val o = kp(ctx, "/api/v2.2/films/collections?type=$type&page=$page")?.jsonObject ?: return null
        return Page(parseHits(o), o.i("totalPages") ?: o.i("pagesCount") ?: 1)
    }
    private fun parseHits(o: JsonObject): List<Hit> {
        return o.arr("items").map { f ->
            Hit(f.s("nameRu").ifBlank { f.s("nameOriginal") }.ifBlank { f.s("nameEn") }, f.s("nameOriginal").ifBlank { f.s("nameEn") }, f.i("year"), kpKind(f.s("type")),
                f.s("posterUrlPreview").ifBlank { f.s("posterUrl") }, kpId = (f["kinopoiskId"] as? JsonPrimitive)?.longOrNull, imdbId = f.s("imdbId").ifBlank { null },
                kpRating = f.d("ratingKinopoisk"), extra = f.arr("genres").joinToString { it.s("genre") })
        }
    }
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }.orEmpty()
    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull
    private fun JsonObject.d(k: String) = (this[k] as? JsonPrimitive)?.let { it.doubleOrNull ?: it.contentOrNull?.replace(',', '.')?.toDoubleOrNull() }
    private fun JsonObject.arr(k: String) = (this[k] as? JsonArray).orEmpty().map { it.jsonObject }

    private fun kpKind(t: String) = when (t) {
        "TV_SERIES", "MINI_SERIES" -> MovieKind.SERIES; "TV_SHOW" -> MovieKind.SHOW; else -> MovieKind.FILM
    }

    // ---------- поиск ----------
    fun search(ctx: Context, q: String): List<Hit> {
        val r = kp(ctx, "/api/v2.1/films/search-by-keyword?keyword=${enc(q.trim())}&page=1")
        if (r != null) {
            val o = r.jsonObject
            return o.arr("films").map { f ->
                Hit(f.s("nameRu").ifBlank { f.s("nameEn") }, f.s("nameEn"), f.s("year").take(4).toIntOrNull(), kpKind(f.s("type")),
                    f.s("posterUrlPreview").ifBlank { f.s("posterUrl") }, kpId = (f["filmId"] as? JsonPrimitive)?.longOrNull,
                    kpRating = f.d("rating"), extra = f.arr("genres").joinToString { it.s("genre") })
            }
        }
        // Без ключа — поиск IMDb
        val first = q.trim().firstOrNull()?.lowercaseChar()?.takeIf { it in 'a'..'z' || it in '0'..'9' } ?: 'x'
        val o = get("https://v3.sg.media-imdb.com/suggestion/$first/${enc(q.trim().lowercase())}.json").jsonObject
        return o.arr("d").filter { it.s("id").startsWith("tt") }.map { f ->
            val q2 = f.s("qid")
            Hit(f.s("l"), f.s("l"), f.i("y"), when {
                q2.contains("Series", true) || q2 == "tvMiniSeries" -> MovieKind.SERIES
                else -> MovieKind.FILM
            }, (f["i"] as? JsonObject)?.s("imageUrl").orEmpty(), imdbId = f.s("id"), extra = f.s("s"))
        }
    }

    // ---------- подробности: описание, оценки, сезоны ----------
    fun details(ctx: Context, base: Movie): Movie {
        var m = base
        val fk = if (m.kpId != null) kp(ctx, "/api/v2.2/films/${m.kpId}") else null
        if (fk != null) {
            val f = fk.jsonObject
            m = m.copy(
                title = f.s("nameRu").ifBlank { m.title }, original = f.s("nameOriginal").ifBlank { f.s("nameEn") }.ifBlank { m.original },
                year = f.i("year") ?: m.year, kind = if (f.s("type").isNotBlank()) kpKind(f.s("type")) else m.kind,
                description = f.s("description").ifBlank { f.s("shortDescription") }.ifBlank { m.description },
                poster = f.s("posterUrlPreview").ifBlank { f.s("posterUrl") }.ifBlank { m.poster },
                minutes = f.i("filmLength") ?: m.minutes, imdbId = f.s("imdbId").ifBlank { m.imdbId.orEmpty() }.ifBlank { null },
                kpRating = f.d("ratingKinopoisk") ?: m.kpRating, imdbRating = f.d("ratingImdb") ?: m.imdbRating,
                genres = f.arr("genres").map { it.s("genre") }.filter { it.isNotBlank() }.ifEmpty { m.genres },
                countries = f.arr("countries").map { it.s("country") }.filter { it.isNotBlank() }.ifEmpty { m.countries },
                ratingsAt = System.currentTimeMillis(),
            )
            if (f.s("serial") == "true" || m.kind == MovieKind.SERIES || m.kind == MovieKind.SHOW) runCatching {
                val s = kp(ctx, "/api/v2.2/films/${m.kpId}/seasons")!!.jsonObject
                val seasons = s.arr("items").map { it.i("number") to it.arr("episodes") }.filter { (n, _) -> n != null && n > 0 }.map { (n, eps) ->
                    Season(n!!, eps.size, m.seasons.firstOrNull { it.number == n }?.watched ?: 0, eps.firstOrNull()?.s("releaseDate")?.ifBlank { null })
                }
                if (seasons.isNotEmpty()) m = m.copy(seasons = seasons.sortedBy { it.number }, kind = if (m.kind == MovieKind.FILM) MovieKind.SERIES else m.kind)
            }
            return m
        }
        // Без ключа: сезоны — TVmaze (по IMDb), описание — Википедия
        if (m.imdbId != null && m.kind != MovieKind.FILM) runCatching {
            val show = get("https://api.tvmaze.com/lookup/shows?imdb=${m.imdbId}").jsonObject
            val id = show.i("id")
            if (id != null) {
                val seasons = (get("https://api.tvmaze.com/shows/$id/seasons") as JsonArray).map { it.jsonObject }
                    .mapNotNull { s -> val n = s.i("number") ?: return@mapNotNull null; val e = s.i("episodeOrder") ?: return@mapNotNull null
                        Season(n, e, m.seasons.firstOrNull { it.number == n }?.watched ?: 0, s.s("premiereDate").ifBlank { null }) }
                m = m.copy(tvmazeId = id, seasons = seasons.ifEmpty { m.seasons }, kind = MovieKind.SERIES)
            }
        }
        if (m.description.isBlank()) runCatching { m = m.copy(description = wiki(m)) }
        return m
    }

    /** Краткое описание из русской Википедии. */
    private fun wiki(m: Movie): String {
        val q = m.title + " " + (m.year ?: "") + if (m.kind == MovieKind.FILM) " фильм" else " сериал"
        val s = get("https://ru.wikipedia.org/w/api.php?action=query&list=search&format=json&srlimit=1&srsearch=${enc(q)}").jsonObject
        val title = ((s["query"] as? JsonObject)?.get("search") as? JsonArray)?.firstOrNull()?.jsonObject?.s("title") ?: return ""
        val sum = get("https://ru.wikipedia.org/api/rest_v1/page/summary/${enc(title.replace(' ', '_'))}").jsonObject
        return sum.s("extract").take(1200)
    }

    // ---------- постеры: кеш на телефоне ----------
    private fun posterFile(ctx: Context, url: String): File {
        val h = MessageDigest.getInstance("MD5").digest(url.toByteArray()).joinToString("") { "%02x".format(it) }
        return File(File(ctx.cacheDir, "posters").apply { mkdirs() }, "$h.jpg")
    }

    fun poster(ctx: Context, url: String): Bitmap? = runCatching {
        if (url.isBlank()) return null
        val f = posterFile(ctx, url)
        if (!f.exists() || f.length() == 0L) {
            // Постеры IMDb — уменьшенная копия, чтобы не тянуть мегабайты
            val u = if (url.contains("media-amazon.com") && url.contains("._V1_")) url.substringBefore("._V1_") + "._V1_UX300.jpg" else url
            val c = URL(u).openConnection() as HttpURLConnection
            c.connectTimeout = 10_000; c.readTimeout = 20_000; c.setRequestProperty("User-Agent", Net.UA)
            try { if (c.responseCode != 200) return null; c.inputStream.use { i -> f.outputStream().use { i.copyTo(it) } } } finally { c.disconnect() }
        }
        BitmapFactory.decodeFile(f.path, BitmapFactory.Options().apply { inSampleSize = 1 })
    }.getOrNull()
}
