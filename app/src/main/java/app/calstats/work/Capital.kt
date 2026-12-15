package app.calstats.work

import kotlinx.serialization.Serializable
import java.time.LocalDate
import java.time.YearMonth

/** Снимок капитала за месяц: счета и накопления, имущество, долги и кредитки. */
@Serializable
data class CapitalSnap(
    val month: String,
    val accounts: Long,
    val property: Long,
    val owedToMe: Long,
    val iOwe: Long,
    val credit: Long,
    val net: Long,
    val updated: Long = System.currentTimeMillis(),
)

object CapitalMath {
    fun snap(w: Workspace, today: LocalDate): CapitalSnap {
        val accounts = DebtMath.savings(w)
        val property = w.property.sumOf { it.price }
        val sum = DebtMath.summary(w, today)
        val credit = w.accounts.filter { !it.archived && it.type == AccountType.CREDIT }
            .sumOf { FinanceMath.balance(it, w.transactions) }.coerceAtMost(0)
        val net = accounts + property + sum.owedToMe - sum.iOwe + credit
        return CapitalSnap(YearMonth.from(today).toString(), accounts, property, sum.owedToMe, sum.iOwe, credit, net)
    }

    fun changed(a: CapitalSnap?, b: CapitalSnap): Boolean =
        a == null || a.accounts != b.accounts || a.property != b.property || a.owedToMe != b.owedToMe ||
            a.iOwe != b.iOwe || a.credit != b.credit || a.net != b.net

    /** Обновить снимок текущего месяца (храним последние 36 месяцев). */
    fun record(w: Workspace, today: LocalDate): Workspace {
        val s = snap(w, today)
        val month = YearMonth.from(today).toString()
        return w.copy(capitalLog = (w.capitalLog.filter { it.month != month } + s).sortedBy { it.month }.takeLast(36))
    }
}
