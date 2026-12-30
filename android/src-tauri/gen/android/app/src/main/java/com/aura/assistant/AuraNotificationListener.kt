package com.aura.assistant

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import java.util.concurrent.CopyOnWriteArrayList

data class CapturedNotification(
    val key: String,
    val app: String,
    val title: String,
    val text: String,
    val important: Boolean,
    val timeMs: Long,
)

class AuraNotificationListener : NotificationListenerService() {
    override fun onListenerConnected() {
        isConnected = true
    }

    override fun onListenerDisconnected() {
        isConnected = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName || sbn.isOngoing) return
        val extras = sbn.notification.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        if (title.isEmpty() && text.isEmpty()) return
        val app = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)
        val safeText = PilotRules.redact(text)
        val important = listOf("whatsapp", "telegram", "messages", "gmail", "outlook", "calendar", "dialer")
            .any { sbn.packageName.lowercase().contains(it) }
        recent.removeAll { it.key == sbn.key }
        recent.add(0, CapturedNotification(sbn.key, app, title, safeText, important, sbn.postTime))
        while (recent.size > 40) recent.removeAt(recent.lastIndex)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        recent.removeAll { it.key == sbn.key }
    }

    companion object {
        @Volatile var isConnected = false
        val recent = CopyOnWriteArrayList<CapturedNotification>()

        fun summarize(): String {
            if (recent.isEmpty()) return "No notifications captured yet."
            val top = recent.sortedByDescending { it.important }.take(5)
            return "${recent.size} notification(s):\n" + top.joinToString("\n") {
                "- ${it.app}: ${it.title}${if (it.text.isNotBlank()) " — ${it.text.take(80)}" else ""}"
            }
        }
    }
}
