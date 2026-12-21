package app.calstats

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import app.calstats.work.DebtDir
import app.calstats.work.DebtMath
import app.calstats.work.ME
import app.calstats.work.SplitMath
import app.calstats.work.Status
import app.calstats.work.Workspace
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * Даты из модулей → события календаря: сроки долгов, документов, платежи, прививки питомцев, ТО, цели, задачи.
 * События создаются в выбранном календаре (Google синхронизирует их сам) с выбранным направлением (цветом)
 * и напоминанием; при изменении в приложении — обновляются, при удалении — удаляются.
 */
object CalendarExport {
    enum class Source(val title: String, val hint: String, val defaultOn: Boolean) {
        DEBTS("Долги", "дата возврата", true),
        DOCS("Документы", "окончание срока", true),
        PAYMENTS("Платежи и подписки", "ближайшее списание", true),
        PETS("Питомцы", "прививки, обработки", true),
        CAR("Авто", "следующее ТО", true),
        GOALS("Цели", "срок цели", false),
        TASKS("Задачи", "срок задачи", false),
        NOTES("Заметки-напоминания", "время напоминания (если в заметке включено «В календарь»)", true),
        TRIPS("Поездки", "даты поездки", true),
        FIN_GOALS("Финансовые цели", "срок накопления", false),
        WISHES("Поводы для подарков", "дата повода в списке желаний", true),
        METERS("Счётчики", "окончание поверки", true),
        SERVICES("Плановые работы", "осмотры, ремонт, расходники", false),
        VACCIN("Прививки и осмотры детей", "срок прививки или осмотра", false),
    }

    data class Item(
        val source: Source, val key: String, val date: LocalDate, val title: String, val desc: String,
        val remindDays: List<Int> = listOf(1), val at: Long? = null, val endDate: LocalDate? = null,
        /** Направление (цвет) конкретного события — например, у отдельного платежа. */
        val directionColor: Int? = null,
        /** Свои календари события (ключи); пусто — календари модуля/общие. */
        val calendarKeys: List<String> = emptyList(),
    )

    /** Метка в описании событий, созданных приложением. */
    const val MARK = "Из «Зелёного ритма»"

    /** Сколько событий не удалось записать при последней синхронизации (и почему). */
    @Volatile var lastFailed: Int = 0
    @Volatile var lastError: String? = null

    class Settings(ctx: Context) {
        private val p = ctx.getSharedPreferences("cal_export", Context.MODE_PRIVATE)
        /** Общий календарь для всех модулей (первый из списка). */
        var calendarKey: String?
            get() = calendarKeys.firstOrNull()
            set(v) { calendarKeys = listOfNotNull(v) }
        /** Общие календари — можно несколько (например, разные почты). */
        var calendarKeys: List<String>
            get() = p.getString("calendars", null)?.split('\n')?.filter { it.isNotBlank() } ?: listOfNotNull(p.getString("calendar", null))
            set(v) = p.edit().putString("calendars", v.distinct().joinToString("\n")).putString("calendar", v.firstOrNull()).apply()
        /** Свои календари модуля; пусто — общие. */
        fun ownCalendarKeys(s: Source): List<String> =
            p.getString("cals_" + s.name, null)?.split('\n')?.filter { it.isNotBlank() } ?: listOfNotNull(p.getString("cal_" + s.name, null))
        fun setOwnCalendarKeys(s: Source, v: List<String>) = p.edit().remove("cal_" + s.name)
            .apply { if (v.isEmpty()) remove("cals_" + s.name) else putString("cals_" + s.name, v.distinct().joinToString("\n")) }.apply()
        fun ownCalendarKey(s: Source): String? = ownCalendarKeys(s).firstOrNull()
        fun on(s: Source) = p.getBoolean("on_" + s.name, s.defaultOn)
        fun setOn(s: Source, v: Boolean) = p.edit().putBoolean("on_" + s.name, v).apply()
        fun colorKey(s: Source): String? = p.getString("color_" + s.name, null)
        fun setColorKey(s: Source, k: String?) = p.edit().putString("color_" + s.name, k).apply()
        /** Номера событий в календаре — свои на каждом телефоне, поэтому в отдельном файле, который не попадает в копии. */
        private val m = ctx.getSharedPreferences("cal_export_map", Context.MODE_PRIVATE)
        init {
            val old = p.all.filterKeys { it.startsWith("m_") }
            if (old.isNotEmpty()) {
                m.edit().apply { old.forEach { (k, v) -> putString(k, v.toString()) } }.commit()
                p.edit().apply { old.keys.forEach { remove(it) } }.apply()
            }
        }
        internal fun mapping(): Map<String, String> = m.all.filterKeys { it.startsWith("m_") }.mapKeys { it.key.removePrefix("m_") }.mapValues { it.value.toString() }
        internal fun put(key: String, v: String?) = m.edit().apply { if (v == null) remove("m_$key") else putString("m_$key", v) }.commit()
    }

