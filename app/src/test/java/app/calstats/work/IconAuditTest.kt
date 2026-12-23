package app.calstats.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Защита от возврата дублей иконок: модули и подсказки категорий финансов. */
class IconAuditTest {
    private fun source(relative: String): String {
        val candidates = listOf(File(relative), File("app/$relative"), File("../app/$relative"))
        return candidates.firstOrNull { it.isFile }?.readText()
            ?: error("Не найден исходник для аудита: $relative (cwd=${File(".").absolutePath})")
    }

    @Test
    fun moduleIconsAreUnique() {
        val text = source("src/main/java/app/calstats/ui/ModulesUi.kt")
        val icons = Regex("Tab\\.([A-Z_]+)\\s*->\\s*R\\.drawable\\.(\\w+)")
            .findAll(text).map { it.groupValues[2] }.toList()
        assertTrue("В карте ModuleIcon слишком мало модулей: ${icons.size}", icons.size >= 30)
        val duplicates = icons.groupingBy { it }.eachCount().filter { it.value > 1 }
        assertTrue("Одинаковые иконки у модулей: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun financeIconSuggestionsAreUnique() {
        val text = source("src/main/java/app/calstats/ui/FinanceTab.kt")
        val emojis = Regex("CatIcon\\(\"([^\"]+)\",\\s*\"[^\"]+\"")
            .findAll(text).map { it.groupValues[1] }.toList()
        assertTrue("Слишком мало подсказок значков: ${emojis.size}", emojis.size >= 50)
        assertEquals("В подборе значков категорий есть дубли", emojis.distinct().size, emojis.size)
    }

    @Test
    fun defaultFinanceCategoriesDoNotRepeatEmojiWithinType() {
        FinanceDefaults.categories().groupBy { it.income }.forEach { (income, list) ->
            val duplicates = list.groupingBy { it.emoji }.eachCount().filter { it.value > 1 }
            assertTrue("Дубли значков в стандартных категориях (income=$income): $duplicates", duplicates.isEmpty())
        }
    }
}
