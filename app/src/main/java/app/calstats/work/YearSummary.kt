package app.calstats.work

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class YearCategory(val name: String, val amount: Long)

data class YearStats(
    val year: Int,
    val spent: Long,
    val income: Long,
    val topCategories: List<YearCategory>,
    val waterMl: Long,
    val workouts: Int,
    val workoutMinutes: Int,
    val pushups: Int,
    val habitMarks: Int,
    val soberDays: Int,
    val drankDays: Int,
    val notes: Int,
    val booksDone: Int,
)

/** Собирает итоги года из локальных данных (без сети и без ИИ). */
fun buildYearStats(w: Workspace, drinks: Map<LocalDate, Boolean>, year: Int): YearStats {
    val from = LocalDate.of(year, 1, 1)
    val to = LocalDate.of(year, 12, 31)
    val tx = w.transactions.filter { !it.localDate.isBefore(from) && !it.localDate.isAfter(to) }
    val expense = tx.filter { it.type == TxType.EXPENSE }
    val categories = expense.groupBy { w.category(it.categoryId)?.name ?: "Без категории" }
        .map { (name, rows) -> YearCategory(name, rows.sumOf { it.amount }) }
        .sortedByDescending { it.amount }
        .take(4)
    val water = w.waterLog.filter { it.date.startsWith(year.toString()) }.sumOf { it.ml.toLong() }
    val workouts = w.workouts.filter { it.date.startsWith(year.toString()) }
    val exNames = w.exercises.associate { it.id to it.name }
    val pushups = workouts.flatMap { it.sets }.filter {
        val n = exNames[it.exerciseId].orEmpty()
        n.contains("отжим", ignoreCase = true) || it.exerciseId == "e5"
    }.sumOf { it.reps }
    val habitMarks = w.habitLogs.filter { it.date.startsWith(year.toString()) && it.value > 0 }.sumOf { it.value }
    val yearDrinks = drinks.filterKeys { it.year == year }
    val notes = w.notes.count {
        runCatching { Instant.ofEpochMilli(it.updated).atZone(ZoneId.systemDefault()).year == year }.getOrDefault(false)
    }
    val booksDone = w.readBooks.count { it.status == BookStatus.DONE }
    return YearStats(
        year, expense.sumOf { it.amount }, tx.filter { it.type == TxType.INCOME }.sumOf { it.amount }, categories,
        water, workouts.size, workouts.sumOf { it.minutes }, pushups, habitMarks,
        yearDrinks.values.count { !it }, yearDrinks.values.count { it }, notes, booksDone,
    )
}
