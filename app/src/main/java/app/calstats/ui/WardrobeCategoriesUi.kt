package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
    var name by remember { mutableStateOf("") }
    var seasonName by remember { mutableStateOf("") }
    var pickCat by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Категории гардероба") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val picking = pickCat
                if (picking != null) {
                    Text("Иконка категории «$picking»", style = MaterialTheme.typography.titleSmall)
                    val used = cats.map { vm.work.garmentCategoryIcon(it) }.toSet()
                    CatIconPicker(vm, vm.work.garmentCategoryIcon(picking), used - vm.work.garmentCategoryIcon(picking)) { key ->
                        vm.updateWork { ws -> ws.copy(garmentCategoryIcons = ws.garmentCategoryIcons + (picking to key)) }
                        pickCat = null
                    }
                    TextButton(onClick = { pickCat = null }) { Text("← Назад к категориям") }
                } else {
                    Text("Названия и иконки категорий вещей. Удалённая категория исчезнет из выбора; старые вещи сохранят своё значение.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    cats.forEach { c ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            TextButton(onClick = { pickCat = c }) { CatGlyph(vm.work.garmentCategoryIcon(c), "x_tag") }
                            Text(c, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            TextButton(enabled = cats.size > 1, onClick = {
                                vm.updateWork { ws -> ws.copy(garmentCategories = ws.garmentCategories.ifEmpty { cats }.filter { it != c }) }
                            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                        }
                    }
                    OutlinedTextField(name, { name = it }, label = { Text("Новая категория") }, singleLine = true)
                    TextButton(enabled = name.isNotBlank() && cats.none { it.equals(name.trim(), true) }, onClick = {
                        val used = cats.map { vm.work.garmentCategoryIcon(it) }.toSet()
                        val icon = VECTOR_CAT_ICONS.firstOrNull { it.key !in used }?.key ?: "x_tag"
                        vm.updateWork { ws -> ws.copy(garmentCategories = cats + name.trim(), garmentCategoryIcons = ws.garmentCategoryIcons + (name.trim() to icon)) }
                        name = ""
                    }) { Text("Добавить категорию") }
                }
                Text("Сезоны одежды", style = MaterialTheme.typography.titleSmall)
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
}
