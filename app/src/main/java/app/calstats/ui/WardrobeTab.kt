@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package app.calstats.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.calstats.Fmt
import app.calstats.MainViewModel
import app.calstats.work.GARMENT_CATEGORIES
import app.calstats.work.GARMENT_SEASONS
import app.calstats.work.garmentCategoryList
import app.calstats.work.garmentCategoryIcon
import app.calstats.work.garmentSeasonList
import app.calstats.work.Garment
import app.calstats.work.Outfit
import app.calstats.work.PersonSize
import app.calstats.work.SplitMath
import app.calstats.work.newId
import java.time.LocalDate
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «Гардероб»: одежда и обувь — стоимость, сезон, сколько раз носили и цена одной носки. */
@Composable
fun WardrobeTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    val w = vm.work
    val today = vm.today
    var add by remember { mutableStateOf(false) }
    var edit by remember { mutableStateOf<Garment?>(null) }
    var view by remember { mutableStateOf(0) }
    var addPerson by remember { mutableStateOf(false) }
    var editPerson by remember { mutableStateOf<PersonSize?>(null) }
    var selPerson by remember { mutableStateOf<String?>(null) }
    var selMeasure by remember { mutableStateOf("chest") }
    var addOutfit by remember { mutableStateOf(false) }
    var editOutfit by remember { mutableStateOf<Outfit?>(null) }
    val personWardrobe = if (selPerson == null) w.wardrobe else w.wardrobe.filter { it.personId == selPerson }
    val fab = when (view) {
        0 -> "Вещь" to { add = true }
        3 -> "Образ" to { addOutfit = true }
        else -> "Человек" to { addPerson = true }
    }
    ModuleScaffold("Гардероб", snackbar, fab = fab) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = selPerson == null, onClick = { selPerson = null }, label = { Text("Обзор") })
                w.personSizes.sortedBy { it.name.lowercase() }.forEach { p ->
                    FilterChip(selected = selPerson == p.id, onClick = { selPerson = p.id }, label = { Text(p.name) })
                }
                FilterChip(selected = false, onClick = { addPerson = true }, label = { Text("Добавить") })
            }
        }
        if (selPerson == null) {
            item(key = "wardrobe_overview") {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("Обзор гардероба", style = MaterialTheme.typography.titleMedium)
                        Text("Вещей: ${w.wardrobe.size} · ${SplitMath.money(w.wardrobe.sumOf { it.price })}", style = MaterialTheme.typography.titleSmall)
                        val totalWears = w.wardrobe.sumOf { it.wears }
                        if (totalWears > 0) Text("Всего носок: $totalWears · в среднем ${SplitMath.money(w.wardrobe.sumOf { it.price } / totalWears)} за одну", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        w.personSizes.sortedBy { it.name.lowercase() }.forEach { p ->
                            val list = w.wardrobe.filter { it.personId == p.id }
                            Text("${p.name}: вещей ${list.size} · ${SplitMath.money(list.sumOf { it.price })}", style = MaterialTheme.typography.bodySmall)
                        }
                        val common = w.wardrobe.filter { it.personId.isBlank() }
                        if (common.isNotEmpty()) Text("Без владельца: вещей ${common.size} · ${SplitMath.money(common.sumOf { it.price })}", style = MaterialTheme.typography.bodySmall)
                        val worn = w.wardrobe.filter { it.wears > 0 }.sortedByDescending { it.wears }.take(5)
                        if (worn.isNotEmpty()) {
                            Text("Что сколько носят", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp))
                            worn.forEach { g ->
                                Text("${g.name} — ${g.wears} раз" + if (g.price > 0) " · ${SplitMath.money(g.price / g.wears)} за носку" else "", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        val replace = worn.filter { it.wears >= 20 }.take(3)
                        if (replace.isNotEmpty()) Text("💡 Часто носится — подумайте о замене или второй такой же: " + replace.joinToString { it.name }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                        if (w.wardrobe.isEmpty()) Text("Добавьте вещи через человека сверху или кнопку «Вещь».", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            return@ModuleScaffold
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                FilterChip(selected = view == 0, onClick = { view = 0 }, label = { Text("Вещи") })
                FilterChip(selected = view == 1 || view == 2, onClick = { view = 2 }, label = { Text("Параметры") })
                FilterChip(selected = view == 3, onClick = { view = 3 }, label = { Text("Образы") })
            }
        }
        if (view == 0) {
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text("Вещей: ${personWardrobe.size}", style = MaterialTheme.typography.labelLarge)
                    Text(SplitMath.money(personWardrobe.sumOf { it.price }), style = MaterialTheme.typography.headlineSmall)
                    val wears = personWardrobe.sumOf { it.wears }
                    if (wears > 0) {
                        Text(
                            "Всего носок: $wears · в среднем ${SplitMath.money(personWardrobe.sumOf { it.price } / wears)} за одну",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (personWardrobe.isEmpty()) item {
            Text(
                "Добавляйте одежду и обувь — приложение посчитает, сколько раз вы их носили и сколько стоила одна носка. Нажимайте «Надел» каждый раз, когда надели.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        personWardrobe.sortedByDescending { it.created }.forEach { g ->
            item(key = g.id) {
                Card(
                    onClick = { edit = g },
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (g.photo.isNotBlank()) {
                            WardrobePhoto(g.photo, Modifier.padding(end = 10.dp).size(48.dp).clip(RoundedCornerShape(8.dp)))
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                g.name + if (g.color.isNotBlank()) " · ${g.color}" else "",
                                style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                listOfNotNull(
                                    g.brand.takeIf { it.isNotBlank() }?.let { "бренд $it" },
                                    g.category, g.season,
                                    g.personId.takeIf { it.isNotBlank() }?.let { pid -> w.personSizes.firstOrNull { it.id == pid }?.name },
                                    g.size.takeIf { it.isNotBlank() }?.let { "размер $it" },
                                    g.bought?.let { "куплено " + Fmt.dateNoYear(LocalDate.parse(it)) },
                                    g.price.takeIf { it > 0 }?.let { SplitMath.money(it) },
                                    if (g.wears > 0) "ношено раз: ${g.wears}" else null,
                                    if (g.wears > 0 && g.price > 0) "цена носки " + SplitMath.money(g.price / g.wears) else null,
                                ).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        TextButton(onClick = {
                            vm.updateWork { x ->
                                x.copy(wardrobe = x.wardrobe.map {
                                    if (it.id == g.id) it.copy(wears = it.wears + 1, lastWorn = today.toString()) else it
                                })
                            }
                        }) { Text("Надел") }
                    }
                }
            }
        }
        } else if (view == 1) {
            item {
                Text(
                    "Размеры людей хранятся на телефоне и в вашей резервной копии. Можно добавить сколько угодно человек: взрослых, детей, родственников.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val people = if (selPerson == null) w.personSizes else w.personSizes.filter { it.id == selPerson }
            people.sortedBy { it.name.lowercase() }.forEach { p ->
                item(key = "size_" + p.id) {
                    Card(
                        onClick = { editPerson = p },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val main = listOfNotNull(
                                p.clothing.takeIf { it.isNotBlank() }?.let { "одежда $it" },
                                p.shoes.takeIf { it.isNotBlank() }?.let { "обувь $it" },
                                p.height.takeIf { it.isNotBlank() }?.let { "рост $it" },
                            )
                            if (main.isNotEmpty()) Text(main.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val volumes = listOfNotNull(
                                p.chest.takeIf { it.isNotBlank() }?.let { "грудь $it" },
                                p.waist.takeIf { it.isNotBlank() }?.let { "талия $it" },
                                p.hips.takeIf { it.isNotBlank() }?.let { "бёдра $it" },
                                p.neck.takeIf { it.isNotBlank() }?.let { "шея $it" },
                            )
                            if (volumes.isNotEmpty()) Text("Объёмы, см: " + volumes.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val lengths = listOfNotNull(
                                p.sleeve.takeIf { it.isNotBlank() }?.let { "рукав $it" },
                                p.back.takeIf { it.isNotBlank() }?.let { "спина $it" },
                                p.inseam.takeIf { it.isNotBlank() }?.let { "шаговый шов $it" },
                                p.foot.takeIf { it.isNotBlank() }?.let { "стопа $it" },
                            )
                            if (lengths.isNotEmpty()) Text("Длины, см: " + lengths.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (p.note.isNotBlank()) Text(p.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            if (people.isEmpty()) item {
                Text(
                    "Пока нет людей. Нажмите «Добавить» сверху, укажите размер одежды и обуви, обхваты и длины — при покупке вещей всё будет под рукой.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else if (view == 2) {
            val person = w.personSizes.firstOrNull { it.id == selPerson } ?: w.personSizes.firstOrNull()
            if (person != null) item(key = "silhouette_" + person.id) {
                WardrobeSilhouetteCard(person, selMeasure, onSelect = { selMeasure = it }, onEdit = { editPerson = person })
            }
            if (person != null) item(key = "params_" + person.id) {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Все параметры · ${person.name}", style = MaterialTheme.typography.titleSmall)
                        val all = listOfNotNull(
                            person.clothing.takeIf { it.isNotBlank() }?.let { "Одежда: $it" },
                            person.shoes.takeIf { it.isNotBlank() }?.let { "Обувь: $it" },
                            person.height.takeIf { it.isNotBlank() }?.let { "Рост: $it см" },
                            person.chest.takeIf { it.isNotBlank() }?.let { "Грудь: $it" },
                            person.waist.takeIf { it.isNotBlank() }?.let { "Талия: $it" },
                            person.hips.takeIf { it.isNotBlank() }?.let { "Бёдра: $it" },
                            person.neck.takeIf { it.isNotBlank() }?.let { "Шея: $it" },
                            person.sleeve.takeIf { it.isNotBlank() }?.let { "Рукав: $it" },
                            person.back.takeIf { it.isNotBlank() }?.let { "Спина: $it" },
                            person.inseam.takeIf { it.isNotBlank() }?.let { "Шаговый шов: $it" },
                            person.foot.takeIf { it.isNotBlank() }?.let { "Стопа: $it" },
                        )
                        if (all.isNotEmpty()) Text(all.joinToString(" · "), style = MaterialTheme.typography.bodySmall)
                        val hands = listOfNotNull(
                            person.leftPalm.takeIf { it.isNotBlank() }?.let { "левая ладонь: $it" },
                            person.rightPalm.takeIf { it.isNotBlank() }?.let { "правая ладонь: $it" },
                            person.leftFinger.takeIf { it.isNotBlank() }?.let { "палец лев.: $it" },
                            person.rightFinger.takeIf { it.isNotBlank() }?.let { "палец прав.: $it" },
                            person.leftFingerLength.takeIf { it.isNotBlank() }?.let { "длина пальца лев.: $it" },
                            person.rightFingerLength.takeIf { it.isNotBlank() }?.let { "длина пальца прав.: $it" },
                        )
                        Text(if (hands.isEmpty()) "Ладони и пальцы: не заполнено" else "Ладони и пальцы, см: " + hands.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else item {
                Text(
                    "Добавьте человека кнопкой «Добавить» сверху — появится силуэт с мерками: нажимайте на точки, чтобы увидеть значения.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            val outfits = w.outfits.filter { it.personId == selPerson }.sortedWith(
                compareByDescending<Outfit> { it.lastWorn == today.toString() }.thenByDescending { it.created },
            )
            if (w.wardrobe.isEmpty()) item {
                Text(
                    "Сначала добавьте вещи, потом можно будет собирать из них образы.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (outfits.isEmpty()) item {
                Text(
                    "Образ — это набор вещей на один выход. Соберите комплект, примерьте цвета на силуэте и отмечайте «Надеть» — вещи и образ посчитают носки.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            outfits.forEach { o ->
                item(key = "outfit_" + o.id) {
                    val items = o.itemIds.mapNotNull { id -> w.wardrobe.firstOrNull { it.id == id } }
                    OutfitCard(
                        o, items, today.toString(),
                        onOpen = { editOutfit = o },
                        onWear = {
                            vm.updateWork { ws ->
                                val now = today.toString()
                                val ids = items.map { it.id }.toSet()
                                ws.copy(
                                    outfits = ws.outfits.map {
                                        if (it.id == o.id) it.copy(wears = it.wears + 1, lastWorn = now) else it
                                    },
                                    wardrobe = ws.wardrobe.map { g ->
                                        if (g.id in ids) g.copy(wears = g.wears + 1, lastWorn = now) else g
                                    },
                                )
                            }
                            vm.message = "Образ «${o.name}» надет"
                        },
                    )
                }
            }
        }
    }
    if (add) GarmentDialog(vm, Garment(newId(), "", personId = selPerson.orEmpty())) { add = false }
    edit?.let { g -> GarmentDialog(vm, g) { edit = null } }
    if (addPerson) PersonSizeDialog(vm, PersonSize(newId(), "")) { addPerson = false }
    editPerson?.let { p -> PersonSizeDialog(vm, p) { editPerson = null } }
    if (addOutfit) OutfitDialog(vm, newOutfit().copy(personId = selPerson.orEmpty())) { addOutfit = false }
    editOutfit?.let { o -> OutfitDialog(vm, o) { editOutfit = null } }
}

@Composable
private fun GarmentDialog(vm: MainViewModel, g: Garment, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val exists = vm.work.wardrobe.any { it.id == g.id }
    var name by remember { mutableStateOf(g.name) }
    var category by remember { mutableStateOf(g.category) }
    var season by remember { mutableStateOf(g.season) }
    var color by remember { mutableStateOf(g.color) }
    var size by remember { mutableStateOf(g.size) }
    var price by remember { mutableStateOf(if (g.price > 0) SplitMath.plain(g.price) else "") }
    var bought by remember { mutableStateOf(g.bought?.let { runCatching { LocalDate.parse(it) }.getOrNull() }) }
    var note by remember { mutableStateOf(g.note) }
    var personId by remember { mutableStateOf(g.personId) }
    var brand by remember { mutableStateOf(g.brand) }
    var photo by remember { mutableStateOf(g.photo) }
    var photoUrl by remember { mutableStateOf("") }
    var photoBusy by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }
    var editPhoto by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            photoBusy = true
            photoError = null
            scope.launch {
                val path = copyWardrobePhoto(ctx, uri)
                if (path != null) photo = path else photoError = "Не удалось сохранить фото"
                photoBusy = false
            }
        }
    }
    var cameraFile by remember { mutableStateOf<File?>(null) }
    val takePhoto = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val file = cameraFile
        cameraFile = null
        if (ok && file != null) {
            photoBusy = true
            photoError = null
            scope.launch {
                val path = copyWardrobePhoto(ctx, android.net.Uri.fromFile(file))
                file.delete()
                if (path != null) photo = path else photoError = "Не удалось сохранить фото"
                photoBusy = false
            }
        } else file?.delete()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Вещь" else "Новая вещь") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название: куртка, кроссовки…") }, singleLine = true)
                OutlinedTextField(brand, { brand = it }, label = { Text("Производитель / бренд") }, singleLine = true)
                if (photo.isNotBlank()) {
                    WardrobePhoto(photo, Modifier.fillMaxWidth().heightIn(max = 180.dp).clip(RoundedCornerShape(10.dp)))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { editPhoto = true }) { Text("Обработать фото") }
                        TextButton(onClick = { photo = "" }) { Text("Убрать фото") }
                    }
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OutlinedButton(enabled = !photoBusy, onClick = { pickPhoto.launch("image/*") }) { Text("Выбрать фото из галереи") }
                    OutlinedButton(enabled = !photoBusy, onClick = {
                        val f = wardrobeCameraFile(ctx)
                        cameraFile = f
                        takePhoto.launch(wardrobeCameraUri(ctx, f))
                    }) { Text("Сфотографировать") }
                }
                OutlinedTextField(photoUrl, { photoUrl = it }, label = { Text("Ссылка на фото из интернета") }, singleLine = true)
                OutlinedButton(enabled = !photoBusy && photoUrl.isNotBlank(), onClick = {
                    photoBusy = true
                    photoError = null
                    scope.launch {
                        val path = downloadWardrobePhoto(ctx, photoUrl)
                        if (path != null) { photo = path; photoUrl = "" } else photoError = "Не удалось скачать фото по ссылке"
                        photoBusy = false
                    }
                }) { Text(if (photoBusy) "Загрузка…" else "Скачать фото по ссылке") }
                OutlinedButton(onClick = {
                    val q = listOf(brand.trim(), name.trim()).filter { it.isNotBlank() }.joinToString(" ").ifBlank { "одежда" }
                    val url = "https://yandex.ru/images/search?text=" + java.net.URLEncoder.encode(q, "UTF-8")
                    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
                }) { Text("Найти другие фото в интернете") }
                photoError?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error) }
                if (vm.work.personSizes.isNotEmpty()) {
                    Text("Член семьи", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(personId.isBlank(), { personId = "" }, label = { Text("Общая") })
                        vm.work.personSizes.sortedBy { it.name.lowercase() }.forEach { p ->
                            FilterChip(personId == p.id, { personId = p.id }, label = { Text(p.name) })
                        }
                    }
                }
                Text("Категория", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.work.garmentCategoryList().forEach { c -> FilterChip(selected = category == c, onClick = { category = c }, label = { Row(verticalAlignment = Alignment.CenterVertically) { CatGlyph(vm.work.garmentCategoryIcon(c), "x_tag"); Spacer(Modifier.width(4.dp)); Text(c) } }) }
                }
                Text("Сезон", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    vm.work.garmentSeasonList().forEach { s -> FilterChip(selected = season == s, onClick = { season = s }, label = { Text(s) }) }
                }
                OutlinedTextField(color, { color = it }, label = { Text("Цвет") }, singleLine = true)
                OutlinedTextField(size, { size = it }, label = { Text("Размер вещи: S, M, 48, 42…") }, singleLine = true)
                OutlinedTextField(
                    price, { v -> price = v.filter { it.isDigit() || it == ',' || it == '.' } },
                    label = { Text("Стоимость, ₽") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(onClick = {
                        val d = bought ?: vm.today
                        android.app.DatePickerDialog(ctx, { _, y, m, dd -> bought = LocalDate.of(y, m + 1, dd) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
                    }) { Text(bought?.let { "Куплено " + Fmt.dateNoYear(it) } ?: "Дата покупки") }
                    if (bought != null) TextButton(onClick = { bought = null }) { Text("✕") }
                }
                OutlinedTextField(note, { note = it }, label = { Text("Заметка: размер, где куплено…") })
                if (exists && g.wears > 0) {
                    Text("Ношено раз: ${g.wears} · цена одной носки: ${SplitMath.money(g.price / g.wears)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    val item = g.copy(
                        name = name.trim(), category = category, season = season, color = color.trim(), size = size.trim(),
                        price = SplitMath.parse(price) ?: 0, bought = bought?.toString(), note = note.trim(), personId = personId,
                        brand = brand.trim(), photo = photo,
                    )
                    if (ws.wardrobe.any { it.id == item.id }) ws.copy(wardrobe = ws.wardrobe.map { if (it.id == item.id) item else it })
                    else ws.copy(wardrobe = ws.wardrobe + item)
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { ws ->
                        ws.copy(
                            wardrobe = ws.wardrobe.filter { it.id != g.id },
                            outfits = ws.outfits.map { o -> o.copy(itemIds = o.itemIds - g.id) },
                        )
                    }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
    if (editPhoto && photo.isNotBlank()) {
        WardrobePhotoEditorDialog(vm, photo, onDismiss = { editPhoto = false }) { newPhoto ->
            photo = newPhoto
            editPhoto = false
        }
    }
}

/** Карточка человека: размеры одежды/обуви, объёмы и длины. */
@Composable
private fun PersonSizeDialog(vm: MainViewModel, p: PersonSize, onDismiss: () -> Unit) {
    val exists = vm.work.personSizes.any { it.id == p.id }
    var name by remember { mutableStateOf(p.name) }
    var gender by remember { mutableStateOf(p.gender) }
    var clothing by remember { mutableStateOf(p.clothing) }
    var shoes by remember { mutableStateOf(p.shoes) }
    var height by remember { mutableStateOf(p.height) }
    var chest by remember { mutableStateOf(p.chest) }
    var waist by remember { mutableStateOf(p.waist) }
    var hips by remember { mutableStateOf(p.hips) }
    var neck by remember { mutableStateOf(p.neck) }
    var sleeve by remember { mutableStateOf(p.sleeve) }
    var back by remember { mutableStateOf(p.back) }
    var inseam by remember { mutableStateOf(p.inseam) }
    var foot by remember { mutableStateOf(p.foot) }
    var leftPalm by remember { mutableStateOf(p.leftPalm) }
    var rightPalm by remember { mutableStateOf(p.rightPalm) }
    var leftFinger by remember { mutableStateOf(p.leftFinger) }
    var rightFinger by remember { mutableStateOf(p.rightFinger) }
    var leftFingerLength by remember { mutableStateOf(p.leftFingerLength) }
    var rightFingerLength by remember { mutableStateOf(p.rightFingerLength) }
    var note by remember { mutableStateOf(p.note) }
    fun num(v: String) = v.filter { it.isDigit() || it == ',' || it == '.' || it == '-' || it == '+' || it == ' ' }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Размеры" else "Новый человек") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Имя: я, жена, сын…") }, singleLine = true)
                Text("Пол (для силуэта)", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Женский", "Мужской").forEach { gx ->
                        FilterChip(gender == gx, { gender = if (gender == gx) "" else gx }, label = { Text(gx) })
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(clothing, { clothing = num(it) }, Modifier.weight(1f), label = { Text("Одежда") }, singleLine = true)
                    OutlinedTextField(shoes, { shoes = num(it) }, Modifier.weight(1f), label = { Text("Обувь") }, singleLine = true)
                }
                OutlinedTextField(height, { height = num(it) }, Modifier.fillMaxWidth(), label = { Text("Рост, см") }, singleLine = true)
                Text("Объёмы, см", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(chest, { chest = num(it) }, Modifier.weight(1f), label = { Text("Грудь") }, singleLine = true)
                    OutlinedTextField(waist, { waist = num(it) }, Modifier.weight(1f), label = { Text("Талия") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(hips, { hips = num(it) }, Modifier.weight(1f), label = { Text("Бёдра") }, singleLine = true)
                    OutlinedTextField(neck, { neck = num(it) }, Modifier.weight(1f), label = { Text("Шея") }, singleLine = true)
                }
                Text("Длины, см", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(sleeve, { sleeve = num(it) }, Modifier.weight(1f), label = { Text("Рукав") }, singleLine = true)
                    OutlinedTextField(back, { back = num(it) }, Modifier.weight(1f), label = { Text("Спина") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(inseam, { inseam = num(it) }, Modifier.weight(1f), label = { Text("Шаг. шов") }, singleLine = true)
                    OutlinedTextField(foot, { foot = num(it) }, Modifier.weight(1f), label = { Text("Стопа") }, singleLine = true)
                }
                Text("Ладони и пальцы, см (для перчаток и колец)", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(leftPalm, { leftPalm = num(it) }, Modifier.weight(1f), label = { Text("Обхват левой ладони") }, singleLine = true)
                    OutlinedTextField(rightPalm, { rightPalm = num(it) }, Modifier.weight(1f), label = { Text("Обхват правой ладони") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(leftFinger, { leftFinger = num(it) }, Modifier.weight(1f), label = { Text("Обхват пальца лев.") }, singleLine = true)
                    OutlinedTextField(rightFinger, { rightFinger = num(it) }, Modifier.weight(1f), label = { Text("Обхват пальца прав.") }, singleLine = true)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(leftFingerLength, { leftFingerLength = num(it) }, Modifier.weight(1f), label = { Text("Длина пальца лев.") }, singleLine = true)
                    OutlinedTextField(rightFingerLength, { rightFingerLength = num(it) }, Modifier.weight(1f), label = { Text("Длина пальца прав.") }, singleLine = true)
                }
                OutlinedTextField(note, { note = it }, label = { Text("Заметка: любимые марки, пожелания…") })
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                vm.updateWork { ws ->
                    val item = p.copy(
                        name = name.trim(), gender = gender, clothing = clothing.trim(), shoes = shoes.trim(), height = height.trim(),
                        chest = chest.trim(), waist = waist.trim(), hips = hips.trim(), neck = neck.trim(),
                        sleeve = sleeve.trim(), back = back.trim(), inseam = inseam.trim(), foot = foot.trim(),
                        leftPalm = leftPalm.trim(), rightPalm = rightPalm.trim(),
                        leftFinger = leftFinger.trim(), rightFinger = rightFinger.trim(),
                        leftFingerLength = leftFingerLength.trim(), rightFingerLength = rightFingerLength.trim(),
                        note = note.trim(), updated = System.currentTimeMillis(),
                    )
                    if (ws.personSizes.any { it.id == item.id }) ws.copy(personSizes = ws.personSizes.map { if (it.id == item.id) item else it })
                    else ws.copy(personSizes = ws.personSizes + item)
                }
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { ws -> ws.copy(personSizes = ws.personSizes.filter { it.id != p.id }) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
