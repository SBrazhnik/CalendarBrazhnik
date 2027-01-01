package app.calstats

import android.Manifest
import kotlinx.serialization.json.*
import kotlin.math.roundToInt
import android.app.Application
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import app.calstats.widget.CalendarWidget
import app.calstats.widget.TasksWidget
import app.calstats.health.HealthLink
import app.calstats.work.HealthSnapshot
import app.calstats.work.NoteOcrScheduler
import app.calstats.work.BankImport
import app.calstats.work.Issue
import app.calstats.work.NoteImport
import app.calstats.work.PALETTE
import app.calstats.work.Project
import app.calstats.work.Wish
import app.calstats.work.newId
import app.calstats.work.ME
import app.calstats.work.WorkLog
import app.calstats.work.Status
import app.calstats.work.WorkOps
import app.calstats.work.WorkStore
import app.calstats.work.Workspace
import java.time.LocalDate
import java.time.ZoneId

/** Режим нижней части модуля «Календарь». */
enum class CalView(val title: String, val days: Int) {
    LIST("Список", 0), DAY("День", 1), THREE("3 дня", 3), WEEK("Неделя", 7), SCHEDULE("Расписание", 0),
}

/** Снимок состояния модулей — для жеста «назад». */
data class NavSnap(val tab: Tab, val calView: CalView, val taskView: String, val projectId: String?, val sub: Map<String, Any?> = emptyMap())

/**
 * Главная и модули приложения. Новый модуль = новая строка здесь + его экран;
 * включение, порядок и место в нижней панели настраиваются в «Модулях».
 */
enum class Tab(val title: String, val description: String) {
    HOME("Главная", ""),
    CALENDAR("Календарь", "События Google Календаря, учёт алкоголя"),
    TASKS("Задачи", "Проекты, доска, спринты, учёт времени"),
    FINANCE("Финансы", "Счета, бюджеты, подписки, цели, импорт выписок"),
    HABITS("Привычки", "Ежедневные отметки, серии, учёт алкоголя"),
    HEALTH("Здоровье", "Питание, вода, вес, шаги и сон из Samsung Health"),
    DOCS("Документы", "Паспорта, права, полисы, гарантии, подписки и их сроки"),
    ACCOUNTS("Подключения", "Samsung Health, Google, Яндекс, Telegram и другие учётные записи"),
    SHOPPING("Покупки", "Списки покупок: продукты, аптека, дом — отмечайте в магазине"),
    CARDS("Карты", "Бонусные и скидочные карты магазинов: штрихкод на кассе"),
    GOALS("Цели", "Цели на год по сферам жизни: шаги и прогресс"),
    JOURNAL("Дневник", "Запись дня, благодарности и лучший момент"),
    CAR("Авто", "Заправки, ТО, расходы, расход топлива и пробег"),
    HOME_UTIL("Дом", "Показания счётчиков по домам и квартирам"),
    PETS("Питомцы", "Прививки, обработки, ветеринар и вес питомцев"),
    PROPERTY("Имущество", "Техника, мебель и гаджеты: стоимость, гарантия, плановые работы и серийный номер"),
    PANTRY("Запасы", "Продукты и бытовая химия дома: сроки годности и список покупок"),
    FAMILY("Семья", "Семейное пространство: задания, домашние дела, покупки и общие деньги"),
    AI("Помощник", "ИИ-помощник: вопросы о финансах, задачах, календаре, привычках и здоровье"),
    WARDROBE("Гардероб", "Одежда и обувь: стоимость, сезон, частота носки и цена одной носки"),
    GUIDE("Инструкции", "Как пользоваться каждым модулем — по шагам с картинками"),
    MONEY("Общие расходы", "Общие чеки с близкими — отдельный модуль, не входит в личные финансы"),
    ANALYSIS("Анализ", "Дни и часы по направлениям"),
    WISHES("Желания", "Списки желаний и подарков"),
    NOTES("Заметки", "Заметки, чек-листы, импорт из других приложений"),
    MEALS("Меню", "Меню на неделю, рецепты и список продуктов одним нажатием"),
    WORKOUTS("Тренировки", "Упражнения, подходы и веса, прогресс и рекорды"),
    TRIPS("Поездки", "Чек-лист вещей, брони, бюджет поездки, проверка документов"),
    READING("Чтение", "Книги и курсы: прогресс, цель на год, серия дней"),
    CHORES("Дела по дому", "Уборка и регулярные дела по графику, очередь в семье"),
    PLANTS("Растения", "Полив и подкормка по расписанию"),
    PARCELS("Посылки", "Трек-номера и коды получения; «можно забрать» — сами из уведомлений магазинов"),
    MOVIES("Кино", "Что посмотреть, просмотры, сериалы по сериям, оценки Кинопоиска и IMDb"),
    CHILDREN("Дети", "Профиль ребёнка, рост и вес, прививки и поручения со звёздочками"),
    MESSAGES("Чат", "Личные сообщения пользователям zritm.ru со сквозным шифрованием"),
    PEOPLE("Близкие", "Кому пора позвонить, дни рождения, идеи подарков, поздравления в один тап"),
    DEV("Доработка", "Идеи, ошибки и вопросы разработчику — с ответами. Свой пароль"),
    ;

    val isModule: Boolean get() = this != HOME

    companion object {
        val modules: List<Tab> get() = entries.filter { it.isModule }
    }
}

sealed interface Screen {
    data object Main : Screen
    data class Direction(val key: String) : Screen
    data class Edit(
        val eventId: Long? = null,
        val instanceBegin: Long? = null,
        val instanceEnd: Long? = null,
        val presetColor: Int? = null,
        val presetDate: LocalDate? = null,
        val presetStart: java.time.LocalDateTime? = null,
        val presetAllDay: Boolean = false,
        val presetTitle: String? = null,
        val presetEnd: java.time.LocalDateTime? = null,
    ) : Screen
    data object Colors : Screen
    /** Временная корзина удалённых событий календаря. */
    data object CalendarTrash : Screen
    data object Profile : Screen
    data object About : Screen
    data class DocEdit(val id: String?) : Screen
    data class IssueDetail(val id: String) : Screen
    data object People : Screen
    data object SharedProjects : Screen
    data class ProjectEdit(val id: String?, val sharedDefault: Boolean = false) : Screen
    data class Book(val id: String) : Screen
    data class ExpenseEdit(val bookId: String, val expenseId: String?) : Screen
    data class Settings(val tab: Int = 1) : Screen
    data object NotifCenter : Screen
    data object HealthDiag : Screen
    /** Категории финансов — настройка, а не раздел финансов. */
    data object FinanceCategories : Screen
    /** Инструменты администратора — вкладка объединённого экрана «Профиль и настройки». */
    data object AdminTools : Screen
    data object Search : Screen
    data object Trash : Screen
    data class Reader(val bookId: String) : Screen
    data object Modules : Screen
    data class NoteEdit(val id: String) : Screen
    data class WishListDetail(val id: String) : Screen
    /** Связь с разработчиком: обратная связь (чат) и сообщения. */
    data class Feedback(val news: Boolean = false) : Screen
}

/** Тема оформления. */
enum class TileSize(val title: String) { SMALL("Маленькая"), MEDIUM("Средняя"), LARGE("Большая") }

val FIN_OVERVIEW_KEYS = listOf(
    "hero", "map", "bank", "salary", "savings", "capital", "debts",
    "trends", "donut", "bars", "budgets", "upcoming", "recent",
)

enum class ThemeMode(val title: String, val description: String) {
    SYSTEM("Как в системе", "Днём светлая, ночью «Лес»"),
    LIGHT("Светлая", "Светло-серый фон, белые карточки, чернильный и лавандовый"),
    DARK("Тёмная", "Ночной синий, графитовые карточки, лавандовый акцент"),
    FOREST("Лес", "Тёмно-зелёная: лес, латунь и пергамент"),
}

