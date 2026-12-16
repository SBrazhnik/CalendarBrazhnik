package app.calstats.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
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
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.calstats.MainActivity
import app.calstats.work.WorkStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SH_BG = ColorProvider(day = Color(0xFFF4F1EA), night = Color(0xFF0F1F17))
private val SH_FG = ColorProvider(day = Color(0xFF0F1F17), night = Color(0xFFEDE6D6))
private val SH_MUTED = ColorProvider(day = Color(0xFF6B6A60), night = Color(0xFFA9B3A4))
private val SH_ACCENT = ColorProvider(day = Color(0xFF1F3A2B), night = Color(0xFFD4A960))
private val SH_ROW = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF16291F))

private class ShopRow(val id: String, val text: String)
private class ShopData(val listName: String, val rows: List<ShopRow>, val left: Int)

private fun loadShop(ctx: Context): ShopData {
    val w = WorkStore(ctx).load()
    val lists = w.shopLists.filter { !it.archived }
    val list = lists.firstOrNull { l -> w.shopItems.any { it.listId == l.id && !it.done } } ?: lists.firstOrNull()
    if (list == null) return ShopData("Покупки", emptyList(), 0)
    val open = w.shopItems.filter { it.listId == list.id && !it.done }
    val rows = open.take(10).map { ShopRow(it.id, it.name + if (it.qty.isNotBlank()) " · ${it.qty}" else "") }
    return ShopData(list.emoji + " " + list.name, rows, open.size)
}

/** Виджет «Покупки»: ближайший список, отметка купленного прямо с рабочего стола. */
class ShoppingWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) { runCatching { loadShop(context) }.getOrNull() }
        provideContent { ShopContent(data) }
    }

    companion object {
        fun refresh(ctx: Context) {
            CoroutineScope(Dispatchers.Default).launch { runCatching { ShoppingWidget().updateAll(ctx.applicationContext) } }
        }
    }
}

class ShoppingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ShoppingWidget()
}

private val SHOP_ID = ActionParameters.Key<String>("shop_id")

/** Нажатие на кружок: товар куплен. */
class BuyShopItemAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val id = parameters[SHOP_ID] ?: return
        withContext(Dispatchers.IO) {
            val store = WorkStore(context)
            val w = store.load()
            store.save(w.copy(shopItems = w.shopItems.map { if (it.id == id) it.copy(done = true) else it }))
        }
        ShoppingWidget().updateAll(context)
    }
}

@Composable
private fun ShopContent(data: ShopData?) {
    val ctx = androidx.glance.LocalContext.current
    val open = Intent(ctx, MainActivity::class.java)
        .putExtra(MainActivity.EXTRA_TAB, "SHOPPING")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    Column(GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(SH_BG).padding(10.dp)) {
        Row(
            GlanceModifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp).clickable(actionStartActivity(open)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                data?.listName ?: "Покупки",
                style = TextStyle(color = SH_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight(),
            )
            Text("открыть", style = TextStyle(color = SH_MUTED, fontSize = 12.sp))
        }
        val rows = data?.rows.orEmpty()
        if (rows.isEmpty()) {
            Text(
                "Список пуст — всё куплено",
                modifier = GlanceModifier.padding(8.dp).clickable(actionStartActivity(open)),
                style = TextStyle(color = SH_MUTED, fontSize = 13.sp),
            )
        }
        rows.forEach { r ->
            Row(
                GlanceModifier.fillMaxWidth().padding(vertical = 3.dp).cornerRadius(10.dp).background(SH_ROW).padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "◯",
                    modifier = GlanceModifier.clickable(actionRunCallback<BuyShopItemAction>(actionParametersOf(SHOP_ID to r.id))),
                    style = TextStyle(color = SH_ACCENT, fontSize = 16.sp),
                )
                Spacer(GlanceModifier.width(8.dp))
                Text(
                    r.text,
                    modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(open)),
                    maxLines = 1,
                    style = TextStyle(color = SH_FG, fontSize = 13.sp),
                )
            }
        }
        if (data != null && data.left > rows.size) {
            Text(
                "и ещё ${data.left - rows.size}",
                modifier = GlanceModifier.padding(start = 8.dp, top = 4.dp).clickable(actionStartActivity(open)),
                style = TextStyle(color = SH_MUTED, fontSize = 12.sp),
            )
        }
    }
}
