package app.calstats.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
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
import app.calstats.Fmt
import app.calstats.MainActivity
import app.calstats.work.FinanceMath
import app.calstats.work.SplitMath
import app.calstats.work.Transaction
import app.calstats.work.TxType
import app.calstats.work.WorkStore
import app.calstats.work.Workspace
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

private val F_BG = ColorProvider(day = Color(0xFFF4F1EA), night = Color(0xFF0F1F17))
private val F_FG = ColorProvider(day = Color(0xFF0F1F17), night = Color(0xFFEDE6D6))
private val F_MUTED = ColorProvider(day = Color(0xFF6B6A60), night = Color(0xFFA9B3A4))
private val F_ACCENT = ColorProvider(day = Color(0xFF1F3A2B), night = Color(0xFFD4A960))
private val F_ROW = ColorProvider(day = Color(0xFFFFFFFF), night = Color(0xFF16291F))

/** Виджет «Финансы»: общий баланс, траты за сегодня и месяц. */
class FinanceWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val data = withContext(Dispatchers.IO) {
            runCatching {
                val w = WorkStore(context).load()
                val today = LocalDate.now()
                val month = YearMonth.from(today)
                val exp = w.transactions.filter { it.type == TxType.EXPENSE }
                FinanceData(
                    total = FinanceMath.total(w),
                    today = exp.filter { it.localDate == today }.sumOf { it.amount },
                    month = exp.filter { YearMonth.from(it.localDate) == month }.sumOf { it.amount },
                    count = w.accounts.count { !it.archived },
                )
            }.getOrDefault(FinanceData(0, 0, 0, 0))
        }
        provideContent { FinanceContent(data) }
    }

    companion object {
        fun refresh(ctx: Context) {
            CoroutineScope(Dispatchers.Default).launch { runCatching { FinanceWidget().updateAll(ctx.applicationContext) } }
        }
    }
}

private class FinanceData(val total: Long, val today: Long, val month: Long, val count: Int)

class FinanceWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = FinanceWidget()
}

@Composable
private fun FinanceContent(d: FinanceData) {
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(F_BG).padding(12.dp).clickable(actionStartActivity<MainActivity>()),
    ) {
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Финансы", style = TextStyle(color = F_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.width(8.dp))
            Text("${d.count} счетов", style = TextStyle(color = F_MUTED, fontSize = 11.sp))
            Spacer(GlanceModifier.defaultWeight())
            Text("Открыть", style = TextStyle(color = F_MUTED, fontSize = 11.sp))
        }
        Text(SplitMath.money(d.total), style = TextStyle(color = F_ACCENT, fontSize = 25.sp, fontWeight = FontWeight.Bold))
        Text("На счетах", style = TextStyle(color = F_MUTED, fontSize = 11.sp))
        Spacer(GlanceModifier.defaultWeight())
        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text(SplitMath.money(d.today), style = TextStyle(color = F_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                Text("Сегодня", style = TextStyle(color = F_MUTED, fontSize = 11.sp))
            }
            Column(GlanceModifier.defaultWeight()) {
                Text(SplitMath.money(d.month), style = TextStyle(color = F_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold))
                Text("За месяц", style = TextStyle(color = F_MUTED, fontSize = 11.sp))
            }
        }
    }
}

private class OpRow(val id: String, val title: String, val sub: String, val amount: String, val incoming: Boolean)

private fun loadOperations(ctx: Context): List<OpRow> {
    val w: Workspace = WorkStore(ctx).load()
    return w.transactions.sortedWith(compareByDescending<Transaction> { it.date }.thenByDescending { it.created })
        .take(12).map { t ->
            val icon = if (t.type == TxType.EXPENSE) "−" else if (t.type == TxType.INCOME) "+" else "↔"
            val title = listOfNotNull(w.category(t.categoryId)?.name, t.note.takeIf { it.isNotBlank() }).joinToString(" · ").ifBlank { t.type.title }
            OpRow(t.id, title, Fmt.dateNoYear(t.localDate) + " · " + t.type.title, icon + SplitMath.money(t.amount), t.type == TxType.INCOME)
        }
}

/** Виджет «Операции»: последние операции с суммой, категорией и датой. */
class OperationsWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val rows = withContext(Dispatchers.IO) { runCatching { loadOperations(context) }.getOrDefault(emptyList()) }
        provideContent { OperationsContent(rows) }
    }
    companion object {
        fun refresh(ctx: Context) {
            CoroutineScope(Dispatchers.Default).launch { runCatching { OperationsWidget().updateAll(ctx.applicationContext) } }
        }
    }
}

class OperationsWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = OperationsWidget()
}

@Composable
private fun OperationsContent(rows: List<OpRow>) {
    Column(GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(F_BG).padding(10.dp)) {
        Row(GlanceModifier.fillMaxWidth().padding(start = 4.dp, bottom = 6.dp).clickable(actionStartActivity<MainActivity>()), verticalAlignment = Alignment.CenterVertically) {
            Text("Операции", style = TextStyle(color = F_FG, fontSize = 15.sp, fontWeight = FontWeight.Bold))
            Spacer(GlanceModifier.defaultWeight())
            Text("Открыть", style = TextStyle(color = F_MUTED, fontSize = 11.sp))
        }
        if (rows.isEmpty()) {
            Text("Операций пока нет", modifier = GlanceModifier.padding(8.dp), style = TextStyle(color = F_MUTED, fontSize = 13.sp))
            return@Column
        }
        LazyColumn(GlanceModifier.fillMaxSize()) {
            items(rows, itemId = { it.id.hashCode().toLong() }) { r ->
                Row(
                    GlanceModifier.fillMaxWidth().padding(bottom = 4.dp).cornerRadius(12.dp).background(F_ROW)
                        .padding(horizontal = 8.dp, vertical = 7.dp).clickable(actionStartActivity<MainActivity>()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(GlanceModifier.defaultWeight()) {
                        Text(r.title, maxLines = 1, style = TextStyle(color = F_FG, fontSize = 12.sp))
                        Text(r.sub, maxLines = 1, style = TextStyle(color = F_MUTED, fontSize = 10.sp))
                    }
                    Text(r.amount, style = TextStyle(color = if (r.incoming) F_ACCENT else F_FG, fontSize = 12.sp, fontWeight = FontWeight.Bold))
                }
            }
        }
    }
}
