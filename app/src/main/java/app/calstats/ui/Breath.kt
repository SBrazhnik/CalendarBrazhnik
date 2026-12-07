package app.calstats.ui

import android.content.Context
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel
import java.time.LocalDate

/** Дыхательные практики: шаги «вдох / пауза / выдох / пауза» в секундах. */
object Breath {
    data class Pattern(val title: String, val hint: String, val steps: List<Pair<String, Int>>)
    val PATTERNS = listOf(
        Pattern("Квадрат", "4-4-4-4 · собраться и успокоиться", listOf("Вдох" to 4, "Задержка" to 4, "Выдох" to 4, "Задержка" to 4)),
        Pattern("4-7-8", "перед сном, снять напряжение", listOf("Вдох" to 4, "Задержка" to 7, "Выдох" to 8)),
        Pattern("Спокойное", "вдох 4 · выдох 6 · в любой момент", listOf("Вдох" to 4, "Выдох" to 6)),
        Pattern("Бодрое", "вдох 6 · выдох 2 · проснуться", listOf("Вдох" to 6, "Выдох" to 2)),
    )

    private fun sp(ctx: Context) = ctx.getSharedPreferences("breath", Context.MODE_PRIVATE)
    fun days(ctx: Context): Set<String> = sp(ctx).getStringSet("days", emptySet()).orEmpty()
    fun minutes(ctx: Context) = sp(ctx).getInt("minutes", 0)
    fun log(ctx: Context, today: LocalDate, mins: Int) {
        sp(ctx).edit().putStringSet("days", days(ctx) + today.toString()).putInt("minutes", minutes(ctx) + mins).apply()
    }

    /** Серия дней подряд (сегодня или вчера — последний день). */
    fun streak(days: Set<String>, today: LocalDate): Int {
        var d = if (today.toString() in days) today else today.minusDays(1)
        var n = 0
        while (d.toString() in days) { n++; d = d.minusDays(1) }
        return n
    }
}

@Composable
fun BreathView(vm: MainViewModel) {
    val ctx = LocalContext.current
    val view = LocalView.current
    var pattern by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(3) }
    var running by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf("Нажмите «Начать»") }
    var left by remember { mutableIntStateOf(0) }
    var total by remember { mutableIntStateOf(0) }
    var ver by remember { mutableIntStateOf(0) }
    val scale = remember { Animatable(0.55f) }
    val days = remember(ver) { Breath.days(ctx) }
    val streak = Breath.streak(days, vm.today)

    LaunchedEffect(running) {
        if (!running) { scale.animateTo(0.55f, tween(600)); return@LaunchedEffect }
        val p = Breath.PATTERNS[pattern]
        val end = System.currentTimeMillis() + minutes * 60_000L
        total = minutes * 60
        view.keepScreenOn = true
        try {
            while (System.currentTimeMillis() < end) {
                for ((name, sec) in p.steps) {
                    if (System.currentTimeMillis() >= end) break
                    phase = name
                    left = ((end - System.currentTimeMillis()) / 1000).toInt()
                    view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                    val target = when (name) { "Вдох" -> 1f; "Выдох" -> 0.55f; else -> scale.value }
                    scale.animateTo(target, tween(sec * 1000, easing = LinearEasing))
                }
            }
            Breath.log(ctx, vm.today, minutes)
            phase = "Готово 🌿"
            ver++
        } finally {
            view.keepScreenOn = false
            running = false
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            if (streak > 0) "🌿 Серия: $streak ${dayWord(streak)} подряд · всего ${Breath.minutes(ctx)} мин" else "Пара минут дыхания помогает успокоиться и собраться",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
        )
        Box(Modifier.size(260.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.size(260.dp).scale(scale.value).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)))
            Box(Modifier.size(190.dp).scale(scale.value).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(phase, style = MaterialTheme.typography.headlineSmall)
                if (running) Text("%d:%02d".format(left / 60, left % 60), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (!running) {
            Breath.PATTERNS.forEachIndexed { i, p ->
                FilterChip(selected = pattern == i, onClick = { pattern = i }, modifier = Modifier.fillMaxWidth(),
                    label = { Column(Modifier.padding(vertical = 6.dp)) { Text(p.title, style = MaterialTheme.typography.titleSmall); Text(p.hint, style = MaterialTheme.typography.bodySmall) } })
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 5, 10).forEach { m -> FilterChip(selected = minutes == m, onClick = { minutes = m }, label = { Text("$m мин") }) }
            }
            Button(onClick = { running = true }, modifier = Modifier.fillMaxWidth()) { Text("Начать") }
        } else {
            OutlinedButton(onClick = { running = false; phase = "Остановлено" }, modifier = Modifier.fillMaxWidth()) { Text("Остановить") }
        }
        Spacer(Modifier.height(80.dp))
    }
}

private fun dayWord(n: Int) = when {
    n % 10 == 1 && n % 100 != 11 -> "день"
    n % 10 in 2..4 && n % 100 !in 12..14 -> "дня"
    else -> "дней"
}
