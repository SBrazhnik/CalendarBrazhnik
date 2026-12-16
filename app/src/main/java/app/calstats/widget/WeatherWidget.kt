package app.calstats.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Column
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.calstats.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private val WE_BG = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF172A20))
private val WE_FG = ColorProvider(day = Color(0xFF121721), night = Color(0xFFEDE6D6))
private val WE_MUTED = ColorProvider(day = Color(0xFF5E6472), night = Color(0xFFA9B3A4))

/** Виджет «Погода»: сегодня и завтра из кэша на телефоне. Не требует VPN/ноутбука — только интернет для обновления. */
class WeatherWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val p = context.getSharedPreferences("weather", Context.MODE_PRIVATE)
        val city = p.getString("city", "") ?: ""
        val summary = p.getString("summary", null)
        val tomorrow = p.getString("tomorrow", null)
        val at = p.getLong("at", 0L)
        val stale = at == 0L || System.currentTimeMillis() - at > 3 * 60 * 60_000L
        provideContent { WeatherContent(city, summary, tomorrow, stale) }
    }

    companion object {
        fun refresh(ctx: Context) {
            CoroutineScope(Dispatchers.Default).launch { runCatching { WeatherWidget().updateAll(ctx.applicationContext) } }
        }
    }
}

class WeatherWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = WeatherWidget()
}

@Composable
private fun WeatherContent(city: String, summary: String?, tomorrow: String?, stale: Boolean) {
    val ctx = androidx.glance.LocalContext.current
    val open = Intent(ctx, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(WE_BG).padding(12.dp)
            .clickable(actionStartActivity(open)),
    ) {
        if (summary == null) {
            Text("Погода", style = TextStyle(color = WE_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Text(
                if (city.isBlank()) "Нажмите, чтобы открыть приложение и выбрать город" else city + ": нет данных — обновите в приложении",
                style = TextStyle(color = WE_MUTED, fontSize = 12.sp),
            )
        } else {
            Text(summary, style = TextStyle(color = WE_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold), maxLines = 4)
            if (!tomorrow.isNullOrBlank()) {
                Text(tomorrow, style = TextStyle(color = WE_MUTED, fontSize = 12.sp), maxLines = 3)
            }
            if (stale) {
                Text("данные старше 3 часов — откройте приложение", style = TextStyle(color = WE_MUTED, fontSize = 10.sp))
            }
        }
    }
}
