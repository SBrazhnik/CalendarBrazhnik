package app.calstats.work

import kotlinx.serialization.Serializable

/** Правило «если — то»: условие на новый расход и автоматическое действие. */
@Serializable
data class AutoRule(
    val id: String,
    val name: String = "",
    val trigger: String = "expense",
    /** category — категория расхода, note — описание. */
    val matchField: String = "category",
    val matchValue: String = "",
    /** task — задача, note — заметка, shop — покупка, property — имущество. */
    val action: String = "task",
    val actionText: String = "",
    val enabled: Boolean = true,
)

val AUTO_RULE_ACTIONS = listOf(
    "task" to "Добавить задачу",
    "note" to "Создать заметку",
    "shop" to "Добавить в покупки",
    "property" to "Добавить в имущество",
)

object AutoRules {
    fun matches(rule: AutoRule, w: Workspace, tx: Transaction): Boolean {
        if (!rule.enabled || rule.trigger != "expense" || tx.type != TxType.EXPENSE) return false
        if (rule.matchValue.isBlank()) return false
        val hay = when (rule.matchField) {
            "category" -> w.category(tx.categoryId)?.name.orEmpty()
            else -> tx.note
        }
        return hay.contains(rule.matchValue.trim(), ignoreCase = true)
    }

    /** Применить правила к только что созданному расходу. */
    fun apply(w0: Workspace, tx: Transaction): Pair<Workspace, Int> {
        var w = w0
        var n = 0
        w.autoRules.filter { matches(it, w, tx) }.forEach { rule ->
            val text = rule.actionText.ifBlank { tx.note }.ifBlank { rule.name }
            when (rule.action) {
                "task" -> {
                    val p = w.projects.firstOrNull { !it.archived } ?: return@forEach
                    val (w2, _) = WorkOps.createIssue(
                        w, Issue(id = newId(), projectId = p.id, number = 0, title = text, type = IssueType.TASK),
                    )
                    w = w2
                    n++
                }
                "note" -> {
                    w = w.copy(notes = w.notes + Note(id = newId(), title = text, body = "Из расхода: " + tx.note + " — " + SplitMath.money(tx.amount) + " ₽"))
                    n++
                }
                "shop" -> {
                    val list = w.shopLists.firstOrNull { !it.archived } ?: ShopList(newId(), "Покупки")
                    if (w.shopLists.none { it.id == list.id }) w = w.copy(shopLists = w.shopLists + list)
                    if (w.shopItems.none { it.listId == list.id && it.name.equals(text, ignoreCase = true) && !it.done }) {
                        w = w.copy(shopItems = w.shopItems + ShopItem(newId(), list.id, text))
                        n++
                    }
                }
                "property" -> {
                    w = w.copy(property = w.property + PropertyItem(newId(), name = text, price = tx.amount, bought = tx.date))
                    n++
                }
            }
        }
        return w to n
    }
}
