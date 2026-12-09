package app.calstats.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import app.calstats.Tab

/**
 * Объединённые модули: в меню — один пункт, внутри — переключатель разделов.
 * «Дом» = коммуналка, покупки, дела по дому, растения, питомцы; «Финансы» = финансы и общие расходы.
 * «Тренировки» живут внутри «Здоровья» (раздел «Тренировки»).
 */
object ModuleGroups {
    data class Group(val parent: Tab, val title: String, val members: List<Pair<Tab, String>>)

    val HOME = Group(Tab.HOME_UTIL, "Дом", listOf(
        Tab.HOME_UTIL to "Коммуналка", Tab.SHOPPING to "Покупки", Tab.CHORES to "Дела по дому", Tab.PLANTS to "Растения", Tab.PETS to "Питомцы",
    ))
    val FIN = Group(Tab.FINANCE, "Финансы", listOf(Tab.FINANCE to "Финансы", Tab.MONEY to "Общие расходы"))
    val ALL = listOf(HOME, FIN)

    /** Модули, которых больше нет отдельным пунктом меню. */
    val CHILDREN: Set<Tab> = ALL.flatMap { g -> g.members.map { it.first }.filter { it != g.parent } }.toSet() + Tab.WORKOUTS

    fun of(t: Tab): Group? = ALL.firstOrNull { g -> g.members.any { it.first == t } }

    /** Последний открытый раздел группы — туда ведёт пункт меню. */
    private val last = mutableMapOf<Tab, Tab>()
    fun remember(t: Tab) { of(t)?.let { last[it.parent] = t } }
    fun entry(vm: MainViewModel, parent: Tab): Tab {
        val g = of(parent) ?: return parent
        return last[parent]?.takeIf { vm.isEnabled(it) } ?: g.members.map { it.first }.firstOrNull { vm.isEnabled(it) } ?: parent
    }

    /** Пункт группы в меню виден, если включён хоть один её раздел. */
    fun visibleInMenu(vm: MainViewModel, parent: Tab): Boolean = of(parent)?.members?.any { vm.isEnabled(it.first) } ?: vm.isEnabled(parent)

    fun open(vm: MainViewModel, t: Tab) {
        if (!vm.isEnabled(t)) vm.setModuleEnabled(t, true)
        remember(t)
        vm.tab = t
    }
}

/** Заголовок группы для экранов-разделов («Дом» вместо «Растения»). */
val LocalGroupTitle = compositionLocalOf<String?> { null }

/** Шапка над содержимым модуля: переключатель разделов группы (или другая вставка, например сводка Samsung Health). */
val LocalModuleHeader = compositionLocalOf<(@Composable () -> Unit)?> { null }

/** Модуль показывается внутри другого (без своей верхней панели), например «Тренировки» в «Здоровье». */
val LocalEmbedded = compositionLocalOf { false }

/** Переключатель разделов группы: «Коммуналка · Покупки · Дела по дому · Растения · Питомцы». */
@Composable
fun GroupChips(vm: MainViewModel, current: Tab, modifier: Modifier = Modifier) {
    val g = ModuleGroups.of(current) ?: return
    LazyRow(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items(g.members) { (t, title) ->
            FilterChip(selected = t == current, onClick = { if (t != current) ModuleGroups.open(vm, t) }, label = { Text(title) })
        }
    }
}
