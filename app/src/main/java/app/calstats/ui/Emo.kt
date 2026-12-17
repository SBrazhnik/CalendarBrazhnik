package app.calstats.ui

import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import app.calstats.R

/**
 * Единый стиль значков: эмодзи в текстах интерфейса (🎂, 💸, 📅…) показываются линейными значками
 * из общего набора, цветом текста. Неизвестные эмодзи остаются как есть.
 */
object Emo {
    val MAP: Map<String, Int> = mapOf(
        "📅" to R.drawable.ic_m_calendar,
        "📆" to R.drawable.ic_m_calendar,
        "🗓" to R.drawable.ic_m_calendar,
        "⏰" to R.drawable.ic_x_clock,
        "⏱" to R.drawable.ic_x_clock,
        "⏳" to R.drawable.ic_x_clock,
        "⌛" to R.drawable.ic_x_clock,
        "🕓" to R.drawable.ic_x_clock,
        "🕰" to R.drawable.ic_x_clock,
        "⌚" to R.drawable.ic_x_clock,
        "🔁" to R.drawable.ic_x_repeat,
        "↻" to R.drawable.ic_x_refresh,
        "🔄" to R.drawable.ic_x_refresh,
        "✅" to R.drawable.ic_x_check,
        "✓" to R.drawable.ic_x_check,
        "✔" to R.drawable.ic_x_check,
        "☑" to R.drawable.ic_x_box_on,
        "☐" to R.drawable.ic_x_box,
        "✕" to R.drawable.ic_x_close,
        "✖" to R.drawable.ic_x_close,
        "❌" to R.drawable.ic_x_close,
        "👍" to R.drawable.ic_x_check,
        "⚠" to R.drawable.ic_x_alert,
        "❗" to R.drawable.ic_x_alert,
        "‼" to R.drawable.ic_x_alert,
        "❓" to R.drawable.ic_x_info,
        "ℹ" to R.drawable.ic_x_info,
        "🤔" to R.drawable.ic_x_info,
        "🎂" to R.drawable.ic_x_cake,
        "🍰" to R.drawable.ic_x_cake,
        "🧁" to R.drawable.ic_x_cake,
        "🎉" to R.drawable.ic_x_party,
        "🎊" to R.drawable.ic_x_party,
        "🥳" to R.drawable.ic_x_party,
        "🎁" to R.drawable.ic_x_gift,
        "🎄" to R.drawable.ic_x_gift,
        "🧸" to R.drawable.ic_m_children,
        "🎈" to R.drawable.ic_x_party,
        "💸" to R.drawable.ic_m_finance,
        "💰" to R.drawable.ic_x_money,
        "💵" to R.drawable.ic_x_money,
        "💶" to R.drawable.ic_x_money,
        "💴" to R.drawable.ic_x_money,
        "💷" to R.drawable.ic_x_money,
        "🪙" to R.drawable.ic_x_money,
        "💱" to R.drawable.ic_x_money,
        "👛" to R.drawable.ic_m_finance,
        "💳" to R.drawable.ic_x_card,
        "🏦" to R.drawable.ic_x_bank,
        "🧾" to R.drawable.ic_x_receipt,
        "🤝" to R.drawable.ic_m_money,
        "📈" to R.drawable.ic_m_analysis,
        "📉" to R.drawable.ic_m_analysis,
        "📊" to R.drawable.ic_m_analysis,
        "🛒" to R.drawable.ic_m_shopping,
        "🛍" to R.drawable.ic_m_shopping,
        "👕" to R.drawable.ic_m_shopping,
        "👗" to R.drawable.ic_m_shopping,
        "👟" to R.drawable.ic_m_shopping,
        "📦" to R.drawable.ic_m_parcels,
        "📬" to R.drawable.ic_x_mail,
        "📮" to R.drawable.ic_x_mail,
        "✉" to R.drawable.ic_x_mail,
        "📧" to R.drawable.ic_x_mail,
        "📨" to R.drawable.ic_x_mail,
        "🚚" to R.drawable.ic_m_parcels,
        "🏷" to R.drawable.ic_x_tag,
        "🎟" to R.drawable.ic_x_receipt,
        "🎫" to R.drawable.ic_x_receipt,
        "💧" to R.drawable.ic_x_water,
        "🚰" to R.drawable.ic_x_water,
        "🧃" to R.drawable.ic_x_water,
        "🥤" to R.drawable.ic_x_water,
        "💊" to R.drawable.ic_x_pill,
        "💉" to R.drawable.ic_x_pill,
        "🧴" to R.drawable.ic_x_pill,
        "🩺" to R.drawable.ic_m_health,
        "🏥" to R.drawable.ic_m_health,
        "🦷" to R.drawable.ic_m_health,
        "❤" to R.drawable.ic_x_heart,
        "♥" to R.drawable.ic_x_heart,
        "💛" to R.drawable.ic_x_heart,
        "💚" to R.drawable.ic_x_heart,
        "💙" to R.drawable.ic_x_heart,
        "💜" to R.drawable.ic_x_heart,
        "🧡" to R.drawable.ic_x_heart,
        "💗" to R.drawable.ic_x_heart,
        "💖" to R.drawable.ic_x_heart,
        "💍" to R.drawable.ic_x_heart,
        "🙏" to R.drawable.ic_x_heart,
        "🚶" to R.drawable.ic_x_steps,
        "👣" to R.drawable.ic_x_steps,
        "🏃" to R.drawable.ic_x_run,
        "🚴" to R.drawable.ic_x_run,
        "⚽" to R.drawable.ic_x_run,
        "🏀" to R.drawable.ic_x_run,
        "🎾" to R.drawable.ic_x_run,
        "💃" to R.drawable.ic_x_run,
        "🕺" to R.drawable.ic_x_run,
        "🏋" to R.drawable.ic_m_workouts,
        "💪" to R.drawable.ic_m_workouts,
        "🤸" to R.drawable.ic_m_workouts,
        "🧘" to R.drawable.ic_x_breath,
        "😴" to R.drawable.ic_x_moon,
        "🛌" to R.drawable.ic_x_moon,
        "🌙" to R.drawable.ic_x_moon,
        "⚖" to R.drawable.ic_x_scale,
        "🌡" to R.drawable.ic_x_thermo,
        "🧠" to R.drawable.ic_x_bulb,
        "🚭" to R.drawable.ic_x_ban,
        "🚫" to R.drawable.ic_x_ban,
        "📵" to R.drawable.ic_x_ban,
        "😣" to R.drawable.ic_x_frown,
        "😞" to R.drawable.ic_x_frown,
        "😕" to R.drawable.ic_x_frown,
        "😢" to R.drawable.ic_x_frown,
        "😐" to R.drawable.ic_x_meh,
        "🙂" to R.drawable.ic_x_smile,
        "😊" to R.drawable.ic_x_smile,
        "😌" to R.drawable.ic_x_smile,
        "😄" to R.drawable.ic_x_laugh,
        "😁" to R.drawable.ic_x_laugh,
        "😃" to R.drawable.ic_x_laugh,
        "🍽" to R.drawable.ic_m_meals,
        "🍲" to R.drawable.ic_m_meals,
        "🍳" to R.drawable.ic_m_meals,
        "🥘" to R.drawable.ic_m_meals,
        "🥣" to R.drawable.ic_m_meals,
        "🍝" to R.drawable.ic_m_meals,
        "🍜" to R.drawable.ic_m_meals,
        "🥗" to R.drawable.ic_x_apple,
        "🍖" to R.drawable.ic_m_meals,
        "🐟" to R.drawable.ic_m_meals,
        "🥩" to R.drawable.ic_m_meals,
        "🥞" to R.drawable.ic_m_meals,
        "🍕" to R.drawable.ic_m_meals,
        "🍔" to R.drawable.ic_m_meals,
        "🍷" to R.drawable.ic_m_meals,
        "🥫" to R.drawable.ic_m_parcels,
        "🍎" to R.drawable.ic_x_apple,
        "🍏" to R.drawable.ic_x_apple,
        "🥦" to R.drawable.ic_x_apple,
        "🍞" to R.drawable.ic_x_apple,
        "🥛" to R.drawable.ic_x_apple,
        "🥚" to R.drawable.ic_x_apple,
        "🍫" to R.drawable.ic_x_apple,
        "🍬" to R.drawable.ic_x_apple,
        "🍊" to R.drawable.ic_x_apple,
        "🍓" to R.drawable.ic_x_apple,
        "🥑" to R.drawable.ic_x_apple,
        "🍌" to R.drawable.ic_x_apple,
        "☕" to R.drawable.ic_x_coffee,
        "🍵" to R.drawable.ic_x_coffee,
        "📝" to R.drawable.ic_m_notes,
        "🗒" to R.drawable.ic_m_notes,
        "📋" to R.drawable.ic_x_file,
        "📄" to R.drawable.ic_x_file,
        "📃" to R.drawable.ic_x_file,
        "📑" to R.drawable.ic_x_file,
        "🪪" to R.drawable.ic_m_docs,
        "📇" to R.drawable.ic_x_contact,
        "📎" to R.drawable.ic_x_attach,
        "📌" to R.drawable.ic_x_pin,
        "📍" to R.drawable.ic_x_map_pin,
        "🔖" to R.drawable.ic_x_bookmark,
        "🔗" to R.drawable.ic_x_link,
        "📁" to R.drawable.ic_x_folder,
        "📂" to R.drawable.ic_x_folder,
        "🗂" to R.drawable.ic_x_folder,
        "🗄" to R.drawable.ic_x_folder,
        "✏" to R.drawable.ic_x_edit,
        "✎" to R.drawable.ic_x_edit,
        "✍" to R.drawable.ic_x_edit,
        "🖍" to R.drawable.ic_x_edit,
        "🖊" to R.drawable.ic_x_edit,
        "🖋" to R.drawable.ic_x_edit,
        "💼" to R.drawable.ic_x_work,
        "🏢" to R.drawable.ic_x_work,
        "💻" to R.drawable.ic_x_laptop,
        "⌨" to R.drawable.ic_x_laptop,
        "🖥" to R.drawable.ic_x_laptop,
        "📱" to R.drawable.ic_x_mobile,
        "📲" to R.drawable.ic_x_mobile,
        "☎" to R.drawable.ic_x_phone,
        "📞" to R.drawable.ic_x_phone,
        "📖" to R.drawable.ic_m_reading,
        "📚" to R.drawable.ic_m_reading,
        "📕" to R.drawable.ic_m_reading,
        "📗" to R.drawable.ic_m_reading,
        "📘" to R.drawable.ic_m_reading,
        "📙" to R.drawable.ic_m_reading,
        "📔" to R.drawable.ic_m_journal,
        "📓" to R.drawable.ic_m_journal,
        "🎓" to R.drawable.ic_m_reading,
        "🔍" to R.drawable.ic_x_search,
        "🔎" to R.drawable.ic_x_search,
        "🔒" to R.drawable.ic_x_lock,
        "🔐" to R.drawable.ic_x_lock,
        "🔑" to R.drawable.ic_x_lock,
        "🛡" to R.drawable.ic_x_shield,
        "⚙" to R.drawable.ic_x_settings,
        "🔧" to R.drawable.ic_x_wrench,
        "🛠" to R.drawable.ic_x_wrench,
        "🧰" to R.drawable.ic_x_wrench,
        "🔔" to R.drawable.ic_x_bell,
        "🔕" to R.drawable.ic_x_bell,
        "💬" to R.drawable.ic_x_message,
        "🗨" to R.drawable.ic_x_message,
        "🗣" to R.drawable.ic_x_voice,
        "🎙" to R.drawable.ic_x_record,
        "🎤" to R.drawable.ic_x_voice,
        "🎧" to R.drawable.ic_x_music,
        "🎵" to R.drawable.ic_x_music,
        "🎶" to R.drawable.ic_x_music,
        "🎸" to R.drawable.ic_x_music,
        "📷" to R.drawable.ic_x_camera,
        "📸" to R.drawable.ic_x_camera,
        "🖼" to R.drawable.ic_x_image,
        "🎬" to R.drawable.ic_m_movies,
        "🎨" to R.drawable.ic_x_palette,
        "🗑" to R.drawable.ic_x_delete,
        "📤" to R.drawable.ic_x_share,
        "📥" to R.drawable.ic_x_download,
        "⬇" to R.drawable.ic_x_download,
        "☁" to R.drawable.ic_x_cloud,
        "🌐" to R.drawable.ic_x_globe,
        "🌍" to R.drawable.ic_x_globe,
        "🌎" to R.drawable.ic_x_globe,
        "👁" to R.drawable.ic_x_eye,
        "✂" to R.drawable.ic_x_scissors,
        "▶" to R.drawable.ic_x_play,
        "⏸" to R.drawable.ic_x_pause,
        "⏹" to R.drawable.ic_x_stop,
        "🔴" to R.drawable.ic_x_record,
        "☰" to R.drawable.ic_x_menu,
        "⭐" to R.drawable.ic_x_star,
        "★" to R.drawable.ic_x_star,
        "☆" to R.drawable.ic_x_star,
        "🌟" to R.drawable.ic_x_star,
        "✨" to R.drawable.ic_m_chores,
        "✦" to R.drawable.ic_m_chores,
        "💫" to R.drawable.ic_m_chores,
        "🚀" to R.drawable.ic_m_chores,
        "🌈" to R.drawable.ic_m_chores,
        "🦋" to R.drawable.ic_m_chores,
        "💅" to R.drawable.ic_m_chores,
        "🎮" to R.drawable.ic_x_game,
        "🎲" to R.drawable.ic_x_game,
        "💡" to R.drawable.ic_x_bulb,
        "⚡" to R.drawable.ic_x_zap,
        "🔥" to R.drawable.ic_x_flame,
        "♨" to R.drawable.ic_x_flame,
        "🏆" to R.drawable.ic_x_trophy,
        "🏅" to R.drawable.ic_x_trophy,
        "🥇" to R.drawable.ic_x_trophy,
        "🥈" to R.drawable.ic_x_trophy,
        "🥉" to R.drawable.ic_x_trophy,
        "👑" to R.drawable.ic_x_trophy,
        "💎" to R.drawable.ic_x_trophy,
        "🎯" to R.drawable.ic_m_goals,
        "🚩" to R.drawable.ic_x_flag,
        "🏁" to R.drawable.ic_x_flag,
        "☀" to R.drawable.ic_x_sun,
        "🌞" to R.drawable.ic_x_sun,
        "🌤" to R.drawable.ic_x_sun,
        "⛅" to R.drawable.ic_x_cloud,
        "🌥" to R.drawable.ic_x_cloud,
        "🌦" to R.drawable.ic_x_cloud,
        "🌧" to R.drawable.ic_x_cloud,
        "⛈" to R.drawable.ic_x_cloud,
        "🌨" to R.drawable.ic_x_snow,
        "🌫" to R.drawable.ic_x_cloud,
        "☂" to R.drawable.ic_x_cloud,
        "❄" to R.drawable.ic_x_snow,
        "🧊" to R.drawable.ic_x_snow,
        "🏠" to R.drawable.ic_m_home,
        "🏡" to R.drawable.ic_m_home,
        "🧹" to R.drawable.ic_m_chores,
        "🧽" to R.drawable.ic_m_chores,
        "🧺" to R.drawable.ic_m_chores,
        "🚗" to R.drawable.ic_m_car,
        "🚕" to R.drawable.ic_m_car,
        "🚓" to R.drawable.ic_m_car,
        "🚙" to R.drawable.ic_m_car,
        "🛞" to R.drawable.ic_m_car,
        "⛽" to R.drawable.ic_m_car,
        "✈" to R.drawable.ic_x_plane,
        "🛫" to R.drawable.ic_x_plane,
        "🚆" to R.drawable.ic_m_trips,
        "🧳" to R.drawable.ic_m_trips,
        "🏔" to R.drawable.ic_m_trips,
        "🏝" to R.drawable.ic_m_trips,
        "🏖" to R.drawable.ic_m_trips,
        "🧭" to R.drawable.ic_m_trips,
        "🗺" to R.drawable.ic_m_trips,
        "🌱" to R.drawable.ic_m_plants,
        "🌿" to R.drawable.ic_m_plants,
        "🪴" to R.drawable.ic_m_plants,
        "🌵" to R.drawable.ic_m_plants,
        "🌸" to R.drawable.ic_m_plants,
        "🌺" to R.drawable.ic_m_plants,
        "🌻" to R.drawable.ic_m_plants,
        "🌳" to R.drawable.ic_m_plants,
        "🍀" to R.drawable.ic_m_plants,
        "💐" to R.drawable.ic_m_plants,
        "🌷" to R.drawable.ic_m_plants,
        "🐶" to R.drawable.ic_m_pets,
        "🐱" to R.drawable.ic_m_pets,
        "🐾" to R.drawable.ic_m_pets,
        "🐰" to R.drawable.ic_m_pets,
        "🐹" to R.drawable.ic_m_pets,
        "🐢" to R.drawable.ic_m_pets,
        "🐠" to R.drawable.ic_m_pets,
        "🦜" to R.drawable.ic_m_pets,
        "🐕" to R.drawable.ic_m_pets,
        "🐈" to R.drawable.ic_m_pets,
        "👥" to R.drawable.ic_m_people,
        "👨‍👩‍👧" to R.drawable.ic_m_people,
        "👪" to R.drawable.ic_m_people,
        "👤" to R.drawable.ic_x_user,
        "👩" to R.drawable.ic_x_user,
        "👨" to R.drawable.ic_x_user,
        "👵" to R.drawable.ic_m_people,
        "👴" to R.drawable.ic_m_people,
        "👶" to R.drawable.ic_m_children,
        "🧒" to R.drawable.ic_m_children,
        "🙋" to R.drawable.ic_x_user,
        "🐞" to R.drawable.ic_m_dev,
        "🇬🇧" to R.drawable.ic_x_globe,
        "🍿" to R.drawable.ic_m_movies,
        "🎥" to R.drawable.ic_m_movies,
        "←" to R.drawable.ic_x_back,
        "▾" to R.drawable.ic_x_chev_d,
        "👆" to R.drawable.ic_x_lock,
        "⬆" to R.drawable.ic_x_chev_u,
        "🔤" to R.drawable.ic_x_edit,
        "🪲" to R.drawable.ic_m_dev,
        "🐛" to R.drawable.ic_m_dev,
        "🏛" to R.drawable.ic_x_bank,
        // Категории платежей: единый линейный стиль для всей семьи, детей и бытовых трат
        "🚿" to R.drawable.ic_x_shower,
        "🛁" to R.drawable.ic_x_bath,
        "🍼" to R.drawable.ic_m_children,
        "🎒" to R.drawable.ic_m_reading,
        "🏫" to R.drawable.ic_m_reading,
        "🧓" to R.drawable.ic_m_people,
        "👨‍👧" to R.drawable.ic_m_people,
        "👩‍👦" to R.drawable.ic_m_people,
        "💔" to R.drawable.ic_x_heart,
        "🚌" to R.drawable.ic_m_car,
        "🅿" to R.drawable.ic_m_car,
        "🧼" to R.drawable.ic_m_chores,
        "🚽" to R.drawable.ic_x_bath,
        "🪥" to R.drawable.ic_x_shower,
        "🧻" to R.drawable.ic_m_chores,
        "🔌" to R.drawable.ic_x_zap,
        "🏘" to R.drawable.ic_m_home,
        "🏗" to R.drawable.ic_m_home_util,
        "🪑" to R.drawable.ic_m_home_util,
        "🧶" to R.drawable.ic_m_chores,
        "🏊" to R.drawable.ic_x_run,
        "🧑‍⚕️" to R.drawable.ic_m_health,
        "💄" to R.drawable.ic_m_chores,
        "📺" to R.drawable.ic_m_movies,
        "🏨" to R.drawable.ic_m_trips,
        "📰" to R.drawable.ic_m_reading,
        "↩" to R.drawable.ic_x_refresh,
    )

