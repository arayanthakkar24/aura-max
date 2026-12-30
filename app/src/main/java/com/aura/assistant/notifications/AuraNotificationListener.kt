package com.aura.assistant.notifications

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.aura.assistant.core.SecretRedactor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class NotificationItem(
    val key: String,
    val pkg: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestampMs: Long,
    val important: Boolean,
)

/**
 * Notification Intelligence listener: reads, scrubs secrets (OTPs/codes), filters important items,
 * and produces clean summaries. Reply sending always requires explicit user confirmation.
 */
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

        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrDefault(sbn.packageName)

        val safeText = SecretRedactor.redact(text)
        val important = isImportant(sbn.packageName, sbn.notification.priority, title, text)
        val item = NotificationItem(
            key = sbn.key,
            pkg = sbn.packageName,
            appName = appName,
            title = title,
            text = safeText,
            timestampMs = sbn.postTime,
            important = important,
        )
        val current = _items.value.filterNot { it.key == item.key }
        _items.value = (listOf(item) + current).take(50)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        sbn ?: return
        _items.value = _items.value.filterNot { it.key == sbn.key }
    }

    private fun isImportant(pkg: String, priority: Int, title: String, text: String): Boolean {
        if (priority >= Notification.PRIORITY_HIGH) return true
        val lowerPkg = pkg.lowercase()
        val comms = listOf("whatsapp", "telegram", "messages", "mms", "dialer", "phone", "gmail", "outlook", "calendar")
        if (comms.any { lowerPkg.contains(it) }) return true
        return Regex("""(?i)\b(urgent|important|meeting|call|reminder|deadline)\b""").containsMatchIn("$title $text")
    }

    companion object {
        @Volatile var isConnected: Boolean = false
        private val _items = MutableStateFlow<List<NotificationItem>>(emptyList())
        val items: StateFlow<List<NotificationItem>> = _items.asStateFlow()

        fun summarize(list: List<NotificationItem> = _items.value): String {
            if (list.isEmpty()) return "No unread notifications captured yet."
            val important = list.filter { it.important }
            val top = (if (important.isNotEmpty()) important else list).take(5)
            return buildString {
                append("${list.size} notification(s) (${important.size} important):\n")
                for (n in top) {
                    append("- ${n.appName}: ${n.title}${if (n.text.isNotBlank()) " — ${n.text.take(80)}" else ""}\n")
                }
            }.trim()
        }

        fun clearCaptured() {
            _items.value = emptyList()
        }
    }
}
