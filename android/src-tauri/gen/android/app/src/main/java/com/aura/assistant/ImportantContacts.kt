package com.aura.assistant

import android.content.Context
import android.content.Intent
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject

/**
 * Important Contacts & Safe Calling / SMS Drafts (D11).
 * Adapted from DeepX Jarvis by Dipeshkrydv (ImportantContacts.kt & ContactsAndCommsHub.kt).
 *
 * Uses zero dangerous permissions: opens Android Dialer (ACTION_DIAL) and Messages (smsto:).
 * Never uses CALL_PHONE or SEND_SMS silently.
 */
object ImportantContacts {
    private const val PREFS = "aura_contacts_v1"
    private const val KEY_LIST = "aliases_json"

    data class ContactAlias(val alias: String, val name: String, val phone: String)

    private fun canonicalKey(raw: String): String =
        raw.trim().lowercase().replace(Regex("""[^\p{L}\p{M}\p{N}]+"""), "")

    fun normalizePhone(raw: String): String? {
        if (raw.any { it in "*#;," }) return null
        val extracted = VoiceNumbers.extractPhoneDigits(raw).ifBlank { raw.filter { it.isDigit() || it == '+' } }
        return extracted.takeIf { Regex("""^\+?[0-9]{7,15}$""").matches(it) }
    }

    fun list(context: Context): List<ContactAlias> {
        val raw = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_LIST, null).orEmpty()
        if (raw.isBlank()) return emptyList()
        val out = ArrayList<ContactAlias>()
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(ContactAlias(o.optString("alias"), o.optString("name"), o.optString("phone")))
            }
        }
        return out
    }

    fun save(context: Context, alias: String, name: String, rawPhone: String): Pair<Boolean, String> {
        val key = canonicalKey(alias)
        val phone = normalizePhone(rawPhone) ?: return false to "Please enter a valid 7 to 15 digit phone number."
        if (key.isEmpty()) return false to "Please enter a contact name or alias."
        val items = list(context).filterNot { canonicalKey(it.alias) == key }.toMutableList()
        items.add(0, ContactAlias(alias.trim(), name.trim().ifBlank { alias.trim() }, phone))
        val arr = JSONArray()
        for (c in items.take(40)) {
            arr.put(JSONObject().put("alias", c.alias).put("name", c.name).put("phone", c.phone))
        }
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LIST, arr.toString()).apply()
        return true to "Saved ${alias.trim()}."
    }

    fun remove(context: Context, alias: String): Boolean {
        val key = canonicalKey(alias)
        val items = list(context).filterNot { canonicalKey(it.alias) == key }
        val arr = JSONArray()
        for (c in items) arr.put(JSONObject().put("alias", c.alias).put("name", c.name).put("phone", c.phone))
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LIST, arr.toString()).apply()
        return true
    }

    fun find(context: Context, query: String): ContactAlias? {
        val key = canonicalKey(query)
        return list(context).firstOrNull { canonicalKey(it.alias) == key || canonicalKey(it.name) == key }
    }

    /** Safe Dialer intent (requires user tap to actually place the call). */
    fun openDialer(context: Context, queryOrNumber: String): Pair<Boolean, String> {
        val resolved = find(context, queryOrNumber)?.phone ?: normalizePhone(queryOrNumber)
            ?: return false to "No saved contact or valid number for \"$queryOrNumber\"."
        return runCatching {
            context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$resolved")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true to "Opened Dialer for $queryOrNumber. Confirm and tap Call yourself."
        }.getOrElse { false to "Couldn't open the Dialer." }
    }

    /** Safe SMS draft intent (requires user tap to send). */
    fun openSmsDraft(context: Context, queryOrNumber: String, body: String): Pair<Boolean, String> {
        val resolved = find(context, queryOrNumber)?.phone ?: normalizePhone(queryOrNumber)
            ?: return false to "No saved contact or valid number for \"$queryOrNumber\"."
        val safeBody = SafetyGuard.redactSecrets(body.trim())
        return runCatching {
            context.startActivity(
                Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$resolved")).apply {
                    putExtra("sms_body", safeBody)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                },
            )
            true to "Opened SMS draft for $queryOrNumber. Confirm and tap Send yourself."
        }.getOrElse { false to "Couldn't open Messages." }
    }
}