    private val maxLen = MAP.keys.maxOf { it.length }

    /** Быстрая проверка: есть ли в строке символы, похожие на эмодзи/пиктограммы. */
    fun has(s: String): Boolean {
        for (ch in s) if (ch.code >= 0x2100 && (ch.isSurrogate() || ch.code in 0x2100..0x2BFF)) return true
        return false
    }

    /** Разбор строки: куски текста и значки. */
    fun split(s: String): List<Any> {
        val out = ArrayList<Any>()
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            var hit: Pair<Int, Int>? = null
            var n = minOf(maxLen, s.length - i)
            while (n > 0) {
                val key = s.substring(i, i + n)
                val id = MAP[key]
                if (id != null) { hit = id to n; break }
                n--
            }
            if (hit != null) {
                if (sb.isNotEmpty()) { out += sb.toString(); sb.clear() }
                out += hit.first
                i += hit.second
                // вариационный селектор и модификаторы после эмодзи не нужны
                while (i < s.length && (s[i] == '\uFE0F' || s[i] == '\u200D')) i++
            } else { sb.append(s[i]); i++ }
        }
        if (sb.isNotEmpty()) out += sb.toString()
        return out
    }

    /** Для уведомлений и мест без значков: убрать эмодзи из набора (и пробел после). */
    fun plain(s: String): String {
        if (!has(s)) return s
        val parts = split(s)
        val b = StringBuilder()
        parts.forEach { p -> if (p is String) b.append(if (b.isEmpty()) p.trimStart() else p) }
        return b.toString().replace("  ", " ").trim()
    }
}

