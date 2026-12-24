package app.calstats.work

import kotlinx.serialization.Serializable
import java.nio.charset.Charset
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/*
 * Модуль «Финансы»: счета, операции, категории, бюджеты, регулярные платежи и цели.
 * Суммы — в копейках (Long), как в «Расходах».
 */

enum class AccountType(val title: String, val emoji: String) {
    CARD("Карта", "💳"),
    CASH("Наличные", "💵"),
    SAVINGS("Накопительный счёт", "🏦"),
    CREDIT("Кредитная карта", "🧾"),
    OTHER("Другое", "👛"),
}

@Serializable
data class Account(
    val id: String,
    val name: String,
    val type: AccountType = AccountType.CARD,
    val startBalance: Long = 0,
    val color: Int = PALETTE[1],
    val includeInTotal: Boolean = true,
    /** Накопления: в общем балансе видны, но в «можно тратить» и прогноз до зарплаты не идут. */
    val excludeFromSpend: Boolean = false,
    val archived: Boolean = false,
    val created: Long = System.currentTimeMillis(),
    /** Банк, к которому относится счёт: счета группируются «Банк → счета». Пусто — без банка (наличные и т.п.). */
    val bank: String = "",
    /** Дата, на которую внесён остаток startBalance: операции до неё (включительно) в баланс не идут. Пусто — остаток «с самого начала». */
    val balanceDate: String? = null,
    /** Ручная поправка к текущему остатку (не влияет на расходы, доходы и бюджеты). */
    val adjustment: Long = 0,
    /** Кредитный лимит карты (для AccountType.CREDIT). */
    val creditLimit: Long = 0,
)

enum class TxType(val title: String) { EXPENSE("Расход"), INCOME("Доход"), TRANSFER("Перевод") }

@Serializable
data class FinCategory(
    val id: String,
    val name: String,
    val emoji: String,
    val income: Boolean = false,
    val color: Int = PALETTE[0],
    val archived: Boolean = false,
    /** Ключ векторной иконки; пусто — старая эмодзи-категория до миграции. */
    val vector: String = "",
    /** Пользователь выбрал/подтвердил значок; false — нужна авто-миграция по названию/эмодзи. */
    val vectorMapped: Boolean = false,
)

@Serializable
data class Transaction(
    val id: String,
    val type: TxType,
    val amount: Long,
    val accountId: String,
    val toAccountId: String? = null,
    val categoryId: String? = null,
    val date: String,
    val note: String = "",
    val source: String = "",
    val importKey: String? = null,
    val created: Long = System.currentTimeMillis(),
    /** Фото чека (путь внутри приложения). */
    val photo: String? = null,
    /** Откуда операция: банк или приложение-источник уведомления (например, Mir Pay). */
    val origin: String = "",
) {
    val localDate: LocalDate get() = runCatching { LocalDate.parse(date) }.getOrDefault(LocalDate.now())
}

/** Прогноз до зарплаты: сколько останется и сколько можно тратить в день. */
object Forecast {
    data class F(val payday: LocalDate, val days: Long, val balance: Long, val bills: Long, val avgDay: Long, val left: Long, val perDay: Long)

    fun nextPayday(today: LocalDate, days: List<Int>): LocalDate {
        val ds = days.ifEmpty { listOf(5) }.sorted()
        for (k in 0..2) {
            val ym = java.time.YearMonth.from(today).plusMonths(k.toLong())
            ds.forEach { d -> val dt = ym.atDay(d.coerceAtMost(ym.lengthOfMonth())); if (dt.isAfter(today)) return dt }
        }
        return today.plusMonths(1)
    }

    fun compute(w: Workspace, today: LocalDate, paydays: List<Int>): F {
        val pay = nextPayday(today, paydays)
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, pay).coerceAtLeast(1)
        val bal = FinanceMath.spendable(w)
        val recurringBills = w.recurrings.filter { it.active && it.type == TxType.EXPENSE }.sumOf { r ->
            val trial = r.trialUntil?.let { t -> runCatching { LocalDate.parse(t) }.getOrNull() }
            r.occurrences(today, pay).count { d -> trial == null || d.isAfter(trial) } * r.amount
        }
        // Долги, срок которых наступает до зарплаты, — тоже обязательные платежи
        val debtBills = w.debts.filter { d ->
            !d.closed && d.dir == DebtDir.I_OWE && d.dueDate?.let { due -> !due.isAfter(pay) } == true
        }.sumOf { DebtMath.status(it, today).totalDue }
        val bills = recurringBills + debtBills
        // средние траты в день за 30 дней без регулярных платежей
        val from = today.minusDays(30)
        val spent = w.transactions.filter { it.type == TxType.EXPENSE && it.localDate.isAfter(from) && !it.localDate.isAfter(today) && it.source != "Регулярный платёж" }.sumOf { it.amount }
        val avg = spent / 30
        val left = bal - bills - avg * days
        val per = ((bal - bills) / days).coerceAtLeast(0)
        return F(pay, days, bal, bills, avg, left, per)
    }
}

