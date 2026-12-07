package com.yasinjahantigh.logarhythm.data.sync

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores the sync room bearer secret encrypted with a hardware-backed Android Keystore AES-256-GCM key.
 * Plaintext secrets never touch DataStore, logs, or JSON backups.
 */
@Singleton
class SyncKeyStore @Inject constructor(
    @ApplicationContext context: Context
) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun hasSecret(): Boolean = !prefs.getString(KEY_CIPHERTEXT, null).isNullOrBlank()

    fun saveSecret(secret: String) {
        saveEncrypted(KEY_CIPHERTEXT, secret)
    }

    fun loadSecret(): String? = loadEncrypted(KEY_CIPHERTEXT)

    fun clear() {
        prefs.edit().remove(KEY_CIPHERTEXT).apply()
    }

    fun saveAccountAuthToken(token: String) {
        saveEncrypted(KEY_ACCOUNT_TOKEN, token)
    }

    fun loadAccountAuthToken(): String? = loadEncrypted(KEY_ACCOUNT_TOKEN)

    fun saveRecoveryCode(code: String) {
        saveEncrypted(KEY_RECOVERY_CODE, code)
    }

    fun loadRecoveryCode(): String? = loadEncrypted(KEY_RECOVERY_CODE)

    fun clearAccountSecrets() {
        prefs.edit().remove(KEY_ACCOUNT_TOKEN).remove(KEY_RECOVERY_CODE).apply()
    }

    private fun saveEncrypted(prefKey: String, value: String) {
        val trimmed = value.trim()
        if (trimmed.isBlank()) {
            prefs.edit().remove(prefKey).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.doFinal(trimmed.toByteArray(Charsets.UTF_8))
        val payload = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
            SEPARATOR + Base64.encodeToString(encrypted, Base64.NO_WRAP)
        prefs.edit().putString(prefKey, payload).apply()
    }

    private fun loadEncrypted(prefKey: String): String? {
        val payload = prefs.getString(prefKey, null) ?: return null
        val parts = payload.split(SEPARATOR)
        if (parts.size != 2) {
            prefs.edit().remove(prefKey).apply()
            return null
        }
        return try {
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val encrypted = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, existingKey() ?: return null, GCMParameterSpec(128, iv))
            String(cipher.doFinal(encrypted), Charsets.UTF_8)
        } catch (_: Exception) {
            prefs.edit().remove(prefKey).apply()
            null
        }
    }

    private fun secretKey(): SecretKey {
        existingKey()?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(KEY_ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun existingKey(): SecretKey? = try {
        val store = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        (store.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
    } catch (_: Exception) {
        null
    }

    private companion object {
        const val PREFS_NAME = "sync_secrets"
        const val KEY_CIPHERTEXT = "room_secret_ciphertext"
        const val KEY_ACCOUNT_TOKEN = "account_token_ciphertext"
        const val KEY_RECOVERY_CODE = "recovery_code_ciphertext"
        const val KEY_ALIAS = "logarhythm_sync_room_key"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val SEPARATOR = ":"
    }
}
