package com.aura.assistant

import android.app.Activity
import android.app.ActivityManager
import android.content.ContentValues
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import app.tauri.annotation.Command
import app.tauri.annotation.InvokeArg
import app.tauri.annotation.TauriPlugin
import app.tauri.plugin.Channel
import app.tauri.plugin.Invoke
import app.tauri.plugin.JSObject
import app.tauri.plugin.Plugin
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import java.security.MessageDigest
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.runBlocking

@InvokeArg
class SaveQrArgs {
    var png: String = "" // base64
}

@InvokeArg
class CloudArgs {
    var url: String = ""
    var key: String = ""
    var body: String = ""
    lateinit var onData: Channel
}

@InvokeArg
class Turn {
    var role: String = ""
    var text: String = ""
}

@InvokeArg
class GemmaArgs {
    var system: String = ""
    var turns: Array<Turn> = emptyArray()
    var ask: String = ""
    var image: String = "" // base64 JPEG
    lateinit var onData: Channel
}

@InvokeArg
class OpenArgs {
    var page: String = ""
}

@InvokeArg
class GemmaGetArgs {
    var allowMetered: Boolean = false
    var modelId: String = "gemma-4-e2b"
}

@InvokeArg
class ModelIdArgs {
    var modelId: String = "gemma-4-e2b"
}

@InvokeArg
class VaultArgs {
    var data: String = ""
}

/**
 * Ultron's brain on the phone, without the PC.
 * cloud: a chat request to an AI service that refuses calls from web pages (no CORS),
 *   only the ones listed in CLOUDS. Answers line by line.
 * gemma: Google's Gemma, running on this phone (LiteRT-LM). Nothing leaves the phone.
 * gemmawarm: loads it before you ask, so the first answer comes sooner.
 * gemmaget / gemmastatus / gemmadelete: its one-time download, by Android's own
 *   DownloadManager (goes on in the background, resumes), checked before use.
 * open / paste: the key pages in the browser, and the key you copied there.
 */
@TauriPlugin
class BrainPlugin(private val activity: Activity) : Plugin(activity) {
    private val work = Executors.newCachedThreadPool()
    @Volatile private var stopNow: () -> Unit = {}

    private fun text(channel: Channel, text: String) = channel.send(JSObject().apply { put("text", text) })
    /** Sent through the channel, not as the command's result: that one may overtake the last words. */
    private fun end(channel: Channel) = channel.send(JSObject().apply { put("end", true) })

    // ---------------------------------------------------------------- cloud
    @Command
    fun cloud(invoke: Invoke) {
        val args = invoke.parseArgs(CloudArgs::class.java)
        val uri = Uri.parse(args.url)
        if (uri.scheme != "https" || uri.authority !in CLOUDS || uri.path?.endsWith("/chat/completions") != true)
            return invoke.reject("Not an AI service Aura knows")
        work.execute {
            var c: HttpURLConnection? = null
            try {
                c = URL(args.url).openConnection() as HttpURLConnection
                val conn = c
                stopNow = { work.execute { conn.disconnect() } }
                conn.instanceFollowRedirects = false // the key goes nowhere else
                conn.connectTimeout = 10_000
                conn.readTimeout = 30_000
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Authorization", "Bearer ${args.key}")
                conn.outputStream.use { it.write(args.body.toByteArray()) }
                if (conn.responseCode != 200) return@execute invoke.reject("${conn.responseCode}")
                conn.inputStream.bufferedReader().forEachLine { if (it.isNotEmpty()) text(args.onData, it) }
                end(args.onData)
                invoke.resolve()
            } catch (e: Exception) {
                invoke.reject(e.javaClass.simpleName) // never the message: it may hold the address
            } finally {
                c?.disconnect()
            }
        }
    }

    @Command
    fun aistop(invoke: Invoke) {
        stopNow()
        invoke.resolve()
    }

    // ---------------------------------------------------------------- offline models (Gemma + Qwen LiteRT-LM)
    private data class OfflineModelSpec(
        val id: String,
        val family: String,
        val displayName: String,
        val description: String,
        val fileName: String,
        val url: String,
        val sizeBytes: Long,
        val sizeLabel: String,
        val minRamGb: Int,
        val supportsVision: Boolean,
        val sha256: String? = null,
    )

