package com.aura.assistant

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import kotlin.math.abs

/**
 * Floating draggable Aura orb overlay (`Neural` or `Web/Classic` style) with the user's
 * chosen accent color and a floating text pill right above the orb.
 */
class FloatingOrbService : Service() {
    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var statusPill: TextView? = null
    private var orbView: FloatingOrbView? = null
    private var panel: LinearLayout? = null
    private var expanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        intent?.getStringExtra(EXTRA_ACCENT)?.takeIf { Regex("^#[0-9a-fA-F]{6}$").matches(it) }?.let {
            currentAccentHex = it
        }
        intent?.getStringExtra(EXTRA_STYLE)?.takeIf { it == "neural" || it == "classic" }?.let {
            currentOrbStyle = it
        }
        intent?.getStringExtra(EXTRA_STATUS)?.let {
            currentStatusText = it
        }
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Aura Orb", NotificationManager.IMPORTANCE_LOW))
        val notif: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aura_tile)
            .setContentTitle("Aura orb active")
            .setContentText("Tap orb for quick actions.")
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        if (root == null) showOrb() else applyStyle()
        isRunning = true
        return START_STICKY
    }

    private fun applyStyle() {
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()
        val accent = runCatching { Color.parseColor(currentAccentHex) }.getOrDefault(Color.parseColor("#22d3ee"))
        orbView?.configure(currentAccentHex, currentOrbStyle)
        statusPill?.apply {
            text = currentStatusText
            visibility = if (currentStatusText.isNotBlank()) View.VISIBLE else View.GONE
            background = GradientDrawable().apply {
                setColor(Color.argb(235, 8, 12, 22))
                cornerRadius = 14 * d
                setStroke(px(1), Color.argb(180, Color.red(accent), Color.green(accent), Color.blue(accent)))
            }
        }
        panel?.background = GradientDrawable().apply {
            setColor(Color.argb(242, 6, 10, 18))
            cornerRadius = 16 * d
            setStroke(px(1), Color.argb(180, Color.red(accent), Color.green(accent), Color.blue(accent)))
        }
    }

    @SuppressLint("ClickableViewAccessibility", "SetTextI18n")
    private fun showOrb() {
        val manager = getSystemService(WindowManager::class.java)
        wm = manager
        val d = resources.displayMetrics.density
        fun px(v: Int) = (v * d).toInt()

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.END
        }
        val pill = TextView(this).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            maxWidth = px(230)
            maxLines = 3
            setPadding(px(12), px(6), px(12), px(6))
            visibility = if (currentStatusText.isNotBlank()) View.VISIBLE else View.GONE
        }
        val orb = FloatingOrbView(this)
        val quickPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(px(12), px(8), px(12), px(8))
        }
        fun addAction(label: String, action: () -> Unit) {
            quickPanel.addView(
                TextView(this).apply {
                    text = label
                    textSize = 13f
                    setTextColor(Color.WHITE)
                    setPadding(px(8), px(8), px(8), px(8))
                    setOnClickListener {
                        expanded = false
                        quickPanel.visibility = View.GONE
                        action()
                    }
                },
            )
        }
        addAction("Open Aura") {
            startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        addAction("Show Numbers") { PilotService.on?.toggleShowNumbers() }
        addAction("Stop Pilot") { PilotService.on?.halt("Stopped by user.") }
        addAction("Hide Orb") { stopSelf() }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.END
            x = px(16)
            y = px(220)
        }
        var sx = 0
        var sy = 0
        var tx = 0f
        var ty = 0f
        var moved = false
        orb.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> { sx = lp.x; sy = lp.y; tx = e.rawX; ty = e.rawY; moved = false; true }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (tx - e.rawX).toInt()
                    val dy = (e.rawY - ty).toInt()
                    if (abs(dx) > px(6) || abs(dy) > px(6)) moved = true
                    lp.x = (sx + dx).coerceAtLeast(0)
                    lp.y = (sy + dy).coerceIn(px(40), resources.displayMetrics.heightPixels - px(150))
                    manager.updateViewLayout(container, lp)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) { expanded = !expanded; quickPanel.visibility = if (expanded) View.VISIBLE else View.GONE }
                    true
                }
                else -> false
            }
        }
        // Floating text sits RIGHT ABOVE the orb
        container.addView(pill, LinearLayout.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT).apply { bottomMargin = px(6) })
        container.addView(orb, LinearLayout.LayoutParams(px(62), px(62)))
        container.addView(quickPanel, LinearLayout.LayoutParams(px(154), WindowManager.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8) })
        runCatching { manager.addView(container, lp) }
        root = container
        statusPill = pill
        orbView = orb
        panel = quickPanel
        applyStyle()
    }

    override fun onDestroy() {
        isRunning = false
        root?.let { runCatching { wm?.removeView(it) } }
        root = null
        statusPill = null
        orbView = null
        panel = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "aura_orb"
        const val NOTIF_ID = 4201
        const val ACTION_STOP = "com.aura.assistant.ACTION_STOP_ORB"
        const val EXTRA_ACCENT = "accent"
        const val EXTRA_STYLE = "orb_style"
        const val EXTRA_STATUS = "status_text"
        @Volatile var currentAccentHex = "#22d3ee"
        @Volatile var currentOrbStyle = "neural"
        @Volatile var currentStatusText = ""
        @Volatile var isRunning = false

        fun start(context: Context, accentHex: String? = null, orbStyle: String? = null, status: String? = null) {
            if (!Settings.canDrawOverlays(context)) return
            val i = Intent(context, FloatingOrbService::class.java)
            if (!accentHex.isNullOrBlank()) i.putExtra(EXTRA_ACCENT, accentHex)
            if (orbStyle == "neural" || orbStyle == "classic") i.putExtra(EXTRA_STYLE, orbStyle)
            if (status != null) i.putExtra(EXTRA_STATUS, status)
            context.startForegroundService(i)
        }

        fun updateAccent(context: Context, accentHex: String) {
            if (!Regex("^#[0-9a-fA-F]{6}$").matches(accentHex)) return
            currentAccentHex = accentHex
            if (isRunning) {
                context.startForegroundService(Intent(context, FloatingOrbService::class.java).putExtra(EXTRA_ACCENT, accentHex))
            }
        }

        fun updateAppearance(context: Context, accentHex: String?, orbStyle: String?) {
            if (!accentHex.isNullOrBlank() && Regex("^#[0-9a-fA-F]{6}$").matches(accentHex)) currentAccentHex = accentHex
            if (orbStyle == "neural" || orbStyle == "classic") currentOrbStyle = orbStyle
            if (isRunning) start(context, currentAccentHex, currentOrbStyle)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOrbService::class.java))
        }
    }
}
