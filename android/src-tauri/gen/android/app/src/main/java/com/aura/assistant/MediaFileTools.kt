package com.aura.assistant

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import java.io.File

/**
 * Zero-Permission Media, File & Clipboard Tools (D15).
 * Adapted from DeepX Jarvis by Dipeshkrydv (MediaAndFileHub.kt & FileOpsHub.kt).
 * Uses Android's built-in system picker / Download intents — no MANAGE_EXTERNAL_STORAGE needed.
 */
object MediaFileTools {
    fun openDocumentPicker(context: Context, mimeType: String = "*/*"): Pair<Boolean, String> =
        runCatching {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = mimeType.ifBlank { "*/*" }
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Opened file picker."
        }.getOrElse { false to "Couldn't open file picker." }

    fun openPhotoPicker(context: Context): Pair<Boolean, String> = openDocumentPicker(context, "image/*")

    fun openDownloads(context: Context): Pair<Boolean, String> =
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(Uri.parse("content://com.android.externalstorage.documents/document/primary%3ADownload"), DocumentsContract.Document.MIME_TYPE_DIR)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true to "Opened Downloads."
        }.getOrElse {
            openDocumentPicker(context, "*/*")
        }

    fun copySafe(context: Context, text: String): Pair<Boolean, String> {
        val safe = SafetyGuard.redactSecrets(text)
        if (safe.isBlank()) return false to "Nothing to copy."
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return false to "Clipboard unavailable."
        cm.setPrimaryClip(ClipData.newPlainText("Aura", safe))
        return true to "Copied to clipboard."
    }

    fun readClipboardRedacted(context: Context): String {
        val cm = context.getSystemService(ClipboardManager::class.java) ?: return ""
        val raw = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        return SafetyGuard.redactSecrets(raw.take(600))
    }

    fun appFilesSummary(context: Context): String {
        val files = context.filesDir.listFiles().orEmpty()
        val totalKb = files.sumOf { if (it.isFile) it.length() else 0L } / 1024L
        return "${files.size} app file(s), $totalKb KB used."
    }
}