    private val prefs = activity.getSharedPreferences("gemma", Context.MODE_PRIVATE)
    private val legacyGemmaFile get() = File(activity.getExternalFilesDir(null), "gemma.litertlm")
    private fun modelDir(id: String) = File(File(activity.getExternalFilesDir(null), "models"), id).apply { mkdirs() }
    private fun modelFile(spec: OfflineModelSpec): File {
        val f = File(modelDir(spec.id), spec.fileName)
        if (!f.exists() && spec.id == "gemma-4-e2b" && legacyGemmaFile.exists()) return legacyGemmaFile
        return f
    }
    private fun partFile(spec: OfflineModelSpec) = File(modelDir(spec.id), "${spec.fileName}.part")
    private fun activeSpec(): OfflineModelSpec {
        val saved = prefs.getString(ACTIVE_MODEL, null)
        OFFLINE_MODELS.firstOrNull { it.id == saved }?.let { return it }
        OFFLINE_MODELS.firstOrNull { modelFile(it).exists() }?.let { return it }
        return OFFLINE_MODELS.first()
    }
    private fun specFor(id: String?): OfflineModelSpec =
        OFFLINE_MODELS.firstOrNull { it.id == id } ?: activeSpec()

    private val lock = Any()
    private val dlLock = Any()
    private var engine: Engine? = null
    private var engineModelId: String? = null
    private var onGpu = false
    @Volatile private var activeDlModelId: String? = null
    @Volatile private var checkingModelId: String? = null
    @Volatile private var dlCancel = false
    @Volatile private var dlPause = false
    @Volatile private var activeDlConn: HttpURLConnection? = null
    private val dlStates = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val dlBytesMap = java.util.concurrent.ConcurrentHashMap<String, Long>()
    private val dlErrors = java.util.concurrent.ConcurrentHashMap<String, String>()

