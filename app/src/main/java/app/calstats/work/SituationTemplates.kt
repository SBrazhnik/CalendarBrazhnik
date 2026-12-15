package app.calstats.work

import java.time.LocalDate

/** Задача сценария: название и через сколько дней срок (null — без срока). */
data class ScenarioTask(val title: String, val dayOffset: Int? = null)

/** Документ, который стоит завести в рамках сценария. */
data class ScenarioDoc(val title: String, val kind: DocKind = DocKind.OTHER, val remindDays: Int = 30)

/** Жизненный сценарий: задачи со сроками, бюджет и документы. */
data class SituationTemplate(
    val name: String,
    val emoji: String,
    val tasks: List<ScenarioTask>,
    val budget: List<Pair<String, Long>> = emptyList(),
    val docs: List<ScenarioDoc> = emptyList(),
)

object SituationTemplates {
    val ALL = listOf(
        SituationTemplate("Переезд", "🚚", listOf(
            ScenarioTask("Разобрать вещи и собрать коробки", 0),
            ScenarioTask("Упаковать хрупкое отдельно", 1),
            ScenarioTask("Договориться с грузчиками и транспортом", 3),
            ScenarioTask("Переоформить доставки и адреса", 5),
            ScenarioTask("Сообщить о смене адреса в важные места", 7),
            ScenarioTask("Разобрать вещи на новом месте", 14),
        ), budget = listOf(
            "Грузчики и транспорт" to 15000, "Коробки и упаковка" to 3000, "Новая мебель и мелочи" to 20000,
        ), docs = listOf(
            ScenarioDoc("Договор аренды", DocKind.CONTRACT, 30),
            ScenarioDoc("Показания счётчиков на новом месте", DocKind.OTHER, 14),
        )),
        SituationTemplate("Ремонт", "🔧", listOf(
            ScenarioTask("Замерить помещение и составить смету", 0),
            ScenarioTask("Закупить материалы", 7),
            ScenarioTask("Договориться с мастерами", 5),
            ScenarioTask("Согласовать сроки этапов", 5),
            ScenarioTask("Проверить электрику и сантехнику", 21),
            ScenarioTask("Принять работу и собрать чеки", 45),
        ), budget = listOf(
            "Материалы" to 60000, "Работы мастеров" to 50000, "Мебель и сантехника" to 40000,
        ), docs = listOf(
            ScenarioDoc("Договор с мастерами", DocKind.CONTRACT, 30),
            ScenarioDoc("Чеки и гарантии на материалы", DocKind.WARRANTY, 14),
        )),
        SituationTemplate("Свадьба", "💍", listOf(
            ScenarioTask("Составить список гостей", 0),
            ScenarioTask("Выбрать дату и площадку", 7),
            ScenarioTask("Подать заявление в ЗАГС", 14),
            ScenarioTask("Костюм и платье", 30),
            ScenarioTask("Фотограф и видеограф", 30),
            ScenarioTask("Меню и торт", 45),
        ), budget = listOf(
            "Площадка и банкет" to 150000, "Фото и видео" to 40000, "Одежда" to 30000, "Торт и декор" to 15000,
        ), docs = listOf(
            ScenarioDoc("Договор с площадкой", DocKind.CONTRACT, 30),
            ScenarioDoc("Договор с фотографом", DocKind.CONTRACT, 30),
        )),
        SituationTemplate("Рождение ребёнка", "👶", listOf(
            ScenarioTask("Оформить документы и больничный", 0),
            ScenarioTask("Кроватка, коляска и мелочи", 14),
            ScenarioTask("Сумка в роддом", 30),
            ScenarioTask("Выбрать имя", 14),
            ScenarioTask("Оформить пособия", 60),
            ScenarioTask("Записаться к врачу на первые осмотры", 14),
        ), budget = listOf(
            "Коляска и кроватка" to 40000, "Вещи и подгузники" to 20000, "Сумка в роддом" to 10000,
        ), docs = listOf(
            ScenarioDoc("Свидетельство о рождении", DocKind.BIRTH, 14),
            ScenarioDoc("Полис ОМС", DocKind.OMS, 30),
            ScenarioDoc("СНИЛС", DocKind.SNILS, 30),
        )),
        SituationTemplate("Отпуск", "✈", listOf(
            ScenarioTask("Выбрать даты и маршрут", 0),
            ScenarioTask("Купить билеты", 3),
            ScenarioTask("Забронировать жильё", 7),
            ScenarioTask("Проверить документы и визы", 14),
            ScenarioTask("Оформить страховку", 14),
            ScenarioTask("Собрать вещи по списку", 1),
        ), budget = listOf(
            "Билеты" to 40000, "Жильё" to 50000, "Страховка" to 3000, "Развлечения и еда" to 30000,
        ), docs = listOf(
            ScenarioDoc("Загранпаспорт", DocKind.INTL_PASSPORT, 60),
            ScenarioDoc("Виза", DocKind.VISA, 30),
            ScenarioDoc("Страховка", DocKind.INSURANCE, 30),
        )),
        SituationTemplate("Учёба", "🎓", listOf(
            ScenarioTask("Выбрать курс или программу", 0),
            ScenarioTask("Составить расписание занятий", 3),
            ScenarioTask("Подготовить материалы и книги", 7),
            ScenarioTask("Договориться об оплате", 7),
            ScenarioTask("Настроить место для занятий", 3),
            ScenarioTask("Назначить время для повторения", 1),
        ), budget = listOf(
            "Оплата обучения" to 50000, "Материалы и книги" to 5000,
        ), docs = listOf(
            ScenarioDoc("Договор на обучение", DocKind.CONTRACT, 30),
        )),
        SituationTemplate("Покупка автомобиля", "🚗", listOf(
            ScenarioTask("Определить бюджет и список моделей", 0),
            ScenarioTask("Сравнить предложения и проверить историю", 7),
            ScenarioTask("Осмотреть машину и проехать", 14),
            ScenarioTask("Оформить договор и страховку", 21),
            ScenarioTask("Поставить на учёт", 30),
            ScenarioTask("Сделать первое ТО", 45),
        ), budget = listOf(
            "Автомобиль" to 800000, "Страховка и учёт" to 30000, "Первое ТО" to 15000,
        ), docs = listOf(
            ScenarioDoc("Договор купли-продажи", DocKind.CONTRACT, 30),
            ScenarioDoc("СТС / ПТС", DocKind.STS, 30),
            ScenarioDoc("ОСАГО", DocKind.OSAGO, 30),
        )),
        SituationTemplate("Покупка недвижимости", "🏠", listOf(
            ScenarioTask("Определить бюджет и район", 0),
            ScenarioTask("Собрать документы для ипотеки", 14),
            ScenarioTask("Проверить объект и историю", 30),
            ScenarioTask("Договориться о сделке", 45),
            ScenarioTask("Подписать договор и зарегистрировать", 60),
            ScenarioTask("Принять квартиру и ключи", 75),
        ), budget = listOf(
            "Первый взнос" to 1000000, "Сделка и оформление" to 50000, "Ремонт и мебель" to 100000,
        ), docs = listOf(
            ScenarioDoc("Договор купли-продажи", DocKind.CONTRACT, 30),
            ScenarioDoc("Выписка ЕГРН", DocKind.OTHER, 30),
            ScenarioDoc("Страховка", DocKind.INSURANCE, 30),
        )),
        SituationTemplate("Подготовка к праздникам", "🎉", listOf(
            ScenarioTask("Составить список гостей", 0),
            ScenarioTask("Придумать подарки", 7),
            ScenarioTask("Продумать меню", 7),
            ScenarioTask("Купить продукты", 2),
            ScenarioTask("Украсить дом", 1),
            ScenarioTask("Поздравить близких", 0),
        ), budget = listOf(
            "Подарки" to 20000, "Продукты и напитки" to 10000, "Украшения" to 5000,
        )),
        SituationTemplate("Смена работы", "💼", listOf(
            ScenarioTask("Обновить резюме и портфолио", 0),
            ScenarioTask("Собрать отклики и пройти интервью", 14),
            ScenarioTask("Согласовать условия и дату выхода", 30),
            ScenarioTask("Оформить документы на новом месте", 35),
            ScenarioTask("Передать дела на старом месте", 40),
            ScenarioTask("Настроить рабочие доступы и место", 42),
        ), docs = listOf(
            ScenarioDoc("Договор с новым работодателем", DocKind.CONTRACT, 30),
        )),
    )