@Serializable
data class Budget(val id: String, val categoryId: String, val monthlyLimit: Long)

/** Выученное правило категории: ключ из описания операции → категория. */
@Serializable
data class CatRule(val key: String, val categoryId: String)

enum class RepeatPeriod(val title: String) { WEEKLY("Каждую неделю"), MONTHLY("Каждый месяц"), YEARLY("Каждый год") }

/** Регулярный платёж или подписка. */
@Serializable
data class Recurring(
    val id: String,
    val name: String,
    val amount: Long,
    val type: TxType = TxType.EXPENSE,
    val accountId: String? = null,
    val categoryId: String? = null,
    val period: RepeatPeriod = RepeatPeriod.MONTHLY,
    val nextDate: String,
    val subscription: Boolean = true,
    val active: Boolean = true,
    /** Пробный период: до этой даты бесплатно, потом начнутся списания. */
    val trialUntil: String? = null,
    /** Дни месяца (1..31). Пусто — день из nextDate. Например, алименты 5 и 20. */
    val days: List<Int> = emptyList(),
    /** Месяцы для ежегодного платежа (1..12). Пусто — месяц из nextDate. Например, налоги в декабре. */
    val months: List<Int> = emptyList(),
    /** Направление (цвет) события в календаре; null — цвет модуля «Платежи» или календаря. */
    val directionColor: Int? = null,
    /** Ключи календарей, в которых хранить событие платежа; пусто — календари из настроек «Платежей». */
    val calendarKeys: List<String> = emptyList(),
    /** Сумма примерная: точная станет известна позже (налоги, ОСАГО). */
    val approx: Boolean = false,
) {
    val next: LocalDate get() = runCatching { LocalDate.parse(nextDate) }.getOrDefault(LocalDate.now())

    /** Даты платежей в диапазоне [from, to] по расписанию. */
    fun occurrences(from: LocalDate, to: LocalDate): List<LocalDate> {
        val res = mutableListOf<LocalDate>()
        var d = if (from.isBefore(next)) next else from
        if (d.isAfter(to)) return res
        when (period) {
            RepeatPeriod.WEEKLY -> while (!d.isAfter(to)) { res += d; d = d.plusWeeks(1) }
            RepeatPeriod.MONTHLY -> {
                val ds = days.ifEmpty { listOf(next.dayOfMonth) }.distinct().sorted()
                var ym = java.time.YearMonth.from(d)
                val end = java.time.YearMonth.from(to)
                while (!ym.isAfter(end)) {
                    ds.forEach { dd ->
                        val dt = ym.atDay(dd.coerceIn(1, ym.lengthOfMonth()))
                        if (!dt.isBefore(d) && !dt.isAfter(to)) res += dt
                    }
                    ym = ym.plusMonths(1)
                }
            }
            RepeatPeriod.YEARLY -> {
                val ms = months.ifEmpty { listOf(next.monthValue) }.distinct().sorted()
                val dd = (days.firstOrNull() ?: next.dayOfMonth)
                for (year in d.year..to.year) {
                    ms.forEach { m ->
                        val ym = java.time.YearMonth.of(year, m.coerceIn(1, 12))
                        val dt = ym.atDay(dd.coerceIn(1, ym.lengthOfMonth()))
                        if (!dt.isBefore(d) && !dt.isAfter(to)) res += dt
                    }
                }
            }
        }
        return res.sorted()
    }

    /** Ближайшая дата после указанной (до трёх лет вперёд). */
    fun nextAfter(after: LocalDate): LocalDate? = occurrences(after, after.plusYears(3)).firstOrNull()

    fun advanced(): Recurring = copy(nextDate = (nextAfter(next.plusDays(1)) ?: next.plusMonths(1)).toString())

    /** Во что обходится в месяц. */
    val monthly: Long get() = when (period) {
        RepeatPeriod.WEEKLY -> amount * 52 / 12
        RepeatPeriod.MONTHLY -> amount * days.ifEmpty { listOf(1) }.size
        RepeatPeriod.YEARLY -> amount * months.ifEmpty { listOf(1) }.size / 12
    }
}

/** Заготовка платежа: подсказка, что обычно бывает у всех. */
data class PlanTemplate(val name: String, val period: RepeatPeriod, val days: List<Int>, val months: List<Int>, val hint: String)

