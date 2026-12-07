package app.calstats

import android.content.Context
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.LocalDate

/** Посылка: трек, перевозчик, статус и код получения. */
@Serializable
data class Parcel(
    val id: String,
    val title: String,
    val track: String = "",
    val carrier: String = "",
    /** TRANSIT, READY, DONE */
    val status: String = "TRANSIT",
    val code: String = "",
    val lastText: String = "",
    val created: String = LocalDate.now().toString(),
    val readyAt: String? = null,
    val auto: Boolean = false,
)

/**
 * Посылки хранятся отдельно от общих данных: их обновляет и экран, и служба уведомлений
 * (когда Ozon, WB, СДЭК или Почта пишут «можно забрать»).
 */
object Parcels {
    val CARRIERS = listOf("Почта", "СДЭК", "Ozon", "WB", "Яндекс Маркет", "Boxberry", "5Post", "Другое")

    private val json = Json { ignoreUnknownKeys = true }
    private fun sp(ctx: Context) = ctx.getSharedPreferences("parcels", Context.MODE_PRIVATE)

    @Synchronized fun list(ctx: Context): List<Parcel> = runCatching { json.decodeFromString<List<Parcel>>(sp(ctx).getString("list", "[]")!!) }.getOrDefault(emptyList())
    @Synchronized fun save(ctx: Context, l: List<Parcel>) { sp(ctx).edit().putString("list", json.encodeToString(l)).apply() }
    @Synchronized fun upsert(ctx: Context, p: Parcel) { val l = list(ctx); save(ctx, if (l.any { it.id == p.id }) l.map { if (it.id == p.id) p else it } else listOf(p) + l) }
    @Synchronized fun remove(ctx: Context, id: String) = save(ctx, list(ctx).filter { it.id != id })

    private val TRACK = Regex("""\b([A-Z]{2}\d{9}[A-Z]{2}|\d{14}|\d{10})\b""")
    fun findTrack(text: String): String? = TRACK.find(text.uppercase())?.value

    /** Перевозчик по виду трек-номера. */
    fun guessCarrier(track: String): String = when {
        Regex("^[A-Z]{2}\\d{9}RU$").matches(track) || Regex("^\\d{14}$").matches(track) -> "Почта"
        Regex("^\\d{10}$").matches(track) -> "СДЭК"
        Regex("^[A-Z]{2}\\d{9}[A-Z]{2}$").matches(track) -> "Почта"
        else -> "Другое"
    }

    fun trackUrl(p: Parcel): String = when (p.carrier) {
        "Почта" -> "https://www.pochta.ru/tracking?barcode=${p.track}"
        "СДЭК" -> "https://www.cdek.ru/ru/tracking?order_id=${p.track}"
        "Ozon" -> "https://www.ozon.ru/my/orderlist"
        "WB" -> "https://www.wildberries.ru/lk/myorders/delivery"
        "Яндекс Маркет" -> "https://market.yandex.ru/my/orders"
        "Boxberry" -> "https://boxberry.ru/tracking-page?id=${p.track}"
        "5Post" -> "https://fivepost.ru/tracking/?id=${p.track}"
        else -> "https://www.google.com/search?q=" + android.net.Uri.encode(p.track.ifBlank { p.title })
    }

    private val PKG = mapOf(
        "ru.ozon.app.android" to "Ozon", "com.wildberries.ru" to "WB", "ru.beru.android" to "Яндекс Маркет",
        "com.octopod.russianpost.client.android" to "Почта", "ru.cdek.mobile" to "СДЭК", "ru.boxberry.mobile" to "Boxberry",
    )
    private val LABEL = listOf(
        "Ozon" to Regex("(?iu)ozon|озон"), "WB" to Regex("(?iu)wildberries|вайлдберриз|\\bwb\\b"), "СДЭК" to Regex("(?iu)сдэк|cdek"),
        "Почта" to Regex("(?iu)почта росс|pochta|russian ?post"), "Яндекс Маркет" to Regex("(?iu)яндекс.?маркет|market"),
        "Boxberry" to Regex("(?iu)boxberry|боксберри"), "5Post" to Regex("(?iu)5post|5 ?пост"),
    )
    private val READY = Regex("(?iu)можно забрать|жд[её]т вас|готов[аоы]? к выдаче|прибыл[аио]? в (пункт|пвз|постамат|отделение)|доставлен[аоы]? в (пункт|пвз|постамат)|в пункте выдачи|ожида[ею]т (вас|получения)|поступил[аио]? в отделение|можно получить|заказ в пвз")
    private val DONE = Regex("(?iu)\\b(получен[аоы]?|вручен[аоы]?|выдан[аоы]?)\\b")
    private val CODE = Regex("(?iu)код(?:\\s+(?:получения|для получения|выдачи))?\\s*[:—-]?\\s*(\\d{4,8})")

    /** Перевозчик по приложению или отправителю SMS, иначе null. */
    fun carrierOf(ctx: Context, pkg: String, title: String?): String? {
        PKG[pkg]?.let { return it }
        val label = if (pkg in app.calstats.work.BankNotify.MESSAGING) title.orEmpty()
        else runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault("")
        return LABEL.firstOrNull { it.second.containsMatchIn(label) }?.first
    }

    /** Разбор уведомления магазина/службы доставки. true — посылка обновлена. */
    fun onNotification(ctx: Context, pkg: String, title: String?, text: String?): Boolean {
        val carrier = carrierOf(ctx, pkg, title) ?: return false
        val all = listOfNotNull(title, text).joinToString(" ")
        val ready = READY.containsMatchIn(all)
        val done = !ready && DONE.containsMatchIn(all)
        if (!ready && !done) return false
        val track = findTrack(all)
        val code = CODE.find(all)?.groupValues?.get(1).orEmpty()
        val l = list(ctx)
        val match = l.firstOrNull { track != null && it.track == track }
            ?: l.filter { it.carrier == carrier && it.status != "DONE" }.maxByOrNull { it.created }
        val today = LocalDate.now().toString()
        val p = (match ?: Parcel(System.currentTimeMillis().toString(36), "Заказ $carrier", track.orEmpty(), carrier, auto = true)).let {
            if (ready) it.copy(status = "READY", code = code.ifBlank { it.code }, readyAt = it.readyAt ?: today, lastText = all.take(300))
            else it.copy(status = "DONE", lastText = all.take(300))
        }
        if (match == null && done) return false
        upsert(ctx, p)
        return true
    }

    fun ready(ctx: Context) = list(ctx).filter { it.status == "READY" }
}
