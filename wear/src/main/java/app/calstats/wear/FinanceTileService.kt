package app.calstats.wear

import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.json.JSONObject

/** Wear OS Tile: финансовая карточка из последних данных, присланных телефоном. */
class FinanceTileService : TileService() {
    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> {
        val o = runCatching { JSONObject(getSharedPreferences("watch_state", MODE_PRIVATE).getString("state", "{}") ?: "{}") }.getOrNull() ?: JSONObject()
        val empty = !o.has("balance")
        val balance = if (empty) "Откройте приложение на часах" else o.optString("balance", "—")
        val today = if (empty) "для получения данных" else "Сегодня: " + o.optString("todaySpend", "—")
        val month = if (empty) "" else "За месяц: " + o.optString("monthSpend", "—")
        val streak = o.optInt("drinkStreak", -1)
        val root = LayoutElementBuilders.Column.Builder()
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(ColorBuilders.argb(0xFF0F1F17.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(DimensionBuilders.dp(22f)).build())
                            .build(),
                    )
                    .build(),
            )
            .addContent(text("ЗЕЛЁНЫЙ РИТМ", 11f, 0xFFD4A960.toInt()))
            .addContent(text(balance, 23f, 0xFFEDE6D6.toInt()))
            .addContent(text(today, 13f, 0xFFEDE6D6.toInt()))
            .apply { if (month.isNotBlank()) addContent(text(month, 13f, 0xFFEDE6D6.toInt())) }
            .apply {
                if (streak >= 0 && !empty) addContent(text("Без алкоголя: $streak дн.", 11f, 0xFFA9B3A4.toInt()))
            }
            .build()
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion("1")
            .setFreshnessIntervalMillis(30 * 60 * 1000L)
            .setTileTimeline(
                TimelineBuilders.Timeline.Builder()
                    .addTimelineEntry(
                        TimelineBuilders.TimelineEntry.Builder()
                            .setLayout(LayoutElementBuilders.Layout.Builder().setRoot(root).build())
                            .build(),
                    )
                    .build(),
            )
            .build()
        return Futures.immediateFuture(tile)
    }

    private fun text(value: String, size: Float, color: Int): LayoutElementBuilders.Text {
        val style = LayoutElementBuilders.FontStyle.Builder()
            .setSize(DimensionBuilders.sp(size))
            .setColor(ColorBuilders.argb(color))
        return LayoutElementBuilders.Text.Builder().setText(value).setFontStyle(style.build()).build()
    }
}