    fun items(w: Workspace, today: LocalDate, s: Settings): List<Item> {
        val out = ArrayList<Item>()
        if (s.on(Source.DEBTS)) w.debts.filter { !it.closed && it.dueDate != null }.forEach { d ->
            val who = w.counterparties.firstOrNull { it.id == d.partyId }?.name ?: "?"
            val st = DebtMath.status(d, today)
            val sum = SplitMath.money(st.atDue ?: st.totalDue)
            out += Item(
                Source.DEBTS, "debt:" + d.id, d.dueDate!!,
                if (d.dir == DebtDir.I_OWE) "💸 Вернуть: $who — $sum" else "💸 $who возвращает $sum",
                listOfNotNull(d.title.takeIf { it.isNotBlank() }, d.ratePerMonth.takeIf { it > 0 }?.let { "под $it% в месяц" }).joinToString(", "),
                listOf(1, 3),
            )
        }
        if (s.on(Source.DOCS)) w.documents.filter { !it.archived && it.expiry != null }.forEach { d ->
            out += Item(Source.DOCS, "doc:" + d.id, d.expiry!!, "${d.kind.emoji} Истекает: ${d.name}" + d.owner.takeIf { it.isNotBlank() }?.let { " ($it)" }.orEmpty(),
                d.issuer, listOf(1, d.remindDays.coerceAtLeast(2)))
        }
        if (s.on(Source.PAYMENTS)) w.recurrings.filter { it.active }.forEach { r ->
            out += Item(Source.PAYMENTS, "pay:" + r.id, r.next, "🔁 ${r.name} — ${SplitMath.money(r.amount)}", "", listOf(1),
                directionColor = r.directionColor, calendarKeys = r.calendarKeys)
        }
        if (s.on(Source.PETS)) app.calstats.work.Pets.upcoming(w.petEvents, today, 3650).forEach { e ->
            val p = w.pets.firstOrNull { it.id == e.petId }?.name.orEmpty()
            out += Item(Source.PETS, "pet:" + e.id, LocalDate.parse(e.next), "${e.type.emoji} $p: ${e.type.title.lowercase()}", e.note, listOf(1))
        }
        if (s.on(Source.VACCIN)) w.vaccinations.filter { !it.done }.forEach { v ->
            runCatching { LocalDate.parse(v.due) }.getOrNull()?.let { d ->
                val child = w.children.firstOrNull { it.id == v.childId }?.name.orEmpty()
                out += Item(Source.VACCIN, "vac:" + v.id, d, "💉 " + v.name + (if (child.isNotBlank()) " — $child" else ""), v.note, listOf(1, 7))
            }
        }
        if (s.on(Source.CAR)) w.cars.forEach { c ->
            app.calstats.work.CarMath.nextService(c, w.carEvents, today)?.date?.let { d ->
                out += Item(Source.CAR, "car:" + c.id, d, "🔧 ТО: ${c.name}", "", listOf(7))
            }
        }
        if (s.on(Source.GOALS)) w.lifeGoals.filter { !it.done && it.deadline != null }.forEach { g ->
            out += Item(Source.GOALS, "goal:" + g.id, LocalDate.parse(g.deadline), "🎯 Срок цели: ${g.title}", g.why, listOf(7))
        }
        if (s.on(Source.TASKS)) w.issues.filter { it.assigneeId == ME && it.status != Status.DONE && it.dueDate != null }.forEach { i ->
            out += Item(Source.TASKS, "task:" + i.id, i.dueDate!!, "📌 ${i.title}", i.description, listOf(1))
        }
        if (s.on(Source.NOTES)) w.notes.filter { it.toCalendar && it.remindAt != null && !it.remindDone && !it.archived }.forEach { n ->
            val at = n.remindAt!!
            out += Item(Source.NOTES, "note:" + n.id, java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault()).toLocalDate(),
                "📝 " + n.title.ifBlank { n.body.lineSequence().firstOrNull().orEmpty() }.take(80), n.body.take(800), listOf(0), at = at)
        }
        if (s.on(Source.TRIPS)) w.trips.forEach { t ->
            val a = runCatching { LocalDate.parse(t.start) }.getOrNull() ?: return@forEach
            val b = runCatching { LocalDate.parse(t.end) }.getOrNull()?.takeIf { !it.isBefore(a) } ?: a
            out += Item(Source.TRIPS, "trip:" + t.id, a, "✈️ ${t.title}" + t.place.takeIf { it.isNotBlank() && it != t.title }?.let { " — $it" }.orEmpty(),
                t.note, listOf(3), endDate = b)
        }
        if (s.on(Source.FIN_GOALS)) w.goals.filter { !it.done && it.deadline != null }.forEach { g ->
            val d = runCatching { LocalDate.parse(g.deadline) }.getOrNull() ?: return@forEach
            out += Item(Source.FIN_GOALS, "fgoal:" + g.id, d, "${g.emoji} Накопить: ${g.name} — ${SplitMath.money(g.target)}",
                "Накоплено ${SplitMath.money(g.saved)}", listOf(7))
        }
        if (s.on(Source.WISHES)) w.wishLists.filter { !it.archived && it.localDate != null }.forEach { l ->
            var d = l.localDate!!
            if (l.yearly) { d = d.withYear(today.year); if (d.isBefore(today)) d = d.plusYears(1) }
            val who = w.person(l.ownerId)?.name?.takeIf { l.ownerId != ME }
            out += Item(Source.WISHES, "wish:" + l.id, d, "${l.emoji} " + (l.occasion.ifBlank { l.title }) + who?.let { " — $it" }.orEmpty(),
                l.note, listOf(7, 1))
        }
        if (s.on(Source.METERS)) w.meters.filter { it.verifyUntil != null }.forEach { m ->
            val d = runCatching { LocalDate.parse(m.verifyUntil) }.getOrNull() ?: return@forEach
            out += Item(Source.METERS, "meter:" + m.id, d, "${m.emoji} Поверка счётчика: ${m.name}", m.serial.takeIf { it.isNotBlank() }?.let { "№ $it" }.orEmpty(), listOf(30, 7))
        }
        if (s.on(Source.SERVICES)) w.services.forEach { sv ->
            val d = sv.nextDue(today)
            val prop = w.property.firstOrNull { it.id == sv.propertyId }?.name
            val desc = listOfNotNull(
                prop?.let { "Вещь: $it" },
                sv.place.takeIf { it.isNotBlank() },
                sv.note.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
            out += Item(
                Source.SERVICES, "service:" + sv.id, d,
                "🔧 ${sv.kind}: ${sv.title}" + (prop?.let { " — $it" } ?: ""),
                desc, listOf(7, 1),
            )
        }
        return out.filter { !(it.endDate ?: it.date).isBefore(today.minusDays(30)) }
    }

