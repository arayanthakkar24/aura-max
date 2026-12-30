package com.aura.assistant.overlay

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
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
import com.aura.assistant.MainActivity
import com.aura.assistant.R
import com.aura.assistant.automation.PilotService
import com.aura.assistant.core.AuraIdentity
import kotlin.math.abs

/**
 * Floating draggable electric-blue Aura orb overlay (`SYSTEM_ALERT_WINDOW`).
 * Works independently without requiring Accessibility permission.
 */
class FloatingOrbService : Service() {
    private var wm: WindowManager? = null
    private var root: LinearLayout? = null
    private var panel: LinearLayout? = null
    private var expanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP || !Settings.canDrawOverlays(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel()
        val notif = buildNotification()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notif)
        }
        if (root == null) showOrb()
        isRunning = true
        return START_STICKY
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

        val orb = TextView(this).apply {
            text = "A"
            textSize = 19f
            setTextColor(Color.parseColor("#E6F8FF"))
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E60B2444"))
                setStroke(px(2), Color.parseColor("#00E5FF"))
            }
            elevation = 10 * d
        }

        val quickPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(px(12), px(10), px(12), px(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F0081426"))
                cornerRadius = 16 * d
                setStroke(px(1), Color.parseColor("#8829A9FF"))
            }
        }

        fun addAction(label: String, onClick: () -> Unit) {
            quickPanel.addView(
                TextView(this).apply {
                    text = label
                    textSize = 13f
                    setTextColor(Color.parseColor("#E2F4FF"))
                    setPadding(px(8), px(8), px(8), px(8))
                    setOnClickListener {
                        expanded = false
                        quickPanel.visibility = View.GONE
                        onClick()
                    }
                },
            )
        }

        addAction("Voice Activate") { openMain(ACTION_OPEN_VOICE) }
        addAction("Open Chat") { openMain(null) }
        addAction("Show Numbers") { PilotService.on?.toggleShowNumbers() }
        addAction("Background Tasks") { openMain(ACTION_OPEN_TASKS) }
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

        var startX = 0
        var startY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        orb.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    startX = lp.x
                    startY = lp.y
                    touchX = e.rawX
                    touchY = e.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (touchX - e.rawX).toInt()
                    val dy = (e.rawY - touchY).toInt()
                    if (abs(dx) > px(6) || abs(dy) > px(6)) moved = true
                    lp.x = (startX + dx).coerceAtLeast(0)
                    lp.y = (startY + dy).coerceIn(px(40), resources.displayMetrics.heightPixels - px(120))
                    manager.updateViewLayout(container, lp)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        expanded = !expanded
                        quickPanel.visibility = if (expanded) View.VISIBLE else View.GONE
                    }
                    true
                }
                else -> false
            }
        }

        container.addView(orb, LinearLayout.LayoutParams(px(52), px(52)))
        container.addView(
            quickPanel,
            LinearLayout.LayoutParams(px(164), WindowManager.LayoutParams.WRAP_CONTENT).apply { topMargin = px(8) },
        )

        runCatching { manager.addView(container, lp) }
        root = container
        panel = quickPanel
    }

    private fun openMain(extraAction: String?) {
        val intent = Intent(this, MainActivity::class.java).apply {
            if (extraAction != null) action = extraAction
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(intent)
    }

    private fun ensureChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_orb), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun buildNotification(): Notification {
        val stop = PendingIntent.getService(
            this, 2, Intent(this, FloatingOrbService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aura_tile)
            .setContentTitle("${AuraIdentity.NAME} Orb active")
            .setContentText("Tap orb for quick actions or tap Hide.")
            .setOngoing(true)
            .addAction(0, "Hide", stop)
            .build()
    }

    override fun onDestroy() {
        isRunning = false
        root?.let { runCatching { wm?.removeView(it) } }
        root = null
        panel = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "aura_orb"
        const val NOTIF_ID = 4101
        const val ACTION_STOP = "com.aura.assistant.ACTION_STOP_ORB"
        const val ACTION_OPEN_VOICE = "com.aura.assistant.ACTION_OPEN_VOICE"
        const val ACTION_OPEN_TASKS = "com.aura.assistant.ACTION_OPEN_TASKS"
        @Volatile var isRunning: Boolean = false

        fun start(context: Context) {
            if (!Settings.canDrawOverlays(context)) return
            context.startForegroundService(Intent(context, FloatingOrbService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FloatingOrbService::class.java))
        }
    }
}
