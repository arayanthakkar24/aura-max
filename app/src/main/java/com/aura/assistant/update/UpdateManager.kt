package com.aura.assistant.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

data class UpdateRelease(
    val tagName: String,
    val versionName: String,
    val apkUrl: String,
    val sha256Hex: String?,
    val notes: String,
)

/**
 * Pure Kotlin update validation helpers (tested on JVM).
 */
object UpdateRules {
    const val MAX_APK_BYTES = 200_000_000L

    fun isNewerSemver(current: String, candidate: String): Boolean {
        val c = parseParts(current)
        val n = parseParts(candidate)
        for (i in 0 until maxOf(c.size, n.size)) {
            val a = c.getOrElse(i) { 0 }
            val b = n.getOrElse(i) { 0 }
            if (b != a) return b > a
        }
        return false
    }

    private fun parseParts(v: String): List<Int> =
        v.trim().removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }

    fun isTrustedDownloadUrl(url: String, repoSlug: String): Boolean {
        return try {
            val uri = URI(url)
            uri.scheme.equals("https", true) &&
                uri.host.equals("github.com", true) &&
                uri.path.startsWith("/$repoSlug/releases/download/") &&
                uri.path.endsWith(".apk")
        } catch (_: Exception) {
            false
        }
    }

    fun isValidSha256(hex: String?): Boolean =
        hex != null && Regex("^[0-9a-fA-F]{64}$").matches(hex.trim())
}

/**
 * GitHub Releases in-place APK updater for `com.aura.assistant`.
 * Security guarantees:
 * - Checks only HTTPS GitHub Releases API for the configured repo.
 * - Rejects untrusted download URLs and APKs exceeding size cap.
 * - Verifies SHA-256 digest when published alongside the release (e.g. `*.apk.sha256`).
 * - Verifies package ID matches `com.aura.assistant`, `versionCode` is strictly newer,
 *   and signing certificate matches the installed app before launching Android's installer.
 */
class UpdateManager(private val context: Context) {
    private val updateFile: File get() = File(File(context.cacheDir, "update").apply { mkdirs() }, "aura-update.apk")

    suspend fun checkLatest(repoSlug: String, currentVersion: String): Result<UpdateRelease?> = withContext(Dispatchers.IO) {
        runCatching {
            val apiUrl = "https://api.github.com/repos/$repoSlug/releases/latest"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Aura-Android/$currentVersion")
            }
            try {
                if (conn.responseCode == 404) return@runCatching null // no releases published yet
                if (conn.responseCode !in 200..299) throw IOException("GitHub API HTTP ${conn.responseCode}")
                val json = JSONObject(conn.inputStream.bufferedReader().readText())
                val tag = json.optString("tag_name").trim()
                val version = tag.removePrefix("v")
                if (!UpdateRules.isNewerSemver(currentVersion, version)) return@runCatching null

                val assets = json.optJSONArray("assets") ?: return@runCatching null
                var apkUrl = ""
                var shaUrl = ""
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    val name = a.optString("name")
                    val url = a.optString("browser_download_url")
                    if (name.endsWith(".apk") && apkUrl.isEmpty()) apkUrl = url
                    if (name.endsWith(".sha256") && shaUrl.isEmpty()) shaUrl = url
                }
                if (apkUrl.isEmpty() || !UpdateRules.isTrustedDownloadUrl(apkUrl, repoSlug)) {
                    throw SecurityException("Release asset URL is missing or untrusted.")
                }
                val sha = if (shaUrl.startsWith("https://github.com/$repoSlug/releases/download/")) {
                    runCatching { fetchText(shaUrl).trim().split(Regex("\\s+")).firstOrNull() }.getOrNull()
                } else {
                    null
                }
                UpdateRelease(
                    tagName = tag,
                    versionName = version,
                    apkUrl = apkUrl,
                    sha256Hex = sha?.takeIf { UpdateRules.isValidSha256(it) },
                    notes = json.optString("body").take(800),
                )
            } finally {
                conn.disconnect()
            }
        }
    }

    suspend fun downloadAndVerify(release: UpdateRelease, repoSlug: String): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            if (!UpdateRules.isTrustedDownloadUrl(release.apkUrl, repoSlug)) {
                throw SecurityException("Refused untrusted APK download URL.")
            }
            val temp = File(updateFile.parentFile, "aura-update.part")
            val digest = MessageDigest.getInstance("SHA-256")
            var total = 0L
            val conn = (URL(release.apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 10_000
                readTimeout = 30_000
            }
            try {
                if (conn.responseCode !in 200..299) throw IOException("Download failed: HTTP ${conn.responseCode}")
                conn.inputStream.use { input ->
                    temp.outputStream().use { output ->
                        val buf = ByteArray(16_384)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            total += n
                            if (total > UpdateRules.MAX_APK_BYTES) throw IOException("APK exceeds maximum allowed size.")
                            digest.update(buf, 0, n)
                            output.write(buf, 0, n)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            val actualSha = digest.digest().joinToString("") { "%02x".format(it) }
            if (release.sha256Hex != null && !actualSha.equals(release.sha256Hex, ignoreCase = true)) {
                temp.delete()
                throw SecurityException("APK SHA-256 checksum mismatch. Update aborted.")
            }

            verifyApkIdentityAndSignature(temp)
            if (!temp.renameTo(updateFile)) {
                temp.copyTo(updateFile, overwrite = true)
                temp.delete()
            }
            updateFile
        }
    }

    @Suppress("DEPRECATION")
    private fun verifyApkIdentityAndSignature(apk: File) {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val candidate = pm.getPackageArchiveInfo(apk.path, flags)
            ?: throw SecurityException("Downloaded file is not a valid APK.")
        val current = pm.getPackageInfo(context.packageName, flags)
        if (candidate.packageName != current.packageName) {
            apk.delete()
            throw SecurityException("APK package ID does not match ${current.packageName}.")
        }
        if (PackageInfoCompat.getLongVersionCode(candidate) <= PackageInfoCompat.getLongVersionCode(current)) {
            apk.delete()
            throw SecurityException("APK versionCode is not newer than installed version.")
        }
        val currentSigs = signingCertDigests(current)
        val candidateSigs = signingCertDigests(candidate)
        if (currentSigs.isEmpty() || currentSigs != candidateSigs) {
            apk.delete()
            throw SecurityException("APK signing certificate does not match installed Aura app.")
        }
    }

    @Suppress("DEPRECATION")
    private fun signingCertDigests(info: android.content.pm.PackageInfo): Set<String> {
        val sigs = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        } ?: return emptySet()
        return sigs.map { sig ->
            MessageDigest.getInstance("SHA-256").digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
        }.toSet()
    }

    fun launchInstaller(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    private fun fetchText(url: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 8_000
        }
        return try {
            c.inputStream.bufferedReader().readText()
        } finally {
            c.disconnect()
        }
    }
}
