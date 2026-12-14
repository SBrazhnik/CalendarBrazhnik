package app.calstats.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Расписание регулярных платежей: несколько дней в месяце, месяцы для годовых, учёт в прогнозе. */
class RecurringScheduleTest {

    private fun recurring(
        name: String = "Тест",
        amount: Long = 1000,
        period: RepeatPeriod = RepeatPeriod.MONTHLY,
        next: String = "2026-01-05",
        days: List<Int> = emptyList(),
        months: List<Int> = emptyList(),
    ) = Recurring(id = "r1", name = name, amount = amount, period = period, nextDate = next, days = days, months = months)

    @Test
    fun `алименты дважды в месяц`() {
        val r = recurring(days = listOf(5, 20))
        val occ = r.occurrences(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 31))
        assertEquals(listOf(LocalDate.of(2026, 1, 5), LocalDate.of(2026, 1, 20)), occ)
    }

    @Test
    fun `в месяце с 30 днями 31-е переносится на последний день`() {
        val r = recurring(next = "2026-01-31", days = listOf(31))
        val occ = r.occurrences(LocalDate.of(2026, 2, 1), LocalDate.of(2026, 2, 28))
        assertEquals(listOf(LocalDate.of(2026, 2, 28)), occ)
    }

    @Test
    fun `налог в двух месяцах раз в год`() {
        val r = recurring(period = RepeatPeriod.YEARLY, next = "2026-03-01", days = listOf(1), months = listOf(3, 12))
        val occ = r.occurrences(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 12, 31))
        assertEquals(listOf(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 12, 1)), occ)
    }

    @Test
    fun `месячная стоимость учитывает несколько дней`() {
        val r = recurring(amount = 10_000, days = listOf(5, 20))
        assertEquals(20_000, r.monthly)
    }

    @Test
    fun `прогноз до зарплаты считает все платежи`() {
        val w = Workspace(
            accounts = listOf(Account(id = "a1", name = "Карта", startBalance = 10_000_00)),
            recurrings = listOf(recurring(amount = 1_000_00, days = listOf(5, 20))),
        )
        val today = LocalDate.of(2026, 1, 1)
        val f = Forecast.compute(w, today, listOf(20))
        // до 20-го числа два платежа: 5-го и 20-го
        assertEquals(2_000_00, f.bills)
        assertTrue(f.perDay > 0)
    }

    @Test
    fun `долг со сроком до зарплаты уменьшает свободные деньги`() {
        val debt = Debt(
            id = "d1", partyId = "p1", dir = DebtDir.I_OWE, title = "Займ",
            principal = 5_000_00, date = "2026-01-01", due = "2026-01-10",
        )
        val base = Workspace(
            accounts = listOf(Account(id = "a1", name = "Карта", startBalance = 10_000_00)),
        )
        val withDebt = base.copy(debts = listOf(debt))
        val today = LocalDate.of(2026, 1, 1)
        val f1 = Forecast.compute(base, today, listOf(20))
        val f2 = Forecast.compute(withDebt, today, listOf(20))
        assertTrue("долг должен уменьшить свободные деньги", f2.perDay < f1.perDay)
    }

    @Test
    fun `категория запоминается по описанию и применяется к похожим`() {
        val w = FinanceOps.learnRule(Workspace(), "Пятёрочка Москва 123", "exp_0")
        assertEquals("exp_0", FinanceOps.categoryFor(w, "Пятёрочка Санкт-Петербург"))
        assertEquals(null, FinanceOps.categoryFor(w, "Кофейня на углу"))
        // повторное обучение тем же ключом меняет категорию
        val w2 = FinanceOps.learnRule(w, "Пятёрочка Москва 999", "exp_5")
        assertEquals("exp_5", FinanceOps.categoryFor(w2, "Пятёрочка"))
        // короткие/числовые описания правила не создают
        assertEquals(0, FinanceOps.learnRule(Workspace(), "12345", "exp_0").catRules.size)
    }

    @Test
    fun `одно списание из пуша и смс не задваивается`() {
        val acc = Account(id = "a1", name = "Карта")
        val first = Transaction(id = "t1", type = TxType.EXPENSE, amount = 55_000_00, accountId = "a1", date = "2026-12-10", note = "Пятёрочка")
        val second = first.copy(id = "t2", note = "Покупка Пятёрочка 55000")
        val w = Workspace(accounts = listOf(acc), transactions = listOf(first))
        assertTrue(FinanceOps.isDuplicate(w, second))
        assertTrue(!FinanceOps.isDuplicate(w, second.copy(amount = 1_000_00)))
        assertTrue(!FinanceOps.isDuplicate(w, second.copy(date = "2026-12-09")))
    }

    @Test
    fun `группы дублей находятся для ручной чистки`() {
        val acc = Account(id = "a1", name = "Карта")
        val a = Transaction(id = "t1", type = TxType.EXPENSE, amount = 1_000_00, accountId = "a1", date = "2026-12-10", note = "Кофе")
        val b = a.copy(id = "t2", note = "Кофе")
        val c = a.copy(id = "t3", amount = 2_000_00, note = "Обед")
        val w = Workspace(accounts = listOf(acc), transactions = listOf(a, b, c))
        val groups = FinanceOps.duplicates(w)
        assertEquals(1, groups.size)
        assertEquals(2, groups.first().size)
    }

    @Test
    fun `операции в день остатка учитываются, до него — нет`() {
        val acc = Account(id = "a1", name = "Карта", startBalance = 166_890_00, balanceDate = "2026-12-10")
        val txs = listOf(
            Transaction(id = "t1", type = TxType.EXPENSE, amount = 55_000_00, accountId = "a1", date = "2026-12-10", note = "Покупка"),
            Transaction(id = "t2", type = TxType.EXPENSE, amount = 10_000_00, accountId = "a1", date = "2026-12-09", note = "До остатка"),
            Transaction(id = "t3", type = TxType.EXPENSE, amount = 5_000_00, accountId = "a1", date = "2026-12-11", note = "После"),
        )
        // 166 890 − 55 000 (в день остатка) − 5 000 (после), операция 9 декабря уже в остатке
        assertEquals(166_890_00 - 55_000_00 - 5_000_00, FinanceMath.balance(acc, txs))
    }

    @Test
    fun `без даты остатка учитываются все операции`() {
        val acc = Account(id = "a1", name = "Карта", startBalance = 1_000_00)
        val txs = listOf(
            Transaction(id = "t1", type = TxType.EXPENSE, amount = 300_00, accountId = "a1", date = "2020-01-01", note = ""),
            Transaction(id = "t2", type = TxType.INCOME, amount = 100_00, accountId = "a1", date = "2026-12-11", note = ""),
        )
        assertEquals(800_00, FinanceMath.balance(acc, txs))
    }

    @Test
    fun `накопления входят в общий баланс но не в деньги на траты`() {
        val w = Workspace(
            accounts = listOf(
                Account(id = "a1", name = "Карта", startBalance = 100_000_00),
                Account(id = "a2", name = "Копилка", startBalance = 500_000_00, excludeFromSpend = true),
            ),
        )
        assertEquals(600_000_00, FinanceMath.total(w))
        assertEquals(100_000_00, FinanceMath.spendable(w))
        assertEquals(500_000_00, FinanceMath.savings(w))
        val f = Forecast.compute(w, LocalDate.of(2026, 1, 1), listOf(20))
        assertTrue("прогноз должен считать только тратные деньги", f.perDay <= 100_000_00 / 19)
    }

    @Test
    fun `осаго 10 марта следующего года`() {
        val r = recurring(period = RepeatPeriod.YEARLY, next = "2026-12-11", days = listOf(10), months = listOf(3))
        assertEquals(LocalDate.of(2027, 3, 10), r.nextAfter(LocalDate.of(2026, 12, 11)))
        assertEquals(LocalDate.of(2027, 3, 10), r.nextAfter(LocalDate.of(2027, 2, 1)))
        assertEquals(LocalDate.of(2028, 3, 10), r.nextAfter(LocalDate.of(2027, 3, 11)))
    }

    @Test
    fun `списание из банка закрывает платёж по сумме и названию`() {
        val r = recurring(name = "Алименты", amount = 1_200_00, days = listOf(5, 20))
        val w = Workspace(
            accounts = listOf(Account(id = "a1", name = "Карта")),
            recurrings = listOf(r),
        )
        val tx = Transaction(
            id = "t1", type = TxType.EXPENSE, amount = 1_200_00, accountId = "a1",
            date = "2026-01-20", note = "Алименты", source = "Уведомление банка",
        )
        assertEquals(r.id, FinanceOps.matchRecurring(w, tx)?.id)
    }

    @Test
    fun `похожая сумма без совпадения названия и даты не закрывает платёж`() {
        val r = recurring(name = "Алименты", amount = 1_200_00, next = "2026-03-05", days = listOf(5))
        val w = Workspace(recurrings = listOf(r))
        val tx = Transaction(
            id = "t1", type = TxType.EXPENSE, amount = 1_200_00, accountId = "a1",
            date = "2026-01-20", note = "Пятёрочка", source = "Уведомление банка",
        )
        assertEquals(null, FinanceOps.matchRecurring(w, tx))
    }

    @Test
    fun `другая сумма не закрывает платёж`() {
        val r = recurring(name = "Алименты", amount = 1_200_00, days = listOf(20))
        val w = Workspace(recurrings = listOf(r))
        val tx = Transaction(
            id = "t1", type = TxType.EXPENSE, amount = 5_000, accountId = "a1",
            date = "2026-01-20", note = "Алименты", source = "Уведомление банка",
        )
        assertEquals(null, FinanceOps.matchRecurring(w, tx))
    }

    @Test
    fun `закрытие платежа сдвигает срок без второй операции`() {
        val r = recurring(amount = 1_000_00, days = listOf(5, 20))
        val w = Workspace(recurrings = listOf(r))
        val after = FinanceOps.markRecurringPaid(w, r.id)
        assertEquals(LocalDate.of(2026, 1, 20), after.recurrings.first().next)
        assertEquals(0, after.transactions.size)
    }
}
