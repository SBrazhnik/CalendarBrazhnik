@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.MovieSearch
import app.calstats.R
import app.calstats.work.Movie
import app.calstats.work.MovieKind
import app.calstats.work.MovieStatus
import app.calstats.work.Movies
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Постер из интернета (кешируется на телефоне); пока грузится — значок модуля. */
@Composable
private fun Poster(url: String, w: Dp, h: Dp) {
    val ctx = LocalContext.current
    val bmp by produceState<android.graphics.Bitmap?>(null, url) { value = withContext(Dispatchers.IO) { MovieSearch.poster(ctx, url) } }
    Box(Modifier.size(w, h).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.size(w, h), contentScale = ContentScale.Crop) }
            ?: Icon(painterResource(R.drawable.ic_m_movies), null, Modifier.size(w / 2.5f), tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun ratings(m: Movie): String = listOfNotNull(
    m.kpRating?.let { "КП " + "%.1f".format(it) }, m.imdbRating?.let { "IMDb " + "%.1f".format(it) }, m.myRating.takeIf { it > 0 }?.let { "моя $it" },
).joinToString(" · ")

@Composable
fun MoviesTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    var tab by rememberSaveable { mutableStateOf("WATCHING") }
    var kind by rememberSaveable { mutableStateOf("ALL") }
    var byRating by rememberSaveable { mutableStateOf(false) }
    var open by remember { mutableStateOf<Movie?>(null) }
    var search by remember { mutableStateOf(false) }
    var keyDlg by remember { mutableStateOf(false) }
    val all = w.movies
    val counts = MovieStatus.entries.associateWith { s -> all.count { it.status == s } }
    if (tab == "WATCHING" && counts[MovieStatus.WATCHING] == 0 && all.isNotEmpty()) tab = "WANT"
    val list = all.filter { tab == "ALL" || it.status.name == tab }
        .filter { kind == "ALL" || (kind == "SERIES") == it.isSeries }
        .sortedWith(if (byRating) compareByDescending<Movie> { it.kpRating ?: it.imdbRating ?: 0.0 } else compareByDescending { it.updated })
    fun save(m: Movie) = vm.updateWork { x -> x.copy(movies = if (x.movies.any { it.id == m.id }) x.movies.map { if (it.id == m.id) m else it } else x.movies + m) }

    ModuleScaffold("Кино", snackbar, fab = "Добавить" to { search = true }, actions = {
        IconButton(onClick = {
            val want = all.filter { it.status == MovieStatus.WANT }
            if (want.isEmpty()) vm.message = "Список «Хочу посмотреть» пуст" else open = want.random()
        }) { Icon(painterResource(R.drawable.ic_m_chores), "Что посмотреть?") }
        IconButton(onClick = { keyDlg = true }) { Icon(painterResource(R.drawable.ic_x_settings), "Настройки") }
    }) {
        item {
            val year = vm.today.year
            val seenYear = all.count { m -> m.watchedDates.any { it.startsWith("$year") } }
            Flat {
                Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    listOf("$seenYear" to "просмотрено в $year", "${Movies.hoursIn(all, year)} ч" to "за экраном", "${counts[MovieStatus.WANT] ?: 0}" to "в списке").forEach { (v, t) ->
                        Column { Text(v, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold); Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("WATCHING" to "Смотрю", "WANT" to "Хочу", "WATCHED" to "Просмотрено", "DROPPED" to "Брошено", "ALL" to "Все").forEach { (k, t) ->
                    val n = if (k == "ALL") all.size else counts[MovieStatus.valueOf(k)] ?: 0
                    FilterChip(tab == k, { tab = k }, label = { Text("$t $n") })
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("ALL" to "Всё", "FILM" to "Фильмы", "SERIES" to "Сериалы").forEach { (k, t) -> FilterChip(kind == k, { kind = k }, label = { Text(t) }) }
                FilterChip(byRating, { byRating = !byRating }, label = { Text("По рейтингу") })
            }
        }
        if (all.isEmpty()) item {
            Text(style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, text = "Добавляйте фильмы и сериалы, которые хотите посмотреть, — по названию из интернета: постер, описание, оценки Кинопоиска и IMDb, сезоны и серии. " +
                "Отмечайте просмотры и серии, ставьте свои оценки. Кнопка со звёздочкой вверху подберёт, что посмотреть сегодня.")
        }
        items(list, key = { it.id }) { m ->
            Flat(onClick = { open = m }) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.Top) {
                    Poster(m.poster, 56.dp, 84.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text((if (m.favorite) "★ " else "") + m.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(m.year?.toString(), m.kind.title, m.genres.take(2).joinToString().ifBlank { null }).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        ratings(m).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary) }
                        if (m.isSeries && m.episodesTotal > 0) {
                            Spacer(Modifier.height(4.dp))
                            LinearProgressIndicator(progress = { m.episodesWatched.toFloat() / m.episodesTotal }, modifier = Modifier.fillMaxWidth().height(4.dp))
                            Text((m.next?.let { "дальше $it · " } ?: "") + "осталось ${m.episodesLeft} из ${m.episodesTotal} серий",
                                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            if (m.isSeries && m.next != null && m.status != MovieStatus.DROPPED) TextButton(onClick = { save(Movies.nextEpisode(m, vm.today)); vm.message = "Отмечено: ${m.next}" }) { Text("+1 серия") }
                            if (!m.isSeries && m.status != MovieStatus.WATCHED) TextButton(onClick = { open = Movies.watched(m, vm.today).also { save(it) } }) { IconText(painterResource(R.drawable.ic_x_check), "Посмотрел") }
                        }
                    }
                }
            }
        }
    }
    if (search) MovieSearchDialog(vm, onPick = { m -> save(m); open = m; search = false }) { search = false }
    if (keyDlg) KpKeyDialog { keyDlg = false }
    open?.let { m -> MovieDialog(vm, vm.work.movies.firstOrNull { it.id == m.id } ?: m, onSave = { save(it) }) { open = null } }
}

@Composable
private fun KpKeyDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var key by remember { mutableStateOf(MovieSearch.key(ctx)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Оценки Кинопоиска и IMDb") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Чтобы находить фильмы по-русски и подтягивать описание, оценки Кинопоиска и IMDb, сезоны и серии, нужен бесплатный ключ:")
                Text("1. Зарегистрируйтесь на kinopoiskapiunofficial.tech (по email).\n2. В профиле скопируйте API-ключ.\n3. Вставьте его сюда.", style = MaterialTheme.typography.bodySmall)
                Text("Без ключа поиск тоже работает (база IMDb, сезоны из TVmaze, описание из Википедии), но без оценок — их можно вписать вручную.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(key, { key = it.trim() }, label = { Text("API-ключ") }, singleLine = true)
                TextButton(onClick = { runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://kinopoiskapiunofficial.tech/signup")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) } }) { Text("Открыть сайт для ключа") }
            }
        },
        confirmButton = { TextButton(onClick = { MovieSearch.setKey(ctx, key); onDismiss() }) { Text("Сохранить") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
private fun MovieSearchDialog(vm: MainViewModel, onPick: (Movie) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var hits by remember { mutableStateOf<List<MovieSearch.Hit>>(emptyList()) }
    var status by remember { mutableStateOf(MovieStatus.WANT) }
    fun run() {
        if (q.isBlank()) return
        busy = true; err = null
        scope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { MovieSearch.search(ctx, q) } }
            busy = false
            hits = r.getOrDefault(emptyList()); err = r.exceptionOrNull()?.let { it.message ?: "Нет связи" } ?: if (hits.isEmpty()) "Ничего не нашлось — попробуйте иначе или добавьте вручную" else null
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Добавить фильм или сериал") },
        text = {
            Column(Modifier.heightIn(max = 560.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), label = { Text("Название") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { run() }),
                    trailingIcon = { IconButton(onClick = { run() }) { Icon(painterResource(R.drawable.ic_x_search), "Найти") } })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(MovieStatus.WANT, MovieStatus.WATCHING, MovieStatus.WATCHED).forEach { s -> FilterChip(status == s, { status = s }, label = { Text(s.title) }) }
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                hits.forEach { h ->
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !busy) {
                        busy = true
                        scope.launch {
                            val base = Movie(newId(), h.title, h.original.takeIf { it != h.title }.orEmpty(), h.year, h.kind, status, poster = h.poster,
                                kpId = h.kpId, imdbId = h.imdbId, kpRating = h.kpRating,
                                watchedDates = if (status == MovieStatus.WATCHED) listOf(vm.today.toString()) else emptyList())
                            val full = withContext(Dispatchers.IO) { runCatching { MovieSearch.details(ctx, base) }.getOrDefault(base) }
                            busy = false
                            onPick(if (status == MovieStatus.WATCHED) full.copy(seasons = full.seasons.map { it.copy(watched = it.episodes) }) else full)
                        }
                    }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Poster(h.poster, 40.dp, 60.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(h.year?.toString(), h.kind.title, h.kpRating?.let { "КП $it" }, h.extra.ifBlank { null }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
                if (q.isNotBlank()) TextButton(onClick = {
                    onPick(Movie(newId(), q.trim(), status = status, watchedDates = if (status == MovieStatus.WATCHED) listOf(vm.today.toString()) else emptyList()))
                }) { Text("Добавить вручную: «${q.trim()}»") }
                if (MovieSearch.key(ctx).isBlank()) Text("Совет: с бесплатным ключом Кинопоиска (настройки вверху модуля) поиск понимает русские названия и показывает оценки КП и IMDb.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

@Composable
private fun MovieDialog(vm: MainViewModel, m0: Movie, onSave: (Movie) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var m by remember(m0.id) { mutableStateOf(m0) }
    var busy by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    var myRating by remember(m0.id) { mutableIntStateOf(m0.myRating) }
    fun commit(x: Movie = m) { onSave(x.copy(myRating = myRating, updated = System.currentTimeMillis())) }
    AlertDialog(
        onDismissRequest = { commit(); onDismiss() },
        text = {
            Column(Modifier.heightIn(max = 620.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row {
                    Poster(m.poster, 96.dp, 144.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(m.title, style = MaterialTheme.typography.titleLarge)
                        if (m.original.isNotBlank()) Text(m.original, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(listOfNotNull(m.year?.toString(), m.kind.title, m.minutes?.let { if (m.isSeries) "серия $it мин" else "$it мин" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        if (m.genres.isNotEmpty()) Text(m.genres.joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (m.countries.isNotEmpty()) Text(m.countries.joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ratings(m.copy(myRating = 0)).takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary) }
                    }
                }
                if (m.description.isNotBlank()) Text(m.description, style = MaterialTheme.typography.bodyMedium, maxLines = if (full) Int.MAX_VALUE else 5,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.clickable { full = !full })
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    MovieStatus.entries.forEach { s ->
                        FilterChip(m.status == s, {
                            m = if (s == MovieStatus.WATCHED && m.status != MovieStatus.WATCHED) Movies.watched(m, vm.today) else m.copy(status = s)
                        }, label = { Text(s.title) })
                    }
                }
                if (m.watchedDates.isNotEmpty()) Text("Просмотры: " + m.watchedDates.joinToString { runCatching { Fmt.date(java.time.LocalDate.parse(it)) }.getOrDefault(it) } +
                    if (m.watchedDates.size > 1) " (пересмотров: ${m.watchedDates.size - 1})" else "", style = MaterialTheme.typography.bodySmall)
                if (m.status == MovieStatus.WATCHED && !m.isSeries) TextButton(onClick = { m = m.copy(watchedDates = m.watchedDates + vm.today.toString()) }) { Text("Пересмотрел сегодня") }
                // Моя оценка 1–10
                Text("Моя оценка" + if (myRating > 0) ": $myRating" else "", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..10).forEach { r -> FilterChip(myRating == r, { myRating = if (myRating == r) 0 else r }, label = { Text("$r") }) }
                }
                if (m.isSeries || m.seasons.isNotEmpty()) {
                    Text("Сезоны" + if (m.episodesTotal > 0) " · ${m.episodesWatched} из ${m.episodesTotal} серий" else "", style = MaterialTheme.typography.labelLarge)
                    m.seasons.sortedBy { it.number }.forEach { s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(s.watched >= s.episodes && s.episodes > 0, { m = Movies.seasonDone(m, s.number, it) })
                            Text("Сезон ${s.number}", Modifier.weight(1f))
                            IconButton(onClick = { m = m.copy(seasons = m.seasons.map { if (it.number == s.number) it.copy(watched = (it.watched - 1).coerceAtLeast(0)) else it }) }, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_x_minus), "Меньше", Modifier.size(18.dp)) }
                            Text("${s.watched}/${s.episodes}", style = MaterialTheme.typography.labelLarge)
                            IconButton(onClick = {
                                m = m.copy(seasons = m.seasons.map { if (it.number == s.number) it.copy(watched = (it.watched + 1).coerceAtMost(it.episodes)) else it },
                                    status = if (m.status == MovieStatus.WANT) MovieStatus.WATCHING else m.status)
                            }, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_x_add), "Ещё серия", Modifier.size(18.dp)) }
                        }
                    }
                    var newEp by remember { mutableStateOf("") }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(newEp, { newEp = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Добавить сезон: серий") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                        TextButton(enabled = (newEp.toIntOrNull() ?: 0) > 0, onClick = {
                            val n = (m.seasons.maxOfOrNull { it.number } ?: 0) + 1
                            m = m.copy(seasons = m.seasons + app.calstats.work.Season(n, newEp.toInt()), kind = if (m.kind == MovieKind.FILM) MovieKind.SERIES else m.kind); newEp = ""
                        }) { Text("Добавить") }
                    }
                }
                var note by remember(m0.id) { mutableStateOf(m0.note) }
                OutlinedTextField(note, { note = it; m = m.copy(note = it) }, Modifier.fillMaxWidth(), label = { Text("Мой отзыв, заметка") }, minLines = 2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var where by remember(m0.id) { mutableStateOf(m0.where) }
                    var advised by remember(m0.id) { mutableStateOf(m0.advisedBy) }
                    OutlinedTextField(where, { where = it; m = m.copy(where = it) }, Modifier.weight(1f), label = { Text("Где смотреть") }, singleLine = true)
                    OutlinedTextField(advised, { advised = it; m = m.copy(advisedBy = it) }, Modifier.weight(1f), label = { Text("Кто посоветовал") }, singleLine = true)
                }
                if (m.kpRating == null && m.imdbRating == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var kp by remember(m0.id) { mutableStateOf("") }
                    var im by remember(m0.id) { mutableStateOf("") }
                    OutlinedTextField(kp, { kp = it; m = m.copy(kpRating = it.replace(',', '.').toDoubleOrNull()) }, Modifier.weight(1f), label = { Text("Оценка КП") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(im, { im = it; m = m.copy(imdbRating = it.replace(',', '.').toDoubleOrNull()) }, Modifier.weight(1f), label = { Text("Оценка IMDb") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("В избранном", Modifier.weight(1f)); Switch(m.favorite, { m = m.copy(favorite = it) })
                }
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(enabled = !busy, onClick = {
                        busy = true
                        scope.launch {
                            val r = withContext(Dispatchers.IO) { runCatching { MovieSearch.details(ctx, m) } }
                            busy = false
                            r.getOrNull()?.let { m = it; vm.message = "Обновлено из интернета" } ?: run { vm.message = r.exceptionOrNull()?.message ?: "Нет связи" }
                        }
                    }) { IconText(painterResource(R.drawable.ic_x_refresh), "Обновить") }
                    if (m.kpId != null || m.imdbId != null) OutlinedButton(onClick = {
                        val url = m.kpId?.let { "https://www.kinopoisk.ru/film/$it/" } ?: "https://www.imdb.com/title/${m.imdbId}/"
                        runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) { Text(if (m.kpId != null) "Кинопоиск" else "IMDb") }
                }
                TextButton(onClick = { vm.updateWork { w -> w.copy(movies = w.movies.filter { it.id != m.id }) }; vm.message = "Удалено: ${m.title}"; onDismiss() }) {
                    Text("Удалить", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = { Button(onClick = { commit(); onDismiss() }) { Text("Готово") } },
    )
}
