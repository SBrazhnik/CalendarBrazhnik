package app.calstats.widget

import android.content.Context
import android.content.Intent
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
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import app.calstats.MainActivity

private val QBG = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF172A20))
private val QBTN = ColorProvider(day = Color(0xFF1F3A2B), night = Color(0xFFD4A960))
private val QBTN_FG = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF172A20))
private val QCHIP = ColorProvider(day = Color(0xFFF3F2F7), night = Color(0xFF1F3528))
private val QFG = ColorProvider(day = Color(0xFF121721), night = Color(0xFFEDE6D6))

/**
 * Виджет быстрого добавления: «🎤 Сказать» — голосом, «✏️ Написать» — текстом.
 * Приложение само поймёт, что это: трата, задача, событие (с направлением и временем), вода, заметка…
 */
class QuickWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        fun open(mode: String) = Intent(context, MainActivity::class.java)
            .setAction("app.calstats.QUICK_" + mode)
            .putExtra(MainActivity.EXTRA_QUICK, mode)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val voice = open("voice")
        val text = open("text")
        provideContent {
            Row(
                GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(QBG).padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(16.dp).background(QBTN).clickable(actionStartActivity(voice)),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.glance.Image(
                            androidx.glance.ImageProvider(app.calstats.R.drawable.ic_voice), "Голосом",
                            GlanceModifier.size(18.dp), colorFilter = androidx.glance.ColorFilter.tint(QBTN_FG),
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        Text("Сказать", style = TextStyle(color = QBTN_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center))
                    }
                }
                Spacer(GlanceModifier.width(8.dp))
                Box(
                    GlanceModifier.defaultWeight().fillMaxHeight().cornerRadius(16.dp).background(QCHIP).clickable(actionStartActivity(text)),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.glance.Image(
                            androidx.glance.ImageProvider(app.calstats.R.drawable.ic_x_edit), "Написать",
                            GlanceModifier.size(18.dp), colorFilter = androidx.glance.ColorFilter.tint(QFG),
                        )
                        Spacer(GlanceModifier.width(6.dp))
                        Text("Написать", style = TextStyle(color = QFG, fontSize = 15.sp, textAlign = TextAlign.Center))
                    }
                }
            }
        }
    }
}

class QuickWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QuickWidget()
}
