package app.calstats.wear

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.Wearable
import org.json.JSONObject

/**
 * Приложение для часов Wear OS: быстрые отметки привычек и задач, стакан воды.
 * Общается с телефоном через Wear Data Layer (сообщения /zritm/sync и /zritm/action).
 */
class WearMain : Activity(), MessageClient.OnMessageReceivedListener {
    private lateinit var content: LinearLayout
    private lateinit var status: TextView
    private lateinit var client: MessageClient

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        client = Wearable.getMessageClient(this)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
        }
        status = TextView(this).apply {
            text = "Подключение…"
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER_HORIZONTAL
        }
        root.addView(status)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(content) }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        client.addListener(this)
        requestSync()
    }

    override fun onPause() {
        client.removeListener(this)
        super.onPause()
    }

    private fun requestSync() {
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            nodes.forEach { n -> client.sendMessage(n.id, "/zritm/sync", ByteArray(0)) }
        }
    }

    private fun sendAction(cmd: String) {
        Wearable.getNodeClient(this).connectedNodes.addOnSuccessListener { nodes ->
            nodes.forEach { n -> client.sendMessage(n.id, "/zritm/action", cmd.toByteArray(Charsets.UTF_8)) }
        }
        status.text = "Отправлено…"
    }

    override fun onMessageReceived(event: MessageEvent) {
        if (event.path != "/zritm/state") return
        val text = String(event.data, Charsets.UTF_8)
        runOnUiThread { render(text) }
    }

    private fun button(label: String, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        setOnClickListener { onClick() }
    }

    private fun header(label: String): TextView = TextView(this).apply {
        text = label
        setTextColor(Color.LTGRAY)
        textSize = 13f
        setPadding(0, 18, 0, 4)
    }

    private fun info(text: String, color: Int = Color.WHITE): TextView = TextView(this).apply {
        this.text = text
        setTextColor(color)
        textSize = 13f
        setPadding(0, 2, 0, 2)
    }

    private fun render(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        val streak = o.optInt("drinkStreak", -1)
        status.text = "Вода: ${o.optInt("water")} мл" + if (streak >= 0) " · без алкоголя: $streak дн." else ""
        content.removeAllViews()
        content.addView(button("+250 мл воды") { sendAction("water") })

        content.addView(header("Финансы"))
        content.addView(info("Баланс: " + o.optString("balance", "—"), Color.WHITE))
        content.addView(info("Сегодня: " + o.optString("todaySpend", "—") + " · за месяц: " + o.optString("monthSpend", "—")))
        val operations = o.optJSONArray("operations")
        if (operations != null && operations.length() > 0) {
            content.addView(header("Последние операции"))
            for (i in 0 until operations.length()) {
                val op = operations.getJSONObject(i)
                content.addView(info(op.optString("title") + " — " + op.optString("amount")))
            }
        }

        content.addView(header("Алкоголь сегодня"))
        val drank = o.optInt("drank", -1)
        content.addView(button((if (drank == 0) "✓ " else "") + "Не пил сегодня") { sendAction("drink:no") })
        content.addView(button((if (drank == 1) "✓ " else "") + "Пил сегодня") { sendAction("drink:yes") })
        if (drank != -1) content.addView(button("Снять отметку") { sendAction("drink:clear") })

        content.addView(header("Платежи на неделю"))
        val finance = o.optJSONArray("finance")
        if (finance == null || finance.length() == 0) {
            content.addView(TextView(this).apply { text = "Нет ближайших платежей"; setTextColor(Color.GRAY); textSize = 13f })
        } else {
            for (i in 0 until finance.length()) {
                val r = finance.getJSONObject(i)
                val title = r.optString("name")
                val sum = r.optString("amount")
                val mark = if (r.optBoolean("overdue")) " !" else ""
                content.addView(button("Оплатить: $title · $sum$mark") { sendAction("pay:" + r.optString("id")) })
            }
        }

        content.addView(header("Привычки"))
        val habits = o.optJSONArray("habits")
        if (habits != null) {
            for (i in 0 until habits.length()) {
                val h = habits.getJSONObject(i)
                val id = h.optString("id")
                val name = h.optString("name")
                val v = h.optInt("v")
                val target = h.optInt("target", 1)
                content.addView(button("$name · $v/$target") { sendAction("habit:$id") })
            }
        }

        content.addView(header("Задачи"))
        val tasks = o.optJSONArray("tasks")
        if (tasks != null) {
            for (i in 0 until tasks.length()) {
                val t = tasks.getJSONObject(i)
                content.addView(button("✓ " + t.optString("title")) { sendAction("task:" + t.optString("id")) })
            }
        }

        content.addView(header("Документы"))
        if (o.optBoolean("docsLocked", false)) {
            content.addView(info("Документы защищены замком на телефоне", Color.LTGRAY))
        } else {
            val docs = o.optJSONArray("docs")
            if (docs == null || docs.length() == 0) content.addView(info("Документов нет", Color.GRAY))
            else for (i in 0 until docs.length()) {
                val d = docs.getJSONObject(i)
                val days = d.optLong("days", Long.MIN_VALUE)
                val until = when {
                    d.optString("until").isBlank() -> "без срока"
                    days < 0 -> "истёк " + d.optString("until")
                    days == 0L -> "сегодня"
                    days > 0 -> "через $days дн."
                    else -> d.optString("until")
                }
                content.addView(info("${d.optString("name")} · ${d.optString("kind")}\n$until"))
            }
        }
    }
}
