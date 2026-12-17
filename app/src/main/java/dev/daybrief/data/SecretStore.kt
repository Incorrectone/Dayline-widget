package dev.daybrief.data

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
 * Hardware-backed encrypted storage for API keys and credentials using Android Keystore (AES-256-GCM).
 * Ciphertext (12-byte IV + encrypted bytes) is stored in private SharedPreferences; keys never touch plaintext prefs.
 */
object SecretStore {
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "daybrief_secrets_v1"
    private const val PREFS_FILE = "secrets_enc"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    const val KEY_FLIGHT_API = "flight_api_key"
    const val KEY_GEMINI_API = "gemini_api_key"
    private const val LEGACY_AIRLABS_KEY = "airlabs_api_key"

    fun getFlightKey(context: Context): String? =
        get(context, KEY_FLIGHT_API) ?: get(context, LEGACY_AIRLABS_KEY)

    fun setFlightKey(context: Context, value: String?) {
        set(context, KEY_FLIGHT_API, value)
        if (value.isNullOrBlank()) set(context, LEGACY_AIRLABS_KEY, null)
    }

    fun get(context: Context, name: String): String? {
        val encoded = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE).getString(name, null)
            ?: return null
        return runCatching {
            val raw = Base64.decode(encoded, Base64.NO_WRAP)
            if (raw.size <= IV_BYTES) return null
            val iv = raw.copyOfRange(0, IV_BYTES)
            val cipherBytes = raw.copyOfRange(IV_BYTES, raw.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(TAG_BITS, iv))
            String(cipher.doFinal(cipherBytes), Charsets.UTF_8).takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    fun set(context: Context, name: String, value: String?) {
        val prefs = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
        val clean = value?.trim().orEmpty()
        if (clean.isEmpty()) {
            prefs.edit().remove(name).apply()
            return
        }
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val iv = cipher.iv
        val encrypted = cipher.doFinal(clean.toByteArray(Charsets.UTF_8))
        val payload = ByteArray(iv.size + encrypted.size)
        System.arraycopy(iv, 0, payload, 0, iv.size)
        System.arraycopy(encrypted, 0, payload, iv.size, encrypted.size)
        val encoded = Base64.encodeToString(payload, Base64.NO_WRAP)
        prefs.edit().putString(name, encoded).apply()
    }

    fun maskedHint(secret: String?): String? {
        val clean = secret?.trim().orEmpty()
        if (clean.isEmpty()) return null
        return if (clean.length <= 4) "••••" else "••••${clean.takeLast(4)}"
    }

    private fun getOrCreateKey(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
        (ks.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER).run {
            init(spec)
            generateKey()
        }
    }
}
