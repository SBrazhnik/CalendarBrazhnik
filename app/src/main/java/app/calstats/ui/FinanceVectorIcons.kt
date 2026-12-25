package app.calstats.ui

import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.calstats.R

data class VectorCatIcon(val key: String, val label: String, val keys: String, val res: Int)
val VECTOR_CAT_ICONS = listOf(
    VectorCatIcon("accounts", "Счета", "счета кошелёк деньги", R.drawable.ic_m_accounts),
    VectorCatIcon("ai", "ИИ", "ии помощник", R.drawable.ic_m_ai),
    VectorCatIcon("analysis", "Анализ", "анализ статистика бизнес", R.drawable.ic_m_analysis),
    VectorCatIcon("calendar", "Календарь", "календарь даты", R.drawable.ic_m_calendar),
    VectorCatIcon("car", "Авто", "авто машина транспорт", R.drawable.ic_m_car),
    VectorCatIcon("cards", "Карты", "карты кредит банк", R.drawable.ic_m_cards),
    VectorCatIcon("chat", "Связь", "связь чат телефон", R.drawable.ic_m_chat),
    VectorCatIcon("children", "Дети", "дети ребёнок школа", R.drawable.ic_m_children),
    VectorCatIcon("chores", "Уборка и ремонт", "уборка ремонт инструменты", R.drawable.ic_m_chores),
    VectorCatIcon("dev", "Подработка", "it разработка фриланс", R.drawable.ic_m_dev),
    VectorCatIcon("docs", "Документы", "документы налоги госуслуги", R.drawable.ic_m_docs),
    VectorCatIcon("finance", "Категория", "категория тег прочее", R.drawable.ic_m_finance),
    VectorCatIcon("goals", "Цели", "цели накопления", R.drawable.ic_m_goals),
    VectorCatIcon("guide", "Инструкции", "инструкции книги", R.drawable.ic_m_guide),
    VectorCatIcon("habits", "Привычки", "привычки", R.drawable.ic_m_habits),
    VectorCatIcon("health", "Здоровье", "здоровье врач аптека", R.drawable.ic_m_health),
    VectorCatIcon("home", "Дом", "дом жилье жкх", R.drawable.ic_m_home),
    VectorCatIcon("home_util", "Коммуналка", "коммуналка свет вода газ", R.drawable.ic_m_home_util),
    VectorCatIcon("homes", "Объекты", "объекты недвижимость дача", R.drawable.ic_m_homes),
    VectorCatIcon("journal", "Дневник", "дневник психолог", R.drawable.ic_m_journal),
    VectorCatIcon("meals", "Питание", "еда питание кофе ресторан", R.drawable.ic_m_meals),
    VectorCatIcon("money", "Деньги", "деньги накопления инвестиции", R.drawable.ic_m_money),
    VectorCatIcon("movies", "Кино", "кино фильмы развлечения", R.drawable.ic_m_movies),
    VectorCatIcon("notes", "Заметки", "заметки подарки", R.drawable.ic_m_notes),
    VectorCatIcon("pantry", "Запасы", "запасы продукты", R.drawable.ic_m_pantry),
    VectorCatIcon("parcels", "Посылки", "посылки доставка", R.drawable.ic_m_parcels),
    VectorCatIcon("people", "Люди", "люди близкие семья", R.drawable.ic_m_people),
    VectorCatIcon("pets", "Питомцы", "питомцы животные", R.drawable.ic_m_pets),
    VectorCatIcon("plants", "Растения", "растения цветы", R.drawable.ic_m_plants),
    VectorCatIcon("reading", "Книги", "книги чтение образование", R.drawable.ic_m_reading),
    VectorCatIcon("shopping", "Покупки", "покупки продукты магазин", R.drawable.ic_m_shopping),
    VectorCatIcon("tasks", "Задачи", "задачи", R.drawable.ic_m_tasks),
    VectorCatIcon("trips", "Поездки", "поездки путешествия отпуск", R.drawable.ic_m_trips),
    VectorCatIcon("wardrobe", "Гардероб", "гардероб одежда обувь", R.drawable.ic_m_wardrobe),
    VectorCatIcon("wishes", "Желания", "желания подарки праздник", R.drawable.ic_m_wishes),
    VectorCatIcon("workouts", "Тренировки", "спорт тренировки фитнес", R.drawable.ic_m_workouts),
    VectorCatIcon("x_apple", "Фрукты", "фрукты яблоко еда", R.drawable.ic_x_apple),
    VectorCatIcon("x_bank", "Банк", "банк кредит вклад", R.drawable.ic_x_bank),
    VectorCatIcon("x_bath", "Ванная", "ванна гигиена", R.drawable.ic_x_bath),
    VectorCatIcon("x_bulb", "Идея и электричество", "идея лампа свет", R.drawable.ic_x_bulb),
    VectorCatIcon("x_cake", "Торт", "торт день рождения сладкое", R.drawable.ic_x_cake),
    VectorCatIcon("x_camera", "Камера", "камера фото видео", R.drawable.ic_x_camera),
    VectorCatIcon("x_card", "Банковская карта", "карта банк", R.drawable.ic_x_card),
    VectorCatIcon("x_clock", "Время", "время часы", R.drawable.ic_x_clock),
    VectorCatIcon("x_cloud", "Облако", "облако интернет", R.drawable.ic_x_cloud),
    VectorCatIcon("x_coffee", "Кофе", "кофе напиток кафе", R.drawable.ic_x_coffee),
    VectorCatIcon("x_contact", "Контакт", "контакт телефон связь", R.drawable.ic_x_contact),
    VectorCatIcon("x_file", "Файл", "файл документ", R.drawable.ic_x_file),
    VectorCatIcon("x_flag", "Флаг", "флаг штраф", R.drawable.ic_x_flag),
    VectorCatIcon("x_flame", "Огонь", "огонь газ отопление", R.drawable.ic_x_flame),
    VectorCatIcon("x_folder", "Папка", "папка документы", R.drawable.ic_x_folder),
    VectorCatIcon("x_game", "Игры", "игры геймпад", R.drawable.ic_x_game),
    VectorCatIcon("x_gift", "Подарок", "подарок праздник", R.drawable.ic_x_gift),
    VectorCatIcon("x_globe", "Интернет", "интернет глобус сеть", R.drawable.ic_x_globe),
    VectorCatIcon("x_heart", "Сердце", "сердце здоровье любовь", R.drawable.ic_x_heart),
    VectorCatIcon("x_image", "Картинка", "картинка фото", R.drawable.ic_x_image),
    VectorCatIcon("x_laptop", "Ноутбук", "ноутбук компьютер работа", R.drawable.ic_x_laptop),
    VectorCatIcon("x_mail", "Почта", "почта письмо", R.drawable.ic_x_mail),
    VectorCatIcon("x_map_pin", "Место", "место адрес карта", R.drawable.ic_x_map_pin),
    VectorCatIcon("x_message", "Сообщение", "сообщение чат связь", R.drawable.ic_x_message),
    VectorCatIcon("x_mobile", "Телефон", "телефон мобильный связь", R.drawable.ic_x_mobile),
    VectorCatIcon("x_money", "Наличные", "деньги наличные", R.drawable.ic_x_money),
    VectorCatIcon("x_moon", "Луна", "луна ночь сон", R.drawable.ic_x_moon),
    VectorCatIcon("x_music", "Музыка", "музыка песни", R.drawable.ic_x_music),
    VectorCatIcon("x_palette", "Творчество", "творчество рисование краски", R.drawable.ic_x_palette),
    VectorCatIcon("x_party", "Праздник", "праздник вечеринка", R.drawable.ic_x_party),
    VectorCatIcon("x_phone", "Звонок", "звонок телефон связь", R.drawable.ic_x_phone),
    VectorCatIcon("x_pill", "Лекарства", "лекарства таблетки здоровье", R.drawable.ic_x_pill),
    VectorCatIcon("x_plane", "Самолёт", "самолёт путешествия перелёт", R.drawable.ic_x_plane),
    VectorCatIcon("x_receipt", "Квитанция", "квитанция чек платежи", R.drawable.ic_x_receipt),
    VectorCatIcon("x_refresh", "Возврат", "возврат обмен подписка", R.drawable.ic_x_refresh),
    VectorCatIcon("x_run", "Бег", "бег спорт тренировка", R.drawable.ic_x_run),
    VectorCatIcon("x_scale", "Весы", "весы здоровье вес", R.drawable.ic_x_scale),
    VectorCatIcon("x_scissors", "Стрижка", "стрижка красота парикмахер", R.drawable.ic_x_scissors),
    VectorCatIcon("x_shield", "Страховка", "страховка защита", R.drawable.ic_x_shield),
    VectorCatIcon("x_shower", "Душ", "душ ванная гигиена", R.drawable.ic_x_shower),
    VectorCatIcon("x_smile", "Улыбка", "улыбка настроение", R.drawable.ic_x_smile),
    VectorCatIcon("x_snow", "Снег", "снег зима", R.drawable.ic_x_snow),
    VectorCatIcon("x_sparkle", "Красота и уход", "красота уход блеск", R.drawable.ic_x_sparkle),
    VectorCatIcon("x_star", "Звезда", "звезда избранное", R.drawable.ic_x_star),
    VectorCatIcon("x_steps", "Шаги", "шаги ходьба", R.drawable.ic_x_steps),
    VectorCatIcon("x_sun", "Солнце", "солнце лето", R.drawable.ic_x_sun),
    VectorCatIcon("x_tag", "Тег", "тег категория", R.drawable.ic_x_tag),
    VectorCatIcon("x_thermo", "Температура", "температура градусник", R.drawable.ic_x_thermo),
    VectorCatIcon("x_trophy", "Награда", "награда кубок", R.drawable.ic_x_trophy),
    VectorCatIcon("x_user", "Человек", "человек профиль", R.drawable.ic_x_user),
    VectorCatIcon("x_water", "Вода", "вода капля", R.drawable.ic_x_water),
    VectorCatIcon("x_work", "Работа", "работа портфель", R.drawable.ic_x_work),
    VectorCatIcon("x_wrench", "Ремонт", "ремонт инструменты", R.drawable.ic_x_wrench),
    VectorCatIcon("x_zap", "Электричество", "электричество молния свет", R.drawable.ic_x_zap),
)

