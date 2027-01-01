package com.aura.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * WhatsApp / Social Chat Draft Helper (D10).
 * Adapted from DeepX Jarvis by Dipeshkrydv (ContactsAndCommsHub.kt, WhatsAppGroup.kt).
 *
 * Strict rule: ALWAYS opens a pre-filled draft for the user to review.
 * Aura NEVER auto-sends a message without explicit user confirmation.
 */
object SocialChatHelper {
    private val PACKAGE_MAP = mapOf(
        "whatsapp" to "com.whatsapp",
        "whatsapp_business" to "com.whatsapp.w4b",
        "telegram" to "org.telegram.messenger",
        "instagram" to "com.instagram.android",
    )

    fun openWhatsAppDraft(context: Context, phoneDigits: String, message: String): Pair<Boolean, String> {
        val cleanPhone = phoneDigits.filter { it.isDigit() }
        val encoded = Uri.encode(SafetyGuard.redactSecrets(message.trim()))
        val url = if (cleanPhone.length in 7..15) {
            "https://wa.me/$cleanPhone?text=$encoded"
        } else {
            "https://api.whatsapp.com/send?text=$encoded"
        }
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true to "Opened WhatsApp draft. Review and tap Send yourself."
        }.getOrElse { false to "WhatsApp isn't installed or couldn't open." }
    }

    fun openShareDraft(context: Context, app: String, text: String): Pair<Boolean, String> {
        val safeText = SafetyGuard.redactSecrets(text.trim())
        if (safeText.isEmpty()) return false to "Message text is empty."
        val pkg = PACKAGE_MAP[app.lowercase()]
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, safeText)
            if (pkg != null) setPackage(pkg)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true to "Opened $app draft. Review and confirm Send yourself."
        }.getOrElse {
            runCatching {
                context.startActivity(Intent.createChooser(intent.apply { setPackage(null) }, "Share draft").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true to "Opened share sheet. Review and confirm Send yourself."
            }.getOrElse { false to "Couldn't open $app." }
        }
    }
}
