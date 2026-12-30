package com.aura.assistant.automation

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.MediaStore

/**
 * Safe Android intent utilities: SMS drafts, WhatsApp navigation, and MediaStore file/photo search.
 * Always drafts or asks confirmation before sending messages or placing calls.
 */
object IntentTools {
    fun draftSms(context: Context, number: String, body: String): String {
        val clean = number.filter { it.isDigit() || it == '+' }
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${Uri.encode(clean)}")).apply {
            putExtra("sms_body", body)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            "Opened SMS draft${if (clean.isNotBlank()) " for $clean" else ""}. Review and press Send."
        }.getOrElse { "No SMS app available." }
    }

    fun openWhatsAppMessage(context: Context, phoneWithCountryCode: String, text: String): String {
        val digits = phoneWithCountryCode.filter { it.isDigit() }
        val url = "https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(text)}"
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            "Opened WhatsApp draft. Review and tap Send."
        }.getOrElse { "WhatsApp is not installed or could not be opened." }
    }

    fun searchMedia(context: Context, query: String, limit: Int = 10): List<String> {
        val results = mutableListOf<String>()
        val uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        val projection = arrayOf(MediaStore.Images.Media.DISPLAY_NAME, MediaStore.Images.Media.DATE_MODIFIED)
        val selection = if (query.isNotBlank()) "${MediaStore.Images.Media.DISPLAY_NAME} LIKE ?" else null
        val args = if (query.isNotBlank()) arrayOf("%${query.trim()}%") else null
        runCatching {
            context.contentResolver.query(
                uri, projection, selection, args, "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val nameIdx = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                while (c.moveToNext() && results.size < limit) {
                    results.add(c.getString(nameIdx))
                }
            }
        }
        return results
    }
}
