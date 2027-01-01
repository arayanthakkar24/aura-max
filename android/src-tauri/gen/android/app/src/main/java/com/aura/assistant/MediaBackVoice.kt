package com.aura.assistant

import android.content.Context
import android.media.AudioManager
import android.os.SystemClock
import android.view.KeyEvent

/**
 * Playback, Back & Document Voice Commands (D13).
 * Adapted from DeepX Jarvis by Dipeshkrydv (PlaybackControl.kt, BackNavigation.kt, DocumentVoice.kt).
 */
object MediaBackVoice {
    private val BACK_RX = Regex(
        """^\s*(?:go back|navigate back|back|peeche|piche|wapas|vapas|बैक|पीछे|वापस|પાછા|બેક)(?:\s+(?:jao|ho|karo|now|once|जाओ|करो|જાઓ))?\s*[.!?।]*\s*$""",
        RegexOption.IGNORE_CASE,
    )
    private val NEXT_PAGE_RX = Regex(
        """\b(next page|scroll down|page down|read next)\b|अगला पेज|नीचे स्क्रॉल|આગળનું પેજ|નીચે સ્ક્રોલ""",
        RegexOption.IGNORE_CASE,
    )
    private val PREV_PAGE_RX = Regex(
        """\b(previous page|prev page|scroll up|page up)\b|पिछला पेज|ऊपर स्क्रॉल|પાછલું પેજ|ઉપર સ્ક્રોલ""",
        RegexOption.IGNORE_CASE,
    )

    fun isBackCommand(text: String): Boolean = BACK_RX.matches(text.trim())
    fun documentDirection(text: String): String? = when {
        NEXT_PAGE_RX.containsMatchIn(text) -> "down"
        PREV_PAGE_RX.containsMatchIn(text) -> "up"
        else -> null
    }

    fun dispatchMedia(context: Context, action: String): Pair<Boolean, String> {
        val code = when (action.trim().lowercase()) {
            "play", "resume" -> KeyEvent.KEYCODE_MEDIA_PLAY
            "pause" -> KeyEvent.KEYCODE_MEDIA_PAUSE
            "toggle", "play_pause" -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
            "next", "skip" -> KeyEvent.KEYCODE_MEDIA_NEXT
            "previous", "prev", "back" -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            "stop" -> KeyEvent.KEYCODE_MEDIA_STOP
            else -> return false to "Unknown media action: $action"
        }
        val am = context.getSystemService(AudioManager::class.java) ?: return false to "Audio service unavailable."
        val t = SystemClock.uptimeMillis()
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_DOWN, code, 0))
        am.dispatchMediaKeyEvent(KeyEvent(t, t, KeyEvent.ACTION_UP, code, 0))
        return true to "Media $action sent."
    }
}
