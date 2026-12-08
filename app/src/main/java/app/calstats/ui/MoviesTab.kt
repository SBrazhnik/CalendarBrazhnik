@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class, androidx.compose.material3.ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.MovieSearch
import app.calstats.R
import app.calstats.work.Movie
import app.calstats.work.MovieKind
import app.calstats.work.MovieStatus
import app.calstats.work.Movies
import app.calstats.work.Season
import app.calstats.work.newId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ---------- общие кусочки ----------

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

/** Цвет оценки как на Кинопоиске: зелёная ≥ 7, серая 5–7, красная < 5. */
private fun rateColor(r: Double) = when { r >= 7 -> Color(0xFF3BB33B); r >= 5 -> Color(0xFF8A8F96); else -> Color(0xFFE0453A) }

@Composable
private fun RateBadge(label: String, r: Double?) {
    if (r == null || r <= 0) return
    Row(Modifier.clip(RoundedCornerShape(6.dp)).background(rateColor(r)).padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("$label ", color = Color.White, fontSize = 10.sp)
        Text("%.1f".format(r), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Ratings(m: Movie) {
    if (m.kpRating == null && m.imdbRating == null && m.myRating == 0) return
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        RateBadge("КП", m.kpRating); RateBadge("IMDb", m.imdbRating)
        if (m.myRating > 0) Text("моя ${m.myRating}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
    }
}

private fun meta(m: Movie) = listOfNotNull(m.year?.toString(), m.kind.title, m.genres.take(2).joinToString().ifBlank { null }).joinToString(" · ")

private val SHORT = mapOf(MovieStatus.WANT to "Хочу", MovieStatus.WATCHING to "Смотрю", MovieStatus.WATCHED to "Смотрел", MovieStatus.DROPPED to "Бросил")

private fun share(ctx: android.content.Context, m: Movie) {
    val text = buildString {
        append(m.title); m.year?.let { append(" ($it)") }
        listOfNotNull(m.kpRating?.let { "КП %.1f".format(it) }, m.imdbRating?.let { "IMDb %.1f".format(it) }).takeIf { it.isNotEmpty() }?.let { append(" · " + it.joinToString(" · ")) }
        if (m.myRating > 0) append("\nМоя оценка: ${m.myRating}/10")
        if (m.note.isNotBlank()) append("\n" + m.note)
        m.kpId?.let { append("\nhttps://www.kinopoisk.ru/film/$it/") } ?: m.imdbId?.let { append("\nhttps://www.imdb.com/title/$it/") }
    }
    runCatching { ctx.startActivity(android.content.Intent.createChooser(android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, text), "Поделиться").addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

// ---------- модуль ----------

@Composable
fun MoviesTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val ctx = LocalContext.current
    val w = vm.work
    var tab by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf("ALL") }
    var sort by rememberSaveable { mutableStateOf("added") }
    var query by rememberSaveable { mutableStateOf("") }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var search by remember { mutableStateOf(false) }
    var keyDlg by remember { mutableStateOf(false) }
    var sortMenu by remember { mutableStateOf(false) }
    val all = w.movies
    val counts = MovieStatus.entries.associateWith { s -> all.count { it.status == s } }
    val cur = tab.ifBlank { if ((counts[MovieStatus.WATCHING] ?: 0) > 0) "WATCHING" else if (all.isEmpty()) "TOP" else "WANT" }
    fun save(m: Movie) = vm.updateWork { x -> x.copy(movies = if (x.movies.any { it.id == m.id }) x.movies.map { if (it.id == m.id) m else it } else x.movies + m) }

    // Администратор: свой ключ становится общим для всех (хранится на сервере)
    LaunchedEffect(Unit) {
        val k = MovieSearch.key(ctx)
        if (k.isNotBlank() && app.calstats.Installs.isAdmin(ctx)) withContext(Dispatchers.IO) {
            val info = runCatching { app.calstats.Cloud.request(ctx, "info") }.getOrNull()
            if (info != null && (info["kp"] as? kotlinx.serialization.json.JsonPrimitive)?.content != "true") runCatching { MovieSearch.shareKey(ctx, k) }
        }
    }

    val list = all.filter { cur == "ALL" || it.status.name == cur }
        .filter { kind == "ALL" || (kind == "SERIES") == it.isSeries }
        .filter { query.isBlank() || (it.title + " " + it.original + " " + it.genres.joinToString()).contains(query.trim(), true) }
        .let { l ->
            when (sort) {
                "rating" -> l.sortedByDescending { it.kpRating ?: it.imdbRating ?: 0.0 }
                "mine" -> l.sortedByDescending { it.myRating }
                "year" -> l.sortedByDescending { it.year ?: 0 }
                "title" -> l.sortedBy { it.title.lowercase() }
                else -> l.sortedByDescending { it.updated }
            }
        }

    ModuleScaffold("Кино", snackbar, fab = "Добавить" to { search = true }, actions = {
        IconButton(onClick = {
            val want = all.filter { it.status == MovieStatus.WANT }
            if (want.isEmpty()) vm.message = "Список «Хочу посмотреть» пуст — загляните в подборки" else openId = want.random().id
        }) { Icon(painterResource(R.drawable.ic_m_chores), "Что посмотреть?") }
        IconButton(onClick = { keyDlg = true }) { Icon(painterResource(R.drawable.ic_x_settings), "Настройки") }
    }) {
        // Сводка за год
        item {
            val year = vm.today.year
            val seenYear = all.count { m -> m.watchedDates.any { it.startsWith("$year") } }
            Flat {
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
                    listOf("$seenYear" to "просмотрено\nв $year", "${Movies.hoursIn(all, year)}" to "часов\nу экрана", "${counts[MovieStatus.WATCHING] ?: 0}" to "смотрю\nсейчас", "${counts[MovieStatus.WANT] ?: 0}" to "хочу\nпосмотреть").forEach { (v, t) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(v, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(t, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        }
        // Вкладки
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val tabs = listOf("WATCHING" to "Смотрю", "WANT" to "Хочу", "WATCHED" to "Просмотрено", "DROPPED" to "Брошено", "ALL" to "Все", "TOP" to "Подборки")
                items(tabs) { (k, t) ->
                    val n = when (k) { "ALL" -> all.size; "TOP" -> null; else -> counts[MovieStatus.valueOf(k)] ?: 0 }
                    FilterChip(cur == k, { tab = k }, label = { Text(if (n != null) "$t $n" else t) })
                }
            }
        }
        if (cur == "TOP") {
            item { TopCollections(vm, all) { m -> save(m); vm.message = "Добавлено: ${m.title}" } }
            return@ModuleScaffold
        }
        // Поиск по своим, тип, сортировка
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(query, { query = it }, Modifier.weight(1f), placeholder = { Text("Найти в моих") }, singleLine = true,
                    leadingIcon = { Icon(painterResource(R.drawable.ic_x_search), null, Modifier.size(18.dp)) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(painterResource(R.drawable.ic_x_close), "Очистить", Modifier.size(18.dp)) } })
                Box {
                    IconButton(onClick = { sortMenu = true }) { Icon(painterResource(R.drawable.ic_x_filter), "Сортировка") }
                    DropdownMenu(sortMenu, { sortMenu = false }) {
                        listOf("added" to "Недавние", "rating" to "Рейтинг КП/IMDb", "mine" to "Моя оценка", "year" to "Год", "title" to "Название").forEach { (k, t) ->
                            DropdownMenuItem(text = { Text((if (sort == k) "✓ " else "") + t) }, onClick = { sort = k; sortMenu = false })
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                listOf("ALL" to "Всё", "FILM" to "Фильмы", "SERIES" to "Сериалы").forEach { (k, t) -> FilterChip(kind == k, { kind = k }, label = { Text(t) }) }
            }
        }
        if (all.isEmpty()) item {
            Text("Добавляйте фильмы и сериалы по названию — постер, описание, оценки Кинопоиска и IMDb, сезоны и серии подтянутся сами. " +
                "Отмечайте просмотры и серии, ставьте свои оценки. Не знаете, что посмотреть, — загляните в «Подборки» или нажмите звёздочку вверху.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (list.isEmpty()) item {
            Text(if (query.isNotBlank()) "Ничего не нашлось" else "Здесь пока пусто", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        items(list, key = { it.id }) { m -> MovieCard(vm, m, onOpen = { openId = m.id }, onSave = { save(it) }) }
    }
    if (search) MovieSearchDialog(vm, all, onPick = { m -> save(m); openId = m.id; search = false }) { search = false }
    if (keyDlg) KpKeyDialog(vm) { keyDlg = false }
    openId?.let { id -> w.movies.firstOrNull { it.id == id }?.let { m -> MovieScreen(vm, m, onSave = { save(it) }) { openId = null } } ?: run { openId = null } }
}

/** Карточка в списке: постер, название, оценки; у сериала — прогресс и «+1 серия». */
@Composable
private fun MovieCard(vm: MainViewModel, m: Movie, onOpen: () -> Unit, onSave: (Movie) -> Unit) {
    Card(onClick = onOpen, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Row(Modifier.fillMaxWidth().padding(10.dp)) {
            Poster(m.poster, 64.dp, 96.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).height(96.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text((if (m.favorite) "★ " else "") + m.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(meta(m), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Ratings(m)
                }
                if (m.isSeries && m.episodesTotal > 0) {
                    Column {
                        LinearProgressIndicator(progress = { m.episodesWatched.toFloat() / m.episodesTotal }, modifier = Modifier.fillMaxWidth().height(4.dp).clip(CircleShape))
                        Text((m.next?.let { "дальше $it · " } ?: "все серии · ") + "${m.episodesWatched}/${m.episodesTotal}",
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    }
                }
            }
            // Быстрое действие справа — одинаковой ширины, не налезает на текст
            Box(Modifier.width(84.dp).height(96.dp), contentAlignment = Alignment.BottomEnd) {
                when {
                    m.isSeries && m.next != null && m.status != MovieStatus.DROPPED ->
                        FilledTonalButton(onClick = { onSave(Movies.nextEpisode(m, vm.today)); vm.message = "Отмечено: ${m.title}, ${m.next}" },
                            contentPadding = PaddingValues(horizontal = 10.dp)) { Text("+1 серия", style = MaterialTheme.typography.labelMedium) }
                    !m.isSeries && m.status == MovieStatus.WANT ->
                        FilledTonalButton(onClick = { onSave(Movies.watched(m, vm.today)); vm.message = "Просмотрено: ${m.title}" },
                            contentPadding = PaddingValues(horizontal = 10.dp)) { Text("Смотрел", style = MaterialTheme.typography.labelMedium) }
                    else -> Text(SHORT[m.status].orEmpty(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Подборки Кинопоиска: популярное, топ-250. */
@Composable
private fun TopCollections(vm: MainViewModel, mine: List<Movie>, onAdd: (Movie) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var type by rememberSaveable { mutableStateOf(MovieSearch.COLLECTIONS.first().first) }
    var list by remember(type) { mutableStateOf<List<MovieSearch.Hit>?>(null) }
    var err by remember(type) { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<Long?>(null) }
    var page by remember(type) { mutableStateOf(1) }
    var pages by remember(type) { mutableStateOf(1) }
    var more by remember(type) { mutableStateOf(false) }
    LaunchedEffect(type) {
        val r = withContext(Dispatchers.IO) { runCatching { MovieSearch.collectionPage(ctx, type, 1) } }
        list = r.getOrNull()?.hits ?: emptyList()
        pages = r.getOrNull()?.pages ?: 1
        err = r.exceptionOrNull()?.message ?: if (r.getOrNull() == null) "Подборки доступны с ключом Кинопоиска (шестерёнка вверху)" else null
    }
    val loadMore = {
        if (!more && page < pages) {
            more = true
            scope.launch {
                val r = withContext(Dispatchers.IO) { runCatching { MovieSearch.collectionPage(ctx, type, page + 1) } }
                r.getOrNull()?.let { p -> val have = list.orEmpty(); list = have + p.hits.filter { h -> have.none { it.kpId == h.kpId } }; page++; pages = p.pages }
                if (r.isFailure) vm.message = r.exceptionOrNull()?.message ?: "Нет связи"
                more = false
            }
        }
    }
    val ranked = type.startsWith("TOP_250")
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(MovieSearch.COLLECTIONS) { (k, t) -> FilterChip(type == k, { type = k }, label = { Text(t) }) }
        }
        if (list == null) LinearProgressIndicator(Modifier.fillMaxWidth())
        err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        list.orEmpty().forEachIndexed { idx, h ->
            val have = mine.any { (h.kpId != null && it.kpId == h.kpId) || (h.imdbId != null && it.imdbId == h.imdbId) }
            Flat {
                Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (ranked) Text("${idx + 1}", Modifier.width(30.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    Poster(h.poster, 46.dp, 69.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(h.year?.toString(), h.kind.title, h.extra.ifBlank { null }).joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RateBadge("КП", h.kpRating)
                    }
                    if (have) Text("в списке", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    else if (busy == h.kpId) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    else IconButton(onClick = {
                        busy = h.kpId
                        scope.launch {
                            val base = Movie(newId(), h.title, h.original.takeIf { it != h.title }.orEmpty(), h.year, h.kind, MovieStatus.WANT, poster = h.poster, kpId = h.kpId, imdbId = h.imdbId, kpRating = h.kpRating)
                            onAdd(withContext(Dispatchers.IO) { runCatching { MovieSearch.details(ctx, base) }.getOrDefault(base) })
                            busy = null
                        }
                    }) { Icon(painterResource(R.drawable.ic_x_add), "Хочу посмотреть") }
                }
            }
        }
        if (list != null && page < pages) {
            androidx.compose.material3.OutlinedButton(enabled = !more, onClick = loadMore, modifier = Modifier.fillMaxWidth()) {
                if (more) androidx.compose.material3.CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text("Показать ещё" + if (ranked) " · ${list.orEmpty().size} из 250" else "")
            }
        }
    }
}

@Composable
private fun KpKeyDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var key by remember { mutableStateOf(MovieSearch.key(ctx)) }
    val admin = remember { app.calstats.Installs.isAdmin(ctx) }
    var forAll by remember { mutableStateOf(admin) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Кинопоиск и IMDb") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (MovieSearch.hasKp(ctx)) "Поиск по-русски, оценки КП и IMDb, сезоны и подборки работают." else "Сейчас поиск идёт по базе IMDb, без оценок.",
                    style = MaterialTheme.typography.bodyMedium)
                Text("Свой ключ не обязателен: если администратор задал общий ключ, всё работает через zritm.ru. Свой ключ (бесплатно, kinopoiskapiunofficial.tech) — если хочется не зависеть от общего лимита.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(key, { key = it.trim() }, label = { Text("Свой API-ключ (необязательно)") }, singleLine = true)
                if (admin) Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Для всех пользователей")
                        Text("Ключ сохранится на сервере и в приложения не попадёт", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(forAll, { forAll = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                MovieSearch.setKey(ctx, key)
                if (admin && forAll && key.isNotBlank()) scope.launch {
                    val r = withContext(Dispatchers.IO) { runCatching { MovieSearch.shareKey(ctx, key) } }
                    vm.message = if (r.isSuccess) "Ключ сохранён для всех пользователей" else r.exceptionOrNull()?.message ?: "Не удалось сохранить на сервере"
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

/** Поиск фильма в интернете и добавление. */
@Composable
private fun MovieSearchDialog(vm: MainViewModel, mine: List<Movie>, onPick: (Movie) -> Unit, onDismiss: () -> Unit) {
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
            hits = r.getOrDefault(emptyList())
            err = r.exceptionOrNull()?.let { it.message ?: "Нет связи" } ?: if (hits.isEmpty()) "Ничего не нашлось — попробуйте иначе или добавьте вручную" else null
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(title = { Text("Найти фильм или сериал") }, navigationIcon = { IconButton(onClick = onDismiss) { Icon(painterResource(R.drawable.ic_x_close), "Закрыть") } })
        }) { pad ->
            LazyColumn(Modifier.fillMaxSize().padding(pad).imePadding(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text("Название") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { run() }),
                        trailingIcon = { IconButton(onClick = { run() }) { Icon(painterResource(R.drawable.ic_x_search), "Найти") } })
                }
                item {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        val opts = listOf(MovieStatus.WANT, MovieStatus.WATCHING, MovieStatus.WATCHED)
                        opts.forEachIndexed { i, s -> SegmentedButton(status == s, { status = s }, SegmentedButtonDefaults.itemShape(i, opts.size)) { Text(SHORT[s]!!) } }
                    }
                }
                if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                err?.let { item { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) } }
                items(hits) { h ->
                    val have = mine.any { (h.kpId != null && it.kpId == h.kpId) || (h.imdbId != null && it.imdbId == h.imdbId) }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(enabled = !busy) {
                        busy = true
                        scope.launch {
                            val base = Movie(newId(), h.title, h.original.takeIf { it != h.title }.orEmpty(), h.year, h.kind, MovieStatus.WANT, poster = h.poster,
                                kpId = h.kpId, imdbId = h.imdbId, kpRating = h.kpRating)
                            val full = withContext(Dispatchers.IO) { runCatching { MovieSearch.details(ctx, base) }.getOrDefault(base) }
                            busy = false
                            onPick(Movies.setStatus(full, status, vm.today))
                        }
                    }.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Poster(h.poster, 46.dp, 69.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(h.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                            if (h.original.isNotBlank() && h.original != h.title) Text(h.original, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Text(listOfNotNull(h.year?.toString(), h.kind.title, h.extra.ifBlank { null }).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            RateBadge("КП", h.kpRating)
                        }
                        if (have) Text("уже в списке", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
                if (q.isNotBlank()) item {
                    TextButton(onClick = { onPick(Movies.setStatus(Movie(newId(), q.trim()), status, vm.today)) }) { Text("Добавить вручную: «${q.trim()}»") }
                }
                if (!MovieSearch.hasKp(ctx)) item {
                    Text("Поиск идёт по базе IMDb (названия чаще английские). С ключом Кинопоиска — по-русски, с оценками КП и IMDb.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Карточка фильма на весь экран: статус, оценка, серии, отзыв. Всё сохраняется сразу. */
@Composable
private fun MovieScreen(vm: MainViewModel, m: Movie, onSave: (Movie) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    fun set(x: Movie) = onSave(x.copy(updated = System.currentTimeMillis()))
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(topBar = {
            TopAppBar(
                title = { Text(m.kind.title) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(painterResource(R.drawable.ic_x_back), "Назад") } },
                actions = {
                    IconButton(onClick = { set(m.copy(favorite = !m.favorite)) }) {
                        Icon(painterResource(R.drawable.ic_x_star), if (m.favorite) "Убрать из избранного" else "В избранное",
                            tint = if (m.favorite) Color(0xFFE0A72E) else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { share(ctx, m) }) { Icon(painterResource(R.drawable.ic_x_share), "Поделиться") }
                    Box {
                        IconButton(onClick = { menu = true }) { Icon(painterResource(R.drawable.ic_x_more), "Ещё") }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem(text = { Text("Обновить из интернета") }, leadingIcon = { Icon(painterResource(R.drawable.ic_x_refresh), null) }, onClick = {
                                menu = false; busy = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { runCatching { MovieSearch.details(ctx, m) } }
                                    busy = false
                                    r.getOrNull()?.let { set(it); vm.message = "Обновлено" } ?: run { vm.message = r.exceptionOrNull()?.message ?: "Нет связи" }
                                }
                            })
                            if (m.kpId != null) DropdownMenuItem(text = { Text("Открыть на Кинопоиске") }, onClick = {
                                menu = false; runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.kinopoisk.ru/film/${m.kpId}/")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            })
                            if (m.imdbId != null) DropdownMenuItem(text = { Text("Открыть на IMDb") }, onClick = {
                                menu = false; runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse("https://www.imdb.com/title/${m.imdbId}/")).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
                            })
                            DropdownMenuItem(text = { Text("Удалить", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(painterResource(R.drawable.ic_x_delete), null, tint = MaterialTheme.colorScheme.error) },
                                onClick = { menu = false; askDelete = true })
                        }
                    }
                },
            )
        }) { pad ->
            Column(Modifier.fillMaxSize().padding(pad).imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                // Шапка
                Row {
                    Poster(m.poster, 112.dp, 168.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(m.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        if (m.original.isNotBlank()) Text(m.original, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(listOfNotNull(m.year?.toString(), m.minutes?.let { if (m.isSeries) "серия ~$it мин" else "${it / 60} ч ${it % 60} мин" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        if (m.genres.isNotEmpty()) Text(m.genres.joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (m.countries.isNotEmpty()) Text(m.countries.joinToString(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(2.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { RateBadge("КП", m.kpRating); RateBadge("IMDb", m.imdbRating) }
                    }
                }
                // Статус
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    MovieStatus.entries.forEachIndexed { i, s ->
                        SegmentedButton(m.status == s, { set(Movies.setStatus(m, s, vm.today)) }, SegmentedButtonDefaults.itemShape(i, MovieStatus.entries.size),
                            icon = {}) { Text(SHORT[s]!!, maxLines = 1, style = MaterialTheme.typography.labelMedium) }
                    }
                }
                // Моя оценка
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(if (m.myRating > 0) "Моя оценка: ${m.myRating} из 10" else "Моя оценка", style = MaterialTheme.typography.titleSmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        (1..10).forEach { r ->
                            val on = r <= m.myRating
                            Box(Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (on) rateColor(r.toDouble()) else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { set(m.copy(myRating = if (m.myRating == r) 0 else r)) }, contentAlignment = Alignment.Center) {
                                Text("$r", color = if (on) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
                // Описание
                if (m.description.isNotBlank()) Column {
                    Text(m.description, style = MaterialTheme.typography.bodyMedium, maxLines = if (full) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis)
                    if (m.description.length > 220) TextButton(onClick = { full = !full }, contentPadding = PaddingValues(0.dp)) { Text(if (full) "Свернуть" else "Читать полностью") }
                }
                // Сериал: серии и сезоны
                if (m.isSeries || m.seasons.isNotEmpty()) SeasonsBlock(vm, m) { set(it) }
                // Просмотры
                if (!m.isSeries) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Просмотры", style = MaterialTheme.typography.titleSmall)
                    Text(if (m.watchedDates.isEmpty()) "ещё не смотрели" else m.watchedDates.joinToString { runCatching { Fmt.date(java.time.LocalDate.parse(it)) }.getOrDefault(it) } +
                        if (m.watchedDates.size > 1) " — пересмотров: ${m.watchedDates.size - 1}" else "", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { set(Movies.watched(m, vm.today)); vm.message = "Отмечен просмотр сегодня" }) { Text(if (m.watchedDates.isEmpty()) "Посмотрел сегодня" else "Пересмотрел сегодня") }
                        if (m.watchedDates.isNotEmpty()) TextButton(onClick = {
                            val d = m.watchedDates.dropLast(1)
                            set(m.copy(watchedDates = d, status = if (d.isEmpty() && m.status == MovieStatus.WATCHED) MovieStatus.WANT else m.status))
                        }) { Text("Убрать последний") }
                    }
                }
                HorizontalDivider()
                // Свои заметки
                var note by remember(m.id) { mutableStateOf(m.note) }
                var where by remember(m.id) { mutableStateOf(m.where) }
                var advised by remember(m.id) { mutableStateOf(m.advisedBy) }
                // Текст сохраняется через секунду после ввода, а не на каждую букву
                LaunchedEffect(note, where, advised) {
                    kotlinx.coroutines.delay(800)
                    if (note != m.note || where != m.where || advised != m.advisedBy) set(m.copy(note = note, where = where, advisedBy = advised))
                }
                OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("Мой отзыв, мысли") }, minLines = 3)
                OutlinedTextField(where, { where = it }, Modifier.fillMaxWidth(), label = { Text("Где смотреть (Кинопоиск, Okko, кинотеатр…)") }, singleLine = true)
                OutlinedTextField(advised, { advised = it }, Modifier.fillMaxWidth(), label = { Text("Кто посоветовал") }, singleLine = true)
                if (m.kpId == null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    var kp by remember(m.id) { mutableStateOf(m.kpRating?.toString().orEmpty()) }
                    var im by remember(m.id) { mutableStateOf(m.imdbRating?.toString().orEmpty()) }
                    LaunchedEffect(kp, im) {
                        kotlinx.coroutines.delay(800)
                        val k2 = kp.replace(',', '.').toDoubleOrNull(); val i2 = im.replace(',', '.').toDoubleOrNull()
                        if (k2 != m.kpRating || i2 != m.imdbRating) set(m.copy(kpRating = k2, imdbRating = i2))
                    }
                    OutlinedTextField(kp, { kp = it }, Modifier.weight(1f), label = { Text("Оценка КП") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    OutlinedTextField(im, { im = it }, Modifier.weight(1f), label = { Text("Оценка IMDb") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
    if (askDelete) AlertDialog(
        onDismissRequest = { askDelete = false },
        title = { Text("Удалить «${m.title}»?") },
        confirmButton = { TextButton(onClick = { askDelete = false; vm.updateWork { w -> w.copy(movies = w.movies.filter { it.id != m.id }) }; vm.message = "Удалено: ${m.title}"; onClose() }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Отмена") } },
    )
}

@Composable
private fun SeasonsBlock(vm: MainViewModel, m: Movie, set: (Movie) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Серии", style = MaterialTheme.typography.titleSmall)
        if (m.episodesTotal > 0) {
            LinearProgressIndicator(progress = { m.episodesWatched.toFloat() / m.episodesTotal }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape))
            Text("Посмотрено ${m.episodesWatched} из ${m.episodesTotal}" + (m.next?.let { " · дальше $it" } ?: " · всё посмотрено") +
                if (m.episodesLeft > 0) " · осталось ${m.episodesLeft}" else "", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(enabled = m.next != null, onClick = { set(Movies.nextEpisode(m, vm.today)) }) { Text("+1 серия" + (m.next?.let { " ($it)" } ?: "")) }
                OutlinedButton(enabled = m.episodesWatched > 0, onClick = { set(Movies.prevEpisode(m)) }) { Text("−1") }
            }
        } else Text("Сезоны не загрузились — обновите из интернета (меню ⋮) или добавьте вручную.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        m.seasons.sortedBy { it.number }.forEach { s ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Checkbox(s.episodes > 0 && s.watched >= s.episodes, { set(Movies.seasonDone(m, s.number, it)) })
                Column(Modifier.weight(1f)) {
                    Text("Сезон ${s.number}" + (s.air?.take(4)?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium)
                    LinearProgressIndicator(progress = { if (s.episodes > 0) s.watched.toFloat() / s.episodes else 0f }, modifier = Modifier.fillMaxWidth().padding(end = 8.dp).height(3.dp).clip(CircleShape))
                }
                IconButton(onClick = { set(m.copy(seasons = m.seasons.map { if (it.number == s.number) it.copy(watched = (it.watched - 1).coerceAtLeast(0)) else it })) }, modifier = Modifier.size(36.dp)) {
                    Icon(painterResource(R.drawable.ic_x_minus), "Меньше", Modifier.size(18.dp))
                }
                Text("${s.watched}/${s.episodes}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(48.dp), textAlign = TextAlign.Center)
                IconButton(onClick = {
                    set(m.copy(seasons = m.seasons.map { if (it.number == s.number) it.copy(watched = (it.watched + 1).coerceAtMost(it.episodes)) else it },
                        status = if (m.status == MovieStatus.WANT) MovieStatus.WATCHING else m.status))
                }, modifier = Modifier.size(36.dp)) { Icon(painterResource(R.drawable.ic_x_add), "Больше", Modifier.size(18.dp)) }
            }
        }
        var newEp by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(newEp, { newEp = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Новый сезон: сколько серий") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            OutlinedButton(enabled = (newEp.toIntOrNull() ?: 0) > 0, onClick = {
                val n = (m.seasons.maxOfOrNull { it.number } ?: 0) + 1
                set(m.copy(seasons = m.seasons + Season(n, newEp.toInt()), kind = if (m.kind == MovieKind.FILM) MovieKind.SERIES else m.kind)); newEp = ""
            }) { Text("Добавить") }
        }
    }
}
