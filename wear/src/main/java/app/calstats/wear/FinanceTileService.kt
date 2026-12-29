package app.calstats.wear

import androidx.wear.protolayout.ColorBuilders
import androidx.wear.protolayout.DimensionBuilders
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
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
        val root = LayoutElementBuilders.Column.Builder()
            .setWidth(DimensionBuilders.expand())
            .setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setBackground(
                        ModifiersBuilders.Background.Builder()
                            .setColor(ColorBuilders.argb(0xFF0F1F17.toInt()))
                            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(DimensionBuilders.dp(22f)).build())
                            .build(),
                    )
                    .setPadding(
                        ModifiersBuilders.Padding.Builder()
                            .setStart(DimensionBuilders.dp(16f)).setEnd(DimensionBuilders.dp(16f))
                            .setTop(DimensionBuilders.dp(14f)).setBottom(DimensionBuilders.dp(14f)).build(),
                    )
                    .build(),
            )
            .addContent(text("Зелёный ритм", 10f, 0xFFD4A960.toInt()))
            .addContent(text(balance, 21f, 0xFFEDE6D6.toInt()))
            .addContent(text(if (empty) today else "Сегодня " + o.optString("todaySpend", "—") + " · месяц " + o.optString("monthSpend", "—"), 11f, 0xFFEDE6D6.toInt()))
            .apply {
                val habits = o.optJSONArray("habits")
                if (habits != null) for (i in 0 until minOf(2, habits.length())) {
                    val h = habits.getJSONObject(i)
                    addContent(text("✓ " + h.optString("name") + " · " + h.optInt("v") + "/" + h.optInt("target", 1), 11f, 0xFFEDE6D6.toInt(), "habit:" + h.optString("id")))
                }
                val tasks = o.optJSONArray("tasks")
                if (tasks != null) for (i in 0 until minOf(2, tasks.length())) {
                    val t = tasks.getJSONObject(i)
                    addContent(text("✓ " + t.optString("title"), 11f, 0xFFA9B3A4.toInt(), "task:" + t.optString("id")))
                }
            }
            .build()
        val tile = TileBuilders.Tile.Builder()
            .setResourcesVersion("1")
            .setFreshnessIntervalMillis(60_000L)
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

    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        Futures.immediateFuture(ResourceBuilders.Resources.Builder().setVersion("1").build())

    private fun text(value: String, size: Float, color: Int, action: String? = null): LayoutElementBuilders.Text {
        val style = LayoutElementBuilders.FontStyle.Builder()
            .setSize(DimensionBuilders.sp(size))
            .setColor(ColorBuilders.argb(color))
        val builder = LayoutElementBuilders.Text.Builder().setText(value).setFontStyle(style.build())
        if (action != null) {
            val launch = ActionBuilders.LaunchAction.Builder().setAndroidActivity(
                ActionBuilders.AndroidActivity.Builder()
                    .setPackageName(packageName)
                    .setClassName(WearMain::class.java.name)
                    .addKeyToExtraMapping("tile_action", ActionBuilders.AndroidStringExtra.Builder().setValue(action).build())
                    .build(),
            ).build()
            builder.setModifiers(
                ModifiersBuilders.Modifiers.Builder()
                    .setClickable(ModifiersBuilders.Clickable.Builder().setOnClick(launch).build())
                    .build(),
            )
        }
        return builder.build()
    }
}
