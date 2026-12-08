package app.calstats.work

import kotlinx.serialization.Serializable
import java.time.LocalDate

/** «Кино»: фильмы и сериалы — хочу посмотреть, смотрю, просмотрено. */
@Serializable
enum class MovieKind(val title: String) { FILM("Фильм"), SERIES("Сериал"), CARTOON("Мультфильм"), ANIME("Аниме"), SHOW("Шоу") }

@Serializable
enum class MovieStatus(val title: String) { WANT("Хочу посмотреть"), WATCHING("Смотрю"), WATCHED("Просмотрено"), DROPPED("Брошено") }

/** Сезон сериала: сколько серий и сколько из них уже посмотрено. */
@Serializable
data class Season(val number: Int, val episodes: Int, val watched: Int = 0, val air: String? = null)

@Serializable
data class Movie(
    val id: String,
    val title: String,
    val original: String = "",
    val year: Int? = null,
    val kind: MovieKind = MovieKind.FILM,
    val status: MovieStatus = MovieStatus.WANT,
    val genres: List<String> = emptyList(),
    val countries: List<String> = emptyList(),
    val description: String = "",
    /** Ссылка на постер в интернете (картинка кешируется на телефоне). */
    val poster: String = "",
    val minutes: Int? = null,
    val kpId: Long? = null,
    val imdbId: String? = null,
    val tvmazeId: Int? = null,
    val kpRating: Double? = null,
    val imdbRating: Double? = null,
    val ratingsAt: Long? = null,
    /** Моя оценка 1–10, 0 — нет. */
    val myRating: Int = 0,
    /** Отзыв или заметка. */
    val note: String = "",
    /** Где смотреть: Кинопоиск, Иви, Okko, кинотеатр… */
    val where: String = "",
    /** Кто посоветовал. */
    val advisedBy: String = "",
    val favorite: Boolean = false,
    val seasons: List<Season> = emptyList(),
    /** Даты просмотров (пересмотры — несколько дат). */
    val watchedDates: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val added: Long = System.currentTimeMillis(),
    val updated: Long = System.currentTimeMillis(),
) {
    val isSeries get() = kind == MovieKind.SERIES || kind == MovieKind.SHOW || (kind == MovieKind.ANIME && seasons.isNotEmpty())
    val episodesTotal get() = seasons.sumOf { it.episodes }
    val episodesWatched get() = seasons.sumOf { it.watched.coerceAtMost(it.episodes) }
    val episodesLeft get() = (episodesTotal - episodesWatched).coerceAtLeast(0)
    /** Следующая серия: «S2 E5». */
    val next: String? get() = seasons.sortedBy { it.number }.firstOrNull { it.watched < it.episodes }?.let { "S${it.number} E${it.watched + 1}" }
}

object Movies {
    /** Отметить следующую серию просмотренной; если всё — сериал «Просмотрено». */
    fun nextEpisode(m: Movie, today: LocalDate): Movie {
        val s = m.seasons.sortedBy { it.number }.firstOrNull { it.watched < it.episodes } ?: return m
        val seasons = m.seasons.map { if (it.number == s.number) it.copy(watched = it.watched + 1) else it }
        val done = seasons.all { it.watched >= it.episodes }
        return m.copy(seasons = seasons, status = if (done) MovieStatus.WATCHED else MovieStatus.WATCHING,
            watchedDates = if (done) m.watchedDates + today.toString() else m.watchedDates, updated = System.currentTimeMillis())
    }

    fun seasonDone(m: Movie, number: Int, done: Boolean): Movie {
        val seasons = m.seasons.map { if (it.number == number) it.copy(watched = if (done) it.episodes else 0) else it }
        val all = seasons.isNotEmpty() && seasons.all { it.watched >= it.episodes }
        val any = seasons.any { it.watched > 0 }
        return m.copy(seasons = seasons, status = if (all) MovieStatus.WATCHED else if (any) MovieStatus.WATCHING else m.status, updated = System.currentTimeMillis())
    }

    fun watched(m: Movie, today: LocalDate): Movie = m.copy(status = MovieStatus.WATCHED, watchedDates = m.watchedDates + today.toString(),
        seasons = m.seasons.map { it.copy(watched = it.episodes) }, updated = System.currentTimeMillis())

    /** Сменить статус. «Хочу посмотреть» обнуляет просмотренные серии (начать заново), «Просмотрено» — отмечает просмотр. */
    fun setStatus(m: Movie, s: MovieStatus, today: LocalDate): Movie = when {
        s == m.status -> m
        s == MovieStatus.WATCHED -> watched(m, today)
        s == MovieStatus.WANT -> m.copy(status = s, seasons = m.seasons.map { it.copy(watched = 0) }, updated = System.currentTimeMillis())
        s == MovieStatus.WATCHING && m.status == MovieStatus.WATCHED && m.seasons.isNotEmpty() && m.seasons.all { it.watched >= it.episodes } ->
            m.copy(status = s, seasons = m.seasons.map { it.copy(watched = 0) }, updated = System.currentTimeMillis())
        else -> m.copy(status = s, updated = System.currentTimeMillis())
    }

    /** Отменить последнюю серию. */
    fun prevEpisode(m: Movie): Movie {
        val s = m.seasons.sortedByDescending { it.number }.firstOrNull { it.watched > 0 } ?: return m
        return m.copy(seasons = m.seasons.map { if (it.number == s.number) it.copy(watched = it.watched - 1) else it },
            status = if (m.status == MovieStatus.WATCHED) MovieStatus.WATCHING else m.status, updated = System.currentTimeMillis())
    }

    /** Часы просмотра за год: фильмы по длительности, сериалы — по сериям (≈ 45 мин). */
    fun hoursIn(list: List<Movie>, year: Int): Int {
        val min = list.sumOf { m ->
            val times = m.watchedDates.count { it.startsWith("$year") }
            if (m.isSeries) (if (times > 0 || m.status == MovieStatus.WATCHING) m.episodesWatched * (m.minutes ?: 45) else 0)
            else times * (m.minutes ?: 110)
        }
        return min / 60
    }
}
