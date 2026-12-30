package dev.koda.data.library

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import java.security.InvalidKeyException
import java.security.KeyStore
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Pure-JVM AES-256-GCM envelope helper used by [SecureTokenCipher] and unit tests.
 * Format: "enc:v1:<base64(12-byte IV || ciphertext+16-byte tag)>"
 */
object AesGcmEnvelopeCipher {
    const val PREFIX = "enc:v1:"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_LENGTH_BYTES = 12
    private const val TAG_LENGTH_BITS = 128

    fun encrypt(plain: String, key: SecretKey): String {
        if (plain.isEmpty()) return ""
        val cipher = Cipher.getInstance(TRANSFORMATION)
        // AndroidKeyStore keys require provider-generated IVs when randomized encryption is enabled.
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        require(iv != null && iv.size == IV_LENGTH_BYTES) {
            "Unexpected GCM IV length: ${iv?.size ?: 0}"
        }
        val ciphertext = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        val combined = ByteArray(iv.size + ciphertext.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(ciphertext, 0, combined, iv.size, ciphertext.size)
        return PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    /**
     * Decrypts an encrypted envelope. Returns "" on tampered/invalid ciphertext,
     * and passes legacy plaintext through unchanged so existing installs keep working
     * until their next save re-encrypts the value.
     */
    fun decrypt(stored: String?, key: SecretKey): String {
        if (stored.isNullOrEmpty()) return ""
        if (!stored.startsWith(PREFIX)) return stored
        return try {
            val encoded = stored.removePrefix(PREFIX)
            val combined = Base64.getDecoder().decode(encoded)
            if (combined.size <= IV_LENGTH_BYTES) return ""
            val iv = combined.copyOfRange(0, IV_LENGTH_BYTES)
            val ciphertext = combined.copyOfRange(IV_LENGTH_BYTES, combined.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
            String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}

@Singleton
class SecureTokenCipher @Inject constructor() {
    @Volatile
    private var cachedKey: SecretKey? = null

    fun encrypt(plain: String): String {
        if (plain.isBlank()) return ""
        val key = getOrCreateKey() ?: run {
            Log.w(TAG, "Keystore key unavailable; cannot encrypt credential.")
            return ""
        }
        return try {
            AesGcmEnvelopeCipher.encrypt(plain, key)
        } catch (e: InvalidKeyException) {
            Log.w(TAG, "Keystore key invalidated; regenerating key and retrying.", e)
            val regenerated = regenerateKey() ?: return ""
            runCatching { AesGcmEnvelopeCipher.encrypt(plain, regenerated) }
                .onFailure { Log.w(TAG, "Retry encryption failed.", it) }
                .getOrDefault("")
        } catch (e: Exception) {
            Log.w(TAG, "Credential encryption failed.", e)
            ""
        }
    }

    fun decrypt(stored: String?): String {
        if (stored.isNullOrBlank()) return ""
        if (!stored.startsWith(AesGcmEnvelopeCipher.PREFIX)) return stored
        val key = getOrCreateKey() ?: return ""
        return AesGcmEnvelopeCipher.decrypt(stored, key)
    }

    private fun regenerateKey(): SecretKey? = synchronized(this) {
        cachedKey = null
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                keyStore.deleteEntry(KEY_ALIAS)
            }
        }
        getOrCreateKey()
    }

    private fun getOrCreateKey(): SecretKey? {
        cachedKey?.let { return it }
        return synchronized(this) {
            cachedKey?.let { return@synchronized it }
            runCatching {
                val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
                val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
                if (existing != null) {
                    cachedKey = existing
                    return@runCatching existing
                }
                val generator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_AES,
                    ANDROID_KEYSTORE
                )
                val spec = KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256)
                    .setRandomizedEncryptionRequired(true)
                    .build()
                generator.init(spec)
                generator.generateKey().also { cachedKey = it }
            }.onFailure {
                Log.w(TAG, "Failed to get or create keystore key.", it)
            }.getOrNull()
        }
    }

    companion object {
        private const val TAG = "SecureTokenCipher"
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "koda_auth_tokens_v1"
    }
}
