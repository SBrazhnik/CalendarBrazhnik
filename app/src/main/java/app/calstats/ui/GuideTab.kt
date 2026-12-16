@file:OptIn(ExperimentalMaterial3Api::class)

package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import app.calstats.ui.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.MainViewModel
import app.calstats.Screen
import app.calstats.Tab

/** Инструкция по модулю: шаги и схема экрана с отмеченными цифрами местами. */
class Guide(
    val tab: Tab?,
    val title: String,
    val intro: String,
    val steps: List<String>,
    val tips: List<String> = emptyList(),
    val screen: (() -> Unit)? = null,
    val mock: @Composable () -> Unit,
)

// ---------- Элементы схем ----------

/** Рамка «телефона» со шапкой экрана. */
@Composable
private fun Phone(title: String, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 300.dp).fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .border(3.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.background)
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("☰", fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp), modifier = Modifier.weight(1f))
            }
            content()
        }
    }
}

/** Номер шага на схеме. */
@Composable
private fun Num(n: Int) {
    Box(Modifier.size(18.dp).clip(CircleShape).background(Color(0xFFE0954F)), contentAlignment = Alignment.Center) {
        Text("$n", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

/** Выделенный элемент с номером шага. */
@Composable
private fun Mark(n: Int?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier) {
        Box(if (n != null) Modifier.border(2.dp, Color(0xFFE0954F), RoundedCornerShape(10.dp)).padding(2.dp) else Modifier) { content() }
        if (n != null) Box(Modifier.align(Alignment.TopEnd).padding(1.dp)) { Num(n) }
    }
}

@Composable
private fun Chips(items: List<String>, selected: Int = 0, mark: Int? = null) {
    Mark(mark) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            items.forEachIndexed { i, t ->
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp))
                        .background(if (i == selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer)
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                ) {
                    Text(t, fontSize = 10.sp, color = if (i == selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun MCard(title: String, value: String? = null, sub: String? = null, mark: Int? = null, modifier: Modifier = Modifier, color: Color? = null) {
    Mark(mark, modifier) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(8.dp)) {
            Text(title, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = color ?: MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (value != null) Text(value, style = MaterialTheme.typography.displaySmall.copy(fontSize = 18.sp, lineHeight = 20.sp), maxLines = 1)
            if (sub != null) Text(sub, fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

@Composable
private fun MRow(text: String, right: String = "", mark: Int? = null) {
    Mark(mark) {
        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(text, fontSize = 10.sp, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(right, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun Fab(text: String, mark: Int? = null) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Mark(mark) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer).padding(horizontal = 10.dp, vertical = 6.dp)) {
                Text("+ $text", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
    }
}

@Composable
private fun Two(a: @Composable (Modifier) -> Unit, b: @Composable (Modifier) -> Unit, gap: Dp = 6.dp) {
    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
        a(Modifier.weight(1f))
        b(Modifier.weight(1f))
    }
}

// ---------- Инструкции ----------

val GUIDES: List<Guide> = listOf(
    Guide(
        null, "Начало работы",
        "Приложение собрано из модулей. Включите нужные, остальные спрячьте — данные не пропадут.",
        listOf(
            "Кнопка ☰ слева вверху открывает меню со всеми модулями.",
            "Вверху меню — фото и имя: открывают «Профиль и настройки» (там же «Подключения»).",
            "Похожее собрано в один пункт: «Дом», «Финансы», «Здоровье», «Задачи» (+ цели), «Заметки» (+ дневник), «Документы» (+ карты), «Досуг» (кино, чтение, поездки) — разделы вверху.",
            "Внизу меню — «Профиль и настройки», Инструкции, «О приложении» и обновления.",
            "Модули включаются и выключаются в «Профиль и настройки» → «Общие» → «Модули».",
            "Тема оформления (авто, светлая, тёмная, «Лес») — там же, на вкладке «Общие».",
        ),
        tips = listOf("Жест «назад» возвращает на предыдущий модуль, двойной «назад» — выход."),
    ) {
        Row(Modifier.fillMaxWidth().widthIn(max = 300.dp), horizontalArrangement = Arrangement.Center) {
            Column(
                Modifier.width(170.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    .border(2.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(14.dp)).padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Mark(1) { Text("☰  Зелёный ритм", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                listOf("Главная", "Календарь", "Задачи", "Финансы", "Здоровье").forEachIndexed { i, t ->
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp))
                            .background(if (i == 0) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent).padding(4.dp),
                    ) { Text(t, fontSize = 10.sp, color = if (i == 0) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface) }
                }
                HorizontalDivider()
                Mark(2) { Text("Профиль и настройки", fontSize = 10.sp) }
                Text("Инструкции · О приложении", fontSize = 10.sp)
                Mark(3) { Chips(listOf("Профиль", "Общие", "Уведомл."), 1) }
                Mark(4) { Text("Тема: Авто · Светлая · Лес", fontSize = 10.sp) }
            }
        }
    },
    Guide(
        Tab.HOME, "Главная",
        "Сводка дня из всех модулей. Плитки можно расставить как удобно.",
        listOf(
            "Быстрые кнопки: + Трата, + Событие, + Задача, + Заметка.",
            "Нажмите плитку — откроется модуль.",
            "Зажмите плитку и перетащите на новое место.",
            "В режиме настройки (✎ вверху) S / M / L меняет размер, глаз — скрывает плитку.",
        ),
    ) {
        Phone("Главная") {
            Mark(1) { Chips(listOf("+ Трата", "+ Событие", "+ Задача"), -1) }
            Mark(2) { MCard("Календарь", "3 события", "10:00 Планёрка") }
            Two({ MCard("Финансы", "1 250 ₽", "сегодня", modifier = it) }, { MCard("Здоровье", "1 240", "ккал из 2100", mark = 3, modifier = it) })
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MCard("Привычки", "3/5", modifier = Modifier.weight(1f))
                MCard("Документы", "2", modifier = Modifier.weight(1f))
                Mark(4, Modifier.weight(1f)) { MCard("S M L 👁", "", "размер") }
            }
        }
    },
    Guide(
        Tab.CALENDAR, "Календарь",
        "События из Google Календаря телефона: всё, что добавлено здесь, появляется в Google, и наоборот.",
        listOf(
            "Переключатель вида: список, день, 3 дня, неделя, расписание.",
            "Месяц сверху сворачивается — потяните его вверх или вниз.",
            "Нажмите на день, затем «+», чтобы добавить событие с повтором и напоминаниями.",
            "Строка «Пил / Не пил» под днём — учёт алкоголя прямо в календаре.",
        ),
        tips = listOf("Цвет события определяет направление в «Анализе».", "⟳ — синхронизировать с Google сейчас."),
    ) {
        Phone("Календарь") {
            Chips(listOf("Список", "День", "3 дня", "Неделя"), 0, 1)
            Mark(2) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(6.dp)) {
                    Text("Ноябрь", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    Text("пн вт ср чт пт сб вс", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("17 18 19 20 21 22 23", fontSize = 9.sp)
                }
            }
            MRow("10:00 Планёрка", "1 ч")
            MRow("19:00 Тренировка", "1,5 ч")
            Mark(4) { Chips(listOf("Не пил", "Пил"), 0) }
            Fab("Событие", 3)
        }
    },
    Guide(
        Tab.TASKS, "Задачи",
        "Задачи и проекты как в Jira: статусы, исполнители, сроки, спринты.",
        listOf(
            "Выберите проект или «Все задачи».",
            "Вид: доска по статусам или список.",
            "«+ Задача» — название, срок, исполнитель, приоритет. Сохраняется сразу.",
            "Задачу можно получить из Telegram: «задача Позвонить в банк».",
        ),
    ) {
        Phone("Задачи") {
            Chips(listOf("Все", "Дом", "Работа"), 0, 1)
            Chips(listOf("Доска", "Список"), 0, 2)
            Two({ MCard("К работе", null, "• Купить билеты\n• Отчёт", modifier = it) }, { MCard("В работе", null, "• Ремонт", modifier = it) })
            Fab("Задача", 3)
        }
    },
    Guide(
        Tab.FINANCE, "Финансы",
        "Расходы и доходы, банки и счета, бюджеты, платежи, долги, цели и общие расходы с друзьями.",
        listOf(
            "«Обзор» — баланс всех счетов, доходы и расходы месяца, накопления и капитал.",
            "«Расходы» и «Доходы» — отдельные разделы: сумма за месяц, разбивка по категориям и операции по дням. «+ Операция» — расход, доход или перевод.",
            "«Счета» — перечень банков; нажмите на банк — его счета и карты с остатками. «+ Банк», внутри банка «+ Счёт или карта». У счёта — остаток на дату: операции после неё прибавятся сами.",
            "«Общие расходы» — чеки на компанию и кто кому должен (раньше отдельный модуль «Расходы»).",
            "«Бюджеты» — лимиты по категориям, «Платежи» — подписки и ЖКХ, «Цели» — на что копите.",
            "⋮ → «Импорт выписки» загружает CSV из банка (Т-Банк, Сбер и др.).",
        ),
        tips = listOf("Трату можно записать и сообщением боту: «трата 350 кофе»."),
    ) {
        Phone("Финансы") {
            Chips(listOf("Обзор", "Расходы", "Доходы", "Счета"), 0, 1)
            MCard("Все счета", "84 300 ₽", "доходы +120 000 · расходы −35 700")
            MCard("Накопления", "250 000 ₽", "мне должны 15 000 · я должен 5 000", mark = 3)
            Fab("Операция", 2)
        }
    },
    Guide(
        Tab.FINANCE, "Долги и займы",
        "Финансы → «Долги»: кто сколько и за что должен — люди и компании, с процентами в месяц.",
        listOf(
            "Вверху — сколько должны вам и сколько должны вы, итог и просрочки.",
            "«+ Мне должны» / «+ Я должен»: выберите человека или компанию (или введите новые), за что, сумму, срок и процент в месяц.",
            "Карточка долга показывает остаток, набежавшие проценты и сколько будет к сроку.",
            "«Мне вернули» / «Я заплатил» — частичный или полный платёж; сначала гасятся проценты.",
        ),
        tips = listOf("Проценты простые: начисляются каждый день на остаток долга.", "«Напомнить» отправит вежливое сообщение в любой мессенджер."),
    ) {
        Phone("Финансы") {
            Chips(listOf("Обзор", "Счета", "Долги"), 2)
            Mark(1) { Two({ MCard("Мне должны", "45 000 ₽", modifier = it, color = Color(0xFF3F8A5A)) }, { MCard("Я должен", "12 000 ₽", modifier = it, color = Color(0xFFC0583F)) }) }
            Mark(2) { Chips(listOf("+ Мне должны", "+ Я должен"), 0) }
            MRow("Иван · ↙ ремонт машины · 3%/мес", "31 800 ₽", 3)
            MRow("ООО «Ромашка» · ↗ аренда", "12 000 ₽")
            MRow("Мне вернули 5 000 ₽", "", 4)
        }
    },
    Guide(
        Tab.HABITS, "Привычки",
        "Полезные привычки и те, что хотите бросить. Серии и проценты выполнения.",
        listOf(
            "Нажмите кружок дня, чтобы отметить выполнение. Стрелки над днями листают недели — можно отметить и прошлые.",
            "Шаги и тренировки отмечаются сами по Samsung Health: в привычке «Отмечать сама» выберите шаги, сон, тренировку или воду.",
            "«Бросить» — отмечайте срывы; серия считает дни без срыва.",
            "Карточка привычки — месяц целиком и статистика.",
            "«+ Привычка» — шаблоны: вода, зарядка, чтение, шаги…",
        ),
    ) {
        Phone("Привычки") {
            MRow("💧 Вода 8 стаканов   ● ● ● ○ ○ ○ ○", "3/7", 1)
            MRow("🚭 Не курю — 12 дней", "", 2)
            MRow("📖 Чтение 20 мин   ● ● ○", "", 3)
            Fab("Привычка", 4)
        }
    },
    Guide(
        Tab.HEALTH, "Здоровье и питание",
        "Питание, вода, вес и данные Samsung Health: шаги, сон, пульс, тренировки.",
        listOf(
            "Стрелками или датой вверху выберите любой день — всё покажется за него.",
            "Кнопки приёмов пищи: поиск в своей базе, в интернете или по штрихкоду.",
            "«+ стакан» — учёт воды; «Записать» — вес.",
            "Разделы: День, Привычки, Питание, Шаги, Сон, Тренировки, Вес, Давление, Лекарства… Лишние можно скрыть или переставить кнопкой ✎ после разделов.",
            "«Статистика» — средние за неделю и месяц, сравнение с прошлым периодом и выводы.",
            "«Профиль» — рост, вес, цель: по ним считаются нормы КБЖУ и воды.",
        ),
        tips = listOf("Подключите Samsung Health: «Профиль и настройки» → «Подключения» → Samsung Health → «Подключить»."),
    ) {
        Phone("Здоровье") {
            Chips(listOf("День", "Питание", "Активность", "Статистика"), 0, 4)
            Mark(1) { MRow("‹   Сегодня, 22 ноября   ›") }
            MCard("Питание", "1 240 ккал", "осталось 860 · Б 70 Ж 40 У 150")
            Chips(listOf("🍳 Завтрак", "🍲 Обед +"), -1, 2)
            Two({ MCard("💧 Вода", "1 250 мл", mark = 3, modifier = it) }, { MCard("🚶 Шаги", "6 420", modifier = it) })
        }
    },
    Guide(
        Tab.DOCS, "Документы и подписки",
        "Сроки документов, их номера и фото; подписки и пробные периоды.",
        listOf(
            "«+ Документ» — тип, владелец, номер, срок действия, фото.",
            "Документы с истекающим сроком поднимаются наверх.",
            "Вкладка «Подписки» — сколько уходит в месяц и год.",
            "Защита отпечатком включается внизу списка.",
        ),
    ) {
        Phone("Документы") {
            Chips(listOf("Документы", "Подписки"), 0, 3)
            MRow("🛡 ОСАГО · •••• 4521", "12 дн", 2)
            MRow("🪪 Паспорт РФ", "до 2031")
            Fab("Документ", 1)
            MRow("🔒 Защита отпечатком", "", 4)
        }
    },
    Guide(
        Tab.MONEY, "Общие расходы",
        "Делите траты с друзьями в поездке или дома — как Kittysplit.",
        listOf(
            "Создайте «счёт» (поездку) и добавьте участников.",
            "Добавляйте траты: кто платил и на кого делить.",
            "Приложение посчитает, кто кому сколько должен, минимальным числом переводов.",
        ),
    ) {
        Phone("Расходы") {
            MCard("Поездка в Казань", "вам должны 3 200 ₽", "4 участника", mark = 1)
            MRow("Отель · платил Иван", "18 000 ₽", 2)
            MRow("Аня → Вам", "3 200 ₽", 3)
        }
    },
    Guide(
        Tab.ANALYSIS, "Анализ",
        "Сколько дней и часов вы уделяете каждому направлению жизни.",
        listOf(
            "Выберите период: неделя, месяц, год, свой.",
            "Направления определяются цветом события в календаре.",
            "Нажмите направление — разбивка по месяцам и список событий.",
        ),
    ) {
        Phone("Анализ") {
            Chips(listOf("Неделя", "Месяц", "Год"), 1, 1)
            MRow("🟢 Спорт · 12 дней", "18 ч", 3)
            MRow("🔵 Работа · 20 дней", "160 ч")
            MRow("Цвет = направление", "", 2)
        }
    },
    Guide(
        Tab.WISHES, "Желания",
        "Списки желаний к праздникам и поводам — как Подаркус.",
        listOf("Создайте список (день рождения, Новый год).", "Добавляйте желания со ссылкой и ценой.", "Отмечайте подаренное; делитесь списком."),
    ) {
        Phone("Желания") {
            MCard("🎂 День рождения", "через 24 дня", "6 желаний", mark = 1)
            MRow("Наушники · ozon.ru", "9 990 ₽", 2)
            MRow("✓ Книга", "подарено", 3)
        }
    },
    Guide(
        Tab.NOTES, "Заметки",
        "Заметки и чек-листы. Можно принимать текст из любого приложения.",
        listOf(
            "«+ Заметка» — текст или список с галочками.",
            "В Samsung Notes, Keep, браузере: «Поделиться» → «В Зелёный ритм».",
            "Импорт архива Google Keep (Takeout) — в меню модуля.",
        ),
    ) {
        Phone("Заметки") {
            MCard("Покупки", null, "☑ молоко  ☐ хлеб  ☐ яйца", mark = 1)
            MRow("↪ Поделиться → В Зелёный ритм", "", 2)
            MRow("⋮ Импорт из Google Keep", "", 3)
        }
    },
    Guide(
        Tab.ACCOUNTS, "Подключения и Telegram",
        "Откуда приложение берёт данные: Samsung Health, Google, Яндекс, банк — и Telegram-бот для записей и напоминаний.",
        listOf(
            "Samsung Health → «Подключить» и разрешите доступ в Health Connect.",
            "Telegram: «Профиль и настройки» → «Профиль» → карточка Telegram → «Подключить». Откроется бот — нажмите «Старт».",
            "Ссылка не открывается? «Подключить по коду»: найдите бота в Telegram сами и отправьте ему 8 цифр из приложения.",
            "Кнопки меню бота: Сегодня, Завтра, Задачи, Финансы, Покупки, Привычки, Напоминания. Боту можно писать: «кофе 250», «купить хлеб», «напомни в пятницу позвонить в банк», любой текст — заметка.",
        ),
        tips = listOf(
            "«Бот на связи» — ответ за 1–2 секунды, даже когда приложение закрыто.",
            "Утренняя сводка, напоминания о документах и подписках, новые версии — переключатели в той же карточке.",
            "Код действует 30 минут. Ответы бот берёт из данных на телефоне, поэтому телефону нужен интернет.",
        ),
    ) {
        Phone("Профиль и настройки") {
            Chips(listOf("Профиль", "Общие", "Уведомл."), 0)
            Mark(1) { MCard("Telegram · бот @Zelenyritm_bot", null, "Напоминания, сводка и записи через Telegram") }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Mark(1) { Chips(listOf("Подключить"), 0) }
                Mark(2) { Chips(listOf("Подключить по коду"), -1) }
            }
            Mark(2) { MCard("Код для бота", "4827 1953", "действует 30 минут") }
            Mark(3) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceContainer).padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("Бот:  ✅ «Зелёный ритм» подключён", fontSize = 9.sp)
                    Chips(listOf("📅 Сегодня", "📆 Завтра"), -1)
                    Chips(listOf("✅ Задачи", "💸 Финансы"), -1)
                }
            }
            MRow("💬 «кофе 250»", "→ Финансы", 4)
        }
    },
    Guide(
        Tab.SHOPPING, "Покупки",
        "Списки покупок: продукты, аптека, дом. Отмечайте прямо в магазине.",
        listOf(
            "Вверху — списки; «+ список» создаёт новый.",
            "Пишите через запятую: «молоко 2, хлеб, яйца 10 шт» — каждая позиция добавится отдельно.",
            "Нажмите позицию — она зачеркнётся и уйдёт вниз.",
            "Кнопка «Поделиться» отправит список в мессенджер.",
        ),
        tips = listOf("Текст из другого приложения: «Поделиться» → «В Зелёный ритм» → «В покупки»."),
    ) {
        Phone("Покупки") {
            Chips(listOf("🛒 Продукты · 3", "💊 Аптека"), 0, 1)
            MRow("молоко 2, хлеб…", "+", 2)
            MRow("☑ Хлеб", "", 3)
            MRow("☐ Молоко", "2")
        }
    },
    Guide(
        Tab.CARDS, "Бонусные карты",
        "Все карты магазинов в одном месте: на кассе — крупный штрихкод и яркий экран.",
        listOf(
            "«+ Карта» → «Сканировать штрихкод»: наведите камеру на карту или на экран другого приложения.",
            "«С фото карты»: выберите фото или скриншот — штрихкод найдётся сам, фото сохранится.",
            "Файлы .pkpass (Wallet, PassWallet) открываются прямо в приложении — «Открыть с помощью».",
            "Нажмите карту на кассе — экран станет ярким. Часто используемые поднимаются наверх.",
        ),
        tips = listOf("Google Кошелёк и «Кошелёк» не отдают карты другим приложениям — переносите сканированием или скриншотом."),
    ) {
        Phone("Карты") {
            Two({ MCard("Пятёрочка", null, "•• 4521", mark = 4, modifier = it, color = Color(0xFFE31E24)) }, { MCard("Лента", null, "•• 1180", modifier = it, color = Color(0xFF003C96)) })
            MRow("📷 Сканировать штрихкод", "", 1)
            MRow("🖼 С фото карты", "", 2)
            MRow("📥 Файл .pkpass", "", 3)
        }
    },
    Guide(
        Tab.GOALS, "Цели",
        "Цели на год по сферам жизни с шагами и прогрессом.",
        listOf("«+ Цель» — название, сфера, зачем это вам.", "Добавьте шаги — прогресс посчитается по выполненным.", "Отмечайте шаги прямо в карточке цели."),
    ) {
        Phone("Цели") {
            MCard("Прогресс года", "42%", mark = 2)
            MCard("💪 Пробежать 10 км", null, "☑ 3 км  ☐ 5 км  ☐ 10 км", mark = 3)
            Fab("Цель", 1)
        }
    },
    Guide(
        Tab.JOURNAL, "Дневник",
        "Короткая запись дня, три благодарности и лучший момент.",
        listOf("Каждый день — новый вопрос-подсказка.", "Заполните благодарности и лучший момент дня.", "Стрелками или датой откройте прошлые записи."),
    ) {
        Phone("Дневник") {
            MRow("‹  Сегодня  ›", "", 3)
            MCard("Что сегодня получилось лучше всего?", null, "…", mark = 1)
            MCard("🙏 Три благодарности", null, "1. … 2. … 3. …", mark = 2)
        }
    },
    Guide(
        Tab.CAR, "Авто",
        "Включается в «Модулях». Заправки, ТО, ремонт и траты на машину.",
        listOf("Добавьте машину и интервал ТО (км и месяцы).", "«+ Запись» — заправка с литрами и пробегом, ТО, ремонт, штраф.", "Расход л/100 км и траты за месяц считаются сами; о ТО напомню."),
    ) {
        Phone("Авто") {
            Two({ MCard("Пробег", "54 300 км", modifier = it) }, { MCard("Расход", "8,4 л", mark = 3, modifier = it) })
            MRow("⛽ Заправка · 40 л", "2 400 ₽", 2)
            MRow("🔧 Следующее ТО через 900 км", "", 3)
            Fab("Запись", 2)
        }
    },
    Guide(
        Tab.HOME_UTIL, "Дом",
        "Всё по дому в одном пункте меню: коммуналка, покупки, дела по дому, растения и питомцы — переключаются вверху.",
        listOf("Вверху «Дома» — разделы: Коммуналка, Покупки, Дела по дому, Растения, Питомцы.", "Коммуналка: добавьте счётчики (вода, свет, газ), нажмите счётчик — показание и тариф.", "С 20 по 25 число напомню передать показания."),
    ) {
        Phone("Дом") {
            MRow("🚰 Холодная вода · 123,4 м³", "", 1)
            MRow("⚡ Электричество · расход 180", "990 ₽", 2)
            MRow("Пора передать показания", "", 3)
        }
    },
    Guide(
        Tab.PETS, "Питомцы",
        "Включается в «Модулях». Прививки, обработки, ветеринар, вес.",
        listOf("«+ Питомец» — кличка, порода, дата рождения, чип.", "«+ Событие» — прививка или обработка: дата повтора ставится сама.", "Ближайшие дела — вверху и в утренней сводке."),
    ) {
        Phone("Питомцы") {
            MCard("Скоро", null, "💉 Рекс: прививка через 5 дн.", mark = 3)
            MRow("🐶 Рекс · 3 г. · 24 кг", "", 1)
            MRow("+ Событие", "", 2)
        }
    },
    Guide(
        Tab.MEALS, "Меню",
        "Включается в меню («Порядок»). Планируйте блюда на неделю — продукты сами попадут в покупки.",
        listOf("Вкладка «Рецепты» — добавьте свои или 6 простых для начала.", "Во вкладке «Неделя» нажмите «+» у завтрака, обеда или ужина и выберите рецепт или впишите блюдо.", "«Продукты на неделю → в покупки» соберёт всё в список «Покупок» без повторов."),
    ) {
        Phone("Меню") {
            MCard("Сегодня", "3 блюда", "🍳 Омлет · 🍲 Суп · 🍝 Паста", mark = 1)
            MRow("🛒 Продукты на неделю → в покупки", "", 2)
            MRow("📖 Рецепты", "6", 3)
        }
    },
    Guide(
        Tab.WORKOUTS, "Тренировки",
        "Подходы, веса и рекорды.",
        listOf("«Тренировка» — выберите упражнения, впишите вес и повторы каждого подхода.", "В следующий раз прошлые значения подставятся сами.", "Новый максимум — сообщение «Новый рекорд», лучшие веса — в «Рекордах»."),
    ) {
        Phone("Тренировки") {
            MCard("На неделе", "3", "тренировки", mark = 1)
            MRow("Жим лёжа · 60 кг × 8", "", 2)
            MRow("🏆 Рекорды", "", 3)
        }
    },
    Guide(
        Tab.TRIPS, "Поездки",
        "Вещи, брони, бюджет и проверка документов.",
        listOf("«Поездка» — название, даты, «За границу», бюджет.", "Откройте поездку — «Заполнить базовым списком» вещей, отмечайте собранное.", "Если загранпаспорт истекает раньше чем через полгода после возвращения — появится предупреждение."),
    ) {
        Phone("Поездки") {
            MCard("Через 12 дней", "Сочи", "собрано 7 из 12", mark = 1)
            MRow("☑ Документы и билеты", "", 2)
            MRow("Расходы", "24 000 ₽", 3)
        }
    },
    Guide(
        Tab.READING, "Чтение",
        "Книги, аудиокниги и курсы, цель на год.",
        listOf("«Книга» — название, сколько страниц или уроков.", "«+ прочитал» — отметьте страницы за день: растёт прогресс и серия дней.", "Нажмите на карточку цели, чтобы изменить, сколько книг за год."),
    ) {
        Phone("Чтение") {
            MCard("Цель на год", "5 из 12", "", mark = 1)
            MRow("📖 Мастер и Маргарита · 45%", "", 2)
            MRow("+ прочитал", "", 3)
        }
    },
    Guide(
        Tab.CHORES, "Дела по дому",
        "Регулярные дела по графику и очередь в семье.",
        listOf("«Добавить типовые дела» — уборка, бельё, фильтры, окна.", "«Сделано» — следующий срок посчитается сам.", "В деле выберите людей в «Очереди» — дело будет переходить по кругу."),
    ) {
        Phone("Дела по дому") {
            MCard("Сегодня", "2 дела", "", mark = 1)
            MRow("Пропылесосить · очередь: Аня", "Сделано", 2)
            MRow("Помыть окна · через 40 дн.", "", 3)
        }
    },
    Guide(
        Tab.PLANTS, "Растения",
        "Полив и подкормка по расписанию.",
        listOf("«Растение» — выберите из списка популярных: частота полива подставится.", "«Полил» — следующий полив посчитается сам.", "Утром в сводке — кого полить сегодня."),
    ) {
        Phone("Растения") {
            MCard("Полить", "2", "Монстера, Фикус", mark = 1)
            MRow("🪴 Монстера · полить сегодня", "Полил", 2)
            MRow("🌵 Кактус · через 12 дн.", "", 3)
        }
    },
    Guide(
        Tab.MOVIES, "Кино",
        "Фильмы и сериалы: что хотите посмотреть, что смотрите, где остановились, ваши оценки.",
        listOf(
            "«Найти фильм или сериал» — поиск по Кинопоиску; нажмите на результат, чтобы добавить.",
            "Статус: «Хочу посмотреть», «Смотрю», «Посмотрел», «Бросил». Для сериала — сезон и серия, «+1 серия».",
            "Карточка фильма: оценки КП и IMDb, где смотреть, кто посоветовал, ваша оценка и отзыв.",
            "«Подборки» — популярное и лучшее с Кинопоиска, чтобы выбрать, что посмотреть.",
        ),
        tips = listOf("Нет в поиске — «Добавить вручную».", "«Поделиться» — отправить фильм другу."),
    ) {
        Phone("Кино") {
            Mark(1) { MRow("🔍 Найти фильм или сериал", "") }
            Mark(2) { Chips(listOf("Все", "Хочу", "Смотрю", "Посмотрел"), 2) }
            MRow("Сериал · 2 сезон, 5 серия", "+1", 2)
            Mark(3) { MCard("Фильм · 2024", "КП 8,1", "IMDb 7,9 · Хочу посмотреть") }
            Mark(4) { Chips(listOf("Подборки"), -1) }
        }
    },
    Guide(
        Tab.PARCELS, "Посылки",
        "Что заказали и что уже ждёт в пункте выдачи — с кодом получения под рукой.",
        listOf(
            "«+ Посылка» — что заказали, служба доставки и трек-номер (если есть).",
            "Уведомления маркетплейсов и почты о прибытии подхватываются сами: посылка отмечается «Пришла», код получения сохраняется.",
            "«Отследить» — открыть отслеживание по трек-номеру.",
            "Забрали — «Получил», посылка уйдёт в историю.",
        ),
    ) {
        Phone("Посылки") {
            Mark(1) { MRow("Наушники · Ozon", "в пути") }
            Mark(2) { MCard("Кроссовки · Wildberries", "Пришла", "Код получения: 4821 · ждёт с 6 дек") }
            Mark(3) { Chips(listOf("Отследить"), -1) }
            Mark(4) { Chips(listOf("Получил"), 0) }
        }
    },
    Guide(
        Tab.PEOPLE, "Близкие",
        "Не забывать о важных людях: дни рождения, как давно были на связи, идеи подарков.",
        listOf(
            "«+ Человек» — имя (можно выбрать из контактов), телефон, ник в Telegram, день рождения.",
            "«Созваниваться не реже» — раз в неделю, месяц… Когда пора, человек попадёт в «Пора связаться».",
            "«Позвонить» или «Написать» — связь отмечается сама; ✓ — отметить, что были на связи.",
            "«Идеи подарков» и заметка: дети, увлечения, что важно.",
        ),
    ) {
        Phone("Близкие") {
            Mark(2) { MCard("Пора связаться", "Мама", "на связи 9 дн. назад") }
            Mark(1) { MRow("Андрей · ДР 14 дек", "") }
            Mark(3) { Chips(listOf("Позвонить", "Написать"), 0) }
            Mark(4) { MRow("🎁 Идеи подарков · 2", "") }
        }
    },
    Guide(
        Tab.DEV, "Доработка",
        "Предложить улучшение или сообщить об ошибке — прямо из приложения, со скриншотами.",
        listOf(
            "«Новый запрос» — коротко, о чём, и подробности; можно приложить снимки экрана.",
            "Укажите модуль, к которому относится запрос.",
            "Ответы разработчика появляются в запросе — можно уточнить или ответить.",
            "Сделанные запросы — во вкладке «Готово»; закрытый запрос можно «Открыть снова».",
        ),
    ) {
        Phone("Доработка") {
            Mark(1) { Fab("Новый запрос") }
            Mark(2) { Chips(listOf("Открытые · 1", "Готово · 24"), 0) }
            Mark(3) { MCard("Подключение по коду", null, "— Готово в сборке 124") }
            Mark(4) { MRow("✓ Профиль и настройки вместе", "124") }
        }
    },
    Guide(
        null, "Уведомления",
        "Утром — план на день, перед событиями — напоминания, вечером — что не отмечено.",
        listOf(
            "«Профиль и настройки» → вкладка «Уведомления»: включите утреннюю сводку и выберите время.",
            "«Напоминать о событиях» — за 5, 10, 15, 30 минут или за час.",
            "«Вечерний итог» — неотмеченные привычки, задачи и платежи на завтра; «Итог недели» — по воскресеньям.",
            "Если уведомления не приходят: Настройки Android → Приложения → Зелёный ритм → Батарея → «Без ограничений».",
        ),
        screen = null,
    ) {
        Phone("Профиль и настройки") {
            Mark(1) { Chips(listOf("Профиль", "Общие", "Уведомления"), 2) }
            MRow("Утренняя сводка · 08:00", "●", 1)
            MRow("Напоминать о событиях · за 15 мин", "●", 2)
            MRow("Вечерний итог · 21:00", "●", 3)
        }
    },
    Guide(
        Tab.CHILDREN, "Дети",
        "Профиль ребёнка, рост и вес, прививки и осмотры, поручения со звёздочками.",
        listOf(
            "«+ Ребёнок» — имя, дата рождения, садик или школа, заметки; возраст считается сам.",
            "«+ Замер» — рост и вес с датой; прибавка к прошлому замеру показывается сразу.",
            "«+ Запись» — прививка или осмотр со сроком; утренняя сводка напомнит за 7 дней и в день срока.",
            "«+ Поручение» — дело и звёзды; кнопка «Сделано» добавляет звёздочки ребёнку.",
        ),
    ) {
        Phone("Дети") {
            MCard("🧒 Миша · 7 лет", "⭐ 12", "1 класс", mark = 1)
            MRow("Рост 124 см · вес 24 кг", "+ Замер", 2)
            MRow("Прививка · через 3 дн.", "✓", 3)
            MRow("Убрать игрушки ⭐2", "Сделано", 4)
        }
    },
    Guide(
        Tab.MESSAGES, "Чат",
        "Личные сообщения пользователям zritm.ru со сквозным шифрованием.",
        listOf(
            "Войдите в аккаунт zritm.ru — без входа чат недоступен.",
            "Введите почту собеседника и нажмите «Найти»; он должен один раз открыть «Чат», чтобы появился ключ.",
            "Пишите сообщения: они шифруются на телефоне, сервер видит только шифртекст.",
            "Закрыть модуль паролем: «Профиль и настройки» → «Защита» → «Замки разделов» → «Чат».",
        ),
        tips = listOf("Ключ хранится только на этом телефоне: после переустановки старые сообщения не расшифровать."),
    ) {
        Phone("Чат") {
            Mark(1) { MRow("🔐 Сквозное шифрование", "") }
            MRow("Почта собеседника", "Найти", 2)
            MCard("Анна", "2", "Привет! Уже иду", mark = 3)
        }
    },
    Guide(
        null, "Профиль и настройки",
        "Один экран для всего: фото и имя, обновления, Telegram, тема, модули, уведомления, календари и резервные копии.",
        listOf(
            "Меню → «Профиль и настройки» (или нажмите на своё фото вверху меню).",
            "Вкладка «Профиль»: нажмите на фото — выбрать снимок или аватар из эмодзи; ниже имя, обновления, ссылка на скачивание и Telegram.",
            "«Общие» — тема, пароль на вход, модули, корзина, аккаунт и синхронизация. «Уведомления», «Календарь», «Копии» — остальные настройки.",
            "«Обновления» — проверить и установить новую версию; «Поделиться ссылкой» — отправить приложение на другой телефон.",
        ),
        tips = listOf("Имя сохраняется само, когда вы уходите с экрана.", "«О приложении» — что нового, история версий и ваша статистика."),
    ) {
        Phone("Профиль и настройки") {
            Mark(3) { Chips(listOf("Профиль", "Общие", "Уведомл.", "Календарь", "Копии"), 0) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mark(2) { Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { Text("🌿") } }
                Column { Text("Сергей", fontSize = 11.sp, fontWeight = FontWeight.SemiBold); Text("Изменить фото", fontSize = 9.sp, color = MaterialTheme.colorScheme.primary) }
            }
            MRow("Доступна новая версия", "Установить", 4)
            MRow("Telegram · бот", "Подключить")
            MRow("Связь с разработчиком", "")
        }
    },
    Guide(
        null, "Аккаунт и вход",
        "Аккаунт нужен для новостей, связи с разработчиком и (по желанию) хранения данных на сервере zritm.ru.",
        listOf(
            "Регистрация: имя, email, пароль от 8 символов и где хранить данные — по умолчанию только на телефоне.",
            "На почту придёт 6-значный код — введите его, так подтверждается, что email ваш.",
            "Вход на новом телефоне или в веб-кабинете zritm.ru — пароль и код из письма (двухфакторная защита).",
            "Забыли пароль? На экране входа «Забыли пароль?» → код из письма → новый пароль. Остальные устройства выйдут из аккаунта.",
        ),
        tips = listOf(
            "Письма нет — загляните в «Спам». «Отправить код ещё раз» — не чаще раза в минуту.",
            "Код действует 15 минут, 5 попыток. Никому его не сообщайте — ни бот, ни разработчик его не спрашивают.",
            "«На телефоне и на сервере» — синхронизация, восстановление на новом телефоне и веб-кабинет: «Профиль и настройки» → «Общие» → «Аккаунт и синхронизация».",
        ),
    ) {
        Phone("Вход в аккаунт") {
            Mark(1) { MRow("sergey@mail.ru", "") }
            MRow("••••••••", "")
            Mark(2) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Подтвердите вход", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Text("Код отправлен на se•••@mail.ru", fontSize = 9.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("4 8 2 7 1 9", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 18.sp, letterSpacing = 4.sp))
                }
            }
            Mark(3) { Chips(listOf("Войти"), 0) }
            Mark(4) { Text("Забыли пароль?", fontSize = 10.sp, color = MaterialTheme.colorScheme.primary) }
        }
    },
)

/** Модуль «Инструкции». */
@Composable
fun GuideTab(vm: MainViewModel, snackbar: SnackbarHostState) {
    var open by rememberSaveable { mutableStateOf(-1) }
    var q by rememberSaveable { mutableStateOf("") }
    val list = GUIDES.withIndex().filter { (_, g) ->
        q.isBlank() || (g.title + g.intro + g.steps.joinToString() + g.tips.joinToString()).contains(q.trim(), ignoreCase = true)
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                navigationIcon = { MenuButton() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                title = { Text("Инструкции", style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                OutlinedTextField(
                    q, { q = it }, Modifier.fillMaxWidth(),
                    placeholder = { Text("Поиск: долг, штрихкод, уведомления…") },
                    leadingIcon = { Icon(androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_search), null) },
                    singleLine = true,
                )
            }
            items(list, key = { it.index }) { (i, g) ->
                val expanded = open == i || q.isNotBlank()
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.fillMaxWidth().clickable { open = if (open == i) -1 else i }.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (g.tab != null) ModuleBadge(g.tab, 34.dp)
                            else Box(Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh), contentAlignment = Alignment.Center) { Text("✦") }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(g.title, style = MaterialTheme.typography.titleMedium)
                                Text(g.intro, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = if (expanded) 4 else 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(if (expanded) androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_u) else androidx.compose.ui.res.painterResource(app.calstats.R.drawable.ic_x_chev_d), null)
                        }
                        if (expanded) {
                            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                g.mock()
                                g.steps.forEachIndexed { n, s ->
                                    Row {
                                        Num(n + 1)
                                        Spacer(Modifier.width(10.dp))
                                        Text(s, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                                g.tips.forEach { Text("💡 $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                                val t = g.tab
                                when {
                                    t != null && t != Tab.HOME && vm.isEnabled(t) -> OutlinedButton(onClick = { vm.tab = t }) { Text("Открыть «${t.title}»") }
                                    t != null && t != Tab.HOME -> OutlinedButton(onClick = { vm.setModuleEnabled(t, true); vm.tab = t }) { Text("Включить модуль «${t.title}»") }
                                    g.title == "Уведомления" -> OutlinedButton(onClick = { vm.push(Screen.Settings()) }) { Text("Открыть «Профиль и настройки»") }
                                    g.title == "Профиль и настройки" || g.title == "Аккаунт и вход" -> OutlinedButton(onClick = { vm.push(Screen.Profile) }) { Text("Открыть «Профиль и настройки»") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
