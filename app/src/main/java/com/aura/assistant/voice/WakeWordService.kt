package com.aura.assistant.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import com.aura.assistant.MainActivity
import com.aura.assistant.R
import com.aura.assistant.core.AuraIdentity

/**
 * Opt-in foreground microphone service listening for "Hey Aura".
 *
 * Honest platform notice:
 * - Android does NOT allow third-party apps to run low-power DSP hotword detection when killed.
 * - Requires an active, visible foreground notification and user microphone permission.
 * - OEM battery optimizers may still pause background listening.
 * - Disabled by default until the user explicitly enables it in Settings.
 */
class WakeWordService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    @Volatile private var running = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel()
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 30) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        if (!running) {
            running = true
            isRunning = true
            main.post { listenLoop() }
        }
        return START_STICKY
    }

    private fun listenLoop() {
        if (!running || !SpeechRecognizer.isRecognitionAvailable(this)) return
        val r = recognizer ?: SpeechRecognizer.createSpeechRecognizer(this).also { recognizer = it }
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(error: Int) {
                if (running) main.postDelayed({ listenLoop() }, 1200)
            }
            override fun onResults(results: Bundle?) {
                val lines = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val hit = lines.any { matchesWakePhrase(it) }
                if (hit) {
                    launchAuraVoice()
                    main.postDelayed({ if (running) listenLoop() }, 4000)
                } else if (running) {
                    main.postDelayed({ listenLoop() }, 600)
                }
            }
            override fun onPartialResults(partialResults: Bundle?) {
                val lines = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                if (lines.any { matchesWakePhrase(it) }) {
                    r.cancel()
                    launchAuraVoice()
                    main.postDelayed({ if (running) listenLoop() }, 4000)
                }
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
        })
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { r.startListening(intent) }
    }

    private fun launchAuraVoice() {
        val open = Intent(this, MainActivity::class.java).apply {
            action = ACTION_WAKE_TRIGGER
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        startActivity(open)
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(R.string.channel_wake), NotificationManager.IMPORTANCE_LOW),
        )
    }

    private fun buildNotification(): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(
            this, 1, Intent(this, WakeWordService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_aura_tile)
            .setContentTitle("${AuraIdentity.NAME} listening for \"${AuraIdentity.WAKE_PHRASE}\"")
            .setContentText("Microphone active (opt-in). Tap Stop to pause.")
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    override fun onDestroy() {
        running = false
        isRunning = false
        recognizer?.destroy()
        recognizer = null
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "aura_wake"
        const val NOTIF_ID = 4102
        const val ACTION_STOP = "com.aura.assistant.ACTION_STOP_WAKE"
        const val ACTION_WAKE_TRIGGER = "com.aura.assistant.ACTION_WAKE_TRIGGER"
        @Volatile var isRunning: Boolean = false

        fun matchesWakePhrase(text: String): Boolean {
            val n = text.lowercase().replace(Regex("""[^\p{L}\s]"""), " ").replace(Regex("""\s+"""), " ").trim()
            return n.contains("hey aura") || n.contains("ok aura") || n.contains("hi aura") || n == "aura"
        }

        fun start(context: Context) {
            val i = Intent(context, WakeWordService::class.java)
            context.startForegroundService(i)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, WakeWordService::class.java))
        }
    }
}
