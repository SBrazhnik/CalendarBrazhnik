package app.calstats.ui

import android.content.Intent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.calstats.MainViewModel
import app.calstats.work.BizCard
import app.calstats.work.BizCards
import app.calstats.work.newId
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.File
import java.io.FileOutputStream

/** QR-код визитки (vCard) — генерируется на телефоне, без интернета. */
private fun qrBitmap(text: String, size: Int): android.graphics.Bitmap? = runCatching {
    val hints = mapOf(
        EncodeHintType.MARGIN to 1,
        EncodeHintType.CHARACTER_SET to "UTF-8",
        EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
    )
    val m = MultiFormatWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
    val w = m.width
    val h = m.height
    val px = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) px[y * w + x] = if (m.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    android.graphics.Bitmap.createBitmap(px, w, h, android.graphics.Bitmap.Config.ARGB_8888)
}.getOrNull()

private fun shareVCard(ctx: android.content.Context, c: BizCard) {
    val vcard = BizCards.vcard(c)
    val file = File(File(ctx.filesDir, "share").apply { mkdirs() }, "vcard_${c.id}.vcf")
    val sent = runCatching {
        file.writeText(vcard, Charsets.UTF_8)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_SEND).setType("text/x-vcard")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, vcard)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Поделиться визиткой"))
    }.isSuccess
    if (!sent) {
        val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vcard)
        runCatching { ctx.startActivity(Intent.createChooser(i, "Поделиться визиткой")) }
    }
}

private fun shareQrImage(ctx: android.content.Context, c: BizCard) {
    val bmp = qrBitmap(BizCards.vcard(c), 1200) ?: return
    val file = File(File(ctx.filesDir, "share").apply { mkdirs() }, "vcard_qr_${c.id}.png")
    runCatching {
        FileOutputStream(file).use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val i = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Поделиться QR-кодом"))
    }
}