fun vectorCatRes(key: String): Int? = VECTOR_CAT_ICONS.firstOrNull { it.key == key }?.res

private val CATEGORY_NAME_VECTORS = mapOf(
    "продукты" to "shopping", "кафе и рестораны" to "meals", "транспорт" to "trips", "авто" to "car",
    "дом и жкх" to "home_util", "связь и интернет" to "chat", "здоровье" to "health", "одежда" to "wardrobe",
    "развлечения" to "movies", "подписки" to "accounts", "подарки" to "wishes", "образование" to "reading",
    "путешествия" to "trips", "красота" to "journal", "дети" to "children", "животные" to "pets",
    "спорт" to "workouts", "другое" to "finance", "зарплата" to "money", "подработка" to "dev",
    "проценты и кэшбэк" to "analysis", "возвраты" to "accounts", "другие доходы" to "finance",
    "одежда и обувь" to "wardrobe", "коммуналка" to "home_util", "растения" to "plants",
    "питомцы" to "pets", "благотворительность" to "people", "ипотека" to "home", "аренда" to "home",
)

private val CATEGORY_EMOJI_VECTORS = mapOf(
    "🛒" to "shopping", "🍽" to "meals", "🚕" to "trips", "⛽" to "car", "🏠" to "home_util",
    "📱" to "chat", "💊" to "health", "👕" to "wardrobe", "🎉" to "movies", "🔁" to "accounts",
    "🎁" to "wishes", "📚" to "reading", "✈" to "trips", "💅" to "journal", "🧸" to "children",
    "🐾" to "pets", "🏃" to "workouts", "🏷" to "finance", "💼" to "money", "🧰" to "dev",
    "🏦" to "accounts", "🔄" to "accounts", "🍔" to "meals", "☕" to "meals", "🍵" to "meals",
    "🚗" to "car", "🚌" to "trips", "🚿" to "home_util", "🪴" to "plants", "🌸" to "plants",
    "👶" to "children", "🧒" to "children", "🐶" to "pets", "🐱" to "pets", "🏋" to "workouts",
    "🎓" to "reading", "🎬" to "movies", "🎮" to "movies", "💳" to "cards", "🧾" to "accounts",
)

fun preferredCategoryVector(name: String, emoji: String): String? {
    val n = name.trim().lowercase().replace('ё', 'е')
    CATEGORY_NAME_VECTORS[n]?.let { return it }
    return CATEGORY_EMOJI_VECTORS[emoji.trim()]
}

@Composable
fun CatGlyph(vector: String, emojiFallback: String, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    val res = vectorCatRes(vector)
    if (res != null) Icon(painterResource(res), null, modifier.size(22.dp), tint = tint) else Text(emojiFallback, modifier = modifier)
}