val PLAN_TEMPLATES = listOf(
    PlanTemplate("Интернет", RepeatPeriod.MONTHLY, listOf(15), emptyList(), "ежемесячно"),
    PlanTemplate("Мобильная связь", RepeatPeriod.MONTHLY, listOf(5), emptyList(), "ежемесячно"),
    PlanTemplate("ЖКХ", RepeatPeriod.MONTHLY, listOf(10), emptyList(), "ежемесячно, до 10-го"),
    PlanTemplate("Алименты", RepeatPeriod.MONTHLY, listOf(5, 20), emptyList(), "дважды в месяц"),
    PlanTemplate("Кредит", RepeatPeriod.MONTHLY, listOf(10), emptyList(), "ежемесячно"),
    PlanTemplate("Налог на квартиру", RepeatPeriod.YEARLY, listOf(1), listOf(12), "раз в год, декабрь"),
    PlanTemplate("Налог на машину", RepeatPeriod.YEARLY, listOf(1), listOf(12), "раз в год, декабрь"),
    PlanTemplate("ОСАГО", RepeatPeriod.YEARLY, listOf(1), listOf(12), "раз в год"),
    PlanTemplate("Подписки", RepeatPeriod.MONTHLY, listOf(1), emptyList(), "ежемесячно"),
)

@Serializable
data class Goal(
    val id: String,
    val name: String,
    val target: Long,
    val saved: Long = 0,
    val deadline: String? = null,
    val emoji: String = "🎯",
    val color: Int = PALETTE[2],
    val done: Boolean = false,
)

object FinanceDefaults {
    private val expense = listOf(
        "Продукты" to "🛒", "Кафе и рестораны" to "🍽", "Транспорт" to "🚕", "Авто" to "⛽",
        "Дом и ЖКХ" to "🏠", "Связь и интернет" to "📱", "Здоровье" to "💊", "Одежда" to "👕",
        "Развлечения" to "🎉", "Подписки" to "🔁", "Подарки" to "🎁", "Образование" to "📚",
        "Путешествия" to "✈", "Красота" to "💅", "Дети" to "🧸", "Животные" to "🐾", "Спорт" to "🏃", "Другое" to "🏷",
    )
    private val income = listOf(
        "Зарплата" to "💼", "Подработка" to "🧰", "Подарки" to "🎁", "Проценты и кэшбэк" to "🏦", "Возвраты" to "🔄", "Другие доходы" to "🏷",
    )
    private val colors = listOf(
        0xFF34553F, 0xFFC9963A, 0xFF4F6BD8, 0xFF7C6BD6, 0xFF2E8B6B, 0xFF3FA3B5, 0xFFD9667A, 0xFF8FBF9F, 0xFFE07B39,
        0xFF8E5BBF, 0xFFCF4F6E, 0xFF5B8DEF, 0xFF26A69A, 0xFFEC8FB0, 0xFFF2B84B, 0xFF8D6E63, 0xFF43A047, 0xFF90A4AE,
    ).map { it.toInt() }

    fun categories(): List<FinCategory> =
        expense.mapIndexed { i, (n, e) -> FinCategory("exp_$i", n, e, false, colors[i % colors.size]) } +
            income.mapIndexed { i, (n, e) -> FinCategory("inc_$i", n, e, true, colors[(i + 4) % colors.size]) }

    /** Сопоставление категорий банка нашим (по ключевым словам). */
    val bankMap: List<Pair<List<String>, String>> = listOf(
        listOf("супермаркет", "продукт", "магазины продуктов") to "Продукты",
        listOf("ресторан", "кафе", "фастфуд", "общепит", "кофе") to "Кафе и рестораны",
        listOf("такси", "транспорт", "метро", "каршеринг", "ж/д", "авиа") to "Транспорт",
        listOf("топливо", "азс", "авто", "парков") to "Авто",
        listOf("жкх", "коммунал", "дом", "ремонт", "строител") to "Дом и ЖКХ",
        listOf("связь", "интернет", "мобиль", "телеком") to "Связь и интернет",
        listOf("аптек", "медицин", "здоров", "клиник") to "Здоровье",
        listOf("одежд", "обув") to "Одежда",
        listOf("развлеч", "кино", "театр", "музык", "игр") to "Развлечения",
        listOf("подписк", "сервис", "цифров") to "Подписки",
        listOf("цвет", "подар", "сувенир") to "Подарки",
        listOf("образован", "книг", "курс") to "Образование",
        listOf("отел", "путешеств", "туризм") to "Путешествия",
        listOf("красот", "салон", "косметик") to "Красота",
        listOf("дет", "игрушк") to "Дети",
        listOf("животн", "зоо", "ветерин") to "Животные",
        listOf("спорт", "фитнес") to "Спорт",
    )
}

