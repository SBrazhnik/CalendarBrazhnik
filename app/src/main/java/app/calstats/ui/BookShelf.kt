package app.calstats.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.calstats.MainViewModel
import app.calstats.work.Book
import app.calstats.work.PALETTE

/** Книжная полка: корешки книг с названием и полосой прогресса; листаются вбок. */
@Composable
fun BookShelf(vm: MainViewModel, books: List<Book>, onOpen: (Book) -> Unit) {
    if (books.isEmpty()) return
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Полка", style = MaterialTheme.typography.titleMedium)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            books.forEach { b ->
                val cover = Color(PALETTE[(b.title.hashCode() and 0x7fffffff) % PALETTE.size])
                val progress = b.progress.coerceIn(0f, 1f)
                Box(
                    Modifier.width(52.dp).height(176.dp)
                        .clip(RoundedCornerShape(topStart = 7.dp, topEnd = 7.dp, bottomStart = 2.dp, bottomEnd = 2.dp))
                        .background(cover)
                        .clickable { onOpen(b) },
                ) {
                    // золотые линии на корешке
                    Box(Modifier.align(Alignment.TopCenter).padding(top = 10.dp).fillMaxWidth().height(1.5.dp).background(Color.White.copy(alpha = 0.35f)))
                    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).fillMaxWidth().height(1.5.dp).background(Color.White.copy(alpha = 0.35f)))
                    Text(
                        b.kind.emoji,
                        Modifier.align(Alignment.TopCenter).padding(top = 15.dp),
                        color = Color.White, fontSize = 12.sp,
                    )
                    // название вдоль корешка
                    Text(
                        b.title,
                        Modifier.align(Alignment.Center).rotate(270f).requiredWidth(142.dp),
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // полоса прогресса справа
                    Box(Modifier.align(Alignment.BottomEnd).width(4.dp).height(156.dp).background(Color.White.copy(alpha = 0.16f)))
                    if (progress > 0f) {
                        Box(Modifier.align(Alignment.BottomEnd).width(4.dp).height((156f * progress).dp).background(Color.White.copy(alpha = 0.82f)))
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.outlineVariant))
    }
}
