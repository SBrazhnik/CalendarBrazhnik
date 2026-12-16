package app.calstats.autofill

import android.app.assist.AssistStructure
import android.os.CancellationSignal
import android.service.autofill.AutofillService
import android.service.autofill.Dataset
import android.service.autofill.FillCallback
import android.service.autofill.FillRequest
import android.service.autofill.FillResponse
import android.service.autofill.SaveCallback
import android.service.autofill.SaveRequest
import android.view.autofill.AutofillId
import android.view.autofill.AutofillValue
import android.widget.RemoteViews
import app.calstats.BankCards
import app.calstats.R

/**
 * Автозаполнение банковских карт из «Зелёного ритма» для браузеров и платёжных форм.
 * Пользователь сам включает сервис в настройках Android → Автозаполнение; данные не покидают телефон.
 */
class CardsAutofillService : AutofillService() {
    override fun onFillRequest(request: FillRequest, cancellationSignal: CancellationSignal, callback: FillCallback) {
        try {
            val structure = request.fillContexts.lastOrNull()?.structure
            val cards = BankCards.all(this)
            if (structure == null || cards.isEmpty()) { callback.onSuccess(null); return }
            val fields = HashMap<String, AutofillId>()
            fun visit(node: AssistStructure.ViewNode) {
                val id = node.autofillId
                if (id != null) {
                    val hints = buildString {
                        append(node.autofillHints?.joinToString(" ") ?: "")
                        append(' ')
                        append(node.hint ?: "")
                        append(' ')
                        append(node.idEntry ?: "")
                        append(' ')
                        append(node.contentDescription?.toString() ?: "")
                        append(' ')
                        node.htmlInfo?.attributes?.forEach { a -> append(a.first).append('=').append(a.second).append(' ') }
                    }.lowercase()
                    when {
                        hints.contains("creditcardnumber") || hints.contains("cc-number") || hints.contains("номер карты") ||
                            hints.contains("cardnumber") || hints.contains("card number") || hints.contains("номер кредитной") ->
                            fields.putIfAbsent("number", id)
                        hints.contains("creditcardsecuritycode") || hints.contains("cc-csc") || hints.contains("cvv") ||
                            hints.contains("cvc") || hints.contains("код безопасности") -> fields.putIfAbsent("cvv", id)
                        hints.contains("creditcardexpirationdate") || hints.contains("cc-exp") || hints.contains("срок действия") ||
                            hints.contains("expir") || hints.contains("срок") -> fields.putIfAbsent("expiry", id)
                        hints.contains("creditcardexpirationmonth") || hints.contains("cc-exp-month") -> fields.putIfAbsent("expMonth", id)
                        hints.contains("creditcardexpirationyear") || hints.contains("cc-exp-year") -> fields.putIfAbsent("expYear", id)
                        hints.contains("creditcardholder") || hints.contains("cc-name") || hints.contains("имя держателя") ||
                            hints.contains("cardholder") -> fields.putIfAbsent("holder", id)
                    }
                }
                for (i in 0 until node.childCount) visit(node.getChildAt(i))
            }
            for (w in 0 until structure.windowNodeCount) structure.getWindowNodeAt(w).rootViewNode?.let(::visit)
            if (fields.isEmpty()) { callback.onSuccess(null); return }
            val datasets = ArrayList<Dataset>()
            cards.forEach { c ->
                val digits = c.digits
                if (digits.length < 12) return@forEach
                val (mm, yy) = BankCards.expiryParts(c.expiry)
                val rv = RemoteViews(packageName, R.layout.autofill_card)
                rv.setTextViewText(R.id.autofill_text, c.title + " •••• " + c.last4)
                val b = Dataset.Builder(rv)
                var has = false
                fields["number"]?.let { b.setValue(it, AutofillValue.forText(digits)); has = true }
                if (c.holder.isNotBlank()) fields["holder"]?.let { b.setValue(it, AutofillValue.forText(c.holder)); has = true }
                if (mm.length == 2) fields["expMonth"]?.let { b.setValue(it, AutofillValue.forText(mm)); has = true }
                if (yy.length == 2) fields["expYear"]?.let { b.setValue(it, AutofillValue.forText("20$yy")); has = true }
                if (mm.length == 2 && yy.length == 2) fields["expiry"]?.let { b.setValue(it, AutofillValue.forText("$mm/$yy")); has = true }
                if (c.cvv.length >= 3) fields["cvv"]?.let { b.setValue(it, AutofillValue.forText(c.cvv)); has = true }
                if (has) datasets.add(b.build())
            }
            if (datasets.isEmpty()) { callback.onSuccess(null); return }
            val response = FillResponse.Builder()
            datasets.forEach { response.addDataset(it) }
            callback.onSuccess(response.build())
        } catch (e: Exception) {
            callback.onFailure(e.message ?: "Не удалось предложить карты")
        }
    }

    override fun onSaveRequest(request: SaveRequest, callback: SaveCallback) {
        callback.onSuccess()
    }
}
