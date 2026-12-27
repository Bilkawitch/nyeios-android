package ru.nya.nyeios

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import ru.nya.nyeios.data.share.ShareCrypto
import ru.nya.nyeios.data.share.ShareProtocol

/**
 * Blob-формат `NY1` + nonce(12) + AES-256-GCM, AAD с id, gzip с ограничением распаковки.
 */
class ShareCryptoTest {

    private val id = ShareProtocol.base64UrlEncode(ByteArray(16) { 0x22 })
    private val key = ByteArray(32) { (it * 7 + 3).toByte() }
    private val plaintext = """{"schema":1,"app":"NyEIOS","exportedAt":1}""".toByteArray(Charsets.UTF_8)

    @Test
    fun roundTripRestoresPlaintext() {
        val blob = ShareCrypto.encryptBlob(id, key, plaintext)
        assertTrue(blob.size >= 3 + 12 + 16)
        assertEquals('N'.code.toByte(), blob[0])
        assertEquals('Y'.code.toByte(), blob[1])
        assertEquals('1'.code.toByte(), blob[2])
        assertArrayEquals(plaintext, ShareCrypto.decryptBlob(id, key, blob))
    }

    @Test
    fun fixedNonceIsEmbeddedAfterMagic() {
        val nonce = ByteArray(12) { (it + 10).toByte() }
        val blob = ShareCrypto.encryptBlob(id, key, plaintext, nonce)
        assertArrayEquals(nonce, blob.copyOfRange(3, 15))
    }

    @Test
    fun wrongKeyFailsAuthentication() {
        val blob = ShareCrypto.encryptBlob(id, key, plaintext)
        val otherKey = key.copyOf().also { it[0] = (it[0] + 1).toByte() }
        assertFormatFailure { ShareCrypto.decryptBlob(id, otherKey, blob) }
    }

    @Test
    fun wrongIdInAadFailsAuthentication() {
        val blob = ShareCrypto.encryptBlob(id, key, plaintext)
        val otherId = ShareProtocol.base64UrlEncode(ByteArray(16) { 0x33 })
        assertFormatFailure { ShareCrypto.decryptBlob(otherId, key, blob) }
    }

    @Test
    fun tamperedCiphertextOrTagFails() {
        val blob = ShareCrypto.encryptBlob(id, key, plaintext)
        val tampered = blob.copyOf().also { it[it.lastIndex] = (it[it.lastIndex] + 1).toByte() }
        assertFormatFailure { ShareCrypto.decryptBlob(id, key, tampered) }
    }

    @Test
    fun malformedBlobsAreRejected() {
        assertFormatFailure { ShareCrypto.decryptBlob(id, key, ByteArray(0)) }
        assertFormatFailure { ShareCrypto.decryptBlob(id, key, "NY1".toByteArray()) }
        assertFormatFailure { ShareCrypto.decryptBlob(id, key, "NY2".toByteArray() + ByteArray(40)) }
        assertFormatFailure {
            ShareCrypto.decryptBlob(id, key, ShareCrypto.encryptBlob(id, key, plaintext).copyOfRange(0, 20))
        }
    }

    @Test
    fun blobOverServerLimitIsRejectedOnEncrypt() {
        // Несжимаемые случайные байты: gzip почти не уменьшит, blob превысит 512 КиБ.
        val random = java.util.Random(42).let { r -> ByteArray(ShareProtocol.MAX_PLAIN_BYTES) { r.nextInt().toByte() } }
        val failure = runCatching { ShareCrypto.encryptBlob(id, key, random) }.exceptionOrNull()
        assertTrue(failure is ShareCrypto.FormatException)
    }

    @Test
    fun gzipBombIsRejectedWithoutReadingAllBytes() {
        val bomb = ShareCrypto.gzipBytes(ByteArray(4 * 1024 * 1024))
        val nonce = ByteArray(12) { 1 }
        val blob = ShareCrypto.sealCompressed(id, key, bomb, nonce)

        val error = runCatching { ShareCrypto.decryptBlob(id, key, blob) }.exceptionOrNull()
        assertTrue(error is ShareCrypto.FormatException)
        assertTrue(error!!.message.orEmpty().contains("too large"))
    }

    @Test
    fun encryptRejectsBadIdAndKeySizes() {
        assertFormatFailure { ShareCrypto.encryptBlob("short", key, plaintext) }
        assertFormatFailure { ShareCrypto.encryptBlob(id, ByteArray(31), plaintext) }
    }

    @Test
    fun generatedIdsAndKeysAreCanonical() {
        val genId = ShareCrypto.generateId()
        val genKey = ShareCrypto.generateKey()
        assertTrue(ShareProtocol.ID_REGEX.matches(genId))
        assertEquals(32, genKey.size)
        assertEquals(22, genId.length)
    }

    private fun assertFormatFailure(block: () -> Unit) {
        try {
            block()
            fail("Expected ShareCrypto.FormatException")
        } catch (expected: ShareCrypto.FormatException) {
            // ok
        }
    }
}
