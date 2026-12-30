package com.aura.assistant.core

/**
 * Scrubs sensitive data (cards, OTPs, API keys, bearer tokens, passwords) before
 * persisting memories, displaying logs, or sending context to an AI provider.
 */
object SecretRedactor {
    private val CARD_PATTERN = Regex("""\b\d(?:[ -]?\d){12,18}\b""")
    private val API_KEY_PATTERN = Regex(
        """\b(?:sk-[A-Za-z0-9_-]{16,}|AIza[A-Za-z0-9_-]{20,}|nvapi-[A-Za-z0-9_-]{16,}|gsk_[A-Za-z0-9_-]{16,}|xox[baprs]-[A-Za-z0-9-]{10,}|AKIA[0-9A-Z]{16})\b""",
    )
    private val BEARER_PATTERN = Regex("""(?i)\bbearer\s+[A-Za-z0-9._\-+/=]{16,}""")
    private val SECRET_KEYWORD = Regex("""(?i)\b(otp|one[- ]time|passcode|password|pin|cvv|secret|api[-_ ]?key|verification code)\b|ओटीपी|कोड|पासवर्ड""")
    private val CODE_DIGITS = Regex("""\b\d(?:[ -]?\d){3,9}\b""")
    private val SECRET_ASSIGNMENT = Regex("""(?i)\b(password|passcode|pin|otp|api[-_ ]?key|secret)\s*[:=]\s*\S+""")

    fun redact(text: String): String {
        var out = text
            .replace(API_KEY_PATTERN, "[REDACTED_KEY]")
            .replace(BEARER_PATTERN, "Bearer [REDACTED]")
            .replace(CARD_PATTERN, "[REDACTED_CARD]")
            .replace(SECRET_ASSIGNMENT) { "${it.groupValues[1]}: [REDACTED]" }
        if (SECRET_KEYWORD.containsMatchIn(out)) {
            out = out.replace(CODE_DIGITS, "[REDACTED_CODE]")
        }
        return out
    }

    fun containsSensitiveData(text: String): Boolean = redact(text) != text
}
