package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.work.garmentCategoryIcon
import app.calstats.work.garmentCategoryList
import app.calstats.work.garmentSeasonList

@Composable
fun WardrobeCategoriesDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val cats = vm.work.garmentCategoryList()
    val seasons = vm.work.garmentSeasonList()
    var editCat by remember { mutableStateOf<String?>(null) }
    var addCat by remember { mutableStateOf(false) }
    var seasonName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Категории гардероба") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Нажмите на категорию, чтобы переименовать её и сменить иконку. Сезоны одежды тоже можно добавлять и удалять.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Категории вещей", style = MaterialTheme.typography.titleMedium)
                cats.forEach { c ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { editCat = c },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            CatGlyph(vm.work.garmentCategoryIcon(c), "x_tag")
                            Spacer(Modifier.width(10.dp))
                            Text(c, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
                OutlinedButton(onClick = { addCat = true }, modifier = Modifier.fillMaxWidth()) { Text("+ Новая категория") }
                Text("Сезоны одежды", style = MaterialTheme.typography.titleMedium)
                seasons.forEach { s ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(s, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(enabled = seasons.size > 1, onClick = {
                            vm.updateWork { ws -> ws.copy(garmentSeasons = seasons.filter { it != s }) }
                        }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                    }
                }
                OutlinedTextField(seasonName, { seasonName = it }, label = { Text("Новый сезон") }, singleLine = true)
                TextButton(enabled = seasonName.isNotBlank() && seasons.none { it.equals(seasonName.trim(), true) }, onClick = {
                    vm.updateWork { ws -> ws.copy(garmentSeasons = seasons + seasonName.trim()) }
                    seasonName = ""
                }) { Text("Добавить сезон") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Готово") } },
    )
    editCat?.let { c -> WardrobeCategoryEditDialog(vm, c) { editCat = null } }
    if (addCat) WardrobeCategoryEditDialog(vm, null) { addCat = false }
}

@Composable
private fun WardrobeCategoryEditDialog(vm: MainViewModel, category: String?, onDismiss: () -> Unit) {
    val cats = vm.work.garmentCategoryList()
    var name by remember { mutableStateOf(category.orEmpty()) }
    var icon by remember { mutableStateOf(category?.let { vm.work.garmentCategoryIcon(it) }.orEmpty()) }
    val taken = cats.filter { it != category }.map { vm.work.garmentCategoryIcon(it) }.toSet()
    val firstFree = VECTOR_CAT_ICONS.firstOrNull { it.key !in taken && it.key !in icon }?.key ?: "x_tag"
    val shownIcon = icon.ifBlank { firstFree }
    val duplicate = cats.any { it != category && it.equals(name.trim(), true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(category ?: "Новая категория") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Название") }, singleLine = true)
                Text("Значок", style = MaterialTheme.typography.labelLarge)
                CatIconPicker(vm, shownIcon, taken) { icon = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !duplicate, onClick = {
                vm.updateWork { ws ->
                    val newName = name.trim()
                    val newCats = if (category == null) cats + newName else cats.map { if (it == category) newName else it }
                    val newIcons = (ws.garmentCategoryIcons - category.orEmpty()) + (newName to shownIcon)
                    ws.copy(garmentCategories = newCats, garmentCategoryIcons = newIcons)
                }
                vm.message = if (category == null) "Категория добавлена" else "Категория сохранена"
                onDismiss()
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (category != null && cats.size > 1) TextButton(onClick = {
                    vm.updateWork { ws -> ws.copy(garmentCategories = cats.filter { it != category }, garmentCategoryIcons = ws.garmentCategoryIcons - category) }
                    vm.message = "Категория удалена"
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
