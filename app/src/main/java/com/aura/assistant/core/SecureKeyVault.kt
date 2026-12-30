package com.aura.assistant.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hardware-backed (where supported) Android Keystore AES-256-GCM vault for AI provider API keys.
 * Adapted pattern from OpenUltron (Apache-2.0) with migrated alias `com.aura.assistant.vault`.
 * Keys never leave this device (allowBackup=false, excluded from cloud backup/device transfer).
 */
class SecureKeyVault(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        gen.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return gen.generateKey()
    }

    fun putKey(providerId: String, value: String): Result<Unit> = synchronized(lock) {
        runCatching {
            val trimmed = value.trim()
            if (trimmed.isEmpty()) {
                prefs.edit().remove(ivKey(providerId)).remove(ctKey(providerId)).apply()
                return@runCatching
            }
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
            prefs.edit()
                .putString(ivKey(providerId), Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
                .putString(ctKey(providerId), Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .commit()
            Unit
        }
    }

    fun getKey(providerId: String): String? = synchronized(lock) {
        val ivB64 = prefs.getString(ivKey(providerId), null) ?: return@synchronized null
        val ctB64 = prefs.getString(ctKey(providerId), null) ?: return@synchronized null
        return@synchronized try {
            val iv = Base64.decode(ivB64, Base64.NO_WRAP)
            val ct = Base64.decode(ctB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        } catch (_: Exception) {
            // Keystore invalidated or corrupted entry — clear safely without leaking data
            prefs.edit().remove(ivKey(providerId)).remove(ctKey(providerId)).apply()
            null
        }
    }

    fun hasKey(providerId: String): Boolean =
        !prefs.getString(ctKey(providerId), null).isNullOrEmpty()

    fun clearAll() = synchronized(lock) {
        prefs.edit().clear().commit()
    }

    fun maskedPreview(providerId: String): String {
        val k = getKey(providerId) ?: return "Not set"
        return if (k.length <= 8) "••••" else "${k.take(4)}••••${k.takeLast(4)}"
    }

    private fun ivKey(id: String) = "iv_$id"
    private fun ctKey(id: String) = "ct_$id"

    private companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "com.aura.assistant.vault"
        const val PREFS_NAME = "aura_secure_vault"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
