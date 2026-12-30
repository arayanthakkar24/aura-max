package com.aura.assistant.automation

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Adapted from OpenUltron (Apache-2.0) Lessons.kt — teach & replay engine.
 */
data class Act(
    val cmd: String,
    val pkg: String,
    val label: String = "",
    val code: String = "",
    val text: String = "",
    val on: Boolean? = null,
    val title: String = "",
    val near: String = "",
)

class Spot(
    val pkg: String,
    val label: String,
    val code: String,
    val editable: Boolean,
    val title: String = "",
    val near: String = "",
)

object Lessons {
    const val STEPS = 60

    fun add(steps: MutableList<Act>, a: Act) {
        val last = steps.lastOrNull()
        if (a.cmd == "type" && last?.cmd == "type" && last.pkg == a.pkg && last.label == a.label && last.code == a.code) {
            steps.removeAt(steps.size - 1)
        }
        steps.add(a)
    }

    private fun words(label: String) = label.trim().lowercase()
    private fun noDigits(label: String) = words(label).replace(Regex("""\d+"""), "0")
    private val COUNT = Regex("""(?<![\w:.])\d[\d,.]*\+?(?=\s+(?:unread|new|missed|notifications?)\b)""")
    private fun noCounts(label: String) = words(label).replace(COUNT, "0")
    private val WHICH = Regex("""(?:\p{L}+ )?#?\d{1,3}(?:[:.]\d{1,2})*(?:\s?[ap]\.?m\.?)?""", RegexOption.IGNORE_CASE)

    fun near(words: List<String>): String {
        if (words.any { PilotRules.secretField(it, "") }) return ""
        return words.map { it.trim() }.filter { WHICH.matches(it) && !secret("", "", it) }.distinct()
            .takeIf { it.size <= 2 }?.joinToString("\n") ?: ""
    }

    private fun other(taught: String, now: String): Pair<String, String>? {
        val here = now.lines()
        val gone = taught.lines().firstOrNull { n -> n.isNotEmpty() && here.none { words(it) == words(n) } } ?: return null
        return gone to (here.firstOrNull { noDigits(it) == noDigits(gone) } ?: here.firstOrNull().orEmpty())
    }

    private fun otherNumber(taught: String, now: String) =
        other(near(listOf(second(taught))), near(listOf(second(now)))) != null

    private fun second(label: String) = label.split(", ").getOrNull(1) ?: ""

    fun find(spots: List<Spot>, a: Act): Pair<Int?, String> {
        val here = spots.indices.filter { spots[it].pkg == a.pkg && (a.cmd != "type" || spots[it].editable) }
        val ways = listOf<(Spot) -> Boolean>(
            { a.label.isNotBlank() && words(it.label) == words(a.label) && it.code == a.code },
            { a.label.isBlank() && a.code.isNotBlank() && it.code == a.code },
            { a.label.isNotBlank() && a.code.isNotBlank() && it.code == a.code && noCounts(it.label) == noCounts(a.label) },
            { a.label.isNotBlank() && words(it.label) == words(a.label) },
            { a.title.any(Char::isLetter) && a.title.length > 1 && words(it.title) == words(a.title) && it.code == a.code && !otherNumber(a.label, it.label) },
            { a.cmd == "type" && a.label.isBlank() && a.code.isBlank() },
        )
        var elsewhere: Pair<String, String>? = null
        for (way in ways) {
            val hits = here.filter { i ->
                way(spots[i]) && other(a.near, spots[i].near).also {
                    if (elsewhere?.second.isNullOrEmpty()) elsewhere = it ?: elsewhere
                } == null
            }
            if (hits.size == 1) return hits[0] to ""
            if (hits.size > 1) return null to "there are ${hits.size} called \"${name(a)}\""
        }
        return null to (elsewhere?.let { (was, now) ->
            "\"${name(a)}\" was next to \"$was\", now ${if (now.isEmpty()) "missing" else "next to \"$now\""}"
        } ?: "I can't find \"${name(a)}\"")
    }

    fun findable(a: Act) = a.cmd == "type" || a.label.isNotBlank() || a.code.isNotBlank()

    fun secret(label: String, code: String, text: String) =
        !PilotRules.typable(text) || PilotRules.secretField(label, code) || PilotRules.redact(text) != text

    fun name(a: Act) = a.title.ifBlank { a.label }.ifBlank { a.code.replace('_', ' ') }.ifBlank { "the text box" }.take(60)

    fun say(a: Act, app: String = a.pkg) = when (a.cmd) {
        "open" -> "Open $app"
        "type" -> "Type \"${a.text.take(40)}\""
        "press" -> if (a.text == "back") "Go back" else "Press Enter"
        else -> if (a.on == null) "Tap \"${name(a)}\"" else "Switch \"${name(a)}\" ${if (a.on) "on" else "off"}"
    }
}

class LessonStore(context: Context) {
    private val file = File(context.noBackupFilesDir, "lessons.json")

    @Synchronized
    fun all(): Map<String, List<Act>> = try {
        val all = JSONObject(file.readText())
        all.keys().asSequence().associateWith { name ->
            val steps = all.getJSONArray(name)
            (0 until steps.length()).map { i ->
                steps.getJSONObject(i).run {
                    Act(
                        cmd = getString("cmd"),
                        pkg = getString("pkg"),
                        label = optString("label"),
                        code = optString("code"),
                        text = optString("text"),
                        on = if (has("on")) getBoolean("on") else null,
                        title = optString("title"),
                        near = optString("near"),
                    )
                }
            }
        }
    } catch (_: Exception) {
        emptyMap()
    }

    fun put(name: String, steps: List<Act>) = save(all() + (name to steps))
    fun remove(name: String) = save(all() - name)

    @Synchronized
    private fun save(all: Map<String, List<Act>>) {
        val out = JSONObject()
        for ((name, steps) in all) {
            out.put(
                name,
                JSONArray().apply {
                    for (a in steps) {
                        put(
                            JSONObject()
                                .put("cmd", a.cmd)
                                .put("pkg", a.pkg)
                                .put("label", a.label)
                                .put("code", a.code)
                                .put("text", a.text)
                                .put("title", a.title)
                                .put("near", a.near)
                                .apply { a.on?.let { put("on", it) } },
                        )
                    }
                },
            )
        }
        val next = File(file.path + ".new")
        next.writeText(out.toString())
        if (!next.renameTo(file)) throw IOException("Could not save lesson")
    }
}
