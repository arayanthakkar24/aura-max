package com.aura.assistant.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.aura.assistant.ai.AiParsing
import com.aura.assistant.ai.ProviderConfig
import com.aura.assistant.core.AuraIdentity
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.TimeUnit

/**
 * Aura Screen Assist Accessibility Service:
 * - Show Numbers overlay for hands-free numbered taps.
 * - AI-driven screen navigation with banking/OTP exclusions & risky-action confirmation.
 * - Emergency stop: STOP button or Volume Down pressed twice within 700ms.
 *
 * Adapted from OpenUltron (Apache-2.0) PilotService.kt.
 * Window reading and click-to-tap fallback follow OpenPhoneUse
 * (MIT, Copyright (c) 2026 joungminsung, github.com/joungminsung/OpenPhoneUse).
 */
class PilotService : AccessibilityService() {
    private class Item(val node: AccessibilityNodeInfo, val label: String, val pkg: String, val bounds: Rect)
    private class Screen(val pkg: String, val text: String, val items: List<Item>)
    private class Stopped(why: String) : Exception(why)

    private val main = Handler(Looper.getMainLooper())
    private val calls: MutableSet<HttpURLConnection> = ConcurrentHashMap.newKeySet()
    private val answers = SynchronousQueue<Boolean>()
    @Volatile private var lastEvent = 0L
    @Volatile private var stopped = ""
    @Volatile private var running = false
    @Volatile private var numbersVisible = false
    @Volatile private var numberedItems: List<Item> = emptyList()
    private var volumeAt = 0L
    private var bar: LinearLayout? = null
    private var numbersView: ShowNumbersView? = null

    override fun onServiceConnected() {
        on = this
    }

    override fun onUnbind(intent: Intent?): Boolean {
        on = null
        hideNumbers()
        halt("Aura Screen Assist was turned off.")
        return super.onUnbind(intent)
    }

    override fun onInterrupt() = halt("Android interrupted Screen Assist.")

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        lastEvent = SystemClock.uptimeMillis()
        if (numbersVisible && event?.eventType in setOf(
                AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                AccessibilityEvent.TYPE_VIEW_SCROLLED,
            )
        ) {
            main.post { refreshNumbers() }
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (running && event.action == KeyEvent.ACTION_DOWN && event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && event.repeatCount == 0) {
            if (event.eventTime - volumeAt < 700) {
                halt("Stopped because Volume Down was pressed twice.")
            }
            volumeAt = event.eventTime
        }
        return false
    }

    fun halt(why: String) {
        if (!running) {
            hideNumbers()
            return
        }
        stopped = why
        answers.offer(false)
        calls.toList().forEach { c -> Thread { runCatching { c.disconnect() } }.start() }
    }

    // --------------------------------------------------------- Show Numbers
    fun toggleShowNumbers(): Boolean {
        if (numbersVisible) {
            hideNumbers()
            return false
        }
        showNumbers()
        return true
    }

