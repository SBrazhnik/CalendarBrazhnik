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

    val HOME = Group(Tab.HOME_UTIL, "Дома и объекты", listOf(
        Tab.HOME_UTIL to "Объекты", Tab.SHOPPING to "Покупки", Tab.CHORES to "Дела по дому", Tab.PLANTS to "Растения", Tab.PETS to "Питомцы", Tab.PROPERTY to "Имущество", Tab.PANTRY to "Запасы",
    ))
    val FIN = Group(Tab.FINANCE, "Финансы", listOf(Tab.FINANCE to "Финансы"))
    val TASKS = Group(Tab.TASKS, "Задачи", listOf(Tab.TASKS to "Задачи", Tab.GOALS to "Цели"))
    val NOTES = Group(Tab.NOTES, "Заметки", listOf(Tab.NOTES to "Заметки", Tab.JOURNAL to "Дневник"))
    val DOCS = Group(Tab.DOCS, "Документы", listOf(Tab.DOCS to "Документы", Tab.CARDS to "Карты"))
    val LEISURE = Group(Tab.MOVIES, "Досуг", listOf(Tab.MOVIES to "Кино", Tab.READING to "Чтение"))
    val LOVED = Group(Tab.PEOPLE, "Близкие и дети", listOf(Tab.PEOPLE to "Близкие", Tab.CHILDREN to "Дети"))
    val ROAD = Group(Tab.CAR, "Авто и поездки", listOf(Tab.CAR to "Авто", Tab.TRIPS to "Поездки"))
    val ALL = listOf(HOME, FIN, TASKS, NOTES, DOCS, LEISURE, LOVED, ROAD)

    /** Разделы «Здоровья»: открываются там, а не отдельным модулем. */
    internal val IN_HEALTH: Map<Tab, HView> = mapOf(Tab.WORKOUTS to HView.TRAIN, Tab.HABITS to HView.HABITS, Tab.MEALS to HView.MENU)

    /** Модули, которых больше нет отдельным пунктом меню. */
    val CHILDREN: Set<Tab> = ALL.flatMap { g -> g.members.map { it.first }.filter { it != g.parent } }.toSet() + IN_HEALTH.keys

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
    if (g === ModuleGroups.HOME) {
        HomeObjectBar(vm, current)
        val modules = g.members.filter { it.first != Tab.HOME_UTIL }
        PillGrid(modules.map { it.first.name to it.second }, current.name, modifier) { id ->
            val t = Tab.valueOf(id)
            if (t != current) ModuleGroups.open(vm, t)
        }
        return
    }
    PillGrid(g.members.map { it.first.name to it.second }, current.name, modifier) { id ->
        val t = Tab.valueOf(id)
        if (t != current) ModuleGroups.open(vm, t)
    }
}
