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

    private fun render(json: String) {
        val o = runCatching { JSONObject(json) }.getOrNull() ?: return
        status.text = "Вода сегодня: ${o.optInt("water")} мл"
        content.removeAllViews()
        content.addView(button("+250 мл воды") { sendAction("water") })
        val habits = o.optJSONArray("habits") ?: return
        for (i in 0 until habits.length()) {
            val h = habits.getJSONObject(i)
            val id = h.optString("id")
            val name = h.optString("name")
            val v = h.optInt("v")
            val target = h.optInt("target", 1)
            content.addView(button("$name · $v/$target") { sendAction("habit:$id") })
        }
        val tasks = o.optJSONArray("tasks") ?: return
        for (i in 0 until tasks.length()) {
            val t = tasks.getJSONObject(i)
            content.addView(button("✓ " + t.optString("title")) { sendAction("task:" + t.optString("id")) })
        }
    }
}