    fun showNumbers() {
        main.post {
            val manager = getSystemService(WindowManager::class.java)
            if (numbersView == null) {
                val view = ShowNumbersView(this)
                val lp = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT,
                )
                runCatching { manager.addView(view, lp) }
                numbersView = view
            }
            numbersVisible = true
            refreshNumbers()
            show("Show Numbers active. Say or tap a number.", listOf("Hide")) {
                hideNumbers()
                hideBar()
            }
        }
    }

    fun hideNumbers() {
        numbersVisible = false
        numberedItems = emptyList()
        main.post {
            numbersView?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
            numbersView = null
        }
    }

    private fun refreshNumbers() {
        if (!numbersVisible) return
        val screen = runCatching { readOnce() }.getOrNull() ?: return
        numberedItems = screen.items
        val targets = screen.items.mapIndexed { idx, item ->
            NumberedTarget(number = idx + 1, label = item.label, bounds = item.bounds)
        }
        numbersView?.updateTargets(targets)
    }

    /** Executes a spoken or tapped Show Numbers selection with risky-action confirmation. */
    fun tapNumber(number: Int): String {
        val screen = runCatching { readOnce() }.getOrElse { return it.message ?: "Unable to read screen." }
        val item = screen.items.getOrNull(number - 1) ?: return "There is no #$number on this screen."
        guard(item.pkg)
        if (item.node.isPassword) return "Password fields can only be tapped by you."
        val ok = clickWithConfirmation(item)
        refreshNumbers()
        return if (ok) "Tapped #$number (${item.label.ifBlank { "control" }})." else "Could not tap #$number."
    }

    // --------------------------------------------------------- AI Screen Assist
    fun assist(request: String, routes: List<ProviderConfig>): String {
        if (!claim()) return "Aura Screen Assist is already running. Press STOP first."
        val said = try {
            drive(request, routes.toMutableList())
        } catch (e: Stopped) {
            e.message ?: "Stopped."
        } catch (_: Exception) {
            "Screen Assist encountered an error and stopped safely."
        }
        running = false
        show(said, null)
        main.postDelayed({ if (!running && !numbersVisible) hideBar() }, 7000)
        return said
    }

    private fun claim(): Boolean = synchronized(this) {
        if (running) return false
        running = true
        stopped = ""
        true
    }

    private fun drive(request: String, routes: MutableList<ProviderConfig>): String {
        val did = mutableListOf<String>()
        repeat(MAX_ROUNDS) {
            show("Reading screen…", listOf("STOP"))
            val screen = readScreen()
            if (screen.items.isEmpty() && screen.pkg != packageName) {
                return "Android keeps this screen private or empty. Please complete this step yourself."
            }
            show("Thinking…", listOf("STOP"))
            val reply = askRoutes(
                routes,
                "Request: $request\n\nDone so far:\n${did.takeLast(10).joinToString("\n").ifEmpty { "(none)" }}\n\nScreen:\n${screen.text}",
            )
            var acted = false
            for (line in PilotRules.commands(reply)) {
                val step = PilotRules.parse(line) ?: continue
                checkActive()
                if (step.cmd == "done") {
                    if (acted) break
                    val missing = PilotRules.unproved(step.text, screen.text)
                    if (missing == null) return step.text
                    did.add("done -> rejected (screen does not show $missing)")
                    acted = true
                    break
                }
                show(line.trim().take(50), listOf("STOP"))
                val res = perform(step, screen)
                did.add("${line.trim().take(100)} -> $res")
                acted = true
                settle()
                if (step.cmd != "type" && step.cmd != "wait") break
            }
            if (!acted) return "I could not determine a safe next step, so I stopped."
        }
        return "Stopped after $MAX_ROUNDS steps."
    }

    private fun perform(s: PilotRules.Step, screen: Screen): String {
        val item = if (s.cmd == "click") {
            val (idx, err) = PilotRules.pick(screen.items.map { PilotRules.redact(it.label) }, s.id, s.text)
            screen.items[idx ?: return err]
        } else {
            s.id?.let { screen.items.getOrNull(it - 1) ?: return "no #$it" }
        }
        if (item != null) {
            guard(item.pkg)
            if (!item.node.refresh() || !item.node.isVisibleToUser) return "control disappeared"
        }
        return when (s.cmd) {
            "open" -> CommandRunner.openApp(this, s.text) ?: "app not found"
            "click" -> {
                if (item!!.node.isPassword) return "password box blocked"
                if (clickWithConfirmation(item)) "tapped" else "tap failed"
            }
            "type" -> {
                val n = item!!.node
                if (!n.isEditable || n.isPassword) return "cannot type here"
                if (!PilotRules.typable(s.text)) return "blocked card number"
                n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
                val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, s.text) }
                if (n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) "ok" else "type failed"
            }
            "press" -> when (s.text) {
                "back" -> if (performGlobalAction(GLOBAL_ACTION_BACK)) "ok" else "failed"
                "home" -> if (performGlobalAction(GLOBAL_ACTION_HOME)) "ok" else "failed"
                "notifications" -> if (performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS)) "ok" else "failed"
                "enter" -> {
                    val f = findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: return "no focused field"
                    if (f.isPassword) return "password field blocked"
                    if (!PilotRules.enterIsSafe(own(f), codeName(f)) && !confirm("Press Enter in ${appName(f.packageName?.toString().orEmpty())}?")) {
                        throw Stopped("Cancelled by user.")
                    }
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
                        f.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
                    ) {
                        "ok"
                    } else {
                        "failed"
                    }
                }
                else -> "unsupported key"
            }
            "scroll" -> {
                val target = item?.node ?: screen.items.map { it.node }.firstOrNull { it.isScrollable }
                val action = if (s.text == "up") AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_UP.id
                else AccessibilityNodeInfo.AccessibilityAction.ACTION_SCROLL_DOWN.id
                if (target != null && target.performAction(action)) "ok"
                else if (swipeScreen(s.text == "up")) "ok"
                else "could not scroll"
            }
            "wait" -> { SystemClock.sleep(s.text.toLongOrNull()?.coerceAtMost(3000) ?: 500); "ok" }
            else -> "ignored"
        }
    }

    private fun clickWithConfirmation(item: Item): Boolean {
        val n = item.node
        if (PilotRules.risky(item.label, codeName(n))) {
            val label = item.label.ifBlank { "unlabeled button" }
            if (!confirm("Tap \"$label\" in ${appName(item.pkg)}?")) {
                throw Stopped("Cancelled by user.")
            }
        }
        return n.refresh() && (n.performAction(AccessibilityNodeInfo.ACTION_CLICK) || tapCenter(item.bounds))
    }

    private fun tapCenter(r: Rect): Boolean {
        if (r.isEmpty) return false
        return gesture(Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }, 60)
    }

    private fun swipeScreen(up: Boolean): Boolean {
        val w = resources.displayMetrics.widthPixels.toFloat()
        val h = resources.displayMetrics.heightPixels.toFloat()
        val (from, to) = if (up) h * 0.3f to h * 0.7f else h * 0.7f to h * 0.3f
        return gesture(Path().apply { moveTo(w / 2f, from); lineTo(w / 2f, to) }, 500)
    }

    private fun gesture(path: Path, ms: Long): Boolean {
        val done = SynchronousQueue<Boolean>()
        val desc = GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(path, 0, ms)).build()
        return dispatchGesture(
            desc,
            object : GestureResultCallback() {
                override fun onCompleted(g: GestureDescription?) { done.offer(true, 1, TimeUnit.SECONDS) }
                override fun onCancelled(g: GestureDescription?) { done.offer(false, 1, TimeUnit.SECONDS) }
            },
            null,
        ) && done.poll(2, TimeUnit.SECONDS) == true
    }

    private fun readScreen(): Screen {
        repeat(3) {
            val s = readOnce()
            if (s.items.isNotEmpty()) return s
            SystemClock.sleep(450)
        }
        return readOnce()
    }

    private fun readOnce(): Screen {
        checkActive()
        val items = mutableListOf<Item>()
        val out = StringBuilder()
        var front = ""
        for (w in windows) {
            if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD || w.type == AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY) continue
            val root = w.root ?: continue
            val pkg = root.packageName?.toString() ?: continue
            if (w.type != AccessibilityWindowInfo.TYPE_APPLICATION && !w.isActive) continue
            guard(pkg)
            if (front.isEmpty() || w.isActive) front = pkg
            if (pkg == packageName) continue
            out.append("App: ${appName(pkg)}\n")
            walk(root, pkg, items, out)
        }
        return Screen(front, PilotRules.listed(out.toString()).take(8000), items)
    }

    private fun walk(n: AccessibilityNodeInfo, pkg: String, items: MutableList<Item>, out: StringBuilder) {
        if (!n.isVisibleToUser || items.size >= 80) return
        val label = own(n)
        val actionable = n.isClickable || n.isEditable || n.isCheckable
        if (actionable) {
            val r = Rect().also { n.getBoundsInScreen(it) }
            if (!r.isEmpty) {
                items.add(Item(n, label, pkg, r))
                val kind = when { n.isEditable -> "field"; n.isCheckable -> "switch"; else -> "button" }
                out.append("#${items.size} $kind \"${PilotRules.redact(label.ifEmpty { codeName(n) })}\"\n")
            }
        } else if (label.isNotEmpty()) {
            out.append("text \"${PilotRules.redact(label)}\"\n")
        }
        for (i in 0 until n.childCount) n.getChild(i)?.let { walk(it, pkg, items, out) }
    }

    private fun own(n: AccessibilityNodeInfo): String {
        val text = if (n.isEditable) n.contentDescription ?: n.hintText ?: n.text else n.contentDescription ?: n.text
        return text?.toString()?.replace(Regex("\\s+"), " ")?.trim()?.take(100) ?: ""
    }

    private fun codeName(n: AccessibilityNodeInfo) = n.viewIdResourceName?.substringAfterLast('/') ?: ""

    private fun appName(pkg: String): String =
        runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg)

    private fun guard(pkg: String) {
        if (PilotRules.blocked(pkg, appName(pkg))) {
            throw Stopped("Aura stays out of banking, payment, password, and permission screens.")
        }
    }

    private fun checkActive() {
        if (stopped.isNotEmpty()) throw Stopped(stopped)
        val pm = getSystemService(PowerManager::class.java)
        val km = getSystemService(KeyguardManager::class.java)
        if (!pm.isInteractive || km.isKeyguardLocked) throw Stopped("Device locked; stopped safely.")
    }

    private fun settle() {
        val start = SystemClock.uptimeMillis()
        SystemClock.sleep(250)
        while (SystemClock.uptimeMillis() - lastEvent < 300 && SystemClock.uptimeMillis() - start < 2500) {
            SystemClock.sleep(50)
        }
    }

    private fun askRoutes(routes: MutableList<ProviderConfig>, userText: String): String {
        var lastCode = 0
        val answer = PilotRules.quickest(routes, 6_000, { checkActive(); SystemClock.sleep(1_500) }) { cfg ->
            checkActive()
            val endpoint = if (cfg.baseUrl.endsWith("/chat/completions")) cfg.baseUrl else "${cfg.baseUrl.trimEnd('/')}/chat/completions"
            if (!AiParsing.isAllowedEndpoint(endpoint, allowLocalHttp = cfg.kind.isLocal)) return@quickest null
            var c: HttpURLConnection? = null
            try {
                c = (URL(endpoint).openConnection() as HttpURLConnection).also { calls.add(it) }
                c.instanceFollowRedirects = false
                c.connectTimeout = 8_000
                c.readTimeout = 20_000
                c.requestMethod = "POST"
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                if (cfg.apiKey.isNotBlank()) c.setRequestProperty("Authorization", "Bearer ${cfg.apiKey}")
                val body = JSONObject()
                    .put("model", cfg.model)
                    .put("stream", false)
                    .put(
                        "messages",
                        JSONArray()
                            .put(JSONObject().put("role", "system").put("content", PilotRules.PROMPT))
                            .put(JSONObject().put("role", "user").put("content", userText)),
                    )
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                if (c.responseCode != 200) { lastCode = c.responseCode; return@quickest null }
                val raw = JSONObject(c.inputStream.bufferedReader().readText())
                    .getJSONArray("choices").getJSONObject(0).getJSONObject("message").optString("content")
                AiParsing.cleanReply(raw).takeIf { it.isNotEmpty() }
            } catch (_: Exception) {
                null
            } finally {
                c?.let { calls.remove(it); it.disconnect() }
            }
        }
        return answer ?: throw Stopped(PilotRules.silent(lastCode))
    }

    private fun confirm(question: String): Boolean {
        show(question, listOf("Cancel", "Confirm")) { b -> answers.offer(b == "Confirm") }
        val ok = answers.poll(30, TimeUnit.SECONDS) == true
        checkActive()
        return ok
    }

    @SuppressLint("SetTextI18n", "ClickableViewAccessibility")
    private fun show(
        text: String,
        buttons: List<String>?,
        onButton: (String) -> Unit = { if (it == "STOP") halt("Stopped by user.") else answers.offer(it == "Confirm") },
    ) {
        main.post {
            val d = resources.displayMetrics.density
            fun px(v: Int) = (v * d).toInt()
            val manager = getSystemService(WindowManager::class.java)
            val box = bar ?: LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(px(14), px(8), px(8), px(8))
                background = GradientDrawable().apply {
                    setColor(Color.parseColor("#F0071528"))
                    cornerRadius = 20 * d
                    setStroke(px(1), Color.parseColor("#29A9FF"))
                }
                filterTouchesWhenObscured = true
                val lp = WindowManager.LayoutParams(
                    resources.displayMetrics.widthPixels - px(24),
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    gravity = Gravity.TOP
                    y = px(44)
                }
                runCatching { manager.addView(this, lp) }
                bar = this
            }
            box.removeAllViews()
            box.addView(
                TextView(this).apply {
                    this.text = "${AuraIdentity.NAME}: $text"
                    setTextColor(Color.parseColor("#E6F7FF"))
                    textSize = 13f
                    maxLines = 3
                },
                LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
            )
            for (b in buttons.orEmpty()) {
                box.addView(
                    Button(this).apply {
                        this.text = b
                        isAllCaps = false
                        setTextColor(Color.parseColor("#00E5FF"))
                        setBackgroundColor(Color.TRANSPARENT)
                        filterTouchesWhenObscured = true
                        setOnClickListener { onButton(b) }
                    },
                )
            }
        }
    }

    private fun hideBar() {
        main.post {
            bar?.let { runCatching { getSystemService(WindowManager::class.java).removeView(it) } }
            bar = null
        }
    }

    companion object {
        private const val MAX_ROUNDS = 20
        @Volatile var on: PilotService? = null
    }
}
