package dev.koda.data.library

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey

class SecureTokenCipherTest {
    private fun newKey(): SecretKey = KeyGenerator.getInstance("AES").apply {
        init(256)
    }.generateKey()

    @Test
    fun roundTripEncryptDecryptWorks() {
        val key = newKey()
        val secret = "mc_live_super_secret_token_12345"
        val encrypted = AesGcmEnvelopeCipher.encrypt(secret, key)
        assertTrue(encrypted.startsWith(AesGcmEnvelopeCipher.PREFIX))
        assertNotEquals(secret, encrypted)
        assertEquals(secret, AesGcmEnvelopeCipher.decrypt(encrypted, key))
    }

    @Test
    fun encryptProducesUniqueProviderIvPerCall() {
        val key = newKey()
        val e1 = AesGcmEnvelopeCipher.encrypt("same-token", key)
        val e2 = AesGcmEnvelopeCipher.encrypt("same-token", key)
        assertNotEquals(e1, e2)
        val raw1 = java.util.Base64.getDecoder().decode(e1.removePrefix(AesGcmEnvelopeCipher.PREFIX))
        val raw2 = java.util.Base64.getDecoder().decode(e2.removePrefix(AesGcmEnvelopeCipher.PREFIX))
        assertFalse(raw1.copyOfRange(0, 12).contentEquals(raw2.copyOfRange(0, 12)))
        assertEquals("same-token", AesGcmEnvelopeCipher.decrypt(e1, key))
        assertEquals("same-token", AesGcmEnvelopeCipher.decrypt(e2, key))
    }

    @Test
    fun tamperedCiphertextReturnsEmptyString() {
        val key = newKey()
        val encrypted = AesGcmEnvelopeCipher.encrypt("sensitive-value", key)
        val lastChar = encrypted.last()
        val flipped = if (lastChar == 'A') 'B' else 'A'
        val tampered = encrypted.dropLast(1) + flipped
        assertEquals("", AesGcmEnvelopeCipher.decrypt(tampered, key))
    }

    @Test
    fun wrongKeyReturnsEmptyString() {
        val encrypted = AesGcmEnvelopeCipher.encrypt("sensitive-value", newKey())
        assertEquals("", AesGcmEnvelopeCipher.decrypt(encrypted, newKey()))
    }

    @Test
    fun blankAndLegacyPlaintextHandledCleanly() {
        val key = newKey()
        assertEquals("", AesGcmEnvelopeCipher.encrypt("", key))
        assertEquals("", AesGcmEnvelopeCipher.decrypt("", key))
        assertEquals("", AesGcmEnvelopeCipher.decrypt(null, key))
        assertEquals("legacy_plain_token", AesGcmEnvelopeCipher.decrypt("legacy_plain_token", key))
    }
}