    private fun canWrite(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** Календарь для дат: выбранный, иначе основной Google, иначе первый доступный для записи. */
    fun target(ctx: Context, s: Settings = Settings(ctx)): CalendarInfo? =
        pick(runCatching { CalendarRepository(ctx).calendars() }.getOrDefault(emptyList()).filter { it.writable }, s.calendarKey)

    /** Календарь конкретного модуля: первый из его календарей. */
    fun target(ctx: Context, s: Settings, src: Source): CalendarInfo? = targets(ctx, s, src).firstOrNull()

    /** Все календари модуля: свои, иначе общие, иначе основной Google. */
    fun targets(ctx: Context, s: Settings, src: Source): List<CalendarInfo> =
        targets(runCatching { CalendarRepository(ctx).calendars() }.getOrDefault(emptyList()).filter { it.writable }, s, src)

    /** Общие календари. */
    fun commons(ctx: Context, s: Settings = Settings(ctx)): List<CalendarInfo> {
        val cals = runCatching { CalendarRepository(ctx).calendars() }.getOrDefault(emptyList()).filter { it.writable }
        return s.calendarKeys.mapNotNull { k -> cals.firstOrNull { it.key == k } }.ifEmpty { listOfNotNull(pick(cals, null)) }
    }

    private fun targets(cals: List<CalendarInfo>, s: Settings, src: Source): List<CalendarInfo> {
        val own = s.ownCalendarKeys(src).mapNotNull { k -> cals.firstOrNull { it.key == k } }
        if (own.isNotEmpty()) return own
        val common = s.calendarKeys.mapNotNull { k -> cals.firstOrNull { it.key == k } }
        return common.ifEmpty { listOfNotNull(pick(cals, null)) }
    }

    private fun pick(cals: List<CalendarInfo>, key: String?): CalendarInfo? =
        cals.firstOrNull { it.key == key }
            ?: cals.firstOrNull { it.accountType == "com.google" && it.primary }
            ?: cals.firstOrNull { it.accountType == "com.google" }
            ?: cals.firstOrNull()

    /** Привести события в календаре к текущим данным. Возвращает число изменений. */
    @Synchronized
    fun sync(ctx: Context, w: Workspace, today: LocalDate = LocalDate.now()): Int {
        if (!canWrite(ctx)) return 0
        val s = Settings(ctx)
        val repo = CalendarRepository(ctx)
        val cals = runCatching { repo.calendars() }.getOrDefault(emptyList()).filter { it.writable }
        val common = pick(cals, s.calendarKey) ?: return 0
        val calsOf = Source.entries.associateWith { src -> targets(cals, s, src) }
        // Цвета (направления) свои у каждого аккаунта: чужой ключ цвета ломает запись события.
        val keysOf = HashMap<String, Set<String>>()
        fun colorFor(src: Source, cal: CalendarInfo): String? {
            val k = s.colorKey(src) ?: return null
            val ok = keysOf.getOrPut(cal.accountName + "|" + cal.accountType) {
                runCatching { repo.eventColors(cal.accountName, cal.accountType).map { it.key }.toSet() }.getOrDefault(emptySet())
            }
            return k.takeIf { it in ok }
        }
        // Направление конкретного платежа: ARGB цвета → ключ цвета аккаунта этого календаря.
        val colorMapOf = HashMap<String, Map<Int, String>>()
        fun colorKeyFor(argb: Int?, cal: CalendarInfo): String? {
            if (argb == null) return null
            val map = colorMapOf.getOrPut(cal.accountName + "|" + cal.accountType) {
                runCatching { repo.eventColors(cal.accountName, cal.accountType).associate { it.color to it.key } }.getOrDefault(emptyMap())
            }
            return map[argb]
        }
        // Одна дата → событие в каждом выбранном календаре модуля. Ключ: «долг:id@календарь».
        data class Pair2(val item: Item, val cal: CalendarInfo) { val key get() = item.key + "@" + cal.id }
        val want = items(w, today, s).flatMap { i ->
            val own = if (i.calendarKeys.isNotEmpty()) cals.filter { it.key in i.calendarKeys } else emptyList()
            (own.ifEmpty { calsOf.getValue(i.source) }).map { Pair2(i, it) }
        }.associateBy { it.key }
        var changes = 0
        var failed = 0
        var err: String? = null
        // Старые записи без календаря в ключе → «ключ@календарь», чтобы не пересоздавать события.
        for ((key, v) in s.mapping()) if ('@' !in key) {
            s.put(key, null)
            v.split("|").getOrNull(2)?.let { s.put("$key@$it", v) }
        }
        // Удалить события, которых больше нет (долг закрыт, источник выключен, календарь сменили).
        for ((key, v) in s.mapping()) {
            val parts = v.split("|")
            val id = parts.getOrNull(0)?.toLongOrNull()
            val calId = parts.getOrNull(2)?.toLongOrNull()
            val pair = want[key]
            if (pair == null || calId != pair.cal.id) {
                // удаляем только своё событие — с меткой приложения
                if (id != null) runCatching { if (repo.event(id)?.description?.contains(MARK) == true) repo.delete(id) }
                s.put(key, null)
                changes++
            }
        }
        // Дубли и «потерянные» события (после переустановки, смены календаря, сбоя удаления):
        // всё с меткой приложения, чего нет в нашем списке, либо берём под учёт, либо удаляем.
        runCatching {
            val known = s.mapping().values.mapNotNull { it.substringBefore('|').toLongOrNull() }.toMutableSet()
            val mapped = s.mapping()
            val free = want.values.filter { mapped[it.key] == null }.groupBy { it.cal.id to it.item.title }.mapValues { it.value.toMutableList() }
            for (m in repo.marked(MARK)) {
                if (m.id in known) continue
                val adopt = free[m.calendarId to m.title]?.removeFirstOrNull()
                if (adopt != null) { s.put(adopt.key, "${m.id}|-|${m.calendarId}"); known += m.id }
                else { runCatching { repo.delete(m.id) }; changes++ }
            }
        }
        val mapping = s.mapping()
        val touched = HashSet<CalendarInfo>()
        for (pair in want.values) {
            val cal = pair.cal
            val it = pair.item
            try {
                val timed = it.at != null
                val begin = it.at ?: it.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                val end = it.at?.plus(30 * 60_000L) ?: (it.endDate ?: it.date).plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
                // Напоминание за N дней в 9:00 (для событий на весь день минуты считаются от полуночи); для заметок — в момент события.
                val rem = if (timed) listOf(0) else it.remindDays.map { d -> d * 1440 - 540 }
                val color = colorKeyFor(it.directionColor, cal) ?: colorFor(it.source, cal)
                val desc = (it.desc.takeIf { d -> d.isNotBlank() }?.let { d -> "$d\n\n" } ?: "") + "$MARK: ${it.source.title}"
                val hash = listOf(it.title, it.date, it.endDate, it.at, desc, color, rem).hashCode().toString()
                val cur = mapping[pair.key]?.split("|")
                val id = cur?.getOrNull(0)?.toLongOrNull()
                val exists = id != null && repo.event(id)?.description?.contains(MARK) == true
                if (exists && cur?.getOrNull(1) == hash) continue
                val ok = exists && repo.update(id!!, it.title, desc, begin, end, !timed, color, null, rem)
                val newId = if (ok) id else repo.insert(cal.id, it.title, desc, begin, end, !timed, color, null, rem)
                if (newId != null) {
                    s.put(pair.key, "$newId|$hash|${cal.id}")
                    touched += cal
                    changes++
                } else { failed++; err = err ?: "календарь «${cal.name}» не принял событие" }
            } catch (e: Exception) {
                // Одна неудачная запись не должна останавливать остальные.
                failed++
                err = err ?: (e.message ?: e.javaClass.simpleName)
            }
        }
        lastFailed = failed
        lastError = err
        if (touched.isNotEmpty() || changes > 0) runCatching { repo.requestSync((touched + common).toList()) }
        return changes
    }

    /** Сколько дат модуля сейчас должно быть в календаре. */
    fun count(w: Workspace, today: LocalDate, s: Settings, src: Source): Int = items(w, today, s).count { it.source == src }

    /** Удалить из календаря всё, что туда добавило приложение. */
    fun removeAll(ctx: Context) {
        if (!canWrite(ctx)) return
        val s = Settings(ctx)
        val repo = CalendarRepository(ctx)
        s.mapping().keys.forEach { s.put(it, null) }
        runCatching { repo.marked(MARK).forEach { runCatching { repo.delete(it.id) } } }
    }

    /** В каких календарях сейчас лежат события приложения: календарь → сколько. */
    fun where(ctx: Context): List<Pair<CalendarInfo, Int>> = runCatching {
        val repo = CalendarRepository(ctx)
        val cals = repo.calendars().associateBy { it.id }
        repo.marked(MARK).groupingBy { it.calendarId }.eachCount().mapNotNull { (id, n) -> cals[id]?.let { it to n } }.sortedByDescending { it.second }
    }.getOrDefault(emptyList())
}
