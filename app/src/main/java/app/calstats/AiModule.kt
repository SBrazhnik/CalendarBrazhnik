package app.calstats

import app.calstats.work.Car
import app.calstats.work.CarEvent
import app.calstats.work.CarMath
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
}
