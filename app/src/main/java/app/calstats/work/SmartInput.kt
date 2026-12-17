package app.calstats.work

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Единый быстрый ввод (голосом или текстом): «потратил 450 на такси», «завтра в 10 позвонить в банк»,
 * «выпил 2 стакана воды», «купить молоко, хлеб», «вес 82,5», «настроение 4», «заметка …».
 * Только разбор — без побочных эффектов, поэтому легко проверяется тестами.
 */
object SmartInput {
    enum class Kind(val title: String, val emoji: String) {
        EXPENSE("Расход", "💸"), INCOME("Доход", "💰"), TASK("Задача", "✅"), EVENT("Событие", "📅"),
        WATER("Вода", "💧"), WEIGHT("Вес", "⚖"), MOOD("Настроение", "🙂"), SHOP("Покупки", "🛒"),
        NOTE("Заметка", "📝"), HABIT("Привычка", "🔁"), JOURNAL("Дневник", "📔"),
    }

    data class Result(
        val kind: Kind,
        val text: String,
        val amount: Long = 0,
        val category: String? = null,
        val date: LocalDate? = null,
        val time: LocalTime? = null,
        val ml: Int = 0,
        val kg: Double = 0.0,
        val mood: Int = 0,
        val items: List<Pair<String, String>> = emptyList(),
        val habitId: String? = null,
        /** Время окончания события («с 10 до 12»). */
        val end: LocalTime? = null,
        /** Направление, названное голосом («в направление Работа»). */
        val direction: String? = null,
    )

    /** Ключевые слова → категория расходов (по названиям стандартных категорий). */
    val CATEGORY_WORDS: List<Pair<String, List<String>>> = listOf(
        "Транспорт" to listOf("такси", "taxi", "uber", "метро", "metro", "автобус", "электричк", "проезд", "каршеринг", "самокат", "яндекс го", "yandex go", "трамва", "делимобиль", "ситидрайв", "whoosh", "юрент", "транспорт", "transport"),
        "Авто" to listOf("бензин", "заправ", "топлив", "дизел", "парковк", "parking", "мойк", "шиномонтаж", "осаго", "каско", "штраф", "азс", "лукойл", "роснефть", "газпромнефт", "тнк", "shell", "fuel", "шины", "гибдд"),
        "Кафе и рестораны" to listOf("кафе", "ресторан", "restaurant", "cafe", "кофе", "coffee", "обед", "ужин", "завтрак", "бар", "пицц", "суши", "доставк", "шаурм", "бургер", "столов", "макдоналдс", "вкусно и точка", "kfc", "ростикс", "додо", "starbucks", "кофейн", "кофемания", "surf coffee"),
        "Продукты" to listOf("продукт", "продуктовый магазин", "магазин продуктов", "пятёрочк", "пятерочк", "pyaterochka", "магнит", "magnit", "перекрёст", "перекрест", "perekrestok", "лента", "ашан", "auchan", "вкусвилл", "vkusvill", "дикси", "dixy", "бристол", "верный", "азбука вкуса", "сбермаркет", "самокат доставк", "молоко", "хлеб", "овощ", "супермаркет", "supermarket", "grocery"),
        "Дом и ЖКХ" to listOf("жкх", "коммунал", "квартплат", "электричеств", "аренд", "rent", "ремонт", "икеа", "ikea", "леруа", "петрович", "максидом", "оби", "хозтовар", "клининг", "сантехник", "электрик", "тсж", "управляющая компания"),
        "Связь и интернет" to listOf("связь", "телефон", "интернет", "мобильн", "mobile", "мтс", "mts", "билайн", "beeline", "мегафон", "megafon", "теле2", "tele2", "ростелеком", "дом.ру", "провайдер", "телеком"),
        "Здоровье" to listOf("аптек", "apteka", "лекарств", "врач", "клиник", "анализ", "стоматолог", "таблетк", "больниц", "поликлиник", "инвитро", "invitro", "гемотест", "медси", "санатор"),
        "Одежда" to listOf("одежд", "обув", "куртк", "кроссовк", "джинс", "футболк", "платье", "zara", "h&m", "adidas", "nike", "puma", "lamoda"),
        "Развлечения" to listOf("кино", "театр", "концерт", "игр", "боулинг", "музей", "квест", "зоопарк", "аквапарк", "steam", "playstation", "xbox"),
        "Подписки" to listOf("подписк", "subscription", "кинопоиск", "kinopoisk", "окко", "okko", "яндекс плюс", "yandex plus", "spotify", "youtube", "netflix", "apple.com", "google one", "icloud", "telegram premium", "premium"),
        "Подарки" to listOf("подар", "цветы", "букет", "gift", "flower"),
        "Образование" to listOf("курс", "книг", "book", "учеб", "репетитор", "школ", "litres", "литрес", "course", "stepik", "skyeng", "университет", "колледж"),
        "Путешествия" to listOf("отел", "hotel", "гостиниц", "билет", "ticket", "самолёт", "самолет", "поезд", "ржд", "rzd", "туризм", "booking", "ostrovok", "avia", "авиа"),
        "Красота" to listOf("парикмах", "стрижк", "маникюр", "косметик", "салон", "барбер", "beauty", "nails", "лэтуаль", "золотое яблоко", "рив гош"),
        "Дети" to listOf("детск", "игрушк", "toys", "садик", "кружок", "детский мир", "ребён", "ребен"),
        "Животные" to listOf("корм", "ветеринар", "зоомагазин", "наполнител", "зоо", "pet", "vet"),
        "Спорт" to listOf("спортзал", "фитнес", "fitness", "gym", "бассейн", "тренировк", "абонемент", "спорт", "sport", "swim"),
    )

