package com.matinee.tv.data.local

import android.content.Context
import android.util.Base64
import com.google.crypto.tink.Aead
import com.google.crypto.tink.KeyTemplates
import com.google.crypto.tink.aead.AeadConfig
import com.google.crypto.tink.integration.android.AndroidKeysetManager
import java.io.IOException
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.KeyStore

/**
 * Provides AES256-GCM AEAD encryption backed by Android Keystore via Google Tink.
 * Includes graceful recovery for API 25 / Fire OS 6 KeyStore corruption quirks.
 */
class TinkAeadProvider(private val context: Context) {

    private companion object {
        const val KEYSET_NAME = "matinee_tink_keyset"
        const val PREF_FILE_NAME = "matinee_tink_prefs"
        const val MASTER_KEY_ALIAS = "matinee_master_key"
        const val MASTER_KEY_URI = "android-keystore://$MASTER_KEY_ALIAS"
        val ASSOCIATED_DATA = "com.matinee.tv.credentials".toByteArray(StandardCharsets.UTF_8)
    }

    @Volatile
    private var aeadInstance: Aead? = null
    private val lock = Any()

    private fun getOrCreateAead(): Aead {
        aeadInstance?.let { return it }
        synchronized(lock) {
            aeadInstance?.let { return it }
            AeadConfig.register()
            val created = try {
                buildAead()
            } catch (e: GeneralSecurityException) {
                resetCorruptedKeyset()
                buildAead()
            } catch (e: IOException) {
                resetCorruptedKeyset()
                buildAead()
            }
            aeadInstance = created
            return created
        }
    }

    @Suppress("DEPRECATION")
    private fun buildAead(): Aead {
        val keysetHandle = AndroidKeysetManager.Builder()
            .withSharedPref(context, KEYSET_NAME, PREF_FILE_NAME)
            .withKeyTemplate(KeyTemplates.get("AES256_GCM"))
            .withMasterKeyUri(MASTER_KEY_URI)
            .build()
            .keysetHandle
        return keysetHandle.getPrimitive(Aead::class.java)
    }

    private fun resetCorruptedKeyset() {
        context.getSharedPreferences(PREF_FILE_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
        try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore")
            keyStore.load(null)
            if (keyStore.containsAlias(MASTER_KEY_ALIAS)) {
                keyStore.deleteEntry(MASTER_KEY_ALIAS)
            }
        } catch (_: Exception) {
            // Best-effort cleanup on older Fire OS KeyStore implementations
        }
    }

    fun encrypt(plaintext: String): String {
        val aead = getOrCreateAead()
        val ciphertext = aead.encrypt(
            plaintext.toByteArray(StandardCharsets.UTF_8),
            ASSOCIATED_DATA
        )
        return Base64.encodeToString(ciphertext, Base64.NO_WRAP)
    }

    fun decrypt(encodedCiphertext: String): String? {
        return try {
            val aead = getOrCreateAead()
            val ciphertext = Base64.decode(encodedCiphertext, Base64.NO_WRAP)
            val plaintext = aead.decrypt(ciphertext, ASSOCIATED_DATA)
            String(plaintext, StandardCharsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }
}
