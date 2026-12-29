package app.calstats.wear

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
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
    private var pendingTileAction: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingTileAction = intent?.getStringExtra("tile_action")
        client = Wearable.getMessageClient(this)
        val shell = layoutInflater.inflate(R.layout.activity_wear, null)
        val root = shell.findViewById<LinearLayout>(R.id.wear_root)
        val brand = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            this.gravity = Gravity.CENTER_HORIZONTAL
            addView(ImageView(this@WearMain).apply {
                setImageResource(R.drawable.ic_watch_logo)
                scaleType = ImageView.ScaleType.FIT_CENTER
                layoutParams = LinearLayout.LayoutParams(26, 26)
            })
            addView(TextView(this@WearMain).apply {
                text = "Зелёный ритм"
                setTextColor(Color.parseColor("#EDE6D6"))
                textSize = 12f
                typeface = Typeface.DEFAULT_BOLD
                setPadding(6, 0, 0, 0)
            })
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 6 }
        }
        root.addView(brand)
        status = TextView(this).apply {
            text = "Подключение…"
            setTextColor(Color.parseColor("#D4A960"))
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(0, 2, 0, 6)
        }
        root.addView(status)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(content); isVerticalScrollBarEnabled = false; clipToPadding = false }
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        setContentView(shell)
    }

    override fun onResume() {
        super.onResume()
        client.addListener(this)
        requestSync()
        pendingTileAction?.let { action ->
            pendingTileAction = null
            sendAction(action)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra("tile_action")?.takeIf { it.isNotBlank() }?.let { sendAction(it) }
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
        getSharedPreferences("watch_state", MODE_PRIVATE).edit().putString("state", text).apply()
        runOnUiThread { render(text) }
    }

    private fun button(label: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        textSize = 13f
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor("#EDE6D6"))
        setPadding(8, 11, 8, 11)
        maxLines = 3
        setLineSpacing(0f, 1.05f)
        background = GradientDrawable().apply {
            cornerRadius = 22f
            setColor(Color.parseColor("#1B3326"))
            setStroke(2, Color.parseColor("#2C4737"))
        }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 6 }
        setOnClickListener { onClick() }
    }

    private fun header(label: String): TextView = TextView(this).apply {
        text = label.uppercase()
        setTextColor(Color.parseColor("#D4A960"))
        textSize = 11f
        typeface = Typeface.DEFAULT_BOLD
        letterSpacing = 0.05f
        setPadding(2, 16, 0, 5)
    }

    private fun info(text: String, color: Int = Color.parseColor("#EDE6D6")): TextView = TextView(this).apply {
        this.text = text
        setTextColor(color)
        textSize = 13f
        setLineSpacing(0f, 1.08f)
        setPadding(2, 3, 2, 3)
    }

    private fun render(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        val streak = o.optInt("drinkStreak", -1)
        status.text = "Вода: ${o.optInt("water")} мл" + if (streak >= 0) " · без алкоголя: $streak дн." else ""
        content.removeAllViews()
        content.addView(button("+250 мл воды") { sendAction("water") })

        content.addView(header("Финансы"))
        content.addView(info("Баланс: " + o.optString("balance", "—"), Color.parseColor("#EDE6D6")))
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
            content.addView(TextView(this).apply { text = "Нет ближайших платежей"; setTextColor(Color.parseColor("#A9B3A4")); textSize = 13f })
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
            content.addView(info("Документы защищены замком на телефоне", Color.parseColor("#A9B3A4")))
        } else {
            val docs = o.optJSONArray("docs")
            if (docs == null || docs.length() == 0) content.addView(info("Документов нет", Color.parseColor("#A9B3A4")))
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
