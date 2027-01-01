package app.calstats.ui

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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.calstats.MainViewModel
import app.calstats.work.YearStats
import app.calstats.work.buildYearStats
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Y_BG_TOP = Color(0xFF1F3A2B)
private val Y_BG_BOTTOM = Color(0xFF0B1711)
private val Y_CREAM = Color(0xFFEDE6D6)
private val Y_GOLD = Color(0xFFD4A960)
private val Y_MUTED = Color(0xFFA9B3A4)

private class YearSlide(val badge: String, val title: String, val big: String, val lines: List<String>)

/** «Итоги года» в формате сториз: полноэкранные карточки с автопереходом и листанием. */
@Composable
fun YearStoriesDialog(vm: MainViewModel, year: Int = vm.today.year - 1, onDismiss: () -> Unit) {
    val stats: YearStats = remember(vm.work, vm.drinks, year) { buildYearStats(vm.work, vm.drinks, year) }
    val slides = remember(stats) { buildSlides(stats) }
    val pager = rememberPagerState(pageCount = { slides.size })
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.currentPage) {
        if (pager.currentPage < slides.lastIndex) {
            delay(9000)
            if (pager.currentPage < slides.lastIndex) pager.animateScrollToPage(pager.currentPage + 1)
        }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Y_BG_TOP, Y_BG_BOTTOM))).systemBarsPadding(),
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        slides.indices.forEach { i ->
                            Box(
                                Modifier.weight(1f).height(3.dp).background(
                                    if (i <= pager.currentPage) Y_GOLD else Color(0x40EDE6D6), RoundedCornerShape(2.dp),
                                ),
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = onDismiss) { Text("Закрыть", color = Y_CREAM) }
                }
                HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { page ->
                    val s = slides[page]
                    Column(
                        Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 24.dp),
                        verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(s.badge, fontSize = 44.sp)
                        Spacer(Modifier.height(12.dp))
                        Text(s.title, color = Y_GOLD, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(10.dp))
                        Text(s.big, color = Y_CREAM, fontSize = 42.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, lineHeight = 46.sp)
                        Spacer(Modifier.height(14.dp))
                        s.lines.forEach { line ->
                            Text(line, color = Y_CREAM, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 3.dp))
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(enabled = pager.currentPage > 0, onClick = { scope.launch { pager.animateScrollToPage((pager.currentPage - 1).coerceAtLeast(0)) } }) { Text("Назад", color = Y_MUTED) }
                    Spacer(Modifier.weight(1f))
                    Text("${pager.currentPage + 1} / ${slides.size}", color = Y_MUTED, fontSize = 12.sp)
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            if (pager.currentPage == slides.lastIndex) onDismiss()
                            else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Y_GOLD, contentColor = Color(0xFF0F1F17)),
                    ) { Text(if (pager.currentPage == slides.lastIndex) "Готово" else "Далее") }
                }
            }
        }
    }
}

private fun buildSlides(s: YearStats): List<YearSlide> {
    val cat = s.topCategories
    val moneyLines = if (cat.isEmpty()) listOf("Операций пока нет") else cat.map { "${it.name} — ${moneyShort(it.amount)}" }
    val slides = mutableListOf(
        YearSlide("🌿", "ИТОГИ ГОДА", s.year.toString(), listOf("Твой год в цифрах", "Листай — это только твои данные")),
        YearSlide("💸", "ПОТРАЧЕНО ЗА ГОД", moneyShort(s.spent), moneyLines),
        YearSlide("💰", "ЗАРАБОТАНО ЗА ГОД", moneyShort(s.income), listOf("Доходы, которые ты записал в «Финансах»")),
        YearSlide("💧", "ВОДЫ ВЫПИТО", "%.1f".format(s.waterMl / 1000.0).trimEnd('0').trimEnd('.') + " л", listOf("По отметкам воды за год")),
        YearSlide("🏋", "ТРЕНИРОВОК", s.workouts.toString(), listOf("Всего минут: ${s.workoutMinutes}", "Отжиманий: ${s.pushups} раз")),
        YearSlide("✅", "ПРИВЫЧЕК ОТМЕЧЕНО", s.habitMarks.toString(), listOf("Дней без алкоголя: ${s.soberDays}", "Дней с алкоголем: ${s.drankDays}")),
        YearSlide("📝", "ЗАМЕТОК НАПИСАНО", s.notes.toString(), listOf("Книг дочитано: ${s.booksDone}")),
    )
    return slides
}

private fun moneyShort(kop: Long): String = app.calstats.work.SplitMath.money(kop)