    /** Ключевые слова → категория доходов. */
    val INCOME_WORDS: List<Pair<String, List<String>>> = listOf(
        "Зарплата" to listOf("зарплат", "аванс", "оклад", "salary", "payroll", "з/п", "зп "),
        "Подработка" to listOf("подработ", "фриланс", "freelance", "гонорар", "самозанят"),
        "Проценты и кэшбэк" to listOf("кэшбэк", "кешбэк", "кешбек", "cashback", "процент", "interest", "дивиденд"),
        "Возвраты" to listOf("возврат", "refund", "возмещен"),
        "Подарки" to listOf("подарок", "подарили", "gift"),
    )

    fun guessCategory(text: String): String? {
        val t = text.lowercase()
        return CATEGORY_WORDS.firstOrNull { (_, words) -> words.any { t.contains(it) } }?.first
    }

    private val MONEY = Regex("""(?iu)(\d[\d\s]*(?:[.,]\d{1,2})?)\s*(тыс(?:яч[аи]?|\.)?|к(?![а-яё]))?\s*(₽|р(?![а-яё])\.?|руб[а-яёa-z]*)?""")
    fun amountOf(text: String): Pair<Long, IntRange>? {
        val m = MONEY.findAll(text).firstOrNull { it.groupValues[1].isNotBlank() } ?: return null
        val n = m.groupValues[1].replace(" ", "").replace(',', '.').toDoubleOrNull() ?: return null
        val mult = if (m.groupValues[2].isNotBlank()) 1000 else 1
        return (n * mult * 100).toLong() to m.range
    }

    private fun clean(s: String) = s.replace(Regex("""(?iu)^\s*(на|за|в|во)\s+"""), "")
        .replace(Regex("\\s+"), " ").trim().trimEnd('.', ',').replaceFirstChar { it.uppercase() }

    private fun starts(t: String, vararg w: String) = w.firstOrNull { t.startsWith(it) }

    /** «… в направление Работа …», «направление "Спорт"» → (текст без этой части, название направления). */
    fun direction(text: String): Pair<String, String?> {
        val m = Regex("""(?iu)(?:^|\s)(?:в|во|для)?\s*направлени[еияю]\s+(?:[«"„“]([^»"“”]+)[»"“”]|([^\s,.]+))""").find(text) ?: return text to null
        val name = (m.groupValues[1].ifBlank { m.groupValues[2] }).trim()
        return text.removeRange(m.range).replace(Regex("\\s+"), " ").trim() to name.takeIf { it.isNotBlank() }
    }

