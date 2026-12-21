package app.calstats.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import app.calstats.MainViewModel

/** Подмодуль «Карты» → «Банковские карты»: список карт и настройка автозаполнения. */
@Composable
fun BankCardsView(vm: MainViewModel, extraTick: Int = 0) {
    val ctx = LocalContext.current
    var tick by remember { mutableStateOf(0) }
    val cards = remember(tick, extraTick) { app.calstats.BankCards.all(ctx) }
    val enabled = remember(tick, extraTick) { app.calstats.BankCards.autofillEnabled(ctx) }
    var edit by remember { mutableStateOf<app.calstats.BankCards.Card?>(null) }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Автозаполнение карт", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (enabled) "Включено: в браузере и платёжных формах над полем карты появятся ваши карты из этого списка."
                    else "Выключено. Включите сервис «Зелёный ритм — банковские карты» в настройках Android → Автозаполнение (Пароли и автозаполнение), чтобы карты подставлялись в браузере и платежах.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!enabled) {
                    OutlinedButton(onClick = {
                        val i = android.content.Intent(android.provider.Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE)
                        i.putExtra(
                            "android.provider.extra.AUTOFILL_SERVICE",
                            android.content.ComponentName(ctx, app.calstats.autofill.CardsAutofillService::class.java).flattenToString(),
                        )
                        runCatching { ctx.startActivity(i) }.onFailure {
                            runCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_SETTINGS)) }
                        }
                    }, modifier = Modifier.fillMaxWidth()) { Text("Открыть настройки автозаполнения") }
                }
                Text(
                    "Карты хранятся на телефоне в зашифрованном виде и входят в зашифрованную резервную копию (файл и облако). " +
                        "В обычную синхронизацию данных они не попадают. Доступ к разделу закрывается замком «Документы», если он включён.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Мои карты", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = { edit = app.calstats.BankCards.Card(app.calstats.work.newId()) }) { Text("+ Карта") }
        }
        if (cards.isEmpty()) {
            Text("Пока нет карт — добавьте, и они появятся в автозаполнении.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        cards.forEach { c ->
            Card(onClick = { edit = c }, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(c.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "•••• ${c.last4}" +
                                (if (c.expiry.isNotBlank()) " · ${c.expiry}" else "") +
                                (if (c.holder.isNotBlank()) " · ${c.holder}" else ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        "✕",
                        modifier = Modifier.padding(start = 4.dp).clickable {
                            app.calstats.BankCards.remove(ctx, c.id)
                            tick++
                            vm.cloudVaultSync()
                        },
                        color = MaterialTheme.colorScheme.outline,
                    )
                }
            }
        }
    }
    edit?.let { c -> BankCardDialog(vm, c, onDismiss = { edit = null }, onSave = { tick++; vm.cloudVaultSync() }) }
}

/** Карточка банковской карты: добавление и изменение. */
@Composable
fun BankCardDialog(vm: MainViewModel, c: app.calstats.BankCards.Card, onDismiss: () -> Unit, onSave: () -> Unit) {
    val ctx = LocalContext.current
    var bank by remember { mutableStateOf(c.bank) }
    var label by remember { mutableStateOf(c.label) }
    var number by remember { mutableStateOf(app.calstats.BankCards.digitsOf(c.number).take(19)) }
    var holder by remember { mutableStateOf(c.holder) }
    var expiry by remember { mutableStateOf(app.calstats.BankCards.digitsOf(c.expiry).take(4)) }
    var cvv by remember { mutableStateOf(c.cvv) }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (c.bank.isBlank() && c.label.isBlank()) "Новая карта" else c.title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(bank, { bank = it }, label = { Text("Банк") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedTextField(label, { label = it }, label = { Text("Название: зарплатная, кредитка…") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                OutlinedTextField(
                    number, { v -> number = v.filter(Char::isDigit).take(19) },
                    label = { Text("Номер карты") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = GroupedTransformation(4, ' '),
                )
                OutlinedTextField(holder, { holder = it }, label = { Text("Имя держателя (как на карте)") }, singleLine = true, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
                OutlinedTextField(
                    expiry, { v -> expiry = v.filter(Char::isDigit).take(4) },
                    label = { Text("Срок ММ/ГГ") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    visualTransformation = GroupedTransformation(2, '/'),
                )
                OutlinedTextField(
                    cvv, { v -> cvv = v.filter(Char::isDigit).take(4) }, label = { Text("CVV/CVC (необязательно)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                )
                error?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
                Text(
                    "Хранится на телефоне в зашифрованном виде и входит в зашифрованную резервную копию. CVV нужен для автозаполнения платёжных форм — если не хотите его хранить, оставьте поле пустым.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val d = app.calstats.BankCards.digitsOf(number)
                if (d.length < 12) {
                    error = "Номер карты слишком короткий"
                } else {
                    app.calstats.BankCards.upsert(
                        ctx,
                        c.copy(
                            bank = bank.trim(), label = label.trim(), number = d, holder = holder.trim(),
                            expiry = app.calstats.BankCards.formatExpiryWhileTyping(expiry), cvv = cvv.trim(),
                        ),
                    )
                    onSave()
                    onDismiss()
                }
            }) { Text("Сохранить") }
        },
        dismissButton = {
            Row {
                if (c.bank.isNotBlank() || c.number.isNotBlank()) {
                    TextButton(onClick = {
                        app.calstats.BankCards.remove(ctx, c.id)
                        onSave()
                        onDismiss()
                    }) { Text("Удалить", color = MaterialTheme.colorScheme.error) }
                }
                TextButton(onClick = onDismiss) { Text("Отмена") }
            }
        },
    )
}

/** Группирует цифры при отображении, не меняя хранимый номер: 1234 5678… */
private class GroupedTransformation(
    private val groupSize: Int,
    private val separator: Char,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        val grouped = raw.chunked(groupSize).joinToString(separator.toString())
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int {
                if (offset <= 0) return 0
                return (offset + (offset - 1) / groupSize).coerceAtMost(grouped.length)
            }

            override fun transformedToOriginal(offset: Int): Int {
                if (offset <= 0) return 0
                return (offset - offset / (groupSize + 1)).coerceAtMost(raw.length)
            }
        }
        return TransformedText(AnnotatedString(grouped), mapping)
    }
}