    /** Добавить задачи сценария в проект, бюджет — заметкой с чек-листом, документы — в «Документы». Возвращает (пространство, задач). */
    fun apply(w0: Workspace, t: SituationTemplate, projectId: String?, today: LocalDate = LocalDate.now()): Pair<Workspace, Int> {
        val p = w0.project(projectId) ?: w0.projects.firstOrNull { !it.archived } ?: return w0 to 0
        var w = w0
        var n = 0
        t.tasks.forEach { task ->
            val due = task.dayOffset?.let { today.plusDays(it.toLong()).toString() }
            val (w2, _) = WorkOps.createIssue(
                w,
                Issue(id = newId(), projectId = p.id, number = 0, title = task.title, type = IssueType.TASK, due = due),
            )
            w = w2
            n++
        }
        if (t.budget.isNotEmpty()) {
            val total = t.budget.sumOf { it.second }
            val note = Note(
                id = newId(),
                title = "Бюджет: ${t.name}",
                body = "План расходов на «${t.name}». Итого: ${SplitMath.money(total)}. Отмечайте статьи по мере оплаты — список можно дополнить.",
                checklist = t.budget.map { CheckItem(id = newId(), text = "${it.first} — ${SplitMath.money(it.second)}") },
                source = "Шаблон ситуации",
            )
            w = WorkOps.upsertNote(w, note)
        }
        t.docs.forEach { d ->
            w = w.copy(documents = w.documents + Document(
                id = newId(), kind = d.kind, title = d.title, remindDays = d.remindDays,
                note = "Из шаблона «${t.name}»: заполните номер и срок, добавьте фото",
            ))
        }
        return w to n
    }
}