object FinanceMath {
    fun balance(a: Account, txs: List<Transaction>): Long {
        var b = a.startBalance + a.adjustment
        val from = a.balanceDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        for (t in txs) {
            // Остаток «на дату» — состояние на начало этого дня: операции этого дня уже учитываются
            if (from != null && t.localDate.isBefore(from)) continue
            when (t.type) {
                TxType.EXPENSE -> if (t.accountId == a.id) b -= t.amount
                TxType.INCOME -> if (t.accountId == a.id) b += t.amount
                TxType.TRANSFER -> {
                    if (t.accountId == a.id) b -= t.amount
                    if (t.toAccountId == a.id) b += t.amount
                }
            }
        }
        return b
    }

    /** Чистое влияние всех операций на счёт (без начального остатка и ручных поправок). */
    fun netForAccount(id: String, txs: List<Transaction>): Long {
        var n = 0L
        for (t in txs) {
            when (t.type) {
                TxType.EXPENSE -> if (t.accountId == id) n -= t.amount
                TxType.INCOME -> if (t.accountId == id) n += t.amount
                TxType.TRANSFER -> {
                    if (t.accountId == id) n -= t.amount
                    if (t.toAccountId == id) n += t.amount
                }
            }
        }
        return n
    }

    /** Доступно на кредитной карте: лимит минус фактический долг (может быть отрицательным при перерасходе). */
    fun creditAvailable(a: Account, txs: List<Transaction>): Long =
        if (a.type == AccountType.CREDIT) a.creditLimit + balance(a, txs) else balance(a, txs)

    /** Фактический долг банку по одной кредитной карте. */
    fun creditDebt(a: Account, txs: List<Transaction>): Long =
        if (a.type == AccountType.CREDIT) (-balance(a, txs)).coerceAtLeast(0) else 0L

    /** Общий долг банку по всем активным кредитным картам. */
    fun creditDebt(w: Workspace): Long =
        w.accounts.filter { !it.archived && it.type == AccountType.CREDIT }.sumOf { creditDebt(it, w.transactions) }

    /**
     * Переводит счета старого формата («остаток на дату» и ручная поправка) в простой текущий остаток.
     * Баланс сохраняется: startBalance становится таким, чтобы все операции давали прежний итог,
     * а дата остатка и отдельная поправка больше не нужны.
     */
    fun normalizeAccounts(w: Workspace): Workspace {
        // Сначала повторяем исправление сборки 251: пустой счёт с датой остатка,
        // совпавшей с днём создания, не должен отбрасывать более ранние операции.
        val previous = w.accounts.map { a ->
            val madeOn = java.time.Instant.ofEpochMilli(a.created)
                .atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString()
            if (a.startBalance == 0L && a.balanceDate != null && a.balanceDate == madeOn) a.copy(balanceDate = null) else a
        }
        val w1 = if (previous != w.accounts) w.copy(accounts = previous) else w
        if (w1.accounts.none { it.balanceDate != null || it.adjustment != 0L }) return w1
        val txs = w1.transactions
        val accounts = w1.accounts.map { a ->
            if (a.balanceDate == null && a.adjustment == 0L) a
            else {
                val current = balance(a, txs)
                val net = netForAccount(a.id, txs)
                a.copy(startBalance = current - net, balanceDate = null, adjustment = 0L)
            }
        }
        return w1.copy(accounts = accounts)
    }

    /** «Альфа-Банк» = «альфа банк» = «Альфа»: сравниваем по первому слову без регистра и знаков. */
    fun sameBank(a: String, b: String): Boolean {
        fun core(s: String) = s.lowercase().replace("ё", "е").split(Regex("[^a-zа-я0-9]+")).firstOrNull { it.isNotBlank() && it != "банк" }.orEmpty()
        val x = core(a); val y = core(b)
        return x.length >= 2 && x == y
    }

    fun total(w: Workspace): Long = w.accounts.filter { !it.archived && it.includeInTotal }.sumOf { balance(it, w.transactions) }

    /** Деньги на траты: без накоплений и счетов, исключённых из общего баланса. */
    fun spendable(w: Workspace): Long = w.accounts.filter { !it.archived && it.includeInTotal && !it.excludeFromSpend }.sumOf { balance(it, w.transactions) }

    /** Что отложено и не участвует в расчёте на день. */
    fun savings(w: Workspace): Long = w.accounts.filter { !it.archived && it.includeInTotal && it.excludeFromSpend }.sumOf { balance(it, w.transactions) }

    fun inMonth(txs: List<Transaction>, m: YearMonth) = txs.filter { YearMonth.from(it.localDate) == m }

    fun inRange(txs: List<Transaction>, from: LocalDate, to: LocalDate) =
        txs.filter { !it.localDate.isBefore(from) && !it.localDate.isAfter(to) }

