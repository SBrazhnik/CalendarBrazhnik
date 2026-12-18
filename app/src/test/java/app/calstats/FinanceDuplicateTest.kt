package app.calstats

import app.calstats.work.FinanceOps
import app.calstats.work.Transaction
import app.calstats.work.TxType
import app.calstats.work.Workspace
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FinanceDuplicateTest {
    private fun tx(id: String, created: Long, origin: String = "Сбер", note: String = "Сбер") = Transaction(
        id = id, type = TxType.INCOME, amount = 100_000, accountId = "acc",
        date = "2026-12-18", note = note, source = "Уведомление банка", origin = origin, created = created,
    )

    @Test fun sameNoteSameDayButLaterIsNotDuplicate() {
        val t0 = 1_800_000_000_000L
        val w = Workspace(transactions = listOf(tx("a", t0)))
        // Два реальных пополнения одной суммы в один день не должны пропадать.
        assertFalse(FinanceOps.isDuplicate(w, tx("b", t0 + 10 * 60_000L)))
        assertTrue(FinanceOps.isDuplicate(w, tx("c", t0 + 60_000L)))
    }

    @Test fun mirPayTwinStillDetected() {
        val t0 = 1_800_000_000_000L
        val w = Workspace(transactions = listOf(tx("a", t0, origin = "Mir Pay", note = "Пятёрочка")))
        assertTrue(FinanceOps.isDuplicate(w, tx("b", t0 + 10 * 60_000L, origin = "Сбер", note = "Пятёрочка 1234")))
    }
}