/** Текст, присланный из другого приложения через «Поделиться». */
data class SharedText(val text: String, val subject: String?, val source: String)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = CalendarRepository(app)
    private val store = DataStore(app)
    private val workStore = WorkStore(app)
    private val sobrietyStore = SobrietyStore(app)
    private val resolver = app.contentResolver

    init {
        // Старые открытые фото и документы шифруются при первом запуске (ключ Android Keystore).
        viewModelScope.launch(Dispatchers.IO) { runCatching { AtRestFiles.migrate(getApplication<Application>()) } }
        NoteOcrScheduler.schedule(app)
        ChatNotify.schedule(app)
    }

    val zone: ZoneId get() = ZoneId.systemDefault()

    /** Сколько лет истории загружаем для статистики «за всё время». */
    private val historyYears = 15L
    val loadStart: LocalDate = LocalDate.now().withDayOfYear(1).minusYears(historyYears)
    val loadEnd: LocalDate = LocalDate.now().withDayOfYear(1).plusYears(3)

    var hasPermission by mutableStateOf(checkPermission())
        private set
    var loading by mutableStateOf(false)
        private set
    var loadedOnce by mutableStateOf(false)
        private set
    var calendars by mutableStateOf<List<CalendarInfo>>(emptyList())
    /** Все цвета, которые есть у календарей и их сервисов (Google, Samsung и др.) — даже без событий. */
    var vendorColors by mutableStateOf<List<Int>>(emptyList())
        private set
    var instances by mutableStateOf<List<EventInstance>>(emptyList())
        private set
    var data by mutableStateOf(store.load())
        private set
    var period by mutableStateOf(Period.initial(LocalDate.now()))
    var today by mutableStateOf(LocalDate.now())
        private set
    var now by mutableLongStateOf(System.currentTimeMillis())
        private set
    var message by mutableStateOf<String?>(null)

    val stack = mutableStateListOf<Screen>(Screen.Main)

    private val uiPrefs = app.getSharedPreferences("calstats_ui", android.content.Context.MODE_PRIVATE)

    /** История переходов между модулями и видами: «назад» возвращает к предыдущему. */
    private val navHistory = mutableListOf<NavSnap>()
    private var restoring = false
    private fun snap() = NavSnap(tabState, calViewState, taskViewState, projectState, subViews.toMap())

    /** Внутренние вкладки модулей (Обзор/Долги, Сегодня/История…) — тоже попадают в историю «назад». */
    val subViews = androidx.compose.runtime.mutableStateMapOf<String, Any?>()
    fun setSubView(key: String, v: Any?) {
        if (subViews[key] == v) return
        val before = snap()
        subViews[key] = v
        record(before)
    }
    private fun record(before: NavSnap) {
        if (restoring || before == snap()) return
        navHistory += before
        if (navHistory.size > 40) navHistory.removeAt(0)
    }

    // ---------- модули ----------

    private fun loadTabs(key: String, default: List<Tab>): List<Tab> =
        uiPrefs.getString(key, null)?.split(",")?.mapNotNull { n -> Tab.entries.firstOrNull { it.name == n } } ?: default

    /** Порядок модулей (новые модули добавляются в конец). */
    var moduleOrder by mutableStateOf(
        loadTabs("modules_order", Tab.modules).let { saved ->
            val list = saved.filter { it.isModule }.toMutableList()
            // Финансы встают сразу после Задач, остальные новые — в конец.
            if (Tab.FINANCE !in list) list.add((list.indexOf(Tab.TASKS) + 1).coerceIn(0, list.size), Tab.FINANCE)
            if (Tab.HABITS !in list) list.add((list.indexOf(Tab.FINANCE) + 1).coerceIn(0, list.size), Tab.HABITS)
            if (Tab.HEALTH !in list) list.add((list.indexOf(Tab.HABITS) + 1).coerceIn(0, list.size), Tab.HEALTH)
            if (Tab.DOCS !in list) list.add((list.indexOf(Tab.HEALTH) + 1).coerceIn(0, list.size), Tab.DOCS)
            list + Tab.modules.filter { it !in list }
        },
    )
        private set
    var disabledModules by mutableStateOf(
        loadTabs("modules_disabled", emptyList()).toSet().let { d ->
            // Авто, Дом и Питомцы нужны не всем — включаются в «Модулях».
            var r = d
            if (!uiPrefs.getBoolean("migr_life", false)) {
                r = r + listOf(Tab.CAR, Tab.HOME_UTIL, Tab.PETS)
                uiPrefs.edit().putBoolean("migr_life", true).putString("modules_disabled", r.joinToString(",") { it.name }).apply()
            }
            // Новые модули включаются по желанию в меню («Порядок») или в «Модулях».
            if (!uiPrefs.getBoolean("migr_extra6", false)) {
                r = r + listOf(Tab.MEALS, Tab.WORKOUTS, Tab.TRIPS, Tab.READING, Tab.CHORES, Tab.PLANTS)
                uiPrefs.edit().putBoolean("migr_extra6", true).putString("modules_disabled", r.joinToString(",") { it.name }).apply()
            }
            // «Доработка» — для владельца приложения, включается в «Модулях»
            if (!uiPrefs.getBoolean("migr_dev", false)) {
                r = r + Tab.DEV
                uiPrefs.edit().putBoolean("migr_dev", true).putString("modules_disabled", r.joinToString(",") { it.name }).apply()
            }
            r
        },
    )
        private set
    /** Модули, которые НЕ показываются в нижней панели (по умолчанию там первые четыре). */
    var unpinnedModules by mutableStateOf(
        loadTabs("modules_unpinned", listOf(Tab.WISHES, Tab.NOTES, Tab.MONEY, Tab.HABITS, Tab.HEALTH, Tab.DOCS)).toSet().let { saved ->
            // Один раз освобождаем место в панели под Финансы: Расходы открываются с Главной и из Финансов.
            var r = saved
            if (!uiPrefs.getBoolean("migr_finance", false)) {
                uiPrefs.edit().putBoolean("migr_finance", true).apply()
                r = r + Tab.MONEY
            }
            if (!uiPrefs.getBoolean("migr_habits", false)) {
                uiPrefs.edit().putBoolean("migr_habits", true).apply()
                r = r + Tab.HABITS
            }
            if (!uiPrefs.getBoolean("migr_health", false)) {
                uiPrefs.edit().putBoolean("migr_health", true).apply()
                r = r + Tab.HEALTH
            }
            if (!uiPrefs.getBoolean("migr_docs", false)) {
                uiPrefs.edit().putBoolean("migr_docs", true).apply()
                r = r + Tab.DOCS
            }
            r
        },
    )
        private set

    val enabledModules: List<Tab> get() = moduleOrder.filter { it !in disabledModules }

    /** NFC-метка, которую сейчас пишем (URI zritm://nfc/…); null — в обычном режиме чтения. */
    var nfcWritePayload by mutableStateOf<String?>(null)

    /** Касание NFC-метки: выполнить действие, записанное на метке. */
    fun handleNfc(uri: String) {
        val path = uri.removePrefix("zritm://").removePrefix("nfc/").trim('/')
        val parts = path.split('/')
        when (parts.firstOrNull()) {
            "habit" -> {
                val h = work.habits.firstOrNull { it.id == parts.getOrNull(1) }
                if (h == null) message = "Привычка с этой метки не найдена"
                else {
                    updateWork { app.calstats.work.HabitOps.tap(it, h, today) }
                    message = "✓ ${h.name}"
                }
            }
            "chore" -> {
                val c = work.chores.firstOrNull { it.id == parts.getOrNull(1) }
                if (c == null) message = "Дело с этой метки не найдено"
                else {
                    updateWork { x -> x.copy(chores = x.chores.map { if (it.id == c.id) app.calstats.work.Chores.done(it, today) else it }) }
                    message = "✓ ${c.title}"
                }
            }
            "water" -> message = "✓ " + applySmart(app.calstats.work.SmartInput.Result(app.calstats.work.SmartInput.Kind.WATER, "250 мл", ml = 250))
            "quick" -> {
                stack.clear(); stack.add(Screen.Main); tab = Tab.HOME; quickInput = true
            }
            else -> message = "NFC-метка не распознана"
        }
    }

    /** Мастер первоначальной настройки — показывается один раз. */
    var onboarding by mutableStateOf(!uiPrefs.getBoolean("onboarded", false))

    // ---------- ИИ-помощник (опционально, свой ключ) ----------
    data class AiMsg(val fromUser: Boolean, val text: String)
    /** Действие, предложенное моделью: пользователь подтверждает — запись создаётся. */
    data class AiAction(
        val type: String, val text: String, val amount: Long = 0, val category: String? = null,
        val date: String? = null, val time: String? = null, val end: String? = null, val items: List<String> = emptyList(),
        val slot: String? = null, val steps: String? = null,
    )
    private val aiPrefs get() = getApplication<android.app.Application>().getSharedPreferences("ai", android.content.Context.MODE_PRIVATE)
    var aiEndpoint by mutableStateOf(aiPrefs.getString("endpoint", "https://api.openai.com/v1") ?: "https://api.openai.com/v1")
        private set
    var aiKey by mutableStateOf(
        run {
            val raw = aiPrefs.getString("key", "") ?: ""
            if (raw.isNotEmpty() && !SecretBox.isEncrypted(raw)) {
                runCatching { aiPrefs.edit().putString("key", SecretBox.encrypt(raw)).apply() }
            }
            SecretBox.read(raw) ?: ""
        }
    )
        private set
    var aiModel by mutableStateOf(aiPrefs.getString("model", "gpt-4o-mini") ?: "gpt-4o-mini")
        private set
    var aiModules by mutableStateOf((aiPrefs.getString("modules", "finance,tasks,calendar,habits,health,food") ?: "").split(',').filter { it.isNotBlank() }.toSet())
        private set
    var aiMessages by mutableStateOf<List<AiMsg>>(emptyList())
    var aiBusy by mutableStateOf(false)
        private set
    var aiError by mutableStateOf<String?>(null)
    var aiActions by mutableStateOf<List<AiAction>>(emptyList())

    fun setAiConfig(endpoint: String, key: String, model: String) {
        val e = endpoint.trim(); val k = key.trim(); val m = model.trim()
        aiPrefs.edit().putString("endpoint", e).putString("key", if (k.isEmpty()) "" else SecretBox.encrypt(k)).putString("model", m).apply()
        aiEndpoint = e; aiKey = k; aiModel = m
    }

    fun saveAiModules(s: Set<String>) {
        aiPrefs.edit().putString("modules", s.joinToString(",")).apply()
        aiModules = s
    }

    fun aiClear() { aiMessages = emptyList(); aiError = null; aiActions = emptyList() }

    /** Короткая сводка выбранных модулей — то, что уходит в модель вместе с вопросом. */
    fun aiContext(mods: Set<String>): String = buildString {
        appendLine("Ты — помощник в приложении «Зелёный ритм» (личный органайзер). Отвечай по-русски, коротко и по делу. Опирайся только на данные ниже; если данных нет — прямо скажи об этом.")
        appendLine("Сегодня: $today.")
        if ("finance" in mods) {
            val month = java.time.YearMonth.from(today)
            val txs = work.transactions.filter { java.time.YearMonth.from(it.localDate) == month }
            val money = { v: Long -> app.calstats.work.SplitMath.money(v) }
            appendLine("Финансы за месяц: расходы ${money(txs.filter { it.type == app.calstats.work.TxType.EXPENSE }.sumOf { it.amount })}, доходы ${money(txs.filter { it.type == app.calstats.work.TxType.INCOME }.sumOf { it.amount })}.")
            val top = txs.filter { it.type == app.calstats.work.TxType.EXPENSE }.groupBy { work.category(it.categoryId)?.name ?: "Без категории" }
                .mapValues { e -> e.value.sumOf { it.amount } }.entries.sortedByDescending { it.value }.take(5)
            if (top.isNotEmpty()) appendLine("Топ категорий расходов: " + top.joinToString { "${it.key} ${money(it.value)}" })
            val next = work.recurrings.filter { it.active }.sortedBy { it.nextDate }.take(5)
            if (next.isNotEmpty()) appendLine("Ближайшие платежи: " + next.joinToString { "${it.name} ${money(it.amount)} — ${it.nextDate}" })
        }
        if ("tasks" in mods) {
            val open = work.issues.filter { it.status != app.calstats.work.Status.DONE }
            appendLine("Задач открыто: ${open.size}, просрочено: ${open.count { it.dueDate?.isBefore(today) == true }}.")
            open.filter { it.assigneeId == app.calstats.work.ME }.sortedBy { it.dueDate ?: LocalDate.MAX }.take(8).forEach {
                appendLine("• ${it.title}" + (it.dueDate?.let { d -> " — до $d" } ?: ""))
            }
        }
        if ("calendar" in mods) {
            val byDay = eventsByDay()
            appendLine("Сегодня событий: ${byDay[today]?.size ?: 0}.")
            byDay[today].orEmpty().sortedBy { it.begin }.take(8).forEach { e ->
                appendLine("• ${app.calstats.Fmt.time(java.time.Instant.ofEpochMilli(e.begin).atZone(zone).toLocalTime())} ${e.title}")
            }
        }
        if ("habits" in mods) {
            work.habits.filter { !it.archived }.take(10).forEach { h ->
                val v = app.calstats.work.HabitMath.values(work.habitLogs, h.id)[today] ?: 0
                appendLine("Привычка: ${h.name} — сегодня $v/${h.target}")
            }
        }
        if ("health" in mods) {
            health?.let { h ->
                val i = h.days.indexOf(today)
                if (i >= 0) {
                    appendLine(
                        "Здоровье: шаги ${h.steps.getOrElse(i) { 0 }}, сон ${h.sleepMin.getOrElse(i) { 0 }} мин" +
                            (h.restingHr?.let { ", пульс в покое $it" } ?: "") + (h.weightKg?.let { ", вес $it кг" } ?: ""),
                    )
                    val from = (i - 6).coerceAtLeast(0)
                    val recent = from..i
                    appendLine("Здоровье по дням за последние ${recent.count()} дн.: " + recent.joinToString("; ") { idx ->
                        "${h.days.getOrNull(idx)} шаги ${h.steps.getOrElse(idx) { 0 }}, сон ${h.sleepMin.getOrElse(idx) { 0 }} мин"
                    })
                    val stepVals = recent.map { h.steps.getOrElse(it) { 0 } }.filter { it > 0 }
                    val sleepVals = recent.map { h.sleepMin.getOrElse(it) { 0 } }.filter { it > 0 }
                    if (stepVals.isNotEmpty() || sleepVals.isNotEmpty()) {
                        appendLine("Среднее за эти дни: шаги ${if (stepVals.isEmpty()) "нет данных" else stepVals.average().toInt().toString()}, сон ${if (sleepVals.isEmpty()) "нет данных" else sleepVals.average().toInt().toString() + " мин"}.")
                    }
                    appendLine("Используй эти дневные данные для вопросов вроде «сколько шагов за 4 дня» или «сколько вчера прошёл». Давай полезные бытовые советы по сну, шагам, питанию и тренировкам на основе этих цифр и целей; не ставь медицинских диагнозов и честно говори, если данных мало.")
                }
            }
        }
        if ("notes" in mods) appendLine("Заметок: ${work.notes.count { !it.archived }}.")
        if ("food" in mods) {
            val st = work.stock.sortedBy { it.expires ?: "9999" }
            if (st.isNotEmpty()) {
                appendLine("Дома (запасы): " + st.take(40).joinToString("; ") { s -> s.name + (if (s.qty.isNotBlank()) " (${s.qty})" else "") + (s.expires?.let { e -> ", до $e" } ?: "") })
            }
            if (work.recipes.isNotEmpty()) {
                appendLine("Рецепты: " + work.recipes.take(25).joinToString("; ") { r -> r.title + " [" + r.ingredients.joinToString(", ") { it.name } + "]" })
            }
            val todayFood = work.foodLog.filter { it.date == today.toString() }
            if (todayFood.isNotEmpty()) {
                val t = app.calstats.work.HealthMath.totals(todayFood)
                appendLine("Съедено сегодня: ${t.kcal.roundToInt()} ккал, белки ${t.protein.roundToInt()} г, жиры ${t.fat.roundToInt()} г, углеводы ${t.carbs.roundToInt()} г.")
            }
            work.healthProfile?.let { hp ->
                val n = app.calstats.work.HealthMath.norms(hp, today)
                appendLine("Норма на сегодня: ${n.kcal} ккал, белки ${n.protein} г, жиры ${n.fat} г, углеводы ${n.carbs} г.")
            }
        }
        if ("family" in mods) {
            val fam = work.people.filter { it.id != app.calstats.work.ME && it.family }
            if (fam.isNotEmpty()) appendLine("Члены семьи: " + fam.joinToString { it.name })
        }
        appendLine("Ты можешь предлагать действия. Если пользователь просит что-то добавить, создать или записать (задачу, расход, доход, покупки, заметку, событие) либо в его сообщении перечислено несколько таких записей — ответь ТОЛЬКО валидным JSON без markdown и без пояснений:")
        appendLine("{\"answer\":\"краткий ответ пользователю\",\"actions\":[{\"type\":\"task|expense|income|shopping|note|event|menu|recipe\",\"text\":\"...\",\"amount\":0,\"category\":\"...\",\"date\":\"YYYY-MM-DD\",\"time\":\"HH:MM\",\"end\":\"HH:MM\",\"items\":[\"молоко\"],\"slot\":\"LUNCH\",\"steps\":\"...\"}]}")
        appendLine("menu — добавить блюдо в меню: text — название блюда, date, slot: BREAKFAST|LUNCH|DINNER|SNACK. recipe — новый рецепт: text — название, items — ингредиенты (\"Курица — 300 г\"), steps — как готовить, amount — ккал на порцию.")
        appendLine("Если спрашивают, что приготовить или что купить, — выбирай из запасов и рецептов; отмечай продукты с истекающим сроком; чего не хватает, можешь предложить добавить в покупки. Если действия не нужны — верни {\"answer\":\"...\",\"actions\":[]}. Даты считай от сегодняшней; поля, которых нет, не добавляй. Текст действий — короткий, на русском.")
    }

    /** Разбор ответа модели: JSON {answer, actions}; если модель ответила обычным текстом — он и есть ответ. */
    private fun parseAiReply(raw: String): Pair<String, List<AiAction>> {
        val text = raw.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        val start = text.indexOf('{')
        val end = text.lastIndexOf('}')
        if (start < 0 || end <= start) return raw to emptyList()
        return try {
            val o = Json.parseToJsonElement(text.substring(start, end + 1)).jsonObject
            val answer = (o["answer"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: raw
            val arr = (o["actions"] as? JsonArray) ?: JsonArray(emptyList())
            val actions = arr.mapNotNull { e ->
                val a = e as? JsonObject ?: return@mapNotNull null
                val type = (a["type"] as? JsonPrimitive)?.contentOrNull?.lowercase() ?: return@mapNotNull null
                AiAction(
                    type = type,
                    text = (a["text"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                    amount = (a["amount"] as? JsonPrimitive)?.longOrNull ?: 0,
                    category = (a["category"] as? JsonPrimitive)?.contentOrNull,
                    date = (a["date"] as? JsonPrimitive)?.contentOrNull,
                    time = (a["time"] as? JsonPrimitive)?.contentOrNull,
                    end = (a["end"] as? JsonPrimitive)?.contentOrNull,
                    items = (a["items"] as? JsonArray)?.mapNotNull { i -> (i as? JsonPrimitive)?.contentOrNull } ?: emptyList(),
                    slot = (a["slot"] as? JsonPrimitive)?.contentOrNull,
                    steps = (a["steps"] as? JsonPrimitive)?.contentOrNull,
                )
            }
            answer to actions
        } catch (e: Exception) { raw to emptyList() }
    }

    /** Подтверждение действия помощника: создаёт запись через общий быстрый ввод. */
    fun aiApply(a: AiAction) {
        val date = a.date?.let { runCatching { java.time.LocalDate.parse(it.take(10)) }.getOrNull() }
        if (a.type == "menu") {
            val title = a.text.trim()
            if (title.isBlank()) { message = "Не понял блюдо для меню"; return }
            val slot = app.calstats.work.MealSlot.entries.firstOrNull {
                it.name.equals(a.slot.orEmpty(), true) || it.title.equals(a.slot.orEmpty(), true)
            } ?: app.calstats.work.MealSlot.LUNCH
            val day = date ?: today
            aiActions = aiActions.filter { it != a }
            updateWork { ws ->
                val rec = ws.recipes.firstOrNull { it.title.equals(title, true) }
                    ?: ws.recipes.firstOrNull { it.title.contains(title, true) || title.contains(it.title, true) }
                ws.copy(mealPlans = ws.mealPlans + app.calstats.work.MealPlan(app.calstats.work.newId(), day.toString(), slot, rec?.id, title))
            }
            message = "🍽 ${slot.title}: $title"
            return
        }
        if (a.type == "recipe") {
            val title = a.text.trim()
            if (title.isBlank()) { message = "Не понял название рецепта"; return }
            val ings = a.items.map { l ->
                val p = l.trim().split(Regex("\\s+[—–-]\\s+|:\\s*"), limit = 2)
                app.calstats.work.RecipeIng(p[0].trim(), p.getOrNull(1)?.trim().orEmpty())
            }.filter { it.name.isNotBlank() }
            aiActions = aiActions.filter { it != a }
            updateWork { ws ->
                ws.copy(recipes = ws.recipes + app.calstats.work.Recipe(
                    app.calstats.work.newId(), title, ingredients = ings, steps = a.steps.orEmpty(),
                    kcal = a.amount.toInt().takeIf { it > 0 }, source = "Помощник",
                ))
            }
            message = "🍲 Рецепт добавлен: $title"
            return
        }
        fun tm(s: String?): java.time.LocalTime? = s?.let { runCatching { java.time.LocalTime.parse(it.trim().padStart(5, '0')) }.getOrNull() }
        val r = when (a.type) {
            "task" -> app.calstats.work.SmartInput.Result(app.calstats.work.SmartInput.Kind.TASK, a.text.trim(), date = date)
            "expense" -> app.calstats.work.SmartInput.Result(app.calstats.work.SmartInput.Kind.EXPENSE, a.text.trim(), amount = a.amount, category = a.category, date = date)
            "income" -> app.calstats.work.SmartInput.Result(app.calstats.work.SmartInput.Kind.INCOME, a.text.trim(), amount = a.amount, category = a.category, date = date)
            "shopping" -> app.calstats.work.SmartInput.Result(
                app.calstats.work.SmartInput.Kind.SHOP, a.text.trim(),
                items = (if (a.items.isNotEmpty()) a.items else a.text.split(",", ";", "\n")).map { it.trim() to "" }.filter { it.first.isNotBlank() },
            )
            "note" -> app.calstats.work.SmartInput.Result(app.calstats.work.SmartInput.Kind.NOTE, a.text.trim())
            "event" -> app.calstats.work.SmartInput.Result(
                app.calstats.work.SmartInput.Kind.EVENT, a.text.trim(), date = date, time = tm(a.time), end = tm(a.end),
            )
            else -> null
        }
        if (r == null || r.text.isBlank()) { message = "Не понял действие"; return }
        aiActions = aiActions.filter { it != a }
        message = applySmart(r).ifBlank { "Готово" }
    }

    fun aiAsk(question: String) {
        val q = question.trim()
        if (q.isEmpty() || aiBusy) return
        aiMessages = aiMessages + AiMsg(true, q)
        aiError = null
        aiBusy = true
        viewModelScope.launch {
            try {
                val ctxText = aiContext(aiModules)
                val reply = withContext(Dispatchers.IO) {
                    app.calstats.AiClient.ask(aiEndpoint, aiKey, aiModel, ctxText, aiMessages, getApplication())
                }
                val parsed = parseAiReply(reply)
                aiMessages = aiMessages + AiMsg(false, parsed.first)
                aiActions = parsed.second
            } catch (e: Exception) {
                aiError = e.message ?: "Ошибка сети"
            } finally {
                aiBusy = false
            }
        }
    }

    // ---------- ИИ-подсказки по модулям: пилот Авто ----------
    var carAiAdvice by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var carAiBusyId by mutableStateOf<String?>(null)
        private set
    var carAiError by mutableStateOf<String?>(null)

    fun askCarAdvice(carId: String) {
        if (carAiBusyId != null) return
        val car = work.cars.firstOrNull { it.id == carId } ?: return
        val context = AiModule.carContext(car, work.carEvents, today)
        carAiBusyId = carId
        carAiError = null
        viewModelScope.launch {
            try {
                val reply = withContext(Dispatchers.IO) {
                    RemoteConfig.refresh(getApplication())
                    val system = RemoteConfig.modulePrompt(getApplication(), "car").ifBlank { AiModule.CAR_SYSTEM }
                    app.calstats.AiClient.ask(aiEndpoint, aiKey, aiModel, system + "\n\n" + context, emptyList(), getApplication())
                }
                carAiAdvice = carAiAdvice + (carId to reply)
            } catch (e: Exception) {
                carAiError = e.message ?: "Ошибка сети"
            } finally {
                carAiBusyId = null
            }
        }
    }

    // ---------- ИИ-советы по разделам (общий слой AiModule) ----------
    var moduleAiAdvice by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var moduleAiBusy by mutableStateOf<String?>(null)
        private set
    var moduleAiError by mutableStateOf<String?>(null)

    fun askModuleAdvice(module: String) {
        if (moduleAiBusy != null) return
        val context = AiModule.contextFor(module, work, health, today)
        moduleAiBusy = module
        moduleAiError = null
        viewModelScope.launch {
            try {
                val reply = withContext(Dispatchers.IO) {
                    RemoteConfig.refresh(getApplication())
                    val system = RemoteConfig.modulePrompt(getApplication(), module).ifBlank { AiModule.systemFor(module) }
                    app.calstats.AiClient.ask(aiEndpoint, aiKey, aiModel, system + "\n\n" + context, emptyList(), getApplication())
                }
                moduleAiAdvice = moduleAiAdvice + (module to reply)
            } catch (e: Exception) {
                moduleAiError = e.message ?: "Ошибка сети"
            } finally {
                moduleAiBusy = null
            }
        }
    }

    // ---------- Погода на сегодня (Open-Meteo, без ключа API) ----------
    private val weatherPrefs get() = getApplication<android.app.Application>().getSharedPreferences("weather", android.content.Context.MODE_PRIVATE)
    var weather by mutableStateOf<Weather.Info?>(null)
        private set
    var weatherCity by mutableStateOf(weatherPrefs.getString("city", "") ?: "")
        private set
    var weatherError by mutableStateOf<String?>(null)
        private set

    fun saveWeatherCity(city: String) {
        weatherPrefs.edit().putString("city", city.trim()).remove("lat").remove("lon").remove("at").apply()
        weatherCity = city.trim()
        weather = null
        weatherError = null
        refreshWeather(force = true)
    }

    /** Обновить погоду: не чаще раза в 30 минут, город и координаты — в prefs (только на телефоне). */
    fun refreshWeather(force: Boolean = false) {
        if (weatherCity.isBlank()) return
        val p = weatherPrefs
        if (!force && System.currentTimeMillis() - p.getLong("at", 0L) < 30 * 60_000L && weather != null) return
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    var lat = p.getString("lat", null)?.toDoubleOrNull()
                    var lon = p.getString("lon", null)?.toDoubleOrNull()
                    var name = weatherCity
                    if (lat == null || lon == null) {
                        val g = Weather.geocode(weatherCity) ?: throw IllegalStateException("Город не найден")
                        name = g.first; lat = g.second; lon = g.third
                        p.edit().putString("city", name).putString("lat", lat.toString()).putString("lon", lon.toString()).apply()
                    }
                    val w = Weather.fetch(lat, lon) ?: throw IllegalStateException("Нет данных о погоде")
                    p.edit().putLong("at", System.currentTimeMillis()).apply()
                    name to w
                }
                weatherCity = res.first
                weather = res.second
                weatherError = null
                val w0 = res.second
                val tomorrow = w0.tomorrowMax?.let { mx ->
                    val mn = w0.tomorrowMin ?: mx
                    val c2 = w0.tomorrowCode ?: 0
                    val r2 = w0.tomorrowRain ?: 0
                    val wet = r2 >= 50 || c2 in 51..67 || c2 in 80..82 || c2 in 95..99
                    "Завтра: $mn…$mx°, " + Weather.codeText(c2) + (if (r2 >= 50) ", дождь $r2%" else "") +
                        (if (wet) " — возьмите зонт" else "")
                }
                weatherPrefs.edit().putString(
                    "summary",
                    res.first + ": " + w0.temp + "°, днём " + w0.tMax + "° · " + Weather.codeText(w0.code) +
                        (if (w0.rain >= 40) " · дождь " + w0.rain + "%" else "") + " · " + Weather.clothes(w0.tMin, w0.code),
                ).putString("tomorrow", tomorrow).apply()
                app.calstats.widget.WeatherWidget.refresh(getApplication())
            } catch (e: Exception) { weatherError = e.message }
        }
    }

    // ---------- Статистика использования модулей (счётчики, без содержимого) ----------
    var usageStatsEnabled by mutableStateOf(uiPrefs.getBoolean("usage_stats", true))
        private set

    fun setUsageStats(on: Boolean) {
        uiPrefs.edit().putBoolean("usage_stats", on).apply()
        usageStatsEnabled = on
    }

    /** Раз в 12 часов отправляет счётчики открытий модулей (только при входе в аккаунт). */
    fun uploadUsage() {
        val ctx = getApplication<android.app.Application>()
        if (!usageStatsEnabled || !Cloud.loggedIn(ctx)) return
        val p = ctx.getSharedPreferences("usage_upload", android.content.Context.MODE_PRIVATE)
        if (System.currentTimeMillis() - p.getLong("last", 0L) < 12 * 3600_000L) return
        val st = app.calstats.Usage.stats(ctx)
        val counts = buildJsonObject { st.modules.forEach { (t, n) -> if (t != Tab.HOME && n > 0) put(t.name, n) } }
        if (counts.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { Cloud.request(ctx, "usage", buildJsonObject { put("counts", counts) }.toString()) }
                .onSuccess { p.edit().putLong("last", System.currentTimeMillis()).apply() }
        }
    }

    fun finishOnboarding(name: String, tabs: Set<Tab>) {
        uiPrefs.edit().putBoolean("onboarded", true).apply()
        disabledModules = Tab.modules.filter { it !in tabs }.toSet()
        saveModules()
        uiChanged()
        if (name.isNotBlank()) updateWork { it.copy(meName = name.trim()) }
        onboarding = false
    }

    /** Нижняя панель: Главная + до 4 закреплённых включённых модулей. */
    val bottomTabs: List<Tab> get() = listOf(Tab.HOME) + enabledModules.filter { it !in unpinnedModules }.take(4)

    fun isEnabled(t: Tab) = t == Tab.HOME || t !in disabledModules

    // ---------- Гибкая Главная ----------
    /** Размер плитки модуля на Главной. */
    var tileSizes by mutableStateOf(
        (uiPrefs.getString("tile_sizes", null)?.split(",")?.mapNotNull { e ->
            val (k, v) = e.split(":").takeIf { it.size == 2 } ?: return@mapNotNull null
            val t = Tab.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
            val z = TileSize.entries.firstOrNull { it.name == v } ?: return@mapNotNull null
            t to z
        }?.toMap()) ?: run {
            // Перенос из прошлой версии: большие карточки остаются большими.
            val large = loadTabs("cards_large", listOf(Tab.CALENDAR, Tab.TASKS, Tab.FINANCE))
            Tab.modules.associateWith { if (it in large) TileSize.LARGE else TileSize.MEDIUM } + (Tab.ACCOUNTS to TileSize.SMALL)
        },
    )
        private set
    fun tileSize(t: Tab): TileSize = tileSizes[t] ?: TileSize.MEDIUM
    fun setTileSize(t: Tab, z: TileSize) {
        uiChanged()
        tileSizes = tileSizes + (t to z)
        uiPrefs.edit().putString("tile_sizes", tileSizes.entries.joinToString(",") { "${it.key.name}:${it.value.name}" }).apply()
    }

    /** Порядок плиток на Главной (не зависит от порядка в меню). */
    var homeOrder by mutableStateOf(loadTabs("home_order", emptyList()).filter { it.isModule }.let { it + Tab.modules.filter { t -> t !in it } })
        private set
    /** Модули, скрытые только с Главной (в меню остаются). */
    var homeHidden by mutableStateOf(loadTabs("home_hidden", emptyList()).toSet())
        private set
    /** В режиме «Фокус» на Главной остаётся только выбранная плитка. */
    var focusHomeTab by mutableStateOf<Tab?>(null)
        private set
    val homeTiles: List<Tab> get() = focusHomeTab?.takeIf { isEnabled(it) && it != Tab.FAMILY }?.let { listOf(it) } ?: homeOrder.filter { isEnabled(it) && it !in homeHidden && it != Tab.FAMILY }

    fun setHomeFocus(t: Tab?) { focusHomeTab = t?.takeIf { isEnabled(it) } }

    /** Поднять плитки, которые чаще всего открывают; остальные остаются в прежнем порядке. */
    fun autoSortHome() {
        val counts = app.calstats.Usage.stats(getApplication()).modules.associate { it.first to it.second }
        val list = homeOrder.sortedWith(compareByDescending<Tab> { counts[it] ?: 0 }.thenBy { homeOrder.indexOf(it) })
        homeOrder = list
        uiPrefs.edit().putString("home_order", list.joinToString(",") { it.name }).apply()
        uiChanged()
    }

    fun moveTile(t: Tab, delta: Int) {
        uiChanged()
        val vis = homeTiles
        val i = vis.indexOf(t)
        val j = i + delta
        if (i < 0 || j !in vis.indices) return
        val other = vis[j]
        val list = homeOrder.toMutableList()
        val a = list.indexOf(t)
        val b = list.indexOf(other)
        list[a] = other
        list[b] = t
        homeOrder = list
        uiPrefs.edit().putString("home_order", list.joinToString(",") { it.name }).apply()
    }

    /** Перетаскивание: поставить плитку [t] на место плитки [target]. */
    fun moveTileTo(t: Tab, target: Tab) {
        uiChanged()
        if (t == target) return
        val list = homeOrder.toMutableList()
        val from = list.indexOf(t)
        val to = list.indexOf(target)
        if (from < 0 || to < 0) return
        list.removeAt(from)
        list.add(list.indexOf(target) + if (from < to) 1 else 0, t)
        homeOrder = list
        uiPrefs.edit().putString("home_order", list.joinToString(",") { it.name }).apply()
    }

    fun setTileHidden(t: Tab, hidden: Boolean) {
        uiChanged()
        homeHidden = if (hidden) homeHidden + t else homeHidden - t
        uiPrefs.edit().putString("home_hidden", homeHidden.joinToString(",") { it.name }).apply()
    }

    var editHome by mutableStateOf(false)

    /** Что показывает плитка модуля (ключ варианта из TILE_VARIANTS). */
    var tileVariants by mutableStateOf(
        uiPrefs.getString("tile_var", "").orEmpty().split(",").mapNotNull { e -> e.split(":").takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap(),
    )
        private set
    fun tileVariant(t: Tab): String? = tileVariants[t.name]
    fun setTileVariant(t: Tab, key: String) {
        uiChanged()
        tileVariants = tileVariants + (t.name to key)
        uiPrefs.edit().putString("tile_var", tileVariants.entries.joinToString(",") { "${it.key}:${it.value}" }).apply()
    }

    /** Какие блоки показывать в большой карточке «Финансы». */
    var finSections by mutableStateOf(uiPrefs.getString("fin_sections", null)?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: setOf("spent", "budget", "payments", "debts"))
        private set
    fun toggleFinSection(k: String) {
        finSections = if (k in finSections) finSections - k else finSections + k
        uiPrefs.edit().putString("fin_sections", finSections.joinToString(",")).apply()
    }
    /** Порядок и видимость блоков обзора Финансов. */
    var finOverviewOrder by mutableStateOf(
        listOf("hero") + ((uiPrefs.getString("fin_overview_order", "").orEmpty().split(",").filter { it in FIN_OVERVIEW_KEYS } + FIN_OVERVIEW_KEYS).distinct().filter { it != "hero" })
    )
        private set
    var finOverviewHidden by mutableStateOf(
        uiPrefs.getString("fin_overview_hidden", "").orEmpty().split(",").filter { it.isNotBlank() }.toSet()
    )
        private set
    fun toggleFinOverview(k: String) {
        if (k == "hero") return
        finOverviewHidden = if (k in finOverviewHidden) finOverviewHidden - k else finOverviewHidden + k
        uiPrefs.edit().putString("fin_overview_hidden", finOverviewHidden.joinToString(",")).apply()
    }
    fun moveFinOverview(k: String, delta: Int) {
        if (k == "hero") return
        val list = finOverviewOrder.filter { it != "hero" }.toMutableList()
        val i = list.indexOf(k)
        if (i < 0) return
        val j = (i + delta).coerceIn(0, list.lastIndex)
        if (i == j) return
        val item = list.removeAt(i)
        list.add(j, item)
        val order = listOf("hero") + list
        finOverviewOrder = order
        uiPrefs.edit().putString("fin_overview_order", order.joinToString(",")).apply()
    }

    /** Плитка, для которой открыто окно настройки. */
    var tileSettings by mutableStateOf<Tab?>(null)
    /** Плитка, для которой открыто быстрое меню по долгому нажатию. */
    var tileQuick by mutableStateOf<Tab?>(null)
    /** Выбранный объект недвижимости в группе «Дома и объекты»; пусто — общий обзор. */
    var homeScope by mutableStateOf(uiPrefs.getString("home_scope", "") ?: "")
        private set
    fun changeHomeScope(id: String) {
        homeScope = id
        uiPrefs.edit().putString("home_scope", id).apply()
    }
    /** Доступность: убрать плавные переходы между разделами. */
    var reduceMotion by mutableStateOf(uiPrefs.getBoolean("reduce_motion", false))
        private set
    fun changeReduceMotion(on: Boolean) {
        reduceMotion = on
        uiPrefs.edit().putBoolean("reduce_motion", on).apply()
    }
    /** Окно «Событие текстом». */
    var quickEvent by mutableStateOf(false)
    /** Быстрая запись: null — закрыта, false — текстом, true — сразу голосом. */
    var quickInput by mutableStateOf<Boolean?>(null)
    /** Счётчик, для которого нужно сразу открыть окно показания из уведомления. */
    var quickMeterId by mutableStateOf<String?>(null)
    /** Операция к подтверждению (например, из QR-кода чека). */
    var pendingTx by mutableStateOf<app.calstats.work.Transaction?>(null)

    /** Сканировать QR-код кассового чека → трата на подтверждение. */
    fun scanReceipt(ctx: android.content.Context) {
        val opts = com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions.Builder()
            .setBarcodeFormats(com.google.mlkit.vision.barcode.common.Barcode.FORMAT_QR_CODE).build()
        com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(ctx, opts).startScan()
            .addOnSuccessListener { b ->
                val r = app.calstats.work.Receipt.parse(b.rawValue.orEmpty())
                if (r == null) { message = "Это не QR-код кассового чека"; return@addOnSuccessListener }
                if (work.transactions.any { it.importKey == r.key }) { message = "Этот чек уже записан"; return@addOnSuccessListener }
                if (!isEnabled(Tab.FINANCE)) setModuleEnabled(Tab.FINANCE, true)
                var w = app.calstats.work.FinanceOps.ensureDefaults(work)
                if (w.accounts.none { !it.archived }) w = app.calstats.work.FinanceOps.upsertAccount(w, app.calstats.work.Account(app.calstats.work.newId(), "Карта"))
                if (w !== work) updateWork { w }
                pendingTx = app.calstats.work.Transaction(
                    app.calstats.work.newId(), if (r.refund) app.calstats.work.TxType.INCOME else app.calstats.work.TxType.EXPENSE, r.amount,
                    w.accounts.first { !it.archived }.id, date = r.date.toString(), note = if (r.refund) "Возврат по чеку" else "Чек",
                    source = "QR чека", importKey = r.key,
                )
            }
            .addOnFailureListener { message = "Сканер недоступен: нужны сервисы Google Play" }
    }
    /** Импорт событий из файла .ics в локальный «Календарь Ритма». */
    fun importIcs(uri: android.net.Uri) {
        val ctx = getApplication<android.app.Application>()
        if (!hasPermission) { message = "Разрешите доступ к календарю, чтобы импортировать события"; return }
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                }
                val events = app.calstats.work.IcsImport.parse(text)
                if (events.isEmpty()) { message = "В файле не найдено событий"; return@launch }
                var added = 0
                withContext(Dispatchers.IO) {
                    val calId = repo.ensureRitmCalendar()
                    if (calId != null) {
                        events.take(1000).forEach { e ->
                            val begin = if (e.allDay) e.begin.toLocalDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                            else e.begin.atZone(zone).toInstant().toEpochMilli()
                            val end = if (e.allDay) e.end.toLocalDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
                            else e.end.atZone(zone).toInstant().toEpochMilli()
                            val desc = listOf(e.location, e.description).filter { it.isNotBlank() }.joinToString("\n")
                            if (repo.insert(calId, e.title, desc, begin, end, e.allDay, null, null, listOf(15)) != null) added++
                        }
                    }
                }
                reload()
                message = "Импортировано событий: $added" + (if (events.size > added) " из ${events.size}" else "")
            } catch (e: Exception) { message = "Импорт не удался: ${e.message}" }
        }
    }

    // ---------- Входящие: фото и PDF из других приложений ----------
    data class SharedFile(
        val path: String, val name: String, val mime: String,
        val ocr: String? = null, val receipt: app.calstats.work.Receipt.Info? = null,
    )
    var incomingFile by mutableStateOf<SharedFile?>(null)

    /** Принять фото или PDF из «Поделиться»: сохранить копию и (для фото) распознать текст на устройстве. */
    fun acceptSharedFile(ctx: android.content.Context, uri: android.net.Uri, mime: String): Boolean {
        return try {
            val ext = when {
                mime == "application/pdf" -> "pdf"
                mime.contains("png") -> "png"
                mime.contains("webp") -> "webp"
                mime.contains("gif") -> "gif"
                else -> "jpg"
            }
            val dir = java.io.File(ctx.filesDir, "inbox").apply { mkdirs() }
            val file = java.io.File(dir, "inbox-${System.currentTimeMillis()}.$ext")
            val input = ctx.contentResolver.openInputStream(uri) ?: return false
            try {
                input.use { AtRestFiles.writeFromStream(ctx, file, it) }
            } catch (e: Exception) {
                file.delete()
                return false
            }
            incomingFile = SharedFile(file.absolutePath, if (mime == "application/pdf") "PDF" else "Фото", mime)
            if (mime.startsWith("image/") && mime != "image/gif") {
                runCatching {
                    val img = com.google.mlkit.vision.common.InputImage.fromFilePath(ctx, uri)
                    com.google.mlkit.vision.text.TextRecognition
                        .getClient(com.google.mlkit.vision.text.latin.TextRecognizerOptions.DEFAULT_OPTIONS)
                        .process(img)
                        .addOnSuccessListener { res ->
                            val txt = res.text
                            incomingFile = incomingFile?.copy(ocr = txt, receipt = app.calstats.work.Receipt.fromText(txt, today))
                        }
                }
            }
            true
        } catch (e: Exception) {
            message = "Не удалось принять файл: ${e.message}"
            false
        }
    }

    /** Сохранить принятый файл вложением к новой заметке. */
    fun saveIncomingFileAsNote() {
        val f = incomingFile ?: return
        val ctx = getApplication<android.app.Application>()
        val src = java.io.File(f.path)
        val dir = java.io.File(ctx.filesDir, "notes").apply { mkdirs() }
        val copy = java.io.File(dir, "note-${System.currentTimeMillis()}.${src.name.substringAfterLast('.', "jpg")}")
        val size = AtRestFiles.copyFile(ctx, src, copy)
        if (size == null) { message = "Не удалось сохранить файл"; return }
        val display = (if (f.mime == "application/pdf") "PDF" else "Фото") + "." + copy.extension
        val nf = app.calstats.work.NoteFile(
            id = app.calstats.work.newId(), name = display, mime = f.mime,
            path = copy.relativeTo(ctx.filesDir).path, size = size,
        )
        val note = app.calstats.work.Note(
            id = app.calstats.work.newId(), title = if (f.mime == "application/pdf") "PDF" else "Фото",
            files = listOf(nf), source = "Поделились",
        )
        updateWork { app.calstats.work.WorkOps.upsertNote(it, note) }
        if (!isEnabled(Tab.NOTES)) setModuleEnabled(Tab.NOTES, true)
        incomingFile = null
        tab = Tab.NOTES
        push(Screen.NoteEdit(note.id))
    }

    /** Записать принятый чек как расход на подтверждение (фото прикрепляется к расходу). */
    fun saveIncomingFileAsReceipt() {
        val f = incomingFile ?: return
        val r = f.receipt ?: return
        if (work.transactions.any { it.importKey == r.key }) { message = "Этот чек уже записан"; incomingFile = null; return }
        if (!isEnabled(Tab.FINANCE)) setModuleEnabled(Tab.FINANCE, true)
        var w = app.calstats.work.FinanceOps.ensureDefaults(work)
        if (w.accounts.none { !it.archived }) w = app.calstats.work.FinanceOps.upsertAccount(w, app.calstats.work.Account(app.calstats.work.newId(), "Карта"))
        if (w !== work) updateWork { w }
        val id = app.calstats.work.newId()
        val tx = app.calstats.work.Transaction(
            id, if (r.refund) app.calstats.work.TxType.INCOME else app.calstats.work.TxType.EXPENSE, r.amount,
            w.accounts.first { !it.archived }.id, date = r.date.toString(),
            note = if (r.refund) "Возврат по чеку" else "Чек с фото", source = "Чек (фото)", importKey = r.key,
        )
        runCatching {
            val dir = java.io.File(getApplication<android.app.Application>().filesDir, "receipts").apply { mkdirs() }
            AtRestFiles.copyFile(getApplication<Application>(), java.io.File(f.path), java.io.File(dir, "$id.jpg"))
        }
        pendingTx = tx
        incomingFile = null
    }

    /** Распознать текст чека/списка с фото и добавить строки в список покупок. */
    fun saveIncomingFileAsShopping() {
        val f = incomingFile ?: return
        val text = f.ocr.orEmpty()
        val bad = Regex("(?i)(итог|итого|всего|сумма|ндс|скидк|оплат|карта|кассир|чек|спасибо|телефон|адрес|сайт|www|http|ооо|\\bип\\b|касса|смена|место расчет|безнал|наличн|фн\\b|фд\\b|фп\\b)")
        val items = text.lines().map { l ->
            l.trim()
                .replace(Regex("""[\s—–-]*\d+[.,]\d{2}\s*$"""), "")
                .replace(Regex("""^\d+\s*(шт|г|кг|мл|л)?\.?\s*"""), "")
                .trim()
        }.filter { l -> l.length in 2..60 && l.any { it.isLetter() } && !bad.containsMatchIn(l) }
            .distinct().take(40)
        if (items.isEmpty()) {
            message = "Не удалось распознать список — сохраните фото в заметку"
            return
        }
        if (!isEnabled(Tab.SHOPPING)) setModuleEnabled(Tab.SHOPPING, true)
        updateWork { ws ->
            val list = ws.shopLists.firstOrNull { !it.archived } ?: app.calstats.work.ShopList(app.calstats.work.newId(), "Продукты", "🛒")
            val lists = if (ws.shopLists.any { it.id == list.id }) ws.shopLists else ws.shopLists + list
            ws.copy(shopLists = lists, shopItems = ws.shopItems + items.map { app.calstats.work.ShopItem(app.calstats.work.newId(), list.id, it) })
        }
        incomingFile = null
        tab = Tab.SHOPPING
        message = "🛒 В покупки: ${items.size}"
    }

    /** Вечерний «Итог дня». */
    var checkIn by mutableStateOf(false)
    /** Куда прокрутить «Итог дня» после быстрого действия из уведомления. */
    var checkInFocus by mutableStateOf<String?>(null)
    /** Утренний «План дня». */
    var morning by mutableStateOf(false)
    var loanCalc by mutableStateOf(false)
    /** Карта, пришедшая из файла .pkpass или «Поделиться», — откроется в модуле «Карты». */
    var pendingCard by mutableStateOf<app.calstats.work.LoyaltyCard?>(null)
    /** Открыть карту на кассе (из поиска, напоминания у магазина). */
    var showCardId by mutableStateOf<String?>(null)
    var openDebt by mutableStateOf<String?>(null)
    var newDebt by mutableStateOf(false)
    /** Окно «Что нового» уже проверено в этом запуске. */
    var whatsNewChecked by mutableStateOf(false)

    // ---------- Финансы: уведомления банков, день зарплаты ----------
    var bankPending by mutableStateOf(BankQueue.list(app))
        private set
    var bankHintHidden by mutableStateOf(uiPrefs.getBoolean("bank_hint_hidden", false))
        private set
    fun hideBankHint() { bankHintHidden = true; uiPrefs.edit().putBoolean("bank_hint_hidden", true).apply() }
    fun refreshBank() { bankPending = BankQueue.list(getApplication()) }
    fun dropBank(ids: Set<String>) { BankQueue.remove(getApplication(), ids); refreshBank() }
    /** «Это реклама»: убрать и больше не принимать похожие уведомления. */
    fun spamBank(t: app.calstats.work.PendingTx) { BankQueue.ignore(getApplication(), t.raw); dropBank(setOf(t.id)); message = "Похожие уведомления больше не попадут в финансы" }
    // ---------- Банки: куда записывать операции из уведомлений ----------
    private val bankPrefs = app.getSharedPreferences("bank_map", android.content.Context.MODE_PRIVATE)
    var bankAuto by mutableStateOf(bankPrefs.getBoolean("auto", false))
        private set
    fun changeBankAuto(on: Boolean) { bankAuto = on; bankPrefs.edit().putBoolean("auto", on).apply(); if (on) autoAcceptBank() }
    /** Ключ: «card:1234» или «bank:Сбер» → id счёта. */
    fun bankAccount(key: String): String? = bankPrefs.getString(key, null)
    fun setBankAccount(key: String, accId: String?) { bankPrefs.edit().apply { if (accId == null) remove(key) else putString(key, accId) }.apply(); bankMapTick++ }
    var bankMapTick by mutableStateOf(0)
        private set
    /** Сначала по номеру карты, потом по банку, иначе первый счёт. */
    fun accountFor(t: app.calstats.work.PendingTx, w: app.calstats.work.Workspace): app.calstats.work.Account? {
        val active = w.accounts.filter { !it.archived }
        val id = (if (t.card.isNotBlank()) bankAccount("card:${t.card}") else null) ?: bankAccount("bank:${t.bank}")
        // Без настройки — первый счёт того же банка (по названию банка у счёта), иначе первый счёт
        return active.firstOrNull { it.id == id } ?: active.firstOrNull { app.calstats.work.FinanceMath.sameBank(it.bank, t.bank) } ?: active.firstOrNull()
    }
    private fun autoAcceptBank() {
        val txs = bankPending.filter { !it.isBill }
        if (bankAuto && txs.isNotEmpty() && work.accounts.any { !it.archived }) acceptBank(txs.map { it.id }.toSet(), quiet = true)
    }

    fun acceptBank(ids: Set<String>, quiet: Boolean = false) {
        val list = bankPending.filter { it.id in ids && !it.isBill }
        runCatching { BankQueue.remember(getApplication(), list) }
        var matched = 0
        var skipped = 0
        updateWork { w0 ->
            val w = app.calstats.work.FinanceOps.ensureDefaults(w0)
            if (w.accounts.none { !it.archived }) return@updateWork w0
            val txs = list.groupBy { accountFor(it, w)!!.id }.flatMap { (accId, items) ->
                val rows = items.map { BankImport.Row(java.time.LocalDate.parse(it.date), if (it.income) it.amount else -it.amount, it.merchant.ifBlank { it.bank }, "") }
                BankImport.toTransactions(rows, accId, w.finCategories, "Уведомление банка")
                    .mapIndexed { idx, tx ->
                        val p = items.getOrNull(idx)
                        tx.copy(origin = p?.bank.orEmpty(), created = p?.at?.takeIf { it > 0 } ?: tx.created)
                    }
            }.map { tx ->
                // Автоопределение категории: выученные правила, прошлые операции, словарь и названия категорий
                val guess = app.calstats.work.FinanceOps.guessCategory(w, tx.type, tx.note)
                if (guess != null) tx.copy(categoryId = guess) else tx
            }
            var w2 = w
            // Сверка и защита от дублей: одно списание часто приходит и пушем, и SMS
            for (tx in txs) {
                if (app.calstats.work.FinanceOps.isDuplicate(w2, tx)) { skipped++; continue }
                w2 = w2.copy(transactions = w2.transactions + tx)
                val r = app.calstats.work.FinanceOps.matchRecurring(w2, tx) ?: continue
                w2 = app.calstats.work.FinanceOps.markRecurringPaid(w2, r.id)
                matched++
            }
            w2
        }
        if (work.accounts.none { !it.archived }) message = "Сначала добавьте счёт в «Финансах»"
        else {
            dropBank(ids)
            message = (if (quiet) "Из банков добавлено автоматически: " else "Добавлено операций: ") + (list.size - skipped) +
                (if (matched > 0) " · совпало с платежами: $matched" else "") +
                (if (skipped > 0) " · пропущено дублей: $skipped" else "")
        }
    }
    var payday by mutableStateOf(uiPrefs.getInt("payday", 0).takeIf { it > 0 })
        private set
    fun changePayday(d: Int?) { payday = d; uiPrefs.edit().putInt("payday", d ?: 0).apply() }

    // ---------- Даты из модулей → календарь ----------
    private var exportJob: kotlinx.coroutines.Job? = null
    fun exportDates(w: app.calstats.work.Workspace = work, now: Boolean = false) {
        exportJob?.cancel()
        exportJob = viewModelScope.launch(Dispatchers.IO) {
            if (!now) kotlinx.coroutines.delay(2500)
            val n = runCatching { CalendarExport.sync(getApplication(), w, today) }.getOrDefault(0)
            if (now) withContext(Dispatchers.Main) { message = if (n == 0) "Календарь уже в актуальном состоянии" else "Обновлено в календаре: $n" }
        }
    }

    // ---------- Фокус (помидор) ----------
    data class Focus(val issueId: String?, val title: String, val minutes: Int, val endAt: Long, val pausedLeft: Long? = null, val breakMode: Boolean = false)
    var focus by mutableStateOf<Focus?>(null)

    fun startFocus(issueId: String?, title: String, minutes: Int = 25) {
        val f = Focus(issueId, title, minutes, System.currentTimeMillis() + minutes * 60_000L)
        focus = f
        Notify.focusAlarm(getApplication(), f.endAt, title)
    }

    fun pauseFocus() {
        val f = focus ?: return
        if (f.pausedLeft != null) {
            val end = System.currentTimeMillis() + f.pausedLeft
            focus = f.copy(endAt = end, pausedLeft = null)
            Notify.focusAlarm(getApplication(), end, f.title)
        } else {
            focus = f.copy(pausedLeft = (f.endAt - System.currentTimeMillis()).coerceAtLeast(0))
            Notify.focusAlarm(getApplication(), null, f.title)
        }
    }

    /** Завершить: записать потраченное время в задачу (кроме перерыва). */
    fun stopFocus(completed: Boolean) {
        val f = focus ?: return
        focus = null
        Notify.focusAlarm(getApplication(), null, f.title)
        if (f.breakMode) return
        val left = f.pausedLeft ?: (f.endAt - System.currentTimeMillis()).coerceAtLeast(0)
        val spent = if (completed) f.minutes else ((f.minutes * 60_000L - left) / 60_000).toInt()
        if (spent > 0 && f.issueId != null) {
            updateWork { WorkOps.addWorklog(it, f.issueId, WorkLog(app.calstats.work.newId(), ME, today.toString(), spent, "Фокус")) }
            message = "Записано ${spent} мин в задачу"
        }
        if (completed) focus = Focus(null, "Перерыв", 5, System.currentTimeMillis() + 5 * 60_000L, breakMode = true)
    }

    fun postponeTasks() {
        var n = 0
        updateWork { val (w, c) = WorkOps.postpone(it, today); n = c; w }
        message = if (n == 0) "Нечего переносить" else "Перенесено на завтра: $n"
    }

    // ---------- Дни рождения из контактов ----------
    var birthdays by mutableStateOf<List<Birthday>>(emptyList())
        private set
    fun loadBirthdays() {
        viewModelScope.launch { birthdays = withContext(Dispatchers.IO) { Birthdays.load(getApplication()) } }
    }
    fun birthdayNamesOn(d: LocalDate): List<String> =
        birthdays.filter { it.day == java.time.MonthDay.from(d) }.map { it.name }

    fun birthdaysOn(d: LocalDate): List<String> =
        birthdays.filter { it.day == java.time.MonthDay.from(d) }.map { Birthdays.text(it, d) }

    // ---------- Профиль и обновления ----------
    var avatarVersion by mutableStateOf(0)
    var autoUpdate by mutableStateOf(uiPrefs.getBoolean("auto_update", true))
        private set
    fun changeAutoUpdate(on: Boolean) {
        autoUpdate = on
        uiPrefs.edit().putBoolean("auto_update", on).apply()
    }
    var update by mutableStateOf<Updater.Release?>(null)
        private set
    var updateDismissed by mutableStateOf(false)
    var updateProgress by mutableStateOf<Int?>(null)
        private set
    var updateChecking by mutableStateOf(false)
        private set
    private var lastUpdateCheck = 0L

    /** Проверить новую версию (автоматически — не чаще раза в 6 часов). */
    fun checkUpdate(manual: Boolean = false) {
        if (!manual && (!autoUpdate || System.currentTimeMillis() - lastUpdateCheck < 6 * 3600_000L)) return
        lastUpdateCheck = System.currentTimeMillis()
        updateChecking = true
        viewModelScope.launch {
            val r = runCatching { Updater.check(getApplication()) }
            updateChecking = false
            r.onSuccess {
                update = it
                if (it != null) updateDismissed = false
                if (manual) message = if (it == null) "У вас последняя версия" else "Есть новая версия ${it.version}"
            }.onFailure { if (manual) message = "Не удалось проверить обновления" }
        }
    }

    fun installUpdate(ctx: android.content.Context) {
        val r = update ?: return
        if (updateProgress != null) return
        updateProgress = 0
        viewModelScope.launch {
            runCatching { Updater.download(getApplication(), r) { updateProgress = it } }
                .onSuccess { f -> updateProgress = null; if (!Updater.install(ctx, f)) message = "Разрешите установку и нажмите «Установить» ещё раз" }
                .onFailure { updateProgress = null; message = "Не удалось скачать обновление" }
        }
    }

    // ---------- Telegram ----------
    val telegram = TelegramBot(app)
    var telegramState by mutableStateOf(telegram.state())
        private set
    fun refreshTelegram() { telegramState = telegram.state() }

    /** Забрать сообщения, присланные боту: «задача …», «заметка …», «трата 350 кофе», просто текст — в заметки. */
    /** Данные для бота, пока приложение открыто. */
    val botAccess = object : BotBrain.Access {
        override suspend fun get() = withContext(Dispatchers.Main) { work }
        override suspend fun update(f: (Workspace) -> Workspace) = withContext(Dispatchers.Main) { updateWork(f) }
    }

    /** Без «бота на связи» сообщения забираются при открытии приложения — и бот сразу отвечает. */
    private var tgShareTried = false
    fun pullTelegram() {
        TelegramService.access = botAccess
        // Администратор: свой бот становится общим для всех пользователей (один раз, если на сервере бота ещё нет)
        val ctx0 = getApplication<android.app.Application>()
        if (!tgShareTried && Installs.isAdmin(ctx0) && telegramState.connected && !telegramState.shared) {
            tgShareTried = true
            viewModelScope.launch(Dispatchers.IO) {
                if (telegram.sharedBot().isBlank()) runCatching {
                    TelegramService.stop(ctx0)
                    telegram.shareOwnBot()
                    withContext(Dispatchers.Main) { refreshTelegram(); message = "Ваш бот @${telegramState.botName} теперь общий для всех пользователей" }
                }
                TelegramService.start(ctx0)
            }
        }
        if (TelegramService.enabled(getApplication())) {
            if (!TelegramService.running) TelegramService.start(getApplication())
            BotWatchdog.schedule(getApplication())
            return
        }
        if (!telegramState.connected || !telegramState.inbox) return
        viewModelScope.launch {
            val msgs = runCatching { telegram.pull() }.getOrDefault(emptyList())
            if (msgs.isEmpty()) return@launch
            msgs.forEach { m ->
                val reply = runCatching { BotBrain.answer(getApplication(), m, botAccess) }.getOrElse { "Ошибка: ${it.message}" }
                telegram.send(reply, keyboard = true)
            }
            message = "Из Telegram обработано сообщений: ${msgs.size}"
        }
    }

    private fun saveModules() {
        uiPrefs.edit()
            .putString("modules_order", moduleOrder.joinToString(",") { it.name })
            .putString("modules_disabled", disabledModules.joinToString(",") { it.name })
            .apply()
    }

    fun setModuleEnabled(t: Tab, on: Boolean) {
        uiChanged()
        disabledModules = if (on) disabledModules - t else disabledModules + t
        if (!on && tabState == t) tabState = Tab.HOME
        saveModules()
    }

    fun setModulePinned(t: Tab, pinned: Boolean) {
        unpinnedModules = if (pinned) unpinnedModules - t else unpinnedModules + t
        saveModules()
    }

    fun moveModule(t: Tab, delta: Int) {
        val list = moduleOrder.toMutableList()
        val i = list.indexOf(t)
        val j = (i + delta).coerceIn(0, list.lastIndex)
        if (i < 0 || i == j) return
        list.removeAt(i)
        list.add(j, t)
        moduleOrder = list
        saveModules()
    }

    /** Сдвиг среди модулей меню (пропуская выключенные и служебные), чтобы каждое нажатие было заметно. */
    fun moveInMenu(t: Tab, delta: Int, visible: List<Tab>) {
        uiChanged()
        val i = visible.indexOf(t)
        val target = visible.getOrNull(i + delta) ?: return
        val list = moduleOrder.toMutableList()
        val a = list.indexOf(t); val b = list.indexOf(target)
        if (a < 0 || b < 0) return
        list[a] = target; list[b] = t
        moduleOrder = list
        saveModules()
    }

    private var tabState by mutableStateOf(Tab.HOME)
    /** Текущий модуль. */
    var tab: Tab
        get() = tabState
        set(v) {
            val before = snap()
            tabState = v
            record(before)
        }

    private var calViewState by mutableStateOf(
        runCatching { CalView.valueOf(uiPrefs.getString("cal_view", null) ?: "LIST") }.getOrDefault(CalView.LIST),
    )
    var calView: CalView
        get() = calViewState
        set(v) {
            val before = snap()
            calViewState = v
            uiPrefs.edit().putString("cal_view", v.name).apply()
            record(before)
        }

    /** «Назад» на главном экране: true — вернулись к предыдущему виду, false — истории нет. */
    fun navigateBack(): Boolean {
        val last = navHistory.removeLastOrNull()
        if (last == null) {
            // Истории нет (открыли из виджета/уведомления) — сначала на Главную, потом уже выход.
            if (tabState == Tab.HOME) return false
            restoring = true; tabState = Tab.HOME; restoring = false
            return true
        }
        restoring = true
        tabState = last.tab
        calViewState = last.calView
        taskViewState = last.taskView
        projectState = last.projectId
        subViews.clear(); subViews.putAll(last.sub)
        restoring = false
        return true
    }

    /** «Назад» из любого верхнего модуля — сразу на Главную, без перебора внутренних вкладок. */
    fun returnHomeFromBack() {
        restoring = true
        tabState = Tab.HOME
        restoring = false
        navHistory.clear()
    }

    /** Сворачивание месяца в модуле «Календарь». */
    var monthCollapsed by mutableStateOf(uiPrefs.getBoolean("month_collapsed", false))
        private set
    fun changeMonthCollapsed(v: Boolean) {
        if (monthCollapsed == v) return
        monthCollapsed = v
        uiPrefs.edit().putBoolean("month_collapsed", v).apply()
    }
    var selectedDate by mutableStateOf(LocalDate.now())
    var work by mutableStateOf(workStore.load())
    @Volatile private var workStamp = workStore.stamp()
        private set
    /** Выбранный проект во вкладке «Задачи» (null — все проекты). */
    private var projectState by mutableStateOf<String?>(uiPrefs.getString("project", null))
    val currentProjectId: String? get() = projectState
    fun selectProject(id: String?) {
        val before = snap()
        projectState = id
        uiPrefs.edit().putString("project", id).apply()
        record(before)
    }
    private var taskViewState by mutableStateOf(uiPrefs.getString("task_view", "BOARD") ?: "BOARD")
    val taskView: String get() = taskViewState
    fun selectTaskView(v: String) {
        val before = snap()
        taskViewState = v
        uiPrefs.edit().putString("task_view", v).apply()
        record(before)
    }
    var onlyMine by mutableStateOf(false)
    var drinks by mutableStateOf(sobrietyStore.load())
        private set
    var reminderEnabled by mutableStateOf(sobrietyStore.reminderEnabled)
        private set
    var reminderTime by mutableStateOf(sobrietyStore.reminderTime)
        private set

    private var observer: ContentObserver? = null
    private var reloadJob: Job? = null
    private var lastLoadFinished = 0L
    private var lastSyncRequest = 0L

    // ---------- навигация ----------

    fun push(s: Screen) {
        stack.add(s)
    }

    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    // ---------- загрузка ----------

    private fun checkPermission(): Boolean {
        val ctx = getApplication<Application>()
        return listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR).all {
            ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED
        }
    }

    // ---------- Пароль на вход ----------
    var appLocked by mutableStateOf(AppLock.enabled(getApplication()))
    var appLockOn by mutableStateOf(AppLock.enabled(getApplication()))

    // ---------- Документы: защита отпечатком / PIN ----------
    var docsLock by mutableStateOf(uiPrefs.getBoolean("docs_lock", false))
        private set
    /** Модуль разблокирован до ухода приложения в фон. */
    var docsUnlocked by mutableStateOf(false)
    /** На время выбора фото из галереи не закрываем модуль. */
    var keepDocsUnlocked = false

    fun changeDocsLock(on: Boolean) {
        docsLock = on
        docsUnlocked = true
        uiPrefs.edit().putBoolean("docs_lock", on).apply()
    }

    // ---------- Здоровье (Health Connect) ----------
    var healthStatus by mutableStateOf(HealthLink.Status.UNAVAILABLE)
        private set
    var healthGranted by mutableStateOf(0)
        private set
    var health by mutableStateOf<HealthSnapshot?>(null)
        private set
    /** Приложения-источники в Health Connect: Samsung Health, Google Fit, Garmin Connect… */
    var healthSources by mutableStateOf<List<app.calstats.health.HealthLink.Source>>(emptyList())
        private set
    var healthLoading by mutableStateOf(false)
        private set
    private var healthLoadedAt = 0L

    fun refreshHealth(force: Boolean = false) {
        if (!isEnabled(Tab.HEALTH)) return
        if (!force && System.currentTimeMillis() - healthLoadedAt < 60_000) return
        healthLoadedAt = System.currentTimeMillis()
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            healthStatus = runCatching { HealthLink.status(ctx) }.getOrDefault(HealthLink.Status.UNAVAILABLE)
            if (healthStatus != HealthLink.Status.AVAILABLE) return@launch
            val g = HealthLink.granted(ctx).count { it in HealthLink.permissions }
            healthGranted = g
            if (g == 0) return@launch
            healthLoading = true
            health = runCatching { withContext(Dispatchers.IO) { HealthLink.load(ctx, 180) } }.getOrNull() ?: health
            healthSources = runCatching { withContext(Dispatchers.IO) { HealthLink.sources(ctx) } }.getOrDefault(emptyList())
            health?.let { s ->
                val auto = app.calstats.work.HabitOps.applyAuto(work, s)
                if (auto != work) updateWork { app.calstats.work.HabitOps.applyAuto(it, s) }
            }
            healthLoading = false
            runCatching { app.calstats.widget.HealthWidget.refresh(ctx) }
        }
    }

    // ---------- Аккаунт и синхронизация с zritm.ru ----------
    var cloudBusy by mutableStateOf(false)
        private set
    var cloudPrivateLocked by mutableStateOf(false)
        private set
    var cloudPrivateChecked by mutableStateOf(false)
        private set
    var cloudConflict by mutableStateOf<Cloud.Result.Conflict?>(null)
    var cloudVer by mutableStateOf(0)
        private set
    fun cloudChanged() { cloudVer++ }
    /** Вид поменялся — отправить в веб-кабинет при следующей синхронизации. */
    private fun uiChanged() { Cloud.markDirty(getApplication()); scheduleCloud() }

    /** Вид приложения для веб-кабинета: тема, меню, нижняя панель, плитки Главной — чтобы на сайте было «как в телефоне». */
    fun uiJson(): kotlinx.serialization.json.JsonObject = kotlinx.serialization.json.buildJsonObject {
        put("theme", kotlinx.serialization.json.JsonPrimitive(themeMode.name))
        put("menu", kotlinx.serialization.json.JsonArray(enabledModules.filter { it != Tab.HOME }.map { kotlinx.serialization.json.JsonPrimitive(it.name) }))
        put("bottom", kotlinx.serialization.json.JsonArray(bottomTabs.map { kotlinx.serialization.json.JsonPrimitive(it.name) }))
        put("tiles", kotlinx.serialization.json.JsonArray(homeTiles.map { t ->
            kotlinx.serialization.json.buildJsonObject {
                put("t", kotlinx.serialization.json.JsonPrimitive(t.name))
                put("z", kotlinx.serialization.json.JsonPrimitive(tileSize(t).name))
                tileVariant(t)?.let { put("v", kotlinx.serialization.json.JsonPrimitive(it)) }
            }
        }))
    }
    private var cloudJob: kotlinx.coroutines.Job? = null

    private fun scheduleCloud() {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx) || !Cloud.auto(ctx) || !Cloud.isCloud(ctx)) return
        cloudJob?.cancel()
        cloudJob = viewModelScope.launch { kotlinx.coroutines.delay(60_000); cloudSync(quiet = true) }
    }

    private fun cloudExtras(ctx: android.app.Application): kotlinx.serialization.json.JsonObject {
        val now = System.currentTimeMillis()
        val ids = calendars.filter { it.visible }.map { it.id }.toSet()
        val evs = runCatching { CalendarRepository(ctx).instances(now - 31L * 86_400_000, now + 92L * 86_400_000) }.getOrDefault(instances)
            .filter { it.calendarId in ids }.distinctEvents()
        return Cloud.extras(ctx, evs, calendars, { directionName(it) }, birthdays, uiJson())
    }

    private suspend fun doCloudSync(
        ctx: android.app.Application,
        force: Cloud.Force,
        quiet: Boolean,
        forceFileUpload: Boolean,
        allowPrivateOff: Boolean = false,
    ) {
        try {
            val w = work
            val r = Cloud.sync(ctx, w, { cloudExtras(ctx) }, force, forceFileUpload, allowPrivateOff)
            withContext(Dispatchers.Main) {
                when (r) {
                    is Cloud.Result.Pulled -> { updateWork { r.w }; Cloud.clearDirty(ctx); cloudJob?.cancel(); if (!quiet) message = "☁ Данные загружены с сервера" }
                    is Cloud.Result.Pushed -> if (!quiet) message = "☁ Отправлено на сервер"
                    is Cloud.Result.Conflict -> cloudConflict = r
                    Cloud.Result.Same -> if (!quiet) message = "☁ Всё уже синхронизировано"
                }
                cloudPrivateLocked = false
                cloudPrivateChecked = true
                // Автообновление зашифрованной копии (банковские карты, ключи чата, настройки)
                cloudVaultSync()
            }
        } catch (e: Exception) {
            Cloud.fail(ctx, e)
            withContext(Dispatchers.Main) {
                if (e is PrivateCloud.Locked) cloudPrivateLocked = true
                cloudPrivateChecked = true
                if (!quiet) message = "☁ " + (e.message ?: "Нет связи с сервером")
            }
        } finally {
            withContext(Dispatchers.Main) { cloudBusy = false; cloudVer++ }
        }
    }

    fun cloudSync(force: Cloud.Force = Cloud.Force.NONE, quiet: Boolean = false, forceFileUpload: Boolean = false) {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx) || cloudBusy) return
        cloudBusy = true
        viewModelScope.launch(Dispatchers.IO) { doCloudSync(ctx, force, quiet, forceFileUpload) }
    }

    /** Проверить, включён ли приватный режим на сервере (для карточки настроек). */
    fun checkPrivateCloud() {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx) || !Cloud.isCloud(ctx) || PrivateCloud.isOn(ctx)) {
            cloudPrivateLocked = false
            cloudPrivateChecked = true
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching { Cloud.remotePrivate(ctx) }.getOrNull()
            withContext(Dispatchers.Main) {
                if (r != null) cloudPrivateLocked = r
                cloudPrivateChecked = true
            }
        }
    }

    /** Включить приватное облако: сначала докачать/выгрузить файлы, затем шифровать всё. */
    fun enablePrivateCloud(pass: String) {
        val ctx = getApplication<android.app.Application>()
        if (cloudBusy) return
        cloudBusy = true
        viewModelScope.launch {
            try {
                if (!Cloud.loggedIn(ctx) || !Cloud.isCloud(ctx)) throw IllegalStateException("Сначала включите облачное хранение")
                withContext(Dispatchers.IO) {
                    CloudFiles.sync(ctx)
                    PrivateCloud.set(ctx, pass)
                }
                withContext(Dispatchers.Main) { cloudPrivateLocked = false }
                doCloudSync(ctx, Cloud.Force.PUSH, quiet = false, forceFileUpload = true)
            } catch (e: Exception) {
                Cloud.fail(ctx, e)
                withContext(Dispatchers.Main) {
                    message = "Не удалось включить приватное облако: ${e.message ?: "ошибка"}"
                    cloudBusy = false
                    cloudVer++
                }
            }
        }
    }

    /** Выключить приватное облако: открытые данные и файлы заменят серверную копию. */
    fun disablePrivateCloud() {
        val ctx = getApplication<android.app.Application>()
        if (cloudBusy) return
        cloudBusy = true
        viewModelScope.launch {
            try {
                val cloud = Cloud.loggedIn(ctx) && Cloud.isCloud(ctx)
                withContext(Dispatchers.IO) {
                    if (cloud) CloudFiles.sync(ctx)
                    PrivateCloud.clear(ctx)
                }
                if (cloud) doCloudSync(ctx, Cloud.Force.PUSH, quiet = false, forceFileUpload = true, allowPrivateOff = true)
                else withContext(Dispatchers.Main) {
                    cloudPrivateLocked = false
                    cloudPrivateChecked = true
                    cloudBusy = false
                    cloudVer++
                    message = "Приватное облако выключено"
                }
            } catch (e: Exception) {
                Cloud.fail(ctx, e)
                withContext(Dispatchers.Main) {
                    message = "Не удалось выключить приватное облако: ${e.message ?: "ошибка"}"
                    cloudBusy = false
                    cloudVer++
                }
            }
        }
    }

    /** Ввести пароль приватного облака на новом устройстве. */
    fun unlockPrivateCloud(pass: String) {
        val ctx = getApplication<android.app.Application>()
        if (cloudBusy) return
        cloudBusy = true
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.IO) { Cloud.verifyPrivate(ctx, pass) }
                if (!ok) {
                    withContext(Dispatchers.Main) {
                        message = "Неверный пароль приватного облака"
                        cloudBusy = false
                        cloudVer++
                    }
                    return@launch
                }
                withContext(Dispatchers.IO) { PrivateCloud.set(ctx, pass) }
                withContext(Dispatchers.Main) { cloudPrivateLocked = false; cloudBusy = false; cloudPrivateChecked = true; cloudVer++ }
                cloudSync()
            } catch (e: Exception) {
                Cloud.fail(ctx, e)
                withContext(Dispatchers.Main) {
                    message = "Не удалось открыть приватное облако: ${e.message ?: "ошибка"}"
                    cloudBusy = false
                    cloudVer++
                }
            }
        }
    }

    /** Регистрация обязательна; если сервер недоступен — можно продолжить, спросим при следующем запуске. */
    var regSkipped by mutableStateOf(false)
    /** Непрочитанное сообщение от разработчика — показывается окном. */
    var newsShow by mutableStateOf<Account.News?>(null)
    var thanksOpen by mutableStateOf(false)

    fun checkInbox() {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx)) return
        viewModelScope.launch(Dispatchers.IO) {
            val unread = runCatching { Account.news(ctx) }.getOrNull()?.filter { !it.read }?.minByOrNull { it.id }
            withContext(Dispatchers.Main) { if (newsShow == null) newsShow = unread }
        }
    }

    fun newsRead(n: Account.News) {
        val ctx = getApplication<android.app.Application>()
        newsShow = null
        viewModelScope.launch(Dispatchers.IO) { runCatching { Account.markRead(ctx, listOf(n.id)) }; checkInbox() }
    }

    /** Ожидаемый код из письма: вход, регистрация или сброс пароля. */
    class EmailCode(val need: Cloud.NeedCode, val done: (String?) -> Unit)
    var emailCode by mutableStateOf<EmailCode?>(null)

    private fun loginError(e: Throwable) = if (e is Cloud.ApiError) e.message ?: "Ошибка" else "Нет связи с сервером zritm.ru — проверьте интернет"

    private fun afterLogin(ctx: android.content.Context) { cloudSync(); sharedSync(quiet = true); Installs.check(ctx); Installs.helloIfDue(ctx); checkInbox() }

    fun cloudLogin(email: String, password: String, name: String?, register: Boolean, storage: String = "local", done: (String?) -> Unit) {
        val ctx = getApplication<android.app.Application>()
        cloudBusy = true
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching { Cloud.login(ctx, email, password, name, register, storage) }
            withContext(Dispatchers.Main) {
                cloudBusy = false; cloudVer++
                val e = r.exceptionOrNull()
                when {
                    e is Cloud.NeedCode -> emailCode = EmailCode(e, done)
                    e != null -> done(loginError(e))
                    else -> { done(null); afterLogin(ctx) }
                }
            }
        }
    }

    fun cloudReset(email: String, done: (String?) -> Unit) {
        val ctx = getApplication<android.app.Application>()
        cloudBusy = true
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching { Cloud.reset(ctx, email) }
            withContext(Dispatchers.Main) {
                cloudBusy = false
                r.onSuccess { emailCode = EmailCode(it, done) }.onFailure { done(loginError(it)) }
            }
        }
    }

    /** Ввод кода из письма. result(null) — успех, иначе текст ошибки. */
    fun cloudVerify(code: String, newPassword: String?, result: (String?) -> Unit) {
        val ctx = getApplication<android.app.Application>()
        val ec = emailCode ?: return
        cloudBusy = true
        viewModelScope.launch(Dispatchers.IO) {
            val r = runCatching { Cloud.verify(ctx, ec.need.ticket, code, newPassword) }
            withContext(Dispatchers.Main) {
                cloudBusy = false; cloudVer++
                val e = r.exceptionOrNull()
                if (e != null) result(loginError(e))
                else { emailCode = null; result(null); ec.done(null); afterLogin(ctx) }
            }
        }
    }

    fun cloudResend(result: (String?) -> Unit) {
        val ctx = getApplication<android.app.Application>()
        val ec = emailCode ?: return
        viewModelScope.launch(Dispatchers.IO) {
            val e = runCatching { Cloud.resend(ctx, ec.need.ticket) }.exceptionOrNull()
            withContext(Dispatchers.Main) { result(e?.let { loginError(it) }) }
        }
    }

    fun cloudLogout() {
        val ctx = getApplication<android.app.Application>()
        viewModelScope.launch(Dispatchers.IO) {
            Cloud.logout(ctx); Installs.reset(ctx)
            withContext(Dispatchers.Main) { cloudPrivateLocked = false; cloudPrivateChecked = false; cloudVer++ }
        }
    }

    fun onResume() {
        if (Cloud.loggedIn(getApplication()) && Cloud.auto(getApplication())) cloudSync(quiet = true)
        uploadUsage()
        refreshWeather()
        // Общий календарь и бюджет семьи: обновляем при открытии, если семья уже создана
        if (Cloud.loggedIn(getApplication()) &&
            getApplication<android.app.Application>().getSharedPreferences("family", android.content.Context.MODE_PRIVATE).getBoolean("in_family", false)) familyRefresh()
        viewModelScope.launch(Dispatchers.IO) { runCatching { Notify.scheduleEvents(getApplication()) } }
        loadBirthdays()
        refreshBank()
        autoAcceptBank()
        exportDates()
        Usage.open(getApplication())
        refreshHealth()
        checkUpdate()
        pullTelegram()
        runCatching { Installs.helloIfDue(getApplication()) }
        checkInbox()
        drinks = sobrietyStore.load()
        // Готовая запись совещания добавляется в заметку через модель, пока приложение открыто
        RecorderService.onSaved = { note, f ->
            updateWork { w -> w.copy(notes = w.notes.map { if (it.id == note) it.copy(files = it.files + f, updated = System.currentTimeMillis()) else it }) }
            message = "🎙 Запись сохранена в заметку"
        }
        // Перечитываем данные, только если их поменяли извне (виджет, уведомление), и не в главном потоке.
        viewModelScope.launch(Dispatchers.IO) {
            if (workStore.stamp() != workStamp && !saveLock.isLocked) {
                val w = workStore.load(); val st = workStore.stamp()
                withContext(Dispatchers.Main) { work = w; workStamp = st }
            }
        }
        if (Backup.autoDue(getApplication())) backupToFolder()
        DrinkReminder.schedule(getApplication())
        DocsReminder.schedule(getApplication())
        viewModelScope.launch(Dispatchers.IO) { runCatching { Notify.scheduleAll(getApplication()) } }
        hasPermission = checkPermission()
        now = System.currentTimeMillis()
        today = LocalDate.now()
        runCatching {
            val snap = app.calstats.work.CapitalMath.snap(work, today)
            val cur = work.capitalLog.firstOrNull { it.month == snap.month }
            if (app.calstats.work.CapitalMath.changed(cur, snap)) updateWork { app.calstats.work.CapitalMath.record(it, today) }
        }
        if (hasPermission) {
            registerObserver()
            reload()
            // Подтягиваем изменения из Google (в т.ч. удаления) при каждом открытии, не чаще раза в минуту.
            if (System.currentTimeMillis() - lastSyncRequest > 60_000) {
                lastSyncRequest = System.currentTimeMillis()
                viewModelScope.launch {
                    delay(1500)
                    repo.requestSync(calendars)
                }
            }
        }
    }

    private fun registerObserver() {
        if (observer != null) return
        val o = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                // Изменения пришли из Google (синхронизация) или из другого приложения.
                // Не пропускаем ни одного изменения: перезагрузка с задержкой, повторные вызовы сливаются в один.
                reload(800)
            }
        }
        resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, o)
        observer = o
    }

    // ---------- Семья: общий доступ между аккаунтами (сервер zritm.ru) ----------
    data class FamilyMember(val id: Int, val name: String, val email: String)
    data class FamilyBoardItem(
        val id: String, val text: String, val done: Boolean = false, val by: String = "", val kind: String = "board",
        val sub: String = "", val ref: String = "", val owner: String = "",
        val day: String = "", val time: String = "", val amount: Long = 0,
    )
    data class FamilyState(
        val id: Int, val name: String, val owner: Int, val members: List<FamilyMember>,
        val code: String?, val codeUntil: Long?, val boardVersion: Int, val boardItems: List<FamilyBoardItem>, val myId: Int = 0,
    )
    var family by mutableStateOf<FamilyState?>(null)
        private set
    var familyLoaded by mutableStateOf(false)
        private set
    var familyBusy by mutableStateOf(false)
        private set
    var familyError by mutableStateOf<String?>(null)

    fun familyRefresh() {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx)) { familyLoaded = true; return }
        if (familyBusy) return
        familyBusy = true
        viewModelScope.launch {
            var followed: List<FamilyBoardItem>? = null
            try {
                val r = withContext(Dispatchers.IO) { Cloud.request(ctx, "family") }
                val f = parseFamily(r, Cloud.email(ctx))
                family = f
                ctx.getSharedPreferences("family", android.content.Context.MODE_PRIVATE).edit().putBoolean("in_family", f != null).apply()
                if (f != null) followed = followList(f.boardItems)
                // Двусторонний статус: задачу, закрытую другим участником в общем списке, закрываем и у себя
                if (f != null) {
                    val meEmail = Cloud.email(ctx)
                    val doneIds = f.boardItems.filter {
                        it.kind == "task" && it.done && it.owner != meEmail && it.ref.startsWith("task:")
                    }.map { it.ref.removePrefix("task:") }.toSet()
                    if (doneIds.isNotEmpty() && work.issues.any { it.id in doneIds && it.status != app.calstats.work.Status.DONE }) {
                        updateWork { ws ->
                            ws.copy(issues = ws.issues.map {
                                if (it.id in doneIds && it.status != app.calstats.work.Status.DONE) {
                                    it.copy(status = app.calstats.work.Status.DONE, resolvedAt = System.currentTimeMillis())
                                } else it
                            })
                        }
                    }
                }
                familyError = null
            } catch (e: Exception) { familyError = e.message ?: "Ошибка" }
            familyLoaded = true
            familyBusy = false
            // «Поделиться и следить»: обновления моих записей уходят в общий список
            followed?.let { list -> familyBoardChange { list } }
        }
    }

    /** Обновить общие записи, которые я делюсь, по текущим данным модулей. */
    private fun followList(list: List<FamilyBoardItem>): List<FamilyBoardItem>? {
        val me = Cloud.email(getApplication())
        var changed = false
        val out = list.mapNotNull { it ->
            if (it.owner != me || it.ref.isBlank()) return@mapNotNull it
            val n = followItem(it)
            if (n == null) { changed = true; null } else { if (n != it) changed = true; n }
        }
        return if (changed) out else null
    }

    private fun followItem(it: FamilyBoardItem): FamilyBoardItem? {
        val w = work
        val id = it.ref.substringAfter(':')
        return when (it.ref.substringBefore(':')) {
            "task" -> w.issues.firstOrNull { it.id == id }?.let { i ->
                it.copy(
                    text = i.title,
                    sub = i.dueDate?.let { d -> "до " + app.calstats.Fmt.dateNoYear(d) } ?: "",
                    done = it.done || i.status == app.calstats.work.Status.DONE,
                )
            }
            "shopping" -> w.shopLists.firstOrNull { it.id == id }?.let { l ->
                val open = w.shopItems.filter { x -> x.listId == id && !x.done }.joinToString(", ") { it.name }
                it.copy(text = l.name, sub = open.take(120))
            }
            "chore" -> w.chores.firstOrNull { it.id == id }?.let { c ->
                it.copy(text = c.title, sub = if (c.everyDays > 0) "каждые ${c.everyDays} дн." else "")
            }
            "wish" -> w.wishLists.firstOrNull { it.id == id }?.let { l ->
                val ws = w.wishes.filter { x -> x.listId == l.id }.joinToString(", ") { it.title }
                it.copy(text = l.emoji + " " + l.title.ifBlank { l.occasion.ifBlank { "Список желаний" } }, sub = ws.take(120))
            }
            "wardrobe" -> w.wardrobe.firstOrNull { it.id == id }?.let { g ->
                it.copy(text = g.name, sub = listOf(g.category, g.season, g.color).filter { x -> x.isNotBlank() }.joinToString(" · "))
            }
            "property" -> w.property.firstOrNull { it.id == id }?.let { p ->
                it.copy(
                    text = p.name,
                    sub = listOfNotNull(
                        p.place.takeIf { x -> x.isNotBlank() },
                        p.category,
                        p.price.takeIf { x -> x > 0 }?.let { m -> app.calstats.work.SplitMath.money(m) },
                    ).joinToString(" · "),
                )
            }
            "service" -> w.services.firstOrNull { it.id == id }?.let { s ->
                it.copy(
                    text = s.title,
                    sub = listOfNotNull(
                        s.place.takeIf { x -> x.isNotBlank() },
                        "каждые ${s.everyDays} дн.",
                        app.calstats.Fmt.dateNoYear(s.nextDue(java.time.LocalDate.now())),
                    ).joinToString(" · "),
                )
            }
            "stock" -> w.stock.firstOrNull { it.id == id }?.let { s ->
                it.copy(
                    text = s.name,
                    sub = listOfNotNull(s.qty.takeIf { x -> x.isNotBlank() }, s.expires?.let { e -> "до $e" }).joinToString(" · "),
                )
            }
            "note" -> w.notes.firstOrNull { it.id == id }?.let { n ->
                val folder = w.noteFolders.firstOrNull { it.id == n.folderId }?.name
                it.copy(
                    text = n.title.ifBlank { n.body.lineSequence().firstOrNull().orEmpty().take(60) },
                    sub = listOfNotNull(
                        folder?.let { f -> "папка: $f" },
                        if (n.isChecklist) "чек-лист" else null,
                        n.body.take(80).takeIf { b -> b.isNotBlank() && n.title.isNotBlank() },
                    ).joinToString(" · "),
                )
            }
            "folder" -> w.noteFolders.firstOrNull { it.id == id }?.let { f ->
                val items = w.notes.filter { n -> !n.archived && n.folderId == f.id }
                it.copy(text = f.name, sub = items.joinToString(", ") { n -> n.title.ifBlank { "без названия" } }.take(120).ifBlank { "заметок: 0" })
            }
            "movie" -> w.movies.firstOrNull { it.id == id }?.let { m ->
                it.copy(
                    text = m.title + (m.year?.let { y -> " ($y)" } ?: ""),
                    sub = listOfNotNull(m.status.title, m.genres.take(3).joinToString(", ").takeIf { x -> x.isNotBlank() }).joinToString(" · "),
                )
            }
            "reading" -> w.readBooks.firstOrNull { it.id == id }?.let { b ->
                it.copy(
                    text = b.title + if (b.author.isNotBlank()) " — ${b.author}" else "",
                    sub = listOfNotNull(b.status.title, b.kind.title, if (b.total > 0) "${b.current}/${b.total}" else null).joinToString(" · "),
                )
            }
            "trip" -> w.trips.firstOrNull { it.id == id }?.let { t ->
                it.copy(
                    text = t.title + if (t.place.isNotBlank() && t.place != t.title) " — ${t.place}" else "",
                    sub = listOfNotNull(
                        t.start.takeIf { x -> x.isNotBlank() },
                        t.end.takeIf { x -> x.isNotBlank() && x != t.start },
                        t.budget.takeIf { x -> x > 0 }?.let { x -> app.calstats.work.SplitMath.money(x) },
                    ).joinToString(" · "),
                )
            }
            "goal" -> w.lifeGoals.firstOrNull { it.id == id }?.let { g ->
                it.copy(
                    text = g.title,
                    sub = listOfNotNull(
                        g.area.takeIf { x -> x.isNotBlank() },
                        if (g.steps.isNotEmpty()) "шагов: ${g.steps.count { s -> s.done }}/${g.steps.size}" else null,
                        "год ${g.year}",
                    ).joinToString(" · "),
                )
            }
            "recipe" -> w.recipes.firstOrNull { it.id == id }?.let { r ->
                it.copy(
                    text = r.title,
                    sub = listOfNotNull(
                        r.minutes?.takeIf { x -> x > 0 }?.let { x -> "$x мин" },
                        if (r.ingredients.isNotEmpty()) "ингредиентов: ${r.ingredients.size}" else null,
                    ).joinToString(" · "),
                )
            }
            "event" -> instances.firstOrNull { it.eventId == id.toLongOrNull() }?.let { e ->
                val day = java.time.Instant.ofEpochMilli(e.begin).atZone(zone).toLocalDate()
                it.copy(
                    text = e.title,
                    sub = app.calstats.Fmt.dateNoYear(day) + if (e.allDay) " · весь день" else " · " + app.calstats.Fmt.time(java.time.Instant.ofEpochMilli(e.begin).atZone(zone).toLocalTime()),
                )
            }
            "habit" -> w.habits.firstOrNull { it.id == id }?.let { h ->
                it.copy(text = h.name, sub = if (h.perWeek != null) "${h.perWeek} раз в неделю" else "цель ${h.target}")
            }
            "budget" -> w.budgets.firstOrNull { it.id == id }?.let { b ->
                it.copy(text = w.category(b.categoryId)?.name ?: "Бюджет", sub = "лимит " + app.calstats.work.SplitMath.money(b.monthlyLimit))
            }
            "expense" -> w.expenses.firstOrNull { it.id == id }?.let { e ->
                it.copy(
                    text = e.title + " — " + app.calstats.work.SplitMath.money(e.amount),
                    sub = (w.books.firstOrNull { it.id == e.bookId }?.name ?: "") + " · " + e.date,
                )
            }
            "doc" -> w.documents.firstOrNull { it.id == id }?.let { d ->
                it.copy(text = d.kind.title + ": " + d.name, sub = d.expires?.let { e -> "до $e" } ?: "")
            }
            else -> it
        }
    }

    private fun parseFamily(r: JsonObject, email: String): FamilyState? {
        val f = (r["family"] as? JsonObject) ?: return null
        val members = (f["members"] as? JsonArray)?.mapNotNull { m ->
            val o = m as? JsonObject ?: return@mapNotNull null
            FamilyMember(
                (o["id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null,
                (o["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["email"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
            )
        } ?: emptyList()
        val board = f["board"] as? JsonObject
        val items = (board?.get("items") as? JsonArray)?.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = (o["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
            FamilyBoardItem(
                id,
                (o["text"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["done"] as? JsonPrimitive)?.booleanOrNull == true,
                (o["by"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["kind"] as? JsonPrimitive)?.contentOrNull ?: "board",
                (o["sub"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["ref"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["owner"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["day"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["time"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (o["amount"] as? JsonPrimitive)?.longOrNull ?: 0L,
            )
        } ?: emptyList()
        return FamilyState(
            id = (f["id"] as? JsonPrimitive)?.intOrNull ?: 0,
            name = (f["name"] as? JsonPrimitive)?.contentOrNull ?: "Семья",
            owner = (f["owner"] as? JsonPrimitive)?.intOrNull ?: 0,
            members = members,
            code = (f["code"] as? JsonPrimitive)?.contentOrNull,
            codeUntil = (f["codeUntil"] as? JsonPrimitive)?.longOrNull,
            boardVersion = (board?.get("version") as? JsonPrimitive)?.intOrNull ?: 0,
            boardItems = items,
            myId = members.firstOrNull { it.email.equals(email, ignoreCase = true) }?.id ?: 0,
        )
    }

    private fun familyPost(route: String, body: JsonObject): JsonObject {
        val ctx = getApplication<android.app.Application>()
        return Cloud.request(ctx, route, body.toString())
    }

    private fun familyAction(call: () -> JsonObject, ok: String = "Семья обновлена") {
        if (familyBusy) return
        familyBusy = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { call() }
                message = ok
                familyError = null
            } catch (e: Exception) {
                familyError = e.message ?: "Ошибка"
                message = familyError
            }
            familyBusy = false
            familyRefresh()
        }
    }

    fun familyCreate(name: String) = familyAction({ familyPost("family_create", buildJsonObject { put("name", name.trim().ifBlank { "Семья" }) }) }, "Семья создана")
    fun familyInvite() = familyAction({ familyPost("family_invite", buildJsonObject { }) }, "Код приглашения готов")
    fun familyJoin(code: String) = familyAction({ familyPost("family_join", buildJsonObject { put("code", code.trim().uppercase()) }) }, "Вы присоединились к семье")
    fun familyLeave() = familyAction({ familyPost("family_leave", buildJsonObject { }) }, "Вы вышли из семьи")

    fun familyBoardAdd(text: String) {
        val my = Cloud.name(getApplication()).ifBlank { Cloud.email(getApplication()) }
        familyBoardChange { it + FamilyBoardItem(java.util.UUID.randomUUID().toString(), text.trim(), false, my) }
    }

    /** Общее событие семьи (общий календарь между аккаунтами). */
    fun familyAddEvent(title: String, day: String, time: String) {
        val t = title.trim()
        if (t.isBlank()) return
        val my = Cloud.name(getApplication()).ifBlank { Cloud.email(getApplication()) }
        familyBoardChange {
            it + FamilyBoardItem(java.util.UUID.randomUUID().toString(), t, false, my, "calevent", time.trim(), "", "", day, time.trim(), 0)
        }
    }

    /** Общая трата семьи (семейный бюджет между аккаунтами), сумма в копейках. */
    fun familyAddBudget(title: String, amountKop: Long, day: String) {
        val t = title.trim()
        if (t.isBlank() || amountKop <= 0) return
        val my = Cloud.name(getApplication()).ifBlank { Cloud.email(getApplication()) }
        familyBoardChange {
            it + FamilyBoardItem(java.util.UUID.randomUUID().toString(), t, false, my, "fbudget", app.calstats.work.SplitMath.money(amountKop), "", "", day, "", amountKop)
        }
    }

    /** Поделиться выбранными записями модуля (тип — раздел общего списка). Triple: текст, подробности, ссылка на исходную запись. */
    fun familyBoardShare(kind: String, entries: List<Triple<String, String, String>>) {
        if (entries.isEmpty()) return
        val my = Cloud.name(getApplication()).ifBlank { Cloud.email(getApplication()) }
        val me = Cloud.email(getApplication())
        familyBoardChange { cur ->
            cur + entries.map { (t, sub, ref) ->
                FamilyBoardItem(java.util.UUID.randomUUID().toString(), t.trim(), false, my, kind, sub, ref, me)
            }
        }
    }

    fun familyBoardToggle(id: String) = familyBoardChange { list -> list.map { if (it.id == id) it.copy(done = !it.done) else it } }

    fun familyBoardRemove(id: String) = familyBoardChange { list -> list.filter { it.id != id } }

    private fun familyBoardChange(transform: (List<FamilyBoardItem>) -> List<FamilyBoardItem>) {
        val cur = family ?: return
        if (familyBusy) return
        val items = transform(cur.boardItems)
        familyBusy = true
        viewModelScope.launch {
            try {
                val ctx = getApplication<android.app.Application>()
                val body = buildJsonObject {
                    put("base", cur.boardVersion)
                    put("items", buildJsonArray {
                        items.forEach { i -> addJsonObject { put("id", i.id); put("text", i.text); put("done", i.done); put("by", i.by); put("kind", i.kind); put("sub", i.sub); put("ref", i.ref); put("owner", i.owner); put("day", i.day); put("time", i.time); put("amount", i.amount) } }
                    })
                }
                val r = withContext(Dispatchers.IO) { Cloud.request(ctx, "family_board", body.toString()) }
                if ((r["ok"] as? JsonPrimitive)?.booleanOrNull == true) {
                    family = cur.copy(
                        boardVersion = (r["version"] as? JsonPrimitive)?.intOrNull ?: (cur.boardVersion + 1),
                        boardItems = items,
                    )
                } else {
                    val serverItems = (r["items"] as? JsonArray)?.mapNotNull { e ->
                        val o = e as? JsonObject ?: return@mapNotNull null
                        val id = (o["id"] as? JsonPrimitive)?.contentOrNull ?: return@mapNotNull null
                        FamilyBoardItem(
                            id,
                            (o["text"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            (o["done"] as? JsonPrimitive)?.booleanOrNull == true,
                            (o["by"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            (o["kind"] as? JsonPrimitive)?.contentOrNull ?: "board",
                            (o["sub"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            (o["ref"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            (o["owner"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            (o["day"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            (o["time"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                            (o["amount"] as? JsonPrimitive)?.longOrNull ?: 0L,
                        )
                    } ?: emptyList()
                    family = cur.copy(
                        boardVersion = (r["version"] as? JsonPrimitive)?.intOrNull ?: cur.boardVersion,
                        boardItems = serverItems,
                    )
                    message = "Список обновили с другого телефона — показан свежий"
                }
            } catch (e: Exception) {
                message = e.message ?: "Не удалось сохранить список"
            }
            familyBusy = false
        }
    }

    override fun onCleared() {
        observer?.let { resolver.unregisterContentObserver(it) }
        RecorderService.onSaved = null
        if (TelegramService.access === botAccess) TelegramService.access = null
        // Не теряем последнее изменение, если система закрывает экран.
        runCatching { kotlinx.coroutines.runBlocking { saveLock.lock(); try { workStore.save(work) } finally { saveLock.unlock() } } }
        super.onCleared()
    }

    fun reload(delayMs: Long = 0) {
        if (!hasPermission) return
        reloadJob?.cancel()
        reloadJob = viewModelScope.launch {
            if (delayMs > 0) delay(delayMs)
            loading = true
            try {
                val z = zone
                val from = loadStart.atStartOfDay(z).toInstant().toEpochMilli()
                val to = loadEnd.atStartOfDay(z).toInstant().toEpochMilli()
                val result = withContext(Dispatchers.IO) {
                    // внутренний календарь приложения создаётся сам при первом запуске
                    repo.ensureRitmCalendar()
                    val cals = repo.calendars()
                    val inst = repo.instances(from, to)
                    val vendor = LinkedHashSet<Int>()
                    cals.forEach { c -> vendor += c.color }
                    cals.map { it.accountName to it.accountType }.distinct().forEach { (an, at) ->
                        runCatching { repo.eventColors(an, at).map { it.color } }.getOrNull()?.let { vendor += it }
                    }
                    Triple(cals, inst, vendor.toList())
                }
                calendars = result.first
                vendorColors = result.third
                instances = result.second
                now = System.currentTimeMillis()
                today = LocalDate.now()
                loadedOnce = true
                CalendarWidget.refresh(getApplication())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                message = "Не удалось прочитать календарь: ${e.message}"
            } finally {
                loading = false
                lastLoadFinished = System.currentTimeMillis()
            }
        }
    }

    fun syncNow() {
        repo.requestSync(calendars)
        message = "Запрошена синхронизация с Google"
        reload()
        reload(5000)
    }

    // ---------- статистика ----------

    fun includedCalendarIds(): Set<Long> =
        calendars.filter { it.key !in data.excludedCalendars }.map { it.id }.toSet()

    fun groups(): List<DirectionGroup> = Stats.buildGroups(instances, data, includedCalendarIds())

    /** Направление для выбора в платежах и карточках: цвет, название, календари, где встречается. */
    data class DirectionOption(val color: Int, val name: String, val calendars: List<String>, val customId: String? = null)

    /** Полный перечень направлений: свои + названные цвета (даже если событий сейчас нет). */
    fun directionOptions(): List<DirectionOption> {
        val calName = calendars.associate { it.id to it.name }
        val calsByColor = HashMap<Int, LinkedHashSet<String>>()
        instances.forEach { i -> calsByColor.getOrPut(i.color) { LinkedHashSet() } += calName[i.calendarId] ?: "календарь" }
        val custom = data.custom.mapNotNull { c ->
            val col = c.eventColor ?: c.display
            DirectionOption(col, c.name.trim().ifEmpty { "Без названия" }, calsByColor[col]?.toList() ?: emptyList(), c.id)
        }
        val seen = custom.map { it.color }.toHashSet()
        val plain = data.directions.entries
            .filter { it.value.name.isNotBlank() && it.key !in seen }
            .map { (c, d) -> DirectionOption(c, d.name.trim(), calsByColor[c]?.toList() ?: emptyList()) }
        return custom + plain
    }

    fun periodWindow(p: Period = period): Window =
        Stats.window(p.start(loadStart), p.endExclusive(loadEnd), now, data.includeFuture, zone)

    fun calendarById(id: Long): CalendarInfo? = calendars.firstOrNull { it.id == id }

    fun directionName(color: Int): String? =
        data.custom.firstOrNull { it.eventColor == color }?.name?.trim()?.takeIf { it.isNotEmpty() }
            ?: data.directions[color]?.name?.trim()?.takeIf { it.isNotEmpty() }

    /** Цвет события по названию направления, сказанному голосом («работа» → «Работа»). */
    fun directionColorByName(name: String): Int? {
        val n = name.trim().lowercase().trimEnd('а', 'у', 'е', 'ы', 'и', 'ю', 'я', 'о').ifBlank { name.trim().lowercase() }
        val all = data.custom.mapNotNull { c -> val col = c.eventColor ?: return@mapNotNull null; c.name.trim().takeIf { it.isNotEmpty() }?.let { it to col } } +
            data.directions.mapNotNull { (color, d) -> d.name.trim().takeIf { it.isNotEmpty() }?.let { it to color } }
        return all.firstOrNull { it.first.equals(name.trim(), true) }?.second
            ?: all.firstOrNull { it.first.lowercase().startsWith(n) }?.second
            ?: all.firstOrNull { n.length >= 3 && it.first.lowercase().contains(n) }?.second
    }

    /** Цвет для показа: свой цвет направления, если задан. */
    fun directionDisplay(color: Int): Int =
        data.custom.firstOrNull { it.eventColor == color }?.display ?: data.directions[color]?.display ?: color

    fun upsertCustomDirection(c: CustomDirection) =
        update(data.copy(custom = if (data.custom.any { it.id == c.id }) data.custom.map { if (it.id == c.id) c else it } else data.custom + c))

    fun deleteCustomDirection(id: String) = update(data.copy(custom = data.custom.filter { it.id != id }))

    fun setDirectionDisplay(color: Int, display: Int?) {
        val cur = data.directions[color] ?: DirectionSetting(color, "")
        update(data.copy(directions = data.directions + (color to cur.copy(display = display))))
    }

    // ---------- направления и настройки ----------

    private fun update(d: AppData) {
        data = d
        store.save(d)
    }

    fun setDirectionName(color: Int, name: String) {
        val cur = data.directions[color] ?: DirectionSetting(color, "")
        update(data.copy(directions = data.directions + (color to cur.copy(name = name))))
    }

    fun setDirectionHidden(color: Int, hidden: Boolean) {
        val cur = data.directions[color] ?: DirectionSetting(color, "")
        update(data.copy(directions = data.directions + (color to cur.copy(hidden = hidden))))
    }

    fun setCalendarIncluded(cal: CalendarInfo, included: Boolean) {
        val set = if (included) data.excludedCalendars - cal.key else data.excludedCalendars + cal.key
        update(data.copy(excludedCalendars = set))
    }

    fun setIncludeFuture(v: Boolean) = update(data.copy(includeFuture = v))

    // ---------- события ----------

    suspend fun loadEvent(id: Long): EventDetails? = withContext(Dispatchers.IO) { repo.event(id) }

    suspend fun eventColors(cal: CalendarInfo): List<EventColorOption> =
        withContext(Dispatchers.IO) { repo.eventColors(cal.accountName, cal.accountType) }

    fun defaultCalendar(): CalendarInfo? {
        val writable = calendars.filter { it.writable && it.visible }.ifEmpty { calendars.filter { it.writable } }
        return writable.firstOrNull { it.key == data.lastCalendarKey }
            ?: writable.firstOrNull { it.primary && it.accountType == "com.google" }
            ?: writable.firstOrNull { it.accountType == "com.google" }
            ?: writable.firstOrNull()
    }

    fun saveEvent(
        existingId: Long?, calendar: CalendarInfo, title: String, description: String,
        begin: Long, end: Long, allDay: Boolean, colorKey: String?,
        rrule: String?, reminders: List<Int>,
        extraCalendars: List<CalendarInfo> = emptyList(),
        location: String = "",
    ) {
        viewModelScope.launch {
            try {
                var copies = 0
                var movedFrom: Long? = null
                val ok = withContext(Dispatchers.IO) {
                    if (existingId == null) {
                        val main = repo.insert(calendar.id, title, description, begin, end, allDay, colorKey, rrule, reminders, location) != null
                        if (main) {
                            // событие сразу в нескольких календарях (копии)
                            extraCalendars.filter { it.id != calendar.id }.forEach { c ->
                                if (repo.insert(c.id, title, description, begin, end, allDay, null, rrule, reminders, location) != null) copies++
                            }
                        }
                        main
                    } else {
                        val old = repo.event(existingId)
                        if (old != null && old.calendarId != calendar.id) {
                            // Перенос между календарями: создаём в новом и удаляем старый — надёжнее смены CALENDAR_ID
                            // (смена через update на Samsung→Google приводила к потере события).
                            val keyOk = colorKey != null && runCatching {
                                repo.eventColors(calendar.accountName, calendar.accountType).any { it.key == colorKey }
                            }.getOrDefault(false)
                            val newId = repo.insert(calendar.id, title, description, begin, end, allDay, if (keyOk) colorKey else null, rrule, reminders, location)
                            if (newId != null) {
                                movedFrom = old.calendarId
                                repo.delete(existingId)
                                true
                            } else false
                        } else {
                            repo.update(existingId, title, description, begin, end, allDay, colorKey, rrule, reminders, location = location)
                        }
                    }
                }
                if (ok) {
                    update(data.copy(lastCalendarKey = calendar.key))
                    val sync = listOfNotNull(calendar, calendars.firstOrNull { it.id == movedFrom }) + extraCalendars
                    repo.requestSync(sync)
                    message = if (existingId == null) "Событие добавлено" + (if (copies > 0) " · копий: $copies" else "")
                    else if (movedFrom != null) "Событие перенесено в «${calendar.name}»" else "Событие сохранено"
                    pop()
                    reload()
                } else {
                    message = "Не удалось сохранить событие"
                }
            } catch (e: Exception) {
                message = "Ошибка: ${e.message}"
            }
        }
    }

    /**
     * Слить цвета направления в один: события цветов fromColors перекрашиваются в target
     * (ключ цвета берётся из цветов того аккаунта, к которому относится календарь события).
     */
    fun mergeDirectionColors(fromColors: List<Int>, target: Int) {
        viewModelScope.launch {
            var done = 0
            var skipped = 0
            withContext(Dispatchers.IO) {
                val keysByCal = HashMap<Long, Map<Int, String>>()
                calendars.forEach { cal ->
                    keysByCal[cal.id] = repo.eventColors(cal.accountName, cal.accountType).associate { it.color to it.key }
                }
                instances.filter { it.color in fromColors && it.color != target }.distinctBy { it.eventId }.forEach { inst ->
                    val ev = repo.event(inst.eventId) ?: return@forEach
                    val key = keysByCal[ev.calendarId]?.get(target)
                    if (key == null) { skipped++; return@forEach }
                    if (repo.recolor(ev.id, key)) done++ else skipped++
                }
            }
            message = "Перекрашено событий: $done" + (if (skipped > 0) " · не удалось: $skipped" else "")
            reload()
        }
    }

    /** Перетаскивание события в сетке дня/недели: сдвиг на deltaMin минут (только неповторяющиеся). */
    fun moveEvent(e: EventInstance, deltaMin: Int) {
        if (deltaMin == 0) return
        viewModelScope.launch {
            val d = withContext(Dispatchers.IO) { repo.event(e.eventId) }
            if (d == null) { message = "Событие не найдено"; return@launch }
            if (d.recurring) { message = "Повторяющееся событие перенесите в редакторе"; return@launch }
            val shift = deltaMin * 60_000L
            val ok = withContext(Dispatchers.IO) {
                repo.update(d.id, d.title, d.description, d.dtStart + shift, (d.dtEnd ?: (d.dtStart + 3600_000L)) + shift, d.allDay, d.colorKey, null, d.reminders)
            }
            if (ok) {
                val t = java.time.Instant.ofEpochMilli(d.dtStart + shift).atZone(zone)
                message = "«${d.title}» → ${Fmt.dayTitle(t.toLocalDate(), today).lowercase()}, ${Fmt.time(t.toLocalTime())}"
                calendars.firstOrNull { it.id == d.calendarId }?.let { repo.requestSync(listOf(it)) }
                reload()
            } else message = "Не удалось перенести (календарь только для чтения?)"
        }
    }

    /** instanceBegin != null — удалить только это повторение серии. */
    fun deleteEvent(id: Long, calendar: CalendarInfo?, instanceBegin: Long? = null, popAfter: Boolean = true) {
        viewModelScope.launch {
            try {
                val ok = withContext(Dispatchers.IO) {
                    if (instanceBegin != null) {
                        repo.deleteInstance(id, instanceBegin)
                    } else {
                        // сохраняем копию в корзину календаря — событие можно восстановить
                        val old = repo.event(id)
                        val deleted = repo.delete(id)
                        if (deleted && old != null) {
                            val key = calendars.firstOrNull { it.id == old.calendarId }?.key ?: calendar?.key ?: ""
                            CalendarTrash.add(
                                getApplication(), CalTrashEvent(
                                    calendarKey = key, calendarId = old.calendarId, title = old.title, description = old.description,
                                    dtStart = old.dtStart, dtEnd = old.dtEnd, allDay = old.allDay, colorKey = old.colorKey,
                                    rrule = old.rrule, reminders = old.reminders,
                                ),
                            )
                        }
                        deleted
                    }
                }
                message = if (!ok) "Не удалось удалить событие"
                else if (instanceBegin != null) "Событие удалено"
                else "Событие удалено — его можно вернуть в «Корзине календаря»"
                if (ok) {
                    calendar?.let { repo.requestSync(listOf(it)) }
                    if (popAfter) pop()
                    reload()
                }
            } catch (e: Exception) {
                message = "Ошибка: ${e.message}"
            }
        }
    }

    // ---------- календарь ----------

    /** Видимые календари — для вкладки «Календарь» (статистика может считать не все). */
    fun visibleCalendarIds(): Set<Long> = calendars.filter { it.visible }.map { it.id }.toSet()

    /** События по дням (многодневные — в каждом дне). */
    fun eventsByDay(): Map<LocalDate, List<EventInstance>> {
        val ids = visibleCalendarIds()
        val z = zone
        val map = HashMap<LocalDate, MutableList<EventInstance>>()
        for (i in instances.filter { it.calendarId in ids }.distinctEvents()) {
            var d = Stats.firstDay(i, z)
            val last = Stats.lastDay(i, z)
            var guard = 0
            while (!d.isAfter(last) && guard < 62) {
                // день рождения из календаря контактов дублирует строку 🎂 — пропускаем
                if (!(i.allDay && Birthdays.isDuplicate(i.title, birthdayNamesOn(d)))) map.getOrPut(d) { mutableListOf() } += i
                d = d.plusDays(1)
                guard++
            }
        }
        return map
    }

    // ---------- задачи, проекты, люди, расходы ----------

    /** Любое изменение рабочего пространства: сохраняем в файл и обновляем виджеты. */
    fun undoDelete(e: TrashEntry) {
        updateWork { Trash.restore(it, e) }
        undo = null
        viewModelScope.launch(Dispatchers.IO) { Trash.remove(getApplication(), e.id) }
    }

    /** Идёт синхронизация общих проектов (облачные копии обычных проектов). */
    var sharedBusy by mutableStateOf(false)
        private set
    private var sharedPushJob: kotlinx.coroutines.Job? = null

    private val saveLock = kotlinx.coroutines.sync.Mutex()
    private var sideJob: kotlinx.coroutines.Job? = null

    /** Последнее удаление — для кнопки «Отменить». */
    var undo by mutableStateOf<TrashEntry?>(null)

    /**
     * Синхронизировать общие проекты: обычные проекты, которые лежат в облаке и доступны участникам.
     * Локально это те же Project/Issue/Sprint, поэтому работают доска, бэклог, спринты и все остальные экраны.
     */
    fun sharedSync(quiet: Boolean = true) {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx) || sharedBusy) return
        sharedBusy = true
        viewModelScope.launch {
            var err: String? = null
            try {
                val infos = withContext(Dispatchers.IO) { SharedProjects.list(ctx) }
                val remoteIds = infos.map { it.id }.toSet()
                for (info in infos) {
                    val remoteParsed = SharedProjectSyncUtil.fromJson(info.data)
                    val local = work.projects.firstOrNull { it.sharedId == info.id }
                        ?: remoteParsed?.project?.id?.let { pid -> work.projects.firstOrNull { it.id == pid && it.sharedId == null } }
                    val remote = run {
                        var r = remoteParsed
                        if (r == null) r = SharedProjectSyncUtil.legacy(work, info)
                        r
                    } ?: continue
                    if (local == null) {
                        val h = SharedProjectSyncUtil.hash(remote)
                        updateWork { ws -> SharedProjectSyncUtil.applyRemote(ws, info, remote, info.version, h) }
                        if (!quiet) message = "Открыт общий проект «${remote.project.name}»"
                        continue
                    }
                    val localBundle = SharedProjectSyncUtil.bundle(work, local)
                    val localHash = SharedProjectSyncUtil.hash(localBundle)
                    val localChanged = localHash != local.sharedHash
                    if (localChanged) {
                        try {
                            val ver = withContext(Dispatchers.IO) {
                                SharedProjects.save(ctx, info.id, local.sharedVersion, local.name, local.color, SharedProjectSyncUtil.json(localBundle))
                            }
                            updateWork { ws -> SharedProjectSyncUtil.updateMeta(ws, local.id, info, ver, localHash) }
                        } catch (e: Cloud.ApiError) {
                            if (e.code != 409) throw e
                            val merged = mergeSharedBundles(localBundle, remote)
                            val ver = withContext(Dispatchers.IO) {
                                SharedProjects.save(ctx, info.id, info.version, merged.project.name, merged.project.color, SharedProjectSyncUtil.json(merged))
                            }
                            val h = SharedProjectSyncUtil.hash(merged)
                            updateWork { ws -> SharedProjectSyncUtil.applyRemote(ws, info, merged, ver, h) }
                            message = "Общий проект «${merged.project.name}»: объединены изменения с нескольких устройств"
                        }
                    } else if (info.version > local.sharedVersion) {
                        val h = SharedProjectSyncUtil.hash(remote)
                        updateWork { ws -> SharedProjectSyncUtil.applyRemote(ws, info, remote, info.version, h) }
                        if (!quiet) message = "Общий проект «${remote.project.name}» обновлён"
                    } else {
                        val metaMembers = SharedProjectSyncUtil.members(info)
                        val metaOwner = SharedProjectSyncUtil.owner(work, info)
                        if (local.sharedMembers != metaMembers || local.sharedOwnerName != info.ownerName || local.sharedOwner != metaOwner) {
                            updateWork { ws -> SharedProjectSyncUtil.updateMeta(ws, local.id, info, local.sharedVersion, local.sharedHash) }
                        }
                    }
                }
                val stale = work.projects.filter { it.sharedId != null && it.sharedId !in remoteIds }
                if (stale.isNotEmpty()) {
                    updateWork { ws -> stale.fold(ws) { acc, p -> app.calstats.work.WorkOps.deleteProject(acc, p.id) } }
                    if (!quiet) message = "Общий проект удалён или доступ к нему закрыт"
                }
            } catch (e: Exception) {
                err = e.message ?: "Нет связи с сервером"
            } finally {
                sharedBusy = false
            }
            if (err != null && !quiet) message = "Общие проекты: $err"
        }
    }

    private fun mergeSharedBundles(local: SharedProjectBundle, remote: SharedProjectBundle): SharedProjectBundle {
        // Локальные задачи важнее при совпадении id, но чужие новые задачи и спринты тоже сохраняем.
        val sprints = (remote.sprints + local.sprints).associateBy { it.id }.values.toList()
        val issues = (remote.issues + local.issues).associateBy { it.id }.values.toList()
        return SharedProjectBundle(local.project, sprints, issues)
    }

    /** Сделать обычный проект общим: создать облачную копию и пригласить телефоны (если переданы). */
    fun makeProjectShared(projectId: String, phones: List<String> = emptyList()) {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx)) { message = "Войдите в аккаунт zritm.ru, чтобы сделать проект общим"; return }
        if (sharedBusy) { message = "Синхронизация уже идёт — попробуйте через пару секунд"; return }
        sharedBusy = true
        viewModelScope.launch {
            try {
                val p = work.project(projectId) ?: throw IllegalStateException("Проект не найден")
                if (p.sharedId != null) {
                    message = "Проект уже общий"
                    return@launch
                }
                val bundle = SharedProjectSyncUtil.bundle(work, p)
                val id = withContext(Dispatchers.IO) { SharedProjects.create(ctx, p.name, p.color, SharedProjectSyncUtil.json(bundle)) }
                val h = SharedProjectSyncUtil.hash(bundle)
                updateWork { ws ->
                    ws.copy(projects = ws.projects.map {
                        if (it.id == p.id) it.copy(sharedId = id, sharedVersion = 1, sharedOwner = true, sharedHash = h) else it
                    })
                }
                var invited = 0
                val failed = mutableListOf<String>()
                for (ph in phones.distinct()) {
                    try {
                        withContext(Dispatchers.IO) { SharedProjects.invite(ctx, id, ph) }
                        invited++
                    } catch (e: Exception) {
                        failed += "${ph}: ${e.message ?: "ошибка"}"
                    }
                }
                val info = withContext(Dispatchers.IO) { runCatching { SharedProjects.list(ctx).firstOrNull { it.id == id } }.getOrNull() }
                if (info != null) updateWork { ws -> SharedProjectSyncUtil.updateMeta(ws, p.id, info, info.version, h) }
                message = "Проект стал общим" +
                    (if (invited > 0) " · приглашено: $invited" else "") +
                    (if (failed.isNotEmpty()) " · не приглашены: ${failed.joinToString("; ")}" else "")
            } catch (e: Exception) {
                message = "Не удалось сделать проект общим: ${e.message ?: "ошибка"}"
            } finally {
                sharedBusy = false
            }
        }
    }

    /** Пригласить в уже существующий общий проект по номеру телефона. */
    fun inviteShared(projectId: String, phone: String, done: (String?) -> Unit) {
        val ctx = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(ctx)) { done("Войдите в аккаунт zritm.ru"); return }
        val p = work.project(projectId)
        val sid = p?.sharedId
        if (sid == null) { done("Проект ещё не опубликован — попробуйте через пару секунд"); return }
        viewModelScope.launch {
            try {
                val nm = withContext(Dispatchers.IO) { SharedProjects.invite(ctx, sid, phone) }
                message = if (nm.isBlank()) "Приглашение отправлено" else "Приглашён(а): $nm"
                done(null)
                sharedSync(quiet = true)
            } catch (e: Exception) {
                done(e.message ?: "Не удалось пригласить")
            }
        }
    }

    /** Удалить проект: общий — у всех (владелец) или выйти из него (участник), обычный — локально. */
    fun deleteProjectAware(project: Project) {
        val ctx = getApplication<android.app.Application>()
        if (project.sharedId == null) {
            updateWork { app.calstats.work.WorkOps.deleteProject(it, project.id) }
            selectProject(null)
            return
        }
        val sid = project.sharedId
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (project.sharedOwner) SharedProjects.delete(ctx, sid) else SharedProjects.leave(ctx, sid)
                }
                updateWork { app.calstats.work.WorkOps.deleteProject(it, project.id) }
                selectProject(null)
                message = if (project.sharedOwner) "Общий проект удалён у всех участников" else "Вы вышли из общего проекта"
            } catch (e: Exception) {
                message = "Не удалось удалить общий проект: ${e.message ?: "ошибка"}"
            }
        }
    }

    fun updateWork(transform: (Workspace) -> Workspace) {
        val old = work
        val w = transform(old)
        work = w
        if (Trash.count(w) < Trash.count(old)) {
            Trash.diff(old, w)?.takeIf { it.count <= 300 }?.let { e ->
                undo = e
                viewModelScope.launch(Dispatchers.IO) { Trash.add(getApplication(), e) }
            }
        }
        // Запись по очереди и только самой свежей версии: быстрые нажатия (вода, привычки)
        // больше не пишут файл параллельно и не могут затереть новое старым.
        viewModelScope.launch(Dispatchers.IO) {
            saveLock.lock()
            try { if (work === w) runCatching { workStore.save(w); workStamp = workStore.stamp() } } finally { saveLock.unlock() }
        }
        // Аккаунт zritm.ru: пометить, что есть новое, и отправить через минуту тишины
        Cloud.markDirty(getApplication())
        scheduleCloud()
        // Если есть общие проекты — отправить изменения в облако общего проекта (после короткой паузы)
        if (!sharedBusy && Cloud.loggedIn(getApplication()) && w.projects.any { it.sharedId != null }) {
            try { sharedPushJob?.cancel() } catch (_: Exception) {}
            sharedPushJob = viewModelScope.launch {
                kotlinx.coroutines.delay(1500)
                sharedSync(quiet = true)
            }
        }
        sideJob?.cancel()
        sideJob = viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(700)
            val cur = work
            runCatching { TasksWidget.refresh(getApplication()) }
            runCatching { app.calstats.widget.TodayWidget.refresh(getApplication()) }
            runCatching { app.calstats.widget.CardsWidget.refresh(getApplication()) }
            runCatching { app.calstats.widget.ShoppingWidget.refresh(getApplication()) }
            runCatching { app.calstats.widget.FinanceWidget.refresh(getApplication()) }
            runCatching { app.calstats.widget.OperationsWidget.refresh(getApplication()) }
            runCatching { Notify.scheduleHabits(getApplication(), cur) }
            runCatching { Notify.scheduleMeds(getApplication(), cur) }
            runCatching { Notify.scheduleNotes(getApplication(), cur) }
            exportDates(cur)
        }
    }



    /** Пришло из «Поделиться» — ждёт выбора, куда сохранить. */
    var incoming by mutableStateOf<SharedText?>(null)

    fun saveIncomingAsShopping() {
        val sh = incoming ?: return
        incoming = null
        updateWork { w0 ->
            var w = w0
            val list = w.shopLists.firstOrNull { !it.archived } ?: app.calstats.work.ShopList(newId(), "Продукты").also { w = w.copy(shopLists = w.shopLists + it) }
            val items = app.calstats.work.Shop.parse(sh.text).map { (n, q) -> app.calstats.work.ShopItem(newId(), list.id, n, q) }
            w.copy(shopItems = w.shopItems + items)
        }
        tab = Tab.SHOPPING
    }

    fun saveIncomingAsNote(navigate: Boolean = true) {
        val sh = incoming ?: return
        incoming = null
        val note = NoteImport.fromSharedText(sh.text, sh.subject, sh.source)
        updateWork { WorkOps.upsertNote(it, note) }
        if (!navigate) return
        tab = Tab.NOTES
        push(Screen.NoteEdit(note.id))
    }

    fun saveIncomingAsWish(listId: String) {
        val sh = incoming ?: return
        incoming = null
        val link = Regex("""https?://\S+""").find(sh.text)?.value.orEmpty()
        val rest = sh.text.replace(link, "").trim().lines().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        val title = (sh.subject?.trim()?.takeIf { it.isNotEmpty() } ?: rest).ifEmpty { "Желание" }.take(120)
        updateWork { WorkOps.upsertWish(it, Wish(newId(), listId, title, link = link)) }
        message = "Добавлено в список желаний"
        tab = Tab.WISHES
        push(Screen.WishListDetail(listId))
    }

    fun saveIncomingAsTask(navigate: Boolean = true) {
        val sh = incoming ?: return
        incoming = null
        var w = work
        if (w.projects.isEmpty()) {
            w = WorkOps.upsertProject(w, Project(newId(), "ЛИЧ", "Личное", PALETTE[0]))
        }
        val project = w.project(currentProjectId) ?: w.projects.first { !it.archived }
        val lines = sh.text.trim().lines()
        val title = (sh.subject?.trim()?.takeIf { it.isNotEmpty() } ?: lines.first()).take(120)
        val (w2, issue) = WorkOps.createIssue(
            w,
            Issue(newId(), project.id, 0, title, description = sh.text.trim(), assigneeId = ME),
        )
        work = w2
        updateWork { w2 }
        if (!navigate) return
        tab = Tab.TASKS
        push(Screen.IssueDetail(issue.id))
    }

    fun reloadWork() {
        work = workStore.load()
    }

    /** Мои незакрытые задачи со сроком — для календаря. */
    fun myIssuesByDue(): Map<LocalDate, List<Issue>> =
        work.issues.filter { it.assigneeId == ME && it.dueDate != null }.groupBy { it.dueDate!! }

    fun toggleIssueDone(i: Issue) = updateWork {
        WorkOps.setStatus(
            it, i.id,
            if (i.status == Status.DONE) Status.TODO else Status.DONE,
        )
    }

    // ---------- учёт алкоголя ----------

    /** null — снять отметку. */
    fun setDrink(date: LocalDate, drank: Boolean?) {
        drinks = sobrietyStore.set(date, drank)
        CalendarWidget.refresh(getApplication())
        if (date == today.minusDays(1)) DrinkReminder.cancel(getApplication())
    }

    var themeMode by mutableStateOf(
        runCatching { ThemeMode.valueOf(uiPrefs.getString("theme", null) ?: "SYSTEM") }.getOrDefault(ThemeMode.SYSTEM),
    )
        private set
    fun changeTheme(t: ThemeMode) {
        uiChanged()
        themeMode = t
        uiPrefs.edit().putString("theme", t.name).apply()
    }

    /** Показывать «Без алкоголя» среди привычек. */
    var alcoholHabitShown by mutableStateOf(uiPrefs.getBoolean("alcohol_habit", true))
        private set
    fun showAlcoholHabit(v: Boolean) {
        alcoholHabitShown = v
        uiPrefs.edit().putBoolean("alcohol_habit", v).apply()
    }

    fun changeReminderEnabled(v: Boolean) {
        sobrietyStore.reminderEnabled = v
        reminderEnabled = v
        DrinkReminder.schedule(getApplication())
    }

    fun changeReminderTime(t: java.time.LocalTime) {
        sobrietyStore.reminderTime = t
        reminderTime = t
        DrinkReminder.schedule(getApplication())
    }

    var notificationAsked: Boolean
        get() = sobrietyStore.notificationAsked
        set(v) { sobrietyStore.notificationAsked = v }

    fun testReminder() {
        val app = getApplication<Application>()
        if (!DrinkReminder.canNotify(app)) {
            message = "Уведомления выключены — разрешите их в настройках Android"
            return
        }
        DrinkReminder.showQuestion(app, today.minusDays(1), force = true)
    }

    // ---------- резервная копия ----------

    fun backupFileName(): String = Backup.fileName()
    fun csvFileName(): String = "napravleniya-sobytiya-${LocalDate.now()}.csv"

    private fun backupJson(): JSONObject {
        val json = DataStore.toJson(data)
        json.put("work", JSONObject(WorkStore.json.encodeToString(Workspace.serializer(), work)))
        json.put("bank_cards", BankCards.exportJson(getApplication()))
        json.put("sobriety", sobrietyStore.backupJson())
        json.put("prefs", Backup.prefsJson(getApplication()))
        val app = getApplication<Application>()
        json.put("account", JSONObject()
            .put("email", Cloud.email(app)).put("name", Cloud.name(app)).put("phone", Cloud.phone(app)))
        json.put("made", java.time.LocalDateTime.now().toString())
        return json
    }

    var backupFolder by mutableStateOf(Backup.folderName(getApplication()))
        private set
    var backupLast by mutableStateOf(Backup.lastAuto(getApplication()))
        private set
    var backupError by mutableStateOf(Backup.lastError(getApplication()))
        private set

    fun exportBackup(uri: Uri, password: String? = null) {
        viewModelScope.launch {
            try {
                val json = backupJson()
                val stored = Backup.backupPass(getApplication())?.concatToString()
                val pw = (password?.takeIf { it.isNotBlank() } ?: stored)?.toCharArray()
                if (pw == null) {
                    message = "Сначала задайте пароль резервной копии"
                    return@launch
                }
                val n = withContext(Dispatchers.IO) {
                    resolver.openOutputStream(uri)?.use { Backup.writeZip(getApplication(), json, it, pw) }
                        ?: error("файл недоступен")
                }
                message = "Копия сохранена с паролем: все модули, аккаунт и $n файлов (фото документов, карт, аватар)"
                cloudVaultSync()
            } catch (e: Exception) {
                message = "Не удалось сохранить копию: ${e.message}"
            }
        }
    }

    fun setBackupFolder(tree: Uri?) {
        try {
            if (tree != null && !Backup.hasPass(getApplication())) {
                message = "Сначала задайте пароль резервной копии"
                return
            }
            Backup.setFolder(getApplication(), tree)
            backupFolder = Backup.folderName(getApplication())
            if (tree != null) backupToFolder(silent = false)
        } catch (e: Exception) {
            message = "Эта папка не даёт постоянного доступа: ${e.message}. Выберите папку Яндекс Диска или память телефона"
        }
    }

    fun backupToFolder(silent: Boolean = true) {
        viewModelScope.launch {
            if (!Backup.hasPass(getApplication())) {
                val m = "Не задан пароль резервной копии"
                backupError = m
                if (!silent) message = m
                return@launch
            }
            try {
                val json = backupJson()
                val name = withContext(Dispatchers.IO) { Backup.writeToFolder(getApplication(), json) }
                if (!silent) message = "Копия $name сохранена в «$backupFolder»"
                cloudVaultSync()
            } catch (e: Exception) {
                if (!silent) message = "Не удалось сохранить в папку: ${e.message}"
            }
            backupLast = Backup.lastAuto(getApplication())
            backupError = Backup.lastError(getApplication())
        }
    }

    fun importBackup(uri: Uri, password: String? = null, onNeedPassword: (() -> Unit)? = null) {
        viewModelScope.launch {
            try {
                val pw = password?.takeIf { it.isNotBlank() }?.toCharArray()
                val json = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)?.use { Backup.read(getApplication(), it, pw) }
                        ?: error("файл недоступен")
                }
                message = applyBackupJson(json)
            } catch (e: Backup.PasswordRequired) {
                onNeedPassword?.invoke() ?: run { message = "Копия защищена паролем" }
            } catch (e: Backup.WrongPassword) {
                onNeedPassword?.invoke()
                message = "Неверный пароль — попробуйте ещё раз"
            } catch (e: Exception) {
                message = "Не удалось восстановить: ${e.message}"
            }
        }
    }

    /** Применяет уже расшифрованный JSON копии (файл или облако). Должно вызываться на главном потоке. */
    private fun applyBackupJson(json: JSONObject): String {
        if (json.optString("app") != DataStore.APP_MARK) {
            return "Это не файл резервной копии этого приложения"
        }
        val restored = DataStore.fromJson(json)
        update(restored)
        val restoredWork = json.optJSONObject("work")?.let {
            WorkStore.json.decodeFromString(Workspace.serializer(), it.toString())
        }
        if (restoredWork != null) updateWork { restoredWork }
        json.optJSONObject("sobriety")?.let {
            sobrietyStore.restore(it)
            drinks = sobrietyStore.load()
            reminderEnabled = sobrietyStore.reminderEnabled
            reminderTime = sobrietyStore.reminderTime
            DrinkReminder.schedule(getApplication())
        }
        json.optJSONArray("bank_cards")?.let { BankCards.restoreJson(getApplication(), it) }
        val prefs = json.optJSONObject("prefs")
        prefs?.let { Backup.restorePrefs(getApplication(), it) }
        Messenger.clearUploadedFlags(getApplication())
        CloudFiles.reset(getApplication())
        // Аккаунт: почта, имя и телефон — без токена. Если на телефоне уже другой аккаунт, не подменяем его.
        json.optJSONObject("account")?.let { acc ->
            val app = getApplication<android.app.Application>()
            val email = acc.optString("email")
            val token = Cloud.token(app)
            if (token == null || Cloud.email(app).equals(email, true)) {
                app.getSharedPreferences("cloud", android.content.Context.MODE_PRIVATE).edit()
                    .putString("email", email)
                    .putString("name", acc.optString("name"))
                    .putString("phone", acc.optString("phone"))
                    .apply()
                cloudChanged()
            }
        }
        return "Восстановлено: направлений ${restored.directions.values.count { it.name.isNotBlank() }}" +
            (restoredWork?.let { ", задач ${it.issues.size}, расходов ${it.expenses.size}, карт ${it.cards.size}" } ?: "") +
            (if (prefs != null) ". Перезапустите приложение, чтобы применились настройки" else "")
    }

    /** Сохранить полную зашифрованную копию в аккаунт (включая банковские карты и ключи чата). */
    fun cloudVaultSync(manual: Boolean = false, force: Boolean = false) {
        val app = getApplication<android.app.Application>()
        if (!Cloud.loggedIn(app)) {
            if (manual) message = "Войдите в аккаунт zritm.ru"
            return
        }
        if (!Cloud.isCloud(app)) {
            if (manual) message = "Включите облачное хранение в аккаунте — тогда в облако попадут и фото с файлами"
            return
        }
        if (!manual && !force && !CloudVault.autoFor(app, Cloud.email(app))) return
        val pw = Backup.backupPass(app)?.concatToString()
        if (pw == null) {
            if (manual || force) message = "Сначала задайте пароль резервной копии"
            return
        }
        val json = backupJson()
        viewModelScope.launch {
            try {
                val uploaded = withContext(Dispatchers.IO) { CloudVault.upload(app, json, pw, force = force || manual) }
                if (manual) message = if (uploaded) "Зашифрованная копия сохранена в облаке" else "В облаке уже актуальная копия"
            } catch (e: Exception) {
                if (manual) message = "Не удалось сохранить в облако: ${e.message}"
                else Cloud.fail(app, e)
            }
        }
    }

    /** Включить/выключить автообновление зашифрованной копии в облаке. */
    fun setCloudVault(on: Boolean): Boolean {
        val app = getApplication<android.app.Application>()
        if (!on) {
            CloudVault.setAuto(app, false, "")
            message = "Автообновление облачной копии выключено"
            return true
        }
        if (!Cloud.loggedIn(app)) {
            message = "Войдите в аккаунт zritm.ru"
            return false
        }
        if (!Backup.hasPass(app)) {
            message = "Сначала задайте пароль резервной копии"
            return false
        }
        if (!Cloud.isCloud(app)) {
            message = "Включите облачное хранение в аккаунте — иначе фото и файлы не попадут в облако"
            return false
        }
        CloudVault.setAuto(app, true, Cloud.email(app))
        cloudVaultSync(manual = true)
        return true
    }

    /** После смены пароля копии перешифровать облачную копию (если она уже использовалась). */
    fun onBackupPasswordChanged() {
        val app = getApplication<android.app.Application>()
        val sameOwner = CloudVault.owner(app).equals(Cloud.email(app), true)
        if (sameOwner && (CloudVault.auto(app) || CloudVault.lastUpload(app) > 0)) cloudVaultSync(force = true)
    }

    /** Восстановить все данные из зашифрованной облачной копии. */
    fun restoreCloudBackup(password: String, onDone: (() -> Unit)? = null) {
        val app = getApplication<android.app.Application>()
        val pw = password.trim()
        if (pw.isEmpty()) { message = "Введите пароль резервной копии"; onDone?.invoke(); return }
        if (!Cloud.loggedIn(app)) { message = "Сначала войдите в аккаунт zritm.ru"; onDone?.invoke(); return }
        viewModelScope.launch {
            try {
                val json = withContext(Dispatchers.IO) { CloudVault.download(app, pw) }
                val summary = applyBackupJson(json)
                CloudVault.setAuto(app, true, Cloud.email(app))
                Cloud.markDirty(app)
                message = summary + ". Облачная копия подключена к этому телефону."
            } catch (e: CloudVault.BadPassword) {
                message = "Неверный пароль облачной копии"
            } catch (e: CloudVault.EmptyVault) {
                message = "В облаке ещё нет сохранённой копии"
            } catch (e: Exception) {
                message = "Не удалось восстановить из облака: ${e.message}"
            } finally {
                onDone?.invoke()
            }
        }
    }

    /** Все события (с направлениями) в таблицу CSV — открывается в Excel и Google Таблицах. */
    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            try {
                val z = zone
                val included = includedCalendarIds()
                val cals = calendars.associateBy { it.id }
                val rows = instances.filter { it.calendarId in included }
                val sb = StringBuilder("﻿")
                sb.append("Дата;Начало;Окончание;Весь день;Часы;Направление;Название;Календарь\n")
                for (i in rows) {
                    val start = java.time.Instant.ofEpochMilli(i.begin).atZone(if (i.allDay) java.time.ZoneOffset.UTC else z)
                    val end = java.time.Instant.ofEpochMilli(i.end).atZone(if (i.allDay) java.time.ZoneOffset.UTC else z)
                    val hours = if (i.allDay) "" else Fmt.hours((i.end - i.begin) / 60_000L)
                    val cells = listOf(
                        start.toLocalDate().toString(),
                        if (i.allDay) "" else Fmt.time(start.toLocalTime()),
                        if (i.allDay) "" else Fmt.time(end.toLocalTime()),
                        if (i.allDay) "да" else "",
                        hours,
                        directionName(i.color) ?: DataStore.colorToHex(i.color),
                        i.title,
                        cals[i.calendarId]?.name ?: "",
                    )
                    sb.append(cells.joinToString(";") { "\"" + it.replace("\"", "\"\"") + "\"" }).append('\n')
                }
                withContext(Dispatchers.IO) {
                    resolver.openOutputStream(uri)?.use { it.write(sb.toString().toByteArray(Charsets.UTF_8)) }
                        ?: error("файл недоступен")
                }
                message = "Выгружено событий: ${rows.size}"
            } catch (e: Exception) {
                message = "Не удалось выгрузить: ${e.message}"
            }
        }
    }
}