/** Подмодуль «Документы» → «Личная визитка»: список визиток с QR-кодами контактов. */
@Composable
fun BizCardsView(vm: MainViewModel) {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf<BizCard?>(null) }
    var qr by remember { mutableStateOf<BizCard?>(null) }
    val cards = vm.work.bizCards

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Личная визитка", style = MaterialTheme.typography.titleMedium)
        Text(
            "QR-код с контактом: человек наводит камеру телефона — и контакт сразу сохраняется в адресную книгу. Всё работает без интернета, визиток может быть сколько угодно — например, «Работа» и «Личное».",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Мои визитки", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { edit = BizCard(newId()) }) { Text("+ Визитка") }
        }
        if (cards.isEmpty()) {
            Text("Пока нет визиток — нажмите «+ Визитка» и заполните контакт.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        cards.forEach { c ->
            val vc = remember(c) { BizCards.vcard(c) }
            val bmp = remember(c) { qrBitmap(vc, 600) }
            Card(onClick = { qr = c }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(
                    Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(88.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(4.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (bmp != null) Image(bmp.asImageBitmap(), "QR-код визитки", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        else Text("QR", style = MaterialTheme.typography.labelSmall, color = Color.Black)
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(c.title, style = MaterialTheme.typography.titleSmall)
                        if (c.fullName.isNotBlank() && c.title != c.fullName) Text(c.fullName, style = MaterialTheme.typography.bodyMedium)
                        val sub = listOf(c.position, c.org).filter { it.isNotBlank() }.joinToString(" · ")
                        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        val contacts = listOf(c.phone.ifBlank { c.phone2 }, c.email).filter { it.isNotBlank() }.joinToString(" · ")
                        if (contacts.isNotBlank()) Text(contacts, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Row {
                            TextButton(onClick = { shareVCard(ctx, c) }) { Text("Поделиться") }
                            TextButton(onClick = { edit = c }) { Text("Изменить") }
                        }
                    }
                }
            }
        }
        Text("Нажмите на визитку — большой QR-код. Внутри можно отправить QR картинкой или контакт файлом .vcf.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    edit?.let { c -> BizCardDialog(vm, c) { edit = null } }
    qr?.let { c ->
        val cur = vm.work.bizCards.firstOrNull { it.id == c.id } ?: c
        BizQrDialog(cur, onDismiss = { qr = null }, onEdit = { qr = null; edit = cur })
    }
}

@Composable
private fun BizQrDialog(c: BizCard, onDismiss: () -> Unit, onEdit: () -> Unit) {
    val ctx = LocalContext.current
    val vc = remember(c) { BizCards.vcard(c) }
    val bmp = remember(c) { qrBitmap(vc, 1000) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(c.title) },
        text = {
            Column(
                Modifier.verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (bmp != null) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(Color.White).padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(bmp.asImageBitmap(), "QR-код контакта", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    }
                } else {
                    Text("Не удалось создать QR — сократите текст заметки или адрес.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (c.fullName.isNotBlank()) Text(c.fullName, style = MaterialTheme.typography.titleSmall)
                listOfNotNull(
                    listOf(c.position, c.org).filter { it.isNotBlank() }.joinToString(" · ").takeIf { it.isNotBlank() },
                    c.phone.takeIf { it.isNotBlank() },
                    c.phone2.takeIf { it.isNotBlank() },
                    c.email.takeIf { it.isNotBlank() },
                    c.site.takeIf { it.isNotBlank() },
                    c.telegram.takeIf { it.isNotBlank() }?.let { tg -> "Telegram: " + if (tg.startsWith("@")) tg else "@$tg" },
                    c.address.takeIf { it.isNotBlank() },
                    c.note.takeIf { it.isNotBlank() },
                ).forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { shareQrImage(ctx, c) }) { Text("QR картинкой") }
                    OutlinedButton(onClick = { shareVCard(ctx, c) }) { Text("Контактом") }
                }
                TextButton(onClick = onEdit) { Text("Изменить") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Закрыть") } },
    )
}

/** Добавление и редактирование визитки. */
@Composable
fun BizCardDialog(vm: MainViewModel, c: BizCard, onDismiss: () -> Unit) {
    val exists = vm.work.bizCards.any { it.id == c.id }
    var label by remember { mutableStateOf(c.label) }
    var firstName by remember { mutableStateOf(c.firstName) }
    var lastName by remember { mutableStateOf(c.lastName) }
    var org by remember { mutableStateOf(c.org) }
    var position by remember { mutableStateOf(c.position) }
    var phone by remember { mutableStateOf(c.phone) }
    var phone2 by remember { mutableStateOf(c.phone2) }
    var email by remember { mutableStateOf(c.email) }
    var site by remember { mutableStateOf(c.site) }
    var telegram by remember { mutableStateOf(c.telegram) }
    var address by remember { mutableStateOf(c.address) }
    var note by remember { mutableStateOf(c.note) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (exists) "Визитка" else "Новая визитка") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Работа", "Личное", "Учёба", "Партнёрство").forEach { t ->
                        FilterChip(selected = label == t, onClick = { label = t }, label = { Text(t) })
                    }
                }
                OutlinedTextField(label, { label = it }, label = { Text("Название визитки") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(firstName, { firstName = it }, label = { Text("Имя") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedTextField(lastName, { lastName = it }, label = { Text("Фамилия") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedTextField(org, { org = it }, label = { Text("Компания") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(position, { position = it }, label = { Text("Должность") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(phone, { phone = it }, label = { Text("Телефон") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(phone2, { phone2 = it }, label = { Text("Второй телефон (рабочий)") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
                OutlinedTextField(email, { email = it }, label = { Text("Email") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, capitalization = KeyboardCapitalization.None))
                OutlinedTextField(site, { site = it }, label = { Text("Сайт") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, capitalization = KeyboardCapitalization.None))
                OutlinedTextField(telegram, { telegram = it }, label = { Text("Telegram (@ник)") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None))
                OutlinedTextField(address, { address = it }, label = { Text("Адрес") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(note, { note = it }, label = { Text("Заметка") }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Text("QR-код строится из этих полей на телефоне — интернет не нужен. Чем короче заметка и адрес, тем проще считать QR.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(
                enabled = firstName.isNotBlank() || lastName.isNotBlank() || org.isNotBlank(),
                onClick = {
                    val nc = c.copy(
                        label = label.trim(), firstName = firstName.trim(), lastName = lastName.trim(), org = org.trim(),
                        position = position.trim(), phone = phone.trim(), phone2 = phone2.trim(), email = email.trim(),
                        site = site.trim(), telegram = telegram.trim(), address = address.trim(), note = note.trim(),
                    )
                    vm.updateWork { ws -> ws.copy(bizCards = if (exists) ws.bizCards.map { if (it.id == c.id) nc else it } else ws.bizCards + nc) }
                    onDismiss()
                },
            ) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (exists) TextButton(onClick = {
                    vm.updateWork { ws -> ws.copy(bizCards = ws.bizCards.filter { it.id != c.id }) }
                    onDismiss()
                }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}