    private fun isMeteredNetwork(): Boolean {
        val cm = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private fun hasNetwork(): Boolean {
        val cm = activity.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /**
     * The graphics chip is faster, but a bad driver can crash the whole app. Each risky step
     * counts a strike first and clears it when it ends well; after two in a row (crashes, not
     * just you closing the app once) the processor does the work.
     */
    private fun strike() = prefs.edit().putInt(GPU_STRIKES, prefs.getInt(GPU_STRIKES, 0) + 1).commit()
    private fun clearStrikes() { if (prefs.getInt(GPU_STRIKES, 0) != 0) prefs.edit().putInt(GPU_STRIKES, 0).apply() }

    private fun engine(): Engine {
        val spec = activeSpec()
        val f = modelFile(spec)
        if (engine != null && engineModelId == spec.id) return engine!!
        engine?.close()
        engine = null
        engineModelId = null
        fun start(b: Backend) = Engine(
            EngineConfig(
                f.path,
                b,
                visionBackend = if (spec.supportsVision) b else null,
                maxNumTokens = 4096,
                cacheDir = activity.cacheDir.path,
            ),
        ).also { it.initialize() }
        if (prefs.getInt(GPU_STRIKES, 0) < 2) {
            strike()
            try {
                return start(Backend.GPU()).also { engine = it; engineModelId = spec.id; onGpu = true; clearStrikes() }
            } catch (_: Throwable) { noGpu() }
        }
        return start(Backend.CPU()).also { engine = it; engineModelId = spec.id; onGpu = false }
    }

    private fun noGpu() = prefs.edit().putInt(GPU_STRIKES, 2).commit()

    @Command
    fun gemmawarm(invoke: Invoke) {
        val spec = activeSpec()
        if (modelFile(spec).exists()) work.execute {
            try { synchronized(lock) { engine() } } catch (e: Throwable) { Log.w("AuraModel", "Warm ${spec.id}", e) }
        }
        invoke.resolve()
    }

    @Command
    fun gemma(invoke: Invoke) {
        val args = invoke.parseArgs(GemmaArgs::class.java)
        val spec = activeSpec()
        if (!modelFile(spec).exists()) return invoke.reject("No offline model downloaded yet.")
        work.execute {
            var stopped = false
            var spoke = false
            stopNow = { stopped = true }
            try {
                fun reply() = synchronized(lock) {
                    val chat = ConversationConfig(
                        systemInstruction = Contents.of(args.system),
                        initialMessages = args.turns.map { if (it.role == "assistant") Message.model(it.text) else Message.user(it.text) },
                        samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = 0.6),
                    )
                    engine().createConversation(chat).use { c ->
                        stopNow = { stopped = true; c.cancelProcess() }
                        if (stopped) throw InterruptedException()
                        val ask = buildList {
                            if (spec.supportsVision && args.image.isNotEmpty()) add(Content.ImageBytes(Base64.decode(args.image, Base64.DEFAULT)))
                            add(Content.Text(args.ask))
                        }
                        if (onGpu) strike()
                        runBlocking {
                            c.sendMessageAsync(Contents.of(ask)).collect {
                                if (!spoke && onGpu) clearStrikes()
                                spoke = true
                                text(args.onData, it.toString())
                            }
                        }
                        stopNow = {}
                    }
                }
                try {
                    reply()
                } catch (e: Throwable) {
                    if (stopped || spoke || !onGpu) throw e
                    Log.w("AuraModel", "${spec.id} GPU fallback to CPU", e)
                    synchronized(lock) { noGpu(); engine?.close(); engine = null; engineModelId = null }
                    reply()
                }
                end(args.onData)
                invoke.resolve()
            } catch (e: Throwable) {
                if (stopped && onGpu) clearStrikes()
                Log.w("AuraModel", "${spec.id} inference error", e)
                invoke.reject(if (stopped) "Stopped" else "${spec.displayName} couldn’t run on this phone. Try a smaller model or close other apps.")
            }
        }
    }

    @Command
    fun gemmaswitch(invoke: Invoke) {
        val args = runCatching { invoke.parseArgs(ModelIdArgs::class.java) }.getOrNull()
        val spec = specFor(args?.modelId)
        if (!modelFile(spec).exists()) return invoke.reject("${spec.displayName} is not downloaded yet.")
        synchronized(lock) {
            if (engineModelId != spec.id) {
                engine?.close()
                engine = null
                engineModelId = null
            }
            prefs.edit().putString(ACTIVE_MODEL, spec.id).remove(GPU_STRIKES).apply()
        }
        Log.i("AuraModel", "Switched active offline model to ${spec.id}")
        invoke.resolve()
    }

    @Command
    fun gemmaget(invoke: Invoke) {
        val args = runCatching { invoke.parseArgs(GemmaGetArgs::class.java) }.getOrNull()
        val spec = specFor(args?.modelId)
        val allowMetered = args?.allowMetered ?: false
        val dir = activity.getExternalFilesDir(null) ?: return invoke.reject("This phone has no storage for models.")
        if (!hasNetwork()) {
            dlStates[spec.id] = "failed"
            dlErrors[spec.id] = "No internet connection. Connect to Wi-Fi or mobile data and retry."
            return invoke.reject(dlErrors[spec.id]!!)
        }
        if (isMeteredNetwork() && !allowMetered) {
            dlStates[spec.id] = "waiting"
            dlErrors[spec.id] = "Mobile data / metered network detected. Confirm to download ${spec.sizeLabel}."
            return invoke.reject("METERED_CONFIRM_REQUIRED")
        }
        val already = partFile(spec).let { if (it.exists()) it.length() else 0L }
        val needed = (spec.sizeBytes - already).coerceAtLeast(0L) + 300_000_000L
        if (dir.usableSpace < needed) {
            val freeMb = dir.usableSpace / 1_000_000L
            dlStates[spec.id] = "failed"
            dlErrors[spec.id] = "Not enough storage (free: ${freeMb} MB, need ~${needed / 1_000_000L} MB)."
            return invoke.reject(dlErrors[spec.id]!!)
        }
        startResumableDownload(spec, allowMetered)
        invoke.resolve()
    }

    @Command
    fun gemmapause(invoke: Invoke) {
        val args = runCatching { invoke.parseArgs(ModelIdArgs::class.java) }.getOrNull()
        val id = args?.modelId?.takeIf { it.isNotBlank() } ?: activeDlModelId
        if (id != null && id == activeDlModelId) {
            dlPause = true
            runCatching { activeDlConn?.disconnect() }
            dlStates[id] = "paused"
            dlErrors[id] = ""
            Log.i("AuraModel", "Paused $id at ${dlBytesMap[id] ?: 0L} bytes")
        }
        invoke.resolve()
    }

    @Command
    fun gemmaresume(invoke: Invoke) {
        val args = runCatching { invoke.parseArgs(GemmaGetArgs::class.java) }.getOrNull()
        val spec = specFor(args?.modelId)
        val allowMetered = args?.allowMetered ?: prefs.getBoolean(ALLOW_METERED, false)
        if (!hasNetwork()) {
            dlStates[spec.id] = "paused"
            dlErrors[spec.id] = "No internet connection. Connect and tap Resume."
            return invoke.reject(dlErrors[spec.id]!!)
        }
        if (isMeteredNetwork() && !allowMetered) {
            return invoke.reject("METERED_CONFIRM_REQUIRED")
        }
        startResumableDownload(spec, allowMetered)
        invoke.resolve()
    }

    private fun startResumableDownload(spec: OfflineModelSpec, allowMetered: Boolean) {
        synchronized(dlLock) {
            if (activeDlModelId != null) return
            activeDlModelId = spec.id
            dlCancel = false
            dlPause = false
            dlErrors[spec.id] = ""
            dlStates[spec.id] = "loading"
            prefs.edit().putBoolean(ALLOW_METERED, allowMetered).apply()
        }
        work.execute {
            var conn: HttpURLConnection? = null
            try {
                val target = partFile(spec)
                var offset = if (target.exists() && target.length() < spec.sizeBytes) target.length() else 0L
                if (target.exists() && target.length() > spec.sizeBytes) {
                    target.delete()
                    offset = 0L
                }
                dlBytesMap[spec.id] = offset
                Log.i("AuraModel", "Downloading ${spec.id} from offset=$offset allowMetered=$allowMetered")

                conn = openFollowingRedirects(spec.url, offset)
                activeDlConn = conn
                val code = conn.responseCode
                if (code == 416) {
                    if (target.exists() && target.length() == spec.sizeBytes) {
                        dlBytesMap[spec.id] = spec.sizeBytes
                        verifyAndInstall(spec, target)
                        return@execute
                    }
                    target.delete()
                    offset = 0L
                    conn.disconnect()
                    conn = openFollowingRedirects(spec.url, 0L)
                    activeDlConn = conn
                } else if (code != 200 && code != 206) {
                    throw IllegalStateException("Server returned HTTP $code")
                }

                val append = conn.responseCode == 206 && offset > 0L
                if (!append) offset = 0L
                dlBytesMap[spec.id] = offset

                conn.inputStream.use { input ->
                    java.io.FileOutputStream(target, append).use { out ->
                        val buf = ByteArray(64 * 1024)
                        while (!dlCancel && !dlPause) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            offset += n
                            dlBytesMap[spec.id] = offset
                        }
                        out.flush()
                    }
                }

                if (dlCancel) {
                    target.delete()
                    dlBytesMap[spec.id] = 0L
                    dlStates[spec.id] = "none"
                    return@execute
                }
                if (dlPause) {
                    dlStates[spec.id] = "paused"
                    return@execute
                }
                if (target.length() != spec.sizeBytes) {
                    throw IllegalStateException("Incomplete download (${target.length()} / ${spec.sizeBytes} bytes). Tap Resume.")
                }
                verifyAndInstall(spec, target)
            } catch (e: Exception) {
                if (dlCancel) {
                    partFile(spec).delete()
                    dlBytesMap[spec.id] = 0L
                    dlStates[spec.id] = "none"
                } else if (dlPause) {
                    dlStates[spec.id] = "paused"
                } else {
                    val msg = e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
                    Log.w("AuraModel", "Download ${spec.id} failed: $msg", e)
                    dlErrors[spec.id] = msg
                    dlStates[spec.id] = "failed"
                }
            } finally {
                activeDlConn = null
                runCatching { conn?.disconnect() }
                synchronized(dlLock) { activeDlModelId = null }
            }
        }
    }

