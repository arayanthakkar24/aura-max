package com.aura.assistant

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Channel
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSArray
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import java.io.File
import java.io.IOException
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.concurrent.Executors

@InvokeArg
class UpdateArgs {
    var url: String = ""
    var sha256: String = ""
    var mb: Long = 0
    lateinit var onData: Channel
}

/**
 * Ultron's own updates (frontend/src/lib/update.ts finds them): downloads the app from this project's
 * releases on GitHub, and hands it to Android's installer, which asks you. Android itself refuses an
 * update that isn't signed with the key of the app you have.
 */
@TauriPlugin
class UpdatePlugin(private val activity: Activity) : Plugin(activity) {
    private val work = Executors.newSingleThreadExecutor()
    private val downloads = activity.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val file get() = File(activity.cacheDir, "update/Aura.apk") // private: no other app can change it

    /** The version you have, the kinds of phone chip it runs on, and the version waiting to be installed. */
    @Command
    fun state(invoke: Invoke) {
        val mine = activity.packageManager.getPackageInfo(activity.packageName, 0)
        val waiting = newer(file, mine)
        if (waiting == null) file.delete() // installed already, or half a file
        invoke.resolve(JSObject().apply {
            put("version", mine.versionName)
            put("abis", JSArray().apply { Build.SUPPORTED_ABIS.forEach { put(it) } })
            put("ready", waiting?.versionName ?: "")
        })
    }

    @Command
    fun get(invoke: Invoke) {
        invoke.reject("Updates are disabled in this build.")
    }

    private class PhoneFull : IOException()

    /**
     * Android's own DownloadManager fetches it: since Android 15 an app you leave loses its internet after
     * a few seconds. It goes on when Ultron is closed too, and "Install now" picks it up again.
     */
    private fun fetch(url: String, mb: Long, onPercent: (Int) -> Unit): Long {
        var id = -1L
        downloads.query(DownloadManager.Query()).use { q -> // only Ultron's own; the AI model is one of them
            while (q.moveToNext()) {
                val from = q.getString(q.getColumnIndexOrThrow(DownloadManager.COLUMN_URI))
                val status = q.num(DownloadManager.COLUMN_STATUS).toInt()
                val good = status != DownloadManager.STATUS_FAILED && status != DownloadManager.STATUS_PAUSED
                if (from == url && good && id < 0) id = q.num(DownloadManager.COLUMN_ID)
                else if (UpdateRules.ours(from)) downloads.remove(q.num(DownloadManager.COLUMN_ID))
            }
        }
        if (id < 0) {
            // Room for the download, our checked copy and the installed app.
            if (activity.cacheDir.usableSpace < mb * 3_000_000) throw PhoneFull()
            id = downloads.enqueue(
                DownloadManager.Request(Uri.parse(url)).setTitle("Aura update").setDestinationInExternalFilesDir(activity, null, "update.apk"),
            )
        }
        var last = -1L
        var still = 0L // milliseconds without a new byte. One look counts 2 s at most: Android may pause Ultron in between
        var looked = SystemClock.elapsedRealtime()
        while (true) {
            downloads.query(DownloadManager.Query().setFilterById(id)).use { q ->
                if (!q.moveToFirst()) throw IOException("cancelled")
                val done = q.num(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)
                val size = q.num(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                val status = q.num(DownloadManager.COLUMN_STATUS).toInt()
                val full = status == DownloadManager.STATUS_FAILED && q.num(DownloadManager.COLUMN_REASON).toInt() == DownloadManager.ERROR_INSUFFICIENT_SPACE
                if (full) { downloads.remove(id); throw PhoneFull() }
                if (status == DownloadManager.STATUS_FAILED || maxOf(size, done) > UpdateRules.MAX) { downloads.remove(id); throw IOException("failed") }
                if (size > 0 && done != last) onPercent((done * 100 / size).toInt())
                if (status == DownloadManager.STATUS_SUCCESSFUL) return id
                val now = SystemClock.elapsedRealtime()
                still = if (done != last) 0 else still + minOf(now - looked, 2000)
                looked = now
                last = done
            }
            if (still > 25_000) throw IOException("no internet")
            Thread.sleep(500)
        }
    }

    private fun Cursor.num(column: String) = getLong(getColumnIndexOrThrow(column))

    /** Auto-updater disabled in this build. */
    @Command
    fun install(invoke: Invoke) {
        invoke.reject("Updates are disabled in this build.")
    }

    /** The app in that file, if it is a newer Ultron. */
    private fun newer(apk: File, mine: PackageInfo): PackageInfo? =
        (if (apk.exists()) activity.packageManager.getPackageArchiveInfo(apk.path, 0) else null)
            ?.takeIf { it.packageName == mine.packageName && PackageInfoCompat.getLongVersionCode(it) > PackageInfoCompat.getLongVersionCode(mine) }
}

object UpdateRules {
    const val MAX = 300_000_000L
    const val REPO = "arayanthakkar24/aura-max"

    fun ours(url: String) = url.startsWith("https://github.com/$REPO/releases/download/")

    fun allowed(url: String, sha256: String) =
        ours(url) && url.endsWith(".apk") && Regex("^[0-9a-fA-F]{64}$").matches(sha256)
}
