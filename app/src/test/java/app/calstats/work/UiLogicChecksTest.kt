package app.calstats.work

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class UiLogicChecksTest {
    @Test fun periodRangeIncludesBoundaries() {
        val txs = listOf(
            Transaction("a", TxType.EXPENSE, 100, "c", date = "2026-12-21"),
            Transaction("b", TxType.EXPENSE, 200, "c", date = "2026-12-22"),
            Transaction("c", TxType.EXPENSE, 300, "c", date = "2026-12-23"),
        )
        val result = FinanceMath.inRange(txs, LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 23))
        assertEquals(listOf("b", "c"), result.map { it.id })
    }

    @Test fun medicationStockCountsDownBySchedule() {
        val med = Med(id = "m", name = "Test", times = listOf("09:00"), days = (1..7).toList(), stock = 3, perDose = 1)
        assertEquals(LocalDate.of(2026, 12, 24), HealthMore.medSupplyUntil(med, LocalDate.of(2026, 12, 22)))
        assertEquals(LocalDate.of(2026, 12, 23), HealthMore.medSupplyUntil(med.copy(stock = 2), LocalDate.of(2026, 12, 22)))
    }

    @Test fun repeatYesterdayFoodSkipsExistingDishes() {
        val day = LocalDate.of(2026, 12, 22)
        val old = FoodEntry("old", "2026-12-21", Meal.BREAKFAST, "Oats", 100, 300.0, 10.0, 5.0, 50.0)
        val w = Workspace(foodLog = listOf(old))
        val once = HealthOps.repeatYesterdayFood(w, day)
        assertEquals(1, once.foodLog.count { it.date == day.toString() })
        assertEquals(0, HealthOps.repeatableFoodCount(once, day))
        val twice = HealthOps.repeatYesterdayFood(once, day)
        assertEquals(1, twice.foodLog.count { it.date == day.toString() })
        assertTrue(twice.foodLog.first().id != twice.foodLog.last().id)
    }
}
