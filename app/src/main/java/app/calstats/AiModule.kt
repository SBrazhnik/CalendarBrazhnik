package app.calstats

import app.calstats.work.Car
import app.calstats.work.CarEvent
import app.calstats.work.CarMath
import app.calstats.work.FinanceMath
import app.calstats.work.HealthSnapshot
import app.calstats.work.TxType
import app.calstats.work.Workspace
import java.time.LocalDate

/** Модульные ИИ-подсказки: узкий контекст, только по делу и без записи без подтверждения. */
object AiModule {
    const val CAR_SYSTEM = "Ты — опытный автомобильный консультант в приложении «Зелёный ритм». Отвечай по-русски, кратко и по делу. " +
        "Дай: 1) что проверить или обслужить сейчас, 2) что скоро, 3) на что обратить внимание мастеру. " +
        "Учитывай тип двигателя, пробег, срок владения и последние записи. Не выдумывай точный регламент производителя — " +
        "говори, что это ориентир и нужно сверить с сервисной книжкой. Не ставь диагнозов; при опасных симптомах советуй очный осмотр."

    fun carContext(car: Car, events: List<CarEvent>, today: LocalDate): String = buildString {
        appendLine("Автомобиль: ${car.name}; бренд ${car.brand.ifBlank { "не указан" }}; модель ${car.model.ifBlank { "не указана" }}; тип двигателя: ${car.fuel}.")
        car.year?.let { appendLine("Год выпуска: $it.") }
        val km = CarMath.currentKm(car, events, today)
        appendLine("Пробег: ${km?.let { "$it км" } ?: (car.startKm.takeIf { it > 0 }?.let { "$it км" } ?: "неизвестен")}.")
        car.bought?.let { b ->
            runCatching { LocalDate.parse(b) }.getOrNull()?.let { d ->
                val days = java.time.temporal.ChronoUnit.DAYS.between(d, today)
                appendLine("Куплена: ${Fmt.date(d)}; срок владения: $days дн.")
            }
        }
        appendLine("ТО каждые ${car.serviceKm} км или ${car.serviceMonths} мес.")
        CarMath.nextService(car, events, today)?.let { n ->
            appendLine("Следующее ТО: " + listOfNotNull(
                n.km?.let { k -> "на $k км" + (n.kmLeft?.let { l -> " (осталось $l км)" } ?: "") },
                n.date?.let { d -> "до ${Fmt.date(d)}" + (n.daysLeft?.let { l -> " (${if (l < 0) "просрочено на ${-l}" else "через $l"} дн.)" } ?: "") },
            ).joinToString(" или "))
        } ?: appendLine("Записей о последнем ТО нет.")
        val recent = events.filter { it.carId == car.id }.sortedByDescending { it.date }.take(12)
        if (recent.isNotEmpty()) {
            appendLine("Последние записи:")
            recent.forEach { e ->
                appendLine("• ${e.type.title}: ${e.date}" + (e.km?.let { " · $it км" } ?: "") + (if (e.cost > 0) " · ${e.cost / 100} ₽" else "") + (if (e.note.isNotBlank()) " · ${e.note.take(100)}" else ""))
            }
        }
        appendLine("Всего записей: ${events.count { it.carId == car.id }}, расход топлива: ${CarMath.consumption(events, car.id)?.let { "%.1f л/100".format(it) } ?: "неизвестен"}.")
    }

    fun systemFor(module: String): String = when (module) {
        "finance" -> "Ты — финансовый консультант в приложении «Зелёный ритм». По данным за период дай 2–4 конкретных бытовых совета: где сократить траты или что проверить. Не давай инвестиционных гарантий и не выдумывай цифры."
        "home" -> "Ты — помощник по дому и объектам недвижимости. По сводке дай 2–4 конкретных совета: что обслужить, проверить или запланировать. Не выдумывай данные."
        "health" -> "Ты — помощник по здоровому образу жизни. По цифрам активности и сна дай 2–4 мягких бытовых совета. Не ставь диагнозов; при тревожных симптомах советуй врача."
        else -> "Ты — персональный помощник в приложении «Зелёный ритм». Отвечай по-русски, коротко, опирайся только на данные ниже."
    }

    fun contextFor(module: String, w: Workspace, health: HealthSnapshot?, today: LocalDate): String = buildString {
        when (module) {
            "finance" -> {
                val txs = FinanceMath.inRange(w.transactions, today.minusDays(30), today)
                val inc = txs.filter { it.type == TxType.INCOME }.sumOf { it.amount }
                val exp = txs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
                appendLine("Финансы за 30 дней: доходы ${inc / 100} ₽, расходы ${exp / 100} ₽, итог ${(inc - exp) / 100} ₽.")
                val top = txs.filter { it.type == TxType.EXPENSE }.groupBy { w.category(it.categoryId)?.name ?: "Без категории" }
                    .mapValues { (_, list) -> list.sumOf { it.amount } }.entries.sortedByDescending { it.value }.take(5)
                if (top.isNotEmpty()) appendLine("Топ категорий расходов: " + top.joinToString { "${it.key} ${it.value / 100} ₽" })
                appendLine("Счетов: ${w.accounts.count { !it.archived }}; бюджетов: ${w.budgets.size}; активных платежей: ${w.recurrings.count { it.active }}.")
            }
            "home" -> {
                appendLine("Объектов: ${w.homes.size}; счётчиков: ${w.meters.size}; имущества: ${w.property.size} на ${w.property.sumOf { it.price } / 100} ₽.")
                appendLine("Растений: ${w.plants.size}; питомцев: ${w.pets.size}; запасов: ${w.stock.size}; покупок: ${w.shopLists.size}.")
                val chores = w.chores.filter { it.inSeason(today) }.sortedBy { it.daysLeft(today) }.take(8)
                if (chores.isNotEmpty()) appendLine("Дела по дому: " + chores.joinToString { "${it.title} (${it.daysLeft(today)} дн.)" })
            }
            "health" -> {
                health?.let { h ->
                    val i = h.days.indexOf(today)
                    if (i >= 0) {
                        val from = (i - 6).coerceAtLeast(0)
                        val days = from..i
                        val steps = days.map { h.steps.getOrElse(it) { 0 } }.filter { it > 0 }
                        val sleep = days.map { h.sleepMin.getOrElse(it) { 0 } }.filter { it > 0 }
                        if (steps.isNotEmpty()) appendLine("Шаги за 7 дней: ${steps.joinToString(", ")}; среднее ${steps.average().toInt()}.")
                        if (sleep.isNotEmpty()) appendLine("Сон за 7 дней (мин): ${sleep.joinToString(", ")}; среднее ${sleep.average().toInt()}.")
                    }
                } ?: appendLine("Данных Health Connect пока нет.")
            }
        }
    }
}