    fun parse(raw: String, now: LocalDateTime, habits: List<Habit> = emptyList()): Result? {
        var text = raw.trim().replace(Regex("\\s+"), " ")
        if (text.isBlank()) return null
        // «добавь / создай / запиши …» — просто вежливое начало
        text = text.replaceFirst(Regex("(?iu)^(добав(?:ь|ить)|созда(?:й|ть)|постав(?:ь|ить))\\s+"), "")
        val (noDir, dir) = direction(text)
        // Явное «событие …» / «встреча …» — в календарь
        Regex("(?iu)^(событие|мероприятие)\\s+").find(noDir)?.let { m ->
            val rest = noDir.removeRange(m.range)
            val q = QuickParse.parse(rest, now)
            return Result(Kind.EVENT, clean(q?.title ?: rest), date = q?.date ?: now.toLocalDate(), time = q?.time, end = q?.end, direction = dir)
        }
        if (dir != null) {
            val q = QuickParse.parse(noDir, now)
            return Result(Kind.EVENT, clean(q?.title ?: noDir), date = q?.date ?: now.toLocalDate(), time = q?.time, end = q?.end, direction = dir)
        }
        val t = text.lowercase()

        // Явные префиксы
        starts(t, "заметка", "запиши заметку", "запомни")?.let { return Result(Kind.NOTE, clean(text.drop(it.length))) }
        starts(t, "дневник", "в дневник")?.let { return Result(Kind.JOURNAL, clean(text.drop(it.length))) }
        starts(t, "купить", "надо купить", "нужно купить", "в список покупок", "список покупок")?.let {
            val items = Shop.parse(text.drop(it.length).replace(Regex("(?iu)\\s+и\\s+"), ", "))
            if (items.isNotEmpty()) return Result(Kind.SHOP, items.joinToString(", ") { p -> p.first }, items = items)
        }

        // Вода: «выпил 2 стакана воды», «вода 300 мл», «500 мл воды»
        if (Regex("(?iu)вод[аыу]|стакан").containsMatchIn(t)) {
            val glasses = Regex("""(?iu)(\d+|один|два|три|четыре|пять)\s*стакан""").find(t)
            val ml = Regex("""(?iu)(\d+(?:[.,]\d+)?)\s*(мл|л(?![а-яё])|литр)""").find(t)
            val v = when {
                ml != null -> { val n = ml.groupValues[1].replace(',', '.').toDouble(); if (ml.groupValues[2].startsWith("мл")) n.toInt() else (n * 1000).toInt() }
                glasses != null -> words(glasses.groupValues[1]) * 250
                t.contains("стакан") -> 250
                else -> 0
            }
            if (v in 50..5000) return Result(Kind.WATER, "$v мл", ml = v)
        }
        // Вес: «вес 82,5», «вешу 80 кг»
        Regex("""(?iu)(?:вес|вешу|взвесил[а-яёa-z]*)\s*(\d{2,3}(?:[.,]\d)?)""").find(t)?.let {
            val kg = it.groupValues[1].replace(',', '.').toDouble()
            if (kg in 20.0..300.0) return Result(Kind.WEIGHT, "$kg кг", kg = kg)
        }
        // Настроение: «настроение 4», «настроение отличное»
        if (t.startsWith("настроение")) {
            val n = Regex("""[1-5]""").find(t)?.value?.toInt() ?: when {
                Regex("отличн|супер|прекрасн").containsMatchIn(t) -> 5
                Regex("хорош").containsMatchIn(t) -> 4
                Regex("нормальн|так себе|средн").containsMatchIn(t) -> 3
                Regex("плох").containsMatchIn(t) -> 2
                Regex("ужасн|отвратит").containsMatchIn(t) -> 1
                else -> 3
            }
            return Result(Kind.MOOD, "$n из 5", mood = n)
        }
        // Привычка: «сделал зарядку», «отметь медитацию»
        if (Regex("(?iu)^(сделал[а-яёa-z]*|выполнил[а-яёa-z]*|отметь|отметить|была?|был)(?![а-яё])").containsMatchIn(t)) {
            habits.filter { !it.archived }.firstOrNull { h ->
                val stem = h.name.lowercase().take(maxOf(4, h.name.length - 2))
                stem.isNotBlank() && t.contains(stem)
            }?.let { return Result(Kind.HABIT, it.name, habitId = it.id) }
        }

        // Доход
        if (Regex("(?iu)^(получил[а-яёa-z]*|пришл[аио]|зарплат|аванс|доход|заработал[а-яёa-z]*|премия|вернули)").containsMatchIn(t)) {
            amountOf(text)?.let { (kop, r) -> return Result(Kind.INCOME, clean(text.removeRange(r).replace(Regex("(?iu)^(получил[а-яёa-z]*|пришл[аио]|доход|заработал[а-яёa-z]*)"), "")), amount = kop) }
        }
        // Расход: глагол траты или сумма с валютой
        val spendVerb = Regex("(?iu)^(потратил[а-яёa-z]*|заплатил[а-яёa-z]*|купил[а-яёa-z]*|оплатил[а-яёa-z]*|трата|расход|отдал[а-яёa-z]*)").find(t)
        val withCurrency = Regex("""(?iu)\d\s*(₽|р(?![а-яё])|руб|тыс)""").containsMatchIn(t)
        if (spendVerb != null || withCurrency) {
            amountOf(text)?.let { (kop, r) ->
                var rest = text.removeRange(r)
                spendVerb?.let { v -> rest = rest.replaceFirst(Regex("(?iu)^\\s*" + Regex.escape(v.value)), "") }
                val note = clean(rest)
                return Result(Kind.EXPENSE, note, amount = kop, category = guessCategory(note))
            }
        }

        // «продукты 500», «такси 350» — слово траты и сумма без даты/времени → расход
        val cat = guessCategory(t)
        if (cat != null && !Regex("""(?iu)\d{1,2}[:.]\d{2}|\d{1,2}\s*(январ|феврал|март|апрел|ма[яй]|июн|июл|август|сентябр|октябр|ноябр|декабр)|завтра|сегодня в|послезавтра|понедельник|вторник|сред[уа]|четверг|пятниц|суббот|воскресень""").containsMatchIn(t)) {
            amountOf(text)?.takeIf { it.first >= 1000 }?.let { (kop, r) ->
                return Result(Kind.EXPENSE, clean(text.removeRange(r)), amount = kop, category = cat)
            }
        }

        // Событие или задача — по дате/времени
        val q = QuickParse.parse(text, now)
        val title = clean((q?.title ?: text).replace(Regex("(?iu)^(напомни(?:ть)?(?: мне)?|задача|надо|нужно|сделать)\\s+"), ""))
        val isMeeting = Regex("(?iu)встреч|созвон|при[её]м|врач|день рождени|концерт|кино|ужин с|обед с|собрани|тренировк").containsMatchIn(t)
        if (q?.time != null && (isMeeting || !Regex("(?iu)^(напомни|задача|надо|нужно|сделать)").containsMatchIn(t))) {
            return Result(Kind.EVENT, title, date = q.date, time = q.time, end = q.end)
        }
        return Result(Kind.TASK, title, date = if (q != null && q.date != now.toLocalDate() || q?.time != null) q?.date else null, time = q?.time)
    }