    fun expense(txs: List<Transaction>) = txs.filter { it.type == TxType.EXPENSE }.sumOf { it.amount }
    fun income(txs: List<Transaction>) = txs.filter { it.type == TxType.INCOME }.sumOf { it.amount }

    /** Расходы по категориям, по убыванию. */
    fun byCategory(txs: List<Transaction>, income: Boolean = false): List<Pair<String?, Long>> =
        txs.filter { it.type == if (income) TxType.INCOME else TxType.EXPENSE }
            .groupBy { it.categoryId }
            .map { (k, v) -> k to v.sumOf { it.amount } }
            .sortedByDescending { it.second }

    /** Расходы по дням месяца (для графика). */
    fun daily(txs: List<Transaction>, m: YearMonth): List<Long> =
        (1..m.lengthOfMonth()).map { d -> txs.filter { it.type == TxType.EXPENSE && it.localDate == m.atDay(d) }.sumOf { it.amount } }
}

object FinanceOps {
    fun ensureDefaults(w: Workspace): Workspace {
        var out = if (w.finCategories.isNotEmpty()) w else w.copy(finCategories = FinanceDefaults.categories())
        val fixed = out.finCategories.map { c ->
            when (c.emoji) {
                "•" -> c.copy(emoji = "🏷")
                "↩" -> c.copy(emoji = "🔄")
                else -> c
            }
        }
        if (fixed != out.finCategories) out = out.copy(finCategories = fixed)
        out = FinanceMath.normalizeAccounts(out)
        return out
    }

    fun upsertAccount(w: Workspace, a: Account) =
        if (w.accounts.any { it.id == a.id }) w.copy(accounts = w.accounts.map { if (it.id == a.id) a else it }) else w.copy(accounts = w.accounts + a)

    fun deleteAccount(w: Workspace, id: String) = w.copy(
        accounts = w.accounts.filter { it.id != id },
        transactions = w.transactions.filter { it.accountId != id && it.toAccountId != id },
    )

    fun upsertTx(w: Workspace, t: Transaction) =
        if (w.transactions.any { it.id == t.id }) w.copy(transactions = w.transactions.map { if (it.id == t.id) t else it })
        else w.copy(transactions = w.transactions + t)

    fun deleteTx(w: Workspace, id: String) = w.copy(transactions = w.transactions.filter { it.id != id })