/** Как material3 Text, но эмодзи из набора рисуются значками. */
@Composable
fun Text(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    onTextLayout: ((TextLayoutResult) -> Unit)? = null,
    style: TextStyle = LocalTextStyle.current,
) {
    if (!Emo.has(text)) {
        androidx.compose.material3.Text(text, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
            textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style)
        return
    }
    val parts = Emo.split(text)
    if (parts.none { it is Int }) {
        androidx.compose.material3.Text(text, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
            textAlign, lineHeight, overflow, softWrap, maxLines, minLines, onTextLayout, style)
        return
    }
    val tint = color.takeOrElse { style.color.takeOrElse { LocalContentColor.current } }
    val ids = parts.filterIsInstance<Int>().distinct()
    val annotated = buildAnnotatedString {
        parts.forEach { p -> if (p is Int) appendInlineContent("i$p", "·") else append(p as String) }
    }
    val inline = ids.associate { id ->
        "i$id" to InlineTextContent(Placeholder(1.2.em, 1.2.em, PlaceholderVerticalAlign.TextCenter)) {
            Icon(painterResource(id), null, tint = tint)
        }
    }
    androidx.compose.material3.Text(annotated, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
        textAlign, lineHeight, overflow, softWrap, maxLines, minLines, inline, onTextLayout ?: {}, style)
}

/** AnnotatedString — без изменений (как в material3). */
@Composable
fun Text(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontStyle: FontStyle? = null,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    textDecoration: TextDecoration? = null,
    textAlign: TextAlign? = null,
    lineHeight: TextUnit = TextUnit.Unspecified,
    overflow: TextOverflow = TextOverflow.Clip,
    softWrap: Boolean = true,
    maxLines: Int = Int.MAX_VALUE,
    minLines: Int = 1,
    inlineContent: Map<String, InlineTextContent> = mapOf(),
    onTextLayout: (TextLayoutResult) -> Unit = {},
    style: TextStyle = LocalTextStyle.current,
) = androidx.compose.material3.Text(text, modifier, color, fontSize, fontStyle, fontWeight, fontFamily, letterSpacing, textDecoration,
    textAlign, lineHeight, overflow, softWrap, maxLines, minLines, inlineContent, onTextLayout, style)

private inline fun Color.takeOrElse(block: () -> Color): Color = if (this != Color.Unspecified) this else block()