    private fun openFollowingRedirects(startUrl: String, offset: Long): HttpURLConnection {
        var current = startUrl
        repeat(6) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Aura-Android/1.0")
                if (offset > 0L) setRequestProperty("Range", "bytes=$offset-")
            }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location") ?: throw IllegalStateException("Redirect missing Location header")
                c.disconnect()
                current = URL(URL(current), loc).toString()
            } else {
                return c
            }
        }
        throw IllegalStateException("Too many redirects from model server")
    }

    private fun verifyAndInstall(spec: OfflineModelSpec, part: File) {
        checkingModelId = spec.id
        dlStates[spec.id] = "checking"
        dlErrors[spec.id] = ""
        try {
            if (spec.sha256 != null) {
                val sha = MessageDigest.getInstance("SHA-256")
                part.inputStream().use { f ->
                    val buf = ByteArray(1 shl 20)
                    while (true) { val n = f.read(buf); if (n < 0) break; sha.update(buf, 0, n) }
                }
                val actual = sha.digest().joinToString("") { "%02x".format(it) }
                if (actual != spec.sha256) {
                    part.delete()
                    dlBytesMap[spec.id] = 0L
                    throw IllegalStateException("SHA-256 mismatch — file corrupted. Tap Retry.")
                }
            }
            val finalFile = File(modelDir(spec.id), spec.fileName)
            if (finalFile.exists()) finalFile.delete()
            if (!part.renameTo(finalFile)) {
                throw IllegalStateException("Could not save verified model file.")
            }
            dlStates[spec.id] = "ready"
            dlBytesMap[spec.id] = spec.sizeBytes
            if (!prefs.contains(ACTIVE_MODEL)) prefs.edit().putString(ACTIVE_MODEL, spec.id).apply()
            Log.i("AuraModel", "Model ${spec.id} ready at ${finalFile.path}")
        } finally {
            checkingModelId = null
        }
    }

    private fun modelStatus(spec: OfflineModelSpec, ramBytes: Long): JSObject {
        val f = modelFile(spec)
        val p = partFile(spec)
        val partBytes = if (p.exists()) p.length() else 0L
        val currentBytes = if (activeDlModelId == spec.id) (dlBytesMap[spec.id] ?: partBytes) else partBytes
        val state = when {
            f.exists() -> "ready"
            checkingModelId == spec.id -> "checking"
            activeDlModelId == spec.id -> dlStates[spec.id] ?: "loading"
            dlStates[spec.id] == "failed" -> "failed"
            partBytes > 0L -> "paused"
            else -> "none"
        }
        return JSObject().apply {
            put("id", spec.id)
            put("family", spec.family)
            put("displayName", spec.displayName)
            put("description", spec.description)
            put("sizeLabel", spec.sizeLabel)
            put("totalBytes", spec.sizeBytes)
            put("minRamGb", spec.minRamGb)
            put("supportsVision", spec.supportsVision)
            put("lowRam", ramBytes < spec.minRamGb * 920_000_000L)
            put("bytes", if (state == "ready") spec.sizeBytes else currentBytes)
            put("done", if (state == "ready") 1.0 else (currentBytes.toDouble() / spec.sizeBytes).coerceIn(0.0, 1.0))
            put("state", state)
            put("error", dlErrors[spec.id] ?: "")
        }
    }

    @Command
    fun gemmastatus(invoke: Invoke) {
        val ram = ActivityManager.MemoryInfo().also {
            (activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it)
        }.totalMem
        val active = activeSpec()
        val activeObj = modelStatus(active, ram)
        val anyReady = OFFLINE_MODELS.any { modelFile(it).exists() }
        val arr = app.tauri.plugin.JSArray()
        for (spec in OFFLINE_MODELS) arr.put(modelStatus(spec, ram))
        invoke.resolve(
            JSObject().apply {
                put("state", if (anyReady) "ready" else activeObj.getString("state"))
                put("done", activeObj.getDouble("done"))
                put("bytes", activeObj.getLong("bytes"))
                put("totalBytes", activeObj.getLong("totalBytes"))
                put("lowMemory", ram < 5_500_000_000L)
                put("isMetered", isMeteredNetwork())
                put("error", activeObj.getString("error"))
                put("activeModelId", active.id)
                put("downloadingModelId", activeDlModelId ?: "")
                put("models", arr)
            },
        )
    }

    @Command
    fun gemmadelete(invoke: Invoke) {
        val args = runCatching { invoke.parseArgs(ModelIdArgs::class.java) }.getOrNull()
        val spec = specFor(args?.modelId)
        if (activeDlModelId == spec.id) {
            dlCancel = true
            dlPause = false
            runCatching { activeDlConn?.disconnect() }
        }
        work.execute {
            synchronized(lock) {
                if (engineModelId == spec.id) {
                    engine?.close()
                    engine = null
                    engineModelId = null
                }
                partFile(spec).delete()
                modelFile(spec).delete()
                if (spec.id == "gemma-4-e2b") legacyGemmaFile.delete()
                dlBytesMap[spec.id] = 0L
                dlErrors[spec.id] = ""
                dlStates[spec.id] = "none"
                if (prefs.getString(ACTIVE_MODEL, null) == spec.id) {
                    val next = OFFLINE_MODELS.firstOrNull { it.id != spec.id && modelFile(it).exists() }
                    prefs.edit().apply {
                        if (next != null) putString(ACTIVE_MODEL, next.id) else remove(ACTIVE_MODEL)
                    }.apply()
                }
            }
            invoke.resolve()
        }
    }

    // ------------------------------------------------------- getting a key
    @Command
    fun open(invoke: Invoke) {
        val url = PAGES[invoke.parseArgs(OpenArgs::class.java).page] ?: return invoke.reject("Unknown page")
        try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            invoke.resolve()
        } catch (_: Exception) {
            invoke.reject("No browser on this phone. Open $url on another device.")
        }
    }

    /** The support QR code, into your gallery: UPI apps can read it there. Needs no permission from Android 10 on. */
    @Command
    fun saveqr(invoke: Invoke) {
        val png = Base64.decode(invoke.parseArgs(SaveQrArgs::class.java).png, Base64.DEFAULT)
        if (Build.VERSION.SDK_INT < 29) return invoke.reject("This Android can't save it from here. Take a screenshot instead.")
        work.execute {
            val gallery = activity.contentResolver
            val about = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "Ultron-UPI-QR.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Ultron")
            }
            var file: Uri? = null
            try {
                file = gallery.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, about)!!
                gallery.openOutputStream(file)!!.use { it.write(png) }
                invoke.resolve()
            } catch (e: Exception) {
                Log.w("Aura", "Saving the QR code", e)
                file?.let { gallery.delete(it, null, null) } // no empty picture in the gallery
                invoke.reject("I couldn't save it. Take a screenshot instead.")
            }
        }
    }

    /** Only when you tap Paste (Android shows its own notice too). */
    @Command
    fun paste(invoke: Invoke) {
        activity.runOnUiThread {
            val clip = (activity.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip
            val out = JSObject()
            out.put("text", clip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(activity)?.toString() ?: "")
            invoke.resolve(out)
        }
    }

    // ------------------------------------------------------- encrypted key vault
    private val vaultPrefs by lazy { activity.getSharedPreferences("aura_vault", Context.MODE_PRIVATE) }
    private val vaultLock = Any()

    private fun vaultKey(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(VAULT_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(VAULT_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    @Command
    fun vaultget(invoke: Invoke) {
        work.execute {
            synchronized(vaultLock) {
                val out = JSObject()
                try {
                    val ivB64 = vaultPrefs.getString(VAULT_IV, null)
                    val ctB64 = vaultPrefs.getString(VAULT_CT, null)
                    if (ivB64.isNullOrEmpty() || ctB64.isNullOrEmpty()) {
                        out.put("data", "")
                    } else {
                        val iv = Base64.decode(ivB64, Base64.NO_WRAP)
                        val ct = Base64.decode(ctB64, Base64.NO_WRAP)
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        cipher.init(Cipher.DECRYPT_MODE, vaultKey(), GCMParameterSpec(128, iv))
                        out.put("data", String(cipher.doFinal(ct), Charsets.UTF_8))
                    }
                    invoke.resolve(out)
                } catch (e: Exception) {
                    Log.w("Aura", "Vault read", e)
                    out.put("data", "")
                    invoke.resolve(out)
                }
            }
        }
    }

    @Command
    fun vaultset(invoke: Invoke) {
        val args = invoke.parseArgs(VaultArgs::class.java)
        work.execute {
            synchronized(vaultLock) {
                try {
                    if (args.data.isEmpty()) {
                        vaultPrefs.edit().clear().commit()
                    } else {
                        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                        cipher.init(Cipher.ENCRYPT_MODE, vaultKey())
                        val ct = cipher.doFinal(args.data.toByteArray(Charsets.UTF_8))
                        vaultPrefs.edit()
                            .putString(VAULT_IV, Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                            .putString(VAULT_CT, Base64.encodeToString(ct, Base64.NO_WRAP))
                            .commit()
                    }
                    invoke.resolve()
                } catch (e: Exception) {
                    Log.w("Aura", "Vault write", e)
                    invoke.reject(e.javaClass.simpleName)
                }
            }
        }
    }

    override fun onDestroy() {
        if (onGpu) clearStrikes() // closed, not crashed
        work.execute { synchronized(lock) { engine?.close(); engine = null } }
        super.onDestroy()
    }

    private companion object {
        val CLOUDS = setOf("integrate.api.nvidia.com", "openrouter.ai", "generativelanguage.googleapis.com", "api.openai.com", "api.anthropic.com", "api.z.ai")
        val PAGES = mapOf(
            "openrouter" to "https://openrouter.ai/settings/keys",
            "nvidia" to "https://build.nvidia.com/settings/api-keys",
            "google" to "https://aistudio.google.com/apikey",
            "claude" to "https://platform.claude.com/settings/keys",
            "openai" to "https://platform.openai.com/api-keys",
        )
        // Gemma 4 E2B (Apache 2.0), text and pictures, pinned to one published version.
        const val MODEL_URL = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm"
        const val SIZE = 2_481_831_936L
        const val SHA256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415"
        const val ACTIVE_MODEL = "active_model"
        const val ALLOW_METERED = "allow_metered"
        const val FAILED = "failed"
        const val GPU_STRIKES = "gpu_strikes"
        const val VAULT_ALIAS = "com.aura.assistant.vault"
        const val VAULT_IV = "iv"
        const val VAULT_CT = "ct"

        // Verified official litert-community HuggingFace model catalog (Qwen specs via DeepX Jarvis by Dipeshkrydv).
        val OFFLINE_MODELS = listOf(
            OfflineModelSpec(
                id = "qwen3-0.6b-lite",
                family = "Qwen",
                displayName = "Qwen 3 · 0.6B Fast",
                description = "Fastest everyday offline replies on phones with 4 GB RAM or more.",
                fileName = "Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
                url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B_dynamic_wi4b32_afp32.litertlm",
                sizeBytes = 343_490_560L,
                sizeLabel = "328 MB",
                minRamGb = 4,
                supportsVision = false,
            ),
            OfflineModelSpec(
                id = "qwen3-0.6b",
                family = "Qwen",
                displayName = "Qwen 3 · 0.6B",
                description = "Sharper Qwen 3 quality for compact offline chat.",
                fileName = "Qwen3-0.6B.litertlm",
                url = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/Qwen3-0.6B.litertlm",
                sizeBytes = 613_722_264L,
                sizeLabel = "585 MB",
                minRamGb = 4,
                supportsVision = false,
            ),
            OfflineModelSpec(
                id = "qwen2.5-1.5b",
                family = "Qwen",
                displayName = "Qwen 2.5 · 1.5B",
                description = "Stronger multilingual, Hindi & Hinglish reasoning.",
                fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
                url = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/5e6e7a58d03777898b31330a15d2e0a5a9107de3/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
                sizeBytes = 1_597_922_856L,
                sizeLabel = "1.49 GB",
                minRamGb = 6,
                supportsVision = false,
            ),
            OfflineModelSpec(
                id = "gemma-4-e2b",
                family = "Gemma",
                displayName = "Gemma 4 · E2B",
                description = "Google Gemma 4 with text & camera vision support.",
                fileName = "gemma-4-E2B-it.litertlm",
                url = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/c6a1202a829ddd234650c1adaebfa7215c935c8b/gemma-4-E2B-it.litertlm",
                sizeBytes = 2_481_831_936L,
                sizeLabel = "2.48 GB",
                minRamGb = 6,
                supportsVision = true,
                sha256 = "3bbd6af6e175fec302cf1a0ebbbf13a0dd15a446215e20abec980042d9f27415",
            ),
        )
    }
}