    /** Нормализованное описание: без знаков, регистра и лишних пробелов. */
    private fun noteKey(s: String) = s.lowercase()
        .replace(Regex("[^a-zа-яё0-9 ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(24)

    /** Совпадает ли описание (или одно входит в другое). */
    private fun sameNote(a: String, b: String): Boolean {
        val x = noteKey(a)
        val y = noteKey(b)
        return x == y || (y.length >= 4 && x.contains(y)) || (x.length >= 4 && y.contains(x))
    }

    /** Приложение-платёжка, которое дублирует уведомления банка (Mir Pay). */
    fun isPaymentSource(origin: String): Boolean =
        origin.contains("mir", ignoreCase = true) && origin.contains("pay", ignoreCase = true)

    /**
     * Похожая операция уже есть — обычно это одно и то же списание, пришедшее из пуша и SMS.
     * Совпадают счёт, сумма, тип, дата и описание (или одно описание входит в другое).
     * Отдельное правило: одно списание из банка и из Mir Pay с тем же счётом/суммой/датой и почти
     * одновременными уведомлениями — это тоже дубль, даже если формулировки разные.
     */
    fun isDuplicate(w: Workspace, t: Transaction): Boolean = w.transactions.any { e ->
        if (e.id == t.id || e.type != t.type || e.amount != t.amount || e.accountId != t.accountId || e.localDate != t.localDate) return@any false
        // Одно описание — дубль только если уведомления пришли почти одновременно. Два реальных
        // пополнения или покупки одной суммы в один день не должны пропадать.
        if (sameNote(e.note, t.note) && kotlin.math.abs(e.created - t.created) <= 3 * 60_000L) return@any true
        val paymentTwin = isPaymentSource(e.origin) != isPaymentSource(t.origin) && (isPaymentSource(e.origin) || isPaymentSource(t.origin))
        paymentTwin && kotlin.math.abs(e.created - t.created) <= 15 * 60_000L
    }

    /** Группы операций-двойников (тот же счёт, сумма, тип и дата) — для ручной чистки. */
    fun duplicates(w: Workspace): List<List<Transaction>> = w.transactions
        .groupBy { listOf(it.accountId, it.type.name, it.amount, it.date) }
        .values
        .filter { it.size > 1 }
        .sortedByDescending { g -> g.maxOf { it.created } }

    /** Ключ из описания для запоминания категории: первые слова без цифр и знаков. */
    fun ruleKey(note: String): String = note.lowercase()
        .replace(Regex("[^a-zа-яё ]"), " ")
        .replace(Regex("\\s+"), " ")
        .trim()
        .split(' ')
        .filter { it.length >= 3 }
        .take(2)
        .joinToString(" ")
        .take(24)

    /** Запомнить: операцию с таким описанием относить к этой категории. */
    fun learnRule(w: Workspace, note: String, categoryId: String?): Workspace {
        val k = ruleKey(note)
        if (k.length < 3 || categoryId == null) return w
        return w.copy(catRules = w.catRules.filter { it.key != k } + CatRule(k, categoryId))
    }

    /** Категория по выученному правилу: ключ входит в описание или его первое слово. */
    fun categoryFor(w: Workspace, note: String): String? {
        if (w.catRules.isEmpty()) return null
        val full = note.lowercase().replace(Regex("[^a-zа-яё ]"), " ").replace(Regex("\\s+"), " ").trim()
        if (full.length < 3) return null
        return w.catRules
            .filter { r ->
                val first = r.key.substringBefore(' ')
                r.key.length >= 3 && (r.key == full || full.contains(r.key) || (first.length >= 3 && full.contains(first)))
            }
            .maxByOrNull { it.key.length }?.categoryId
    }

    private fun normText(s: String): String = s.lowercase().replace('ё', 'е')
        .replace(Regex("[^a-zа-я0-9 ]"), " ").replace(Regex("\\s+"), " ").trim()

    private fun similarNote(a: String, b: String): Boolean {
        if (a == b) return a.length >= 3
        if (a.length < 4 || b.length < 4) return false
        if (a.contains(b) || b.contains(a)) return true
        val aw = a.split(' ').filter { it.length >= 4 }
        val bw = b.split(' ').filter { it.length >= 4 }
        return aw.any { it in bw }
    }

    /**
     * Автоопределение категории по описанию операции:
     * выученное правило → похожая прошлая операция → название категории в тексте → словарь.
     * Возвращает null, если уверенного совпадения нет (вызывающий код решает, что поставить).
     */
    fun guessCategory(w: Workspace, type: TxType, note: String): String? {
        if (type == TxType.TRANSFER) return null
        val income = type == TxType.INCOME
        val cats = w.finCategories.filter { it.income == income && !it.archived }
        if (cats.isEmpty()) return null
        val text = normText(note)
        if (text.isEmpty()) return null
        val fallback = setOf("другое", "другие доходы", "прочие расходы", "прочие доходы")
        // 1. Правило, выученное при ручной правке категории
        categoryFor(w, note)?.let { id -> if (cats.any { it.id == id }) return id }
        // 2. Такая же (похожая) операция уже была — берём её категорию
        val hist = w.transactions.asSequence()
            .filter { it.type == type && it.categoryId != null && it.note.isNotBlank() && cats.any { c -> c.id == it.categoryId } }
            .filter { !fallback.contains(w.category(it.categoryId)?.name?.lowercase()?.replace('ё', 'е').orEmpty()) }
            .sortedByDescending { it.created }
        hist.firstOrNull { e -> similarNote(text, normText(e.note)) }?.let { return it.categoryId }
        // 3. Название категории встречается в описании (свои категории тоже)
        cats.filter { it.name.trim().length >= 4 && text.contains(normText(it.name)) }.maxByOrNull { it.name.length }?.let { return it.id }
        // 4. Словарь ключевых слов: более длинное совпадение приоритетнее
        val dict = if (income) SmartInput.INCOME_WORDS else SmartInput.CATEGORY_WORDS
        val flat = dict.flatMap { (cat, words) -> words.map { normText(it) to cat } }
            .filter { it.first.length >= 3 }.sortedByDescending { it.first.length }
        val hit = flat.firstOrNull { text.contains(it.first) }?.second ?: return null
        return cats.firstOrNull { normText(it.name) == normText(hit) }?.id
            ?: cats.firstOrNull { it.name.length >= 4 && (normText(it.name).contains(normText(hit).take(5)) || normText(hit).contains(normText(it.name).take(5))) }?.id
    }

    private val fallbackCategoryNames = setOf("другое", "другие доходы", "прочие расходы", "прочие доходы")

    /** «Другое» / «Другие доходы» — всегда в конце списка категорий. */
    fun isFallbackCategory(c: FinCategory): Boolean = normText(c.name) in fallbackCategoryNames

    /** Стабильная сортировка: скрытые — в конце, «Другое» — последним среди остальных. */
    fun sortedCategories(list: List<FinCategory>): List<FinCategory> =
        list.sortedWith(compareBy<FinCategory> { it.archived }.thenBy { isFallbackCategory(it) })

    fun upsertCategory(w: Workspace, c: FinCategory) =
        if (w.finCategories.any { it.id == c.id }) w.copy(finCategories = w.finCategories.map { if (it.id == c.id) c else it })
        else w.copy(finCategories = w.finCategories + c)

    fun setBudget(w: Workspace, categoryId: String, limit: Long?): Workspace {
        val rest = w.budgets.filter { it.categoryId != categoryId }
        return w.copy(budgets = if (limit == null || limit <= 0) rest else rest + Budget(newId(), categoryId, limit))
    }

    fun upsertRecurring(w: Workspace, r: Recurring) =
        if (w.recurrings.any { it.id == r.id }) w.copy(recurrings = w.recurrings.map { if (it.id == r.id) r else it })
        else w.copy(recurrings = w.recurrings + r)

    /**
     * Найти регулярный платёж, которому соответствует фактическая операция из банка.
     * Совпадать должна сумма (в пределах 2% или 2 ₽), а также дата рядом со сроком или название в описании.
     */
    fun matchRecurring(w: Workspace, tx: Transaction): Recurring? {
        if (tx.type != TxType.EXPENSE || tx.amount <= 0) return null
        val day = tx.localDate
        val tol = maxOf(tx.amount / 50, 200)
        return w.recurrings
            .filter { it.active && it.type == TxType.EXPENSE && it.amount > 0 }
            .map { r -> r to matchScore(r, tx, day, tol) }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }?.first
    }

    private fun matchScore(r: Recurring, tx: Transaction, day: LocalDate, tol: Long): Int {
        if (kotlin.math.abs(r.amount - tx.amount) > tol) return 0
        val near = r.occurrences(day.minusDays(4), day.plusDays(4)).any { it == day }
        val note = tx.note.lowercase()
        val full = r.name.trim().lowercase()
        val name = full.length >= 3 && note.contains(full)
        val word = r.name.split(' ', ',', '-', '(').any { it.trim().length >= 4 && note.contains(it.trim().lowercase()) }
        return when {
            near && (name || word) -> 3
            name || word -> 2
            near -> 1
            else -> 0
        }
    }

    /** Платёж уже случился (пришло списание): сдвигаем срок, не создавая вторую операцию. */
    fun markRecurringPaid(w: Workspace, id: String): Workspace =
        w.copy(recurrings = w.recurrings.map { if (it.id == id) it.advanced() else it })

    fun deleteRecurring(w: Workspace, id: String) = w.copy(recurrings = w.recurrings.filter { it.id != id })

    /** «Оплачено»: создаёт операцию и переносит платёж на следующий период. */
    fun payRecurring(w: Workspace, id: String, date: LocalDate): Workspace {
        val r = w.recurrings.firstOrNull { it.id == id } ?: return w
        val acc = r.accountId ?: w.accounts.firstOrNull { !it.archived }?.id ?: return w.copy(recurrings = w.recurrings.map { if (it.id == id) r.advanced() else it })
        val t = Transaction(newId(), r.type, r.amount, acc, categoryId = r.categoryId, date = date.toString(), note = r.name, source = "Регулярный платёж")
        return upsertTx(w, t).copy(recurrings = w.recurrings.map { if (it.id == id) r.advanced() else it })
    }

    fun upsertGoal(w: Workspace, g: Goal) =
        if (w.goals.any { it.id == g.id }) w.copy(goals = w.goals.map { if (it.id == g.id) g else it }) else w.copy(goals = w.goals + g)

    fun deleteGoal(w: Workspace, id: String) = w.copy(goals = w.goals.filter { it.id != id })

    /** Добавляет импортированные операции, пропуская уже загруженные. */
    fun importTxs(w: Workspace, list: List<Transaction>): Pair<Workspace, Int> {
        val keys = w.transactions.mapNotNull { it.importKey }.toHashSet()
        val fresh = list.filter { it.importKey == null || it.importKey !in keys }.distinctBy { it.importKey ?: it.id }
        return w.copy(transactions = w.transactions + fresh) to fresh.size
    }
}

/** Импорт банковских выписок (CSV): Т-Банк и любые таблицы с колонками «дата / сумма / описание». */
object BankImport {
    data class Row(val date: LocalDate, val amount: Long, val description: String, val bankCategory: String)

