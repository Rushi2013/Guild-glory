package com.voltarc.guildglory

import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.voltarc.guildglory.engine.GloryEngine
import com.voltarc.guildglory.engine.GloryEngineHolder
import com.voltarc.guildglory.engine.UiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class FloatingOverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var engine: GloryEngine
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var button: TextView? = null
    private var panel: LinearLayout? = null
    private var panelContent: LinearLayout? = null
    private var visible = false

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) { stopSelf(); return }
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        engine = GloryEngineHolder.get(this)
        addButton()
        scope.launch {
            engine.state.collect { s -> if (visible) refreshPanel(s) }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        scope.cancel()
        button?.let { runCatching { wm.removeView(it) } }
        panel?.let { runCatching { wm.removeView(it) } }
        super.onDestroy()
    }

    private fun addButton() {
        val size = dp(64)
        val tv = TextView(this).apply {
            text = "🔥"
            textSize = 26f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#FF6B00"))
            }
            elevation = dp(8).toFloat()
            setOnClickListener { togglePanel() }
        }
        val lp = WindowManager.LayoutParams(
            size, size, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12); y = dp(300)
        }
        wm.addView(tv, lp)
        button = tv
    }

    private fun togglePanel() {
        if (panel == null) createPanel()
        visible = !visible
        panel?.visibility = if (visible) android.view.View.VISIBLE else android.view.View.GONE
        if (visible) refreshPanel(engine.state.value)
    }

    private fun createPanel() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#F7F7FA"))
            }
        }
        val header = TextView(this).apply {
            text = "Guild Glory — Live"
            textSize = 16f
            setTextColor(Color.parseColor("#0B0B0C"))
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(content)
        val stopBtn = Button(this).apply {
            text = "STOP ENGINE"
            setOnClickListener { engine.stopEngine() }
        }
        root.addView(header)
        root.addView(scroll, LinearLayout.LayoutParams(dp(300), dp(380)))
        root.addView(stopBtn, LinearLayout.LayoutParams(dp(300), dp(48)))
        panelContent = content

        val lp = WindowManager.LayoutParams(
            dp(328), WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(88); y = dp(300)
        }
        wm.addView(root, lp)
        panel = root
    }

    private fun refreshPanel(s: UiState) {
        val content = panelContent ?: return
        content.removeAllViews()
        content.addView(text(
            "🟢 ${s.online}/${s.total} online\n🏆 ${s.totalGlory} glory\n⏱ ${s.elapsedMinutes} min | ⚔️ ${s.completed} matches",
            13f, "#19B36B"
        ))
        s.bots.forEach { b ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(10), dp(8), dp(10), dp(8))
                background = GradientDrawable().apply {
                    cornerRadius = dp(10).toFloat()
                    setColor(Color.parseColor("#FFFFFF"))
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            }
            card.addView(text(
                "${b.nickname}  ${if (b.online) "🟢" else "🔴"}\n" +
                    "Lv.${b.level} | UID: ${b.uid}\n" +
                    "Matches: ${b.matches} | Glory: ${b.glory}",
                12f, "#0B0B0C"
            ))
            content.addView(card)
        }
    }

    private fun text(t: String, size: Float, color: String) = TextView(this).apply {
        text = t
        textSize = size
        setTextColor(Color.parseColor(color))
        setPadding(dp(2), dp(2), dp(2), dp(2))
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()
}