    /** Принудительно как запись выбранного типа (если угадали неверно). */
    fun asKind(kind: Kind, raw: String, now: LocalDateTime, habits: List<Habit> = emptyList()): Result {
        val prefix = when (kind) {
            Kind.EXPENSE -> "трата "; Kind.INCOME -> "получил "; Kind.SHOP -> "купить "; Kind.WATER -> "вода "
            Kind.WEIGHT -> "вес "; Kind.MOOD -> "настроение "; Kind.NOTE -> "заметка "; Kind.JOURNAL -> "дневник "
            Kind.HABIT -> "сделал "; Kind.TASK -> "задача "; Kind.EVENT -> ""
        }
        val r = parse(prefix + raw.trim(), now, habits)
        if (r != null && r.kind == kind) return r
        val q = QuickParse.parse(raw, now)
        return when (kind) {
            Kind.EVENT -> direction(raw).let { (r2, d) -> val q2 = QuickParse.parse(r2, now); Result(Kind.EVENT, clean(q2?.title ?: r2), date = q2?.date ?: now.toLocalDate(), time = q2?.time, end = q2?.end, direction = d) }
            Kind.TASK -> Result(Kind.TASK, clean(q?.title ?: raw), date = q?.date?.takeIf { it != now.toLocalDate() || q.time != null }, time = q?.time)
            else -> Result(kind, clean(raw))
        }
    }

    private fun words(s: String) = when (s.lowercase()) {
        "один" -> 1; "два" -> 2; "три" -> 3; "четыре" -> 4; "пять" -> 5; else -> s.toIntOrNull() ?: 1
    }
}