    fun decode(bytes: ByteArray): String {
        val utf = bytes.toString(Charsets.UTF_8)
        // Выписки банков часто в Windows-1251
        return if (utf.contains('�')) bytes.toString(Charset.forName("windows-1251")) else utf.removePrefix("﻿")
    }

    private fun splitLine(line: String, sep: Char): List<String> {
        val out = ArrayList<String>()
        val sb = StringBuilder()
        var q = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                c == '"' && q && i + 1 < line.length && line[i + 1] == '"' -> { sb.append('"'); i++ }
                c == '"' -> q = !q
                c == sep && !q -> { out += sb.toString().trim(); sb.clear() }
                else -> sb.append(c)
            }
            i++
        }
        out += sb.toString().trim()
        return out
    }

    private val dateFormats = listOf("dd.MM.yyyy HH:mm:ss", "dd.MM.yyyy HH:mm", "dd.MM.yyyy", "yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd", "dd.MM.yy", "dd/MM/yyyy")
        .map { DateTimeFormatter.ofPattern(it) }

    fun parseDate(s: String): LocalDate? {
        val t = s.trim()
        for (f in dateFormats) {
            runCatching { return java.time.LocalDateTime.parse(t, f).toLocalDate() }
            runCatching { return LocalDate.parse(t, f) }
        }
        return null
    }

    fun parseAmount(s: String): Long? {
        val t = s.replace(Regex("[\\s\\u00A0\\u202F]"), "").replace("₽", "").replace("RUB", "").replace(',', '.').trim()
        if (t.isEmpty()) return null
        val v = t.toBigDecimalOrNull() ?: return null
        return v.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    }

    /** Разбор CSV: сам находит разделитель, строку заголовка и нужные колонки. */
    fun parse(text: String): List<Row> {
        val lines = text.lines().filter { it.isNotBlank() }
        if (lines.isEmpty()) return emptyList()
        val sep = listOf(';', '\t', ',').maxBy { s -> lines.first().count { it == s } }
        val headerIdx = lines.indexOfFirst { l ->
            val low = l.lowercase()
            low.contains("дата") && listOf("сумм", "приход", "расход", "списан", "зачисл").any { low.contains(it) }
        }
        if (headerIdx < 0) return emptyList()
        val header = splitLine(lines[headerIdx], sep).map { it.lowercase() }
        fun col(vararg keys: String, avoid: List<String> = emptyList()) =
            header.indexOfFirst { h -> keys.any { h.contains(it) } && avoid.none { h.contains(it) } }
        val iDate = col("дата операции").takeIf { it >= 0 } ?: col("дата")
        val iAmount = col("сумма операции", avoid = listOf("округлен")).takeIf { it >= 0 } ?: col("сумма", avoid = listOf("округлен", "кэшбэк", "бонус"))
        val iDesc = col("описание", "назначение", "контрагент", "комментарий", "получатель")
        val iCat = col("категория")
        val iStatus = col("статус")
        val iIncome = col("приход", "зачислен", "поступлен")
        val iOutcome = col("расход", "списан")
        val out = ArrayList<Row>()
        for (l in lines.drop(headerIdx + 1)) {
            val c = splitLine(l, sep)
            fun g(i: Int) = if (i in c.indices) c[i] else ""
            if (iStatus >= 0 && g(iStatus).uppercase().let { it == "FAILED" || it.contains("ОТКЛОН") }) continue
            val date = parseDate(g(iDate)) ?: continue
            var amount = if (iAmount >= 0) parseAmount(g(iAmount)) else null
            if (amount == null && (iIncome >= 0 || iOutcome >= 0)) {
                val inc = parseAmount(g(iIncome)) ?: 0L
                val outc = parseAmount(g(iOutcome)) ?: 0L
                amount = inc - kotlin.math.abs(outc)
            }
            if (amount == null || amount == 0L) continue
            out += Row(date, amount, g(iDesc), g(iCat))
        }
        return out
    }

    /** Строки выписки → операции на выбранный счёт с подбором категорий. */
    fun toTransactions(rows: List<Row>, accountId: String, categories: List<FinCategory>, source: String): List<Transaction> {
        fun find(name: String, income: Boolean) = categories.firstOrNull { it.name == name && it.income == income }
        val otherExp = categories.firstOrNull { !it.income && it.name == "Другое" }
        val otherInc = categories.firstOrNull { it.income && it.name == "Другие доходы" }
        return rows.map { r ->
            val income = r.amount > 0
            val text = (r.bankCategory + " " + r.description).lowercase()
            val cat = if (income) {
                when {
                    text.contains("зарплат") -> find("Зарплата", true)
                    text.contains("кэшбэк") || text.contains("процент") -> find("Проценты и кэшбэк", true)
                    text.contains("возврат") -> find("Возвраты", true)
                    else -> otherInc
                }
            } else {
                FinanceDefaults.bankMap.firstOrNull { (keys, _) -> keys.any { text.contains(it) } }?.let { find(it.second, false) } ?: otherExp
            }
            Transaction(
                id = newId(),
                type = if (income) TxType.INCOME else TxType.EXPENSE,
                amount = kotlin.math.abs(r.amount),
                accountId = accountId,
                categoryId = cat?.id,
                date = r.date.toString(),
                note = r.description,
                source = source,
                importKey = "${r.date}|${r.amount}|${r.description.trim().lowercase()}",
            )
        }
    }
}
