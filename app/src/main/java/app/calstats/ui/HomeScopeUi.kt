package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.Tab
import app.calstats.work.Home
import app.calstats.work.Homes
import app.calstats.work.Workspace

/** Мини-рабочая область, в которой данные домашних разделов уже отфильтрованы по выбранному объекту. */
fun Workspace.forHome(homeId: String): Workspace {
    if (homeId.isBlank()) return this
    val petIds = pets.filter { it.homeId == homeId }.map { it.id }.toSet()
    val listIds = shopLists.filter { it.homeId == homeId }.map { it.id }.toSet()
    return copy(
        meters = meters.filter { it.homeId == homeId },
        property = property.filter { it.homeId == homeId },
        services = services.filter { it.homeId == homeId },
        chores = chores.filter { it.homeId == homeId },
        plants = plants.filter { it.homeId == homeId },
        pets = pets.filter { it.homeId == homeId },
        petEvents = petEvents.filter { it.petId in petIds },
        stock = stock.filter { it.homeId == homeId },
        shopLists = shopLists.filter { it.homeId == homeId },
        shopItems = shopItems.filter { it.listId in listIds },
    )
}

fun homeKindEmoji(kind: String): String = when (kind) {
    "Квартира" -> "🏢"; "Дом" -> "🏠"; "Дача" -> "🌳"; else -> "📍"
}

@Composable
private fun ObjectTile(emoji: String, title: String, selected: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainer,
            contentColor = if (selected) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.widthIn(min = 88.dp),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(emoji, style = MaterialTheme.typography.titleMedium)
            Text(title, style = MaterialTheme.typography.labelMedium, maxLines = 1)
        }
    }
}

/** Верхние плитки объекта: Обзор / дома, квартиры, дачи / Добавить. */
@Composable
fun HomeObjectBar(vm: MainViewModel, current: Tab) {
    val w = vm.work
    var add by remember { mutableStateOf(false) }
    LaunchedEffect(w.homes, w.meters) {
        val fixed = Homes.ensureDefaults(w)
        if (fixed != w) vm.updateWork { Homes.ensureDefaults(it) }
    }
    LaunchedEffect(w.homes, vm.homeScope) {
        if (vm.homeScope.isNotBlank() && w.homes.none { it.id == vm.homeScope }) vm.changeHomeScope("")
    }
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ObjectTile("📊", "Обзор", vm.homeScope.isBlank()) {
            vm.changeHomeScope("")
            if (current != Tab.HOME_UTIL) ModuleGroups.open(vm, Tab.HOME_UTIL)
        }
        w.homes.forEach { h: Home ->
            ObjectTile(homeKindEmoji(h.kind), h.name, vm.homeScope == h.id) { vm.changeHomeScope(h.id) }
        }
        ObjectTile("＋", "Добавить", false) { add = true }
    }
    if (add) HomeDialog(vm, null) { add = false }
}
