package app.calstats.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.calstats.Fmt
import app.calstats.MainActivity
import app.calstats.health.HealthLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val H_BG = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF172A20))
private val H_FG = ColorProvider(day = Color(0xFF121721), night = Color(0xFFEDE6D6))
private val H_MUTED = ColorProvider(day = Color(0xFF5E6472), night = Color(0xFFA9B3A4))
private val H_ACCENT = ColorProvider(day = Color(0xFF1F3A2B), night = Color(0xFFD4A960))

private class HealthWidgetData(val steps: Long, val sleepMin: Long, val pulse: Int?)

private suspend fun loadHealthWidget(ctx: Context): HealthWidgetData? {
    val granted = runCatching { HealthLink.granted(ctx) }.getOrDefault(emptySet())
    if (granted.isEmpty()) return null
    val s = runCatching { HealthLink.load(ctx, 2) }.getOrNull() ?: return null
    return HealthWidgetData(s.todaySteps, s.lastSleep, s.restingHr ?: s.avgHr)
}

/** Виджет здоровья на рабочем столе: шаги, сон и пульс за сегодня. */
class HealthWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) { runCatching { loadHealthWidget(context) }.getOrNull() }
        provideContent { HealthWidgetContent(data) }
    }

    companion object {
        fun refresh(ctx: Context) {
            CoroutineScope(Dispatchers.Default).launch { runCatching { HealthWidget().updateAll(ctx.applicationContext) } }
        }
    }
}

class HealthWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HealthWidget()
}

@Composable
private fun HealthWidgetContent(data: HealthWidgetData?) {
    val ctx = LocalContext.current
    val open = Intent(ctx, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_TAB, "HEALTH")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(H_BG).padding(12.dp)
            .clickable(actionStartActivity(open)),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Здоровье", style = TextStyle(color = H_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.defaultWeight())
            Text("сегодня", style = TextStyle(color = H_MUTED, fontSize = 11.sp))
        }
        if (data == null) {
            Spacer(GlanceModifier.defaultWeight())
            Text("Шаги, сон и пульс", style = TextStyle(color = H_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Text("Подключите Health Connect и разрешите доступ к данным", style = TextStyle(color = H_MUTED, fontSize = 11.sp), modifier = GlanceModifier.padding(top = 4.dp))
            Spacer(GlanceModifier.defaultWeight())
        } else {
            Spacer(GlanceModifier.height(10.dp))
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                Column(GlanceModifier.defaultWeight()) {
                    Text(data.steps.toString(), style = TextStyle(color = H_FG, fontSize = 24.sp, fontWeight = FontWeight.Bold))
                    Text("шагов", style = TextStyle(color = H_MUTED, fontSize = 11.sp))
                }
                Column(GlanceModifier.defaultWeight()) {
                    Text(if (data.sleepMin > 0) Fmt.hours(data.sleepMin) + " ч" else "—", style = TextStyle(color = H_FG, fontSize = 19.sp, fontWeight = FontWeight.Bold))
                    Text("сон", style = TextStyle(color = H_MUTED, fontSize = 11.sp))
                }
                Column(GlanceModifier.defaultWeight()) {
                    Text(data.pulse?.toString() ?: "—", style = TextStyle(color = H_FG, fontSize = 19.sp, fontWeight = FontWeight.Bold))
                    Text("пульс", style = TextStyle(color = H_MUTED, fontSize = 11.sp))
                }
            }
            if (data.steps == 0L && data.sleepMin == 0L && data.pulse == null) {
                Text("Данных за сегодня пока нет", style = TextStyle(color = H_MUTED, fontSize = 11.sp), modifier = GlanceModifier.padding(top = 8.dp))
            } else {
                Text("Открыть здоровье →", style = TextStyle(color = H_ACCENT, fontSize = 11.sp), modifier = GlanceModifier.padding(top = 8.dp))
            }
        }
    }
}
