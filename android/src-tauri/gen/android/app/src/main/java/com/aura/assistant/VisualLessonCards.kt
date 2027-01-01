package com.aura.assistant

import org.json.JSONArray
import org.json.JSONObject

/**
 * Structured Visual Lesson Cards (D19).
 * Adapted from DeepX Jarvis by Dipeshkrydv (VisualLessonEngine.kt).
 */
object VisualLessonCards {
    data class Card(val badge: String, val title: String, val subtitle: String)
    data class Lesson(val title: String, val kind: String, val cards: List<Card>)

    @Volatile private var active: Lesson? = null

    fun current(): Lesson? = active

    fun createTable(number: Int, upTo: Int = 10): Lesson {
        val n = number.coerceIn(1, 100)
        val max = upTo.coerceIn(1, 20)
        val cards = (1..max).map { i -> Card("$n × $i", "${n * i}", "$n times $i equals ${n * i}") }
        return Lesson("Table of $n", "TABLE", cards).also { active = it }
    }

    fun createSteps(title: String, steps: List<String>): Lesson {
        val cards = steps.filter { it.isNotBlank() }.take(12).mapIndexed { i, s ->
            Card("Step ${i + 1}", s.trim().take(80), "")
        }
        return Lesson(title.ifBlank { "Guide" }, "STEPS", cards).also { active = it }
    }

    fun toJson(lesson: Lesson? = active): JSONObject {
        if (lesson == null) return JSONObject().put("empty", true)
        val arr = JSONArray()
        for (c in lesson.cards) {
            arr.put(JSONObject().put("badge", c.badge).put("title", c.title).put("subtitle", c.subtitle))
        }
        return JSONObject().put("title", lesson.title).put("kind", lesson.kind).put("cards", arr)
    }

    fun clear() {
        active = null
    }
}
