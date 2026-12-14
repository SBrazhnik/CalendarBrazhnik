package app.calstats.ui

import app.calstats.MainViewModel
import app.calstats.work.Status
import app.calstats.work.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * «Наблюдения недели»: простые выводы из своих же данных — без нейросети.
 * Сравниваем занятые дни со спокойными, смотрим настроение, траты и контакты.
 */
object WeekInsights {
    private fun avg(list: List<Int>): Double? = if (list.isEmpty()) null else list.sum().toDouble() / list.size

    fun of(vm: MainViewModel): List<String> {
        val w = vm.work
        val today = vm.today
        val from = today.minusDays(55)               // последние 8 недель
        val zone = vm.zone
        val startMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()

        // Сколько часов событий было в каждый день
        val hours = HashMap<LocalDate, Long>()
        vm.instances.filter { !it.allDay && it.end > startMs && it.begin < endMs }.forEach { e ->
            val d = Instant.ofEpochMilli(e.begin).atZone(zone).toLocalDate()
            hours[d] = (hours[d] ?: 0) + maxOf(0L, (e.end - e.begin) / 3_600_000)
        }
        val out = ArrayList<String>()

        // 1. Настроение и энергия в занятые дни
        val moods = w.moods.filter { runCatching { !LocalDate.parse(it.date).isBefore(from) }.getOrDefault(false) }
        if (moods.isNotEmpty()) {
            val busy = moods.filter { (hours[runCatching { LocalDate.parse(it.date) }.getOrNull()] ?: 0) >= 4 }
            val calm = moods.filter { (hours[runCatching { LocalDate.parse(it.date) }.getOrNull()] ?: 0) < 2 }
            if (busy.size >= 3 && calm.size >= 3) {
                avg(calm.map { it.mood })?.let { c -> avg(busy.map { it.mood })?.let { b ->
                    val diff = c - b
                    if (diff >= 0.4) out += "В занятые дни (от 4 ч событий) настроение в среднем на %.1f балла ниже, чем в спокойные.".format(Locale("ru"), diff)
                } }
                val eBusy = busy.map { it.energy }.filter { it > 0 }
                val eCalm = calm.map { it.energy }.filter { it > 0 }
                if (eBusy.size >= 3 && eCalm.size >= 3) {
                    avg(eCalm)?.let { c -> avg(eBusy)?.let { b ->
                        val diff = c - b
                        if (diff >= 0.8) out += "Энергии в занятые дни в среднем на %.1f балла меньше.".format(Locale("ru"), diff)
                    } }
                }
            }
        }

        // 2. Траты в занятые и спокойные дни
        val spentByDay = w.transactions.filter { it.type == TxType.EXPENSE && !it.localDate.isBefore(from) }
            .groupBy { it.localDate }.mapValues { it.value.sumOf { t -> t.amount } }
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(today) }.toList()
        val busyDays = days.filter { (hours[it] ?: 0) >= 4 }
        val calmDays = days.filter { (hours[it] ?: 0) < 2 }
        if (busyDays.size >= 5 && calmDays.size >= 5) {
            val avgBusy = busyDays.sumOf { spentByDay[it] ?: 0 } / busyDays.size
            val avgCalm = calmDays.sumOf { spentByDay[it] ?: 0 } / calmDays.size
            if (avgCalm > 0 && avgBusy > avgCalm) {
                val pct = (avgBusy - avgCalm) * 100 / avgCalm
                if (pct >= 20) out += "В занятые дни траты в среднем на $pct% выше, чем в спокойные."
            }
        }

        // 3. Близкие: с кем давно не общались
        w.friends.mapNotNull { f -> f.daysSince(today)?.let { d -> Triple(f.name, d, f.everyDays) } }
            .filter { it.second >= it.third }
            .maxByOrNull { it.second - it.third }
            ?.let { (name, days, every) ->
                out += "С $name не общались $days ${plural(days)} — обычно вы на связи раз в $every ${plural(every)}."
            }

        // 4. В какой день недели чаще закрываются задачи
        val resolved = w.issues.filter {
            it.status == Status.DONE && (it.resolvedAt ?: 0) >= startMs && (it.resolvedAt ?: 0) < endMs
        }
        if (resolved.size >= 5) {
            val byDow = resolved.groupingBy { Instant.ofEpochMilli(it.resolvedAt!!).atZone(zone).dayOfWeek }.eachCount()
            val top = byDow.maxByOrNull { it.value }
            if (top != null && top.value >= 2) {
                out += "Чаще всего задачи закрываются по ${weekdayGen(top.key.value)} — ${top.value} за 8 недель."
            }
        }

        return out.take(3)
    }

    private fun plural(n: Int): String {
        val a = Math.abs(n) % 100
        if (a in 11..14) return "дней"
        return when (a % 10) {
            1 -> "день"
            2, 3, 4 -> "дня"
            else -> "дней"
        }
    }

    private fun weekdayGen(dow: Int): String = when (dow) {
        1 -> "понедельникам"; 2 -> "вторникам"; 3 -> "средам"; 4 -> "четвергам"
        5 -> "пятницам"; 6 -> "субботам"; else -> "воскресеньям"
    }
}
