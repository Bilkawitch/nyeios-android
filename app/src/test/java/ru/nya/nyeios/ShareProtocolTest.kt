package ru.nya.nyeios

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.share.ShareProtocol

/**
 * Контракт QR-кода обмена: канонические id/key длины, AAD, разбор и сборка URI.
 */
class ShareProtocolTest {

    private val id = ShareProtocol.base64UrlEncode(ByteArray(16) { 0x11 })
    private val keyBytes = ByteArray(32) { (it + 1).toByte() }
    private val key = ShareProtocol.base64UrlEncode(keyBytes)

    @Test
    fun canonicalEncodingsHaveFixedLengths() {
        assertEquals(22, id.length)
        assertEquals(43, key.length)
        assertTrue(ShareProtocol.ID_REGEX.matches(id))
        assertTrue(ShareProtocol.KEY_REGEX.matches(key))
    }

    @Test
    fun aadIsAsciiPrefixPlusCanonicalId() {
        val expected = "NYEIOS-SHARE-V1|$id".toByteArray(Charsets.US_ASCII)
        assertArrayEquals(expected, ShareProtocol.aad(id))
    }

    @Test
    fun aadRejectsMalformedId() {
        val bad = runCatching { ShareProtocol.aad("short") }
        assertTrue(bad.isFailure)
    }

    @Test
    fun qrUriRoundTrip() {
        val uri = ShareProtocol.buildQrUri(id, keyBytes)
        assertEquals("nyeios://share/$id#$key", uri)

        val parsed = ShareProtocol.parseQrUri("  $uri \n")
        assertNotNull(parsed)
        assertEquals(id, parsed!!.id)
        assertArrayEquals(keyBytes, parsed.key)
    }

    @Test
    fun parseRejectsForeignOrMalformedUris() {
        assertNull(ShareProtocol.parseQrUri(""))
        assertNull(ShareProtocol.parseQrUri("https://example.org/share/$id#$key"))
        assertNull(ShareProtocol.parseQrUri("nyeios://share/$id")) // нет ключа
        assertNull(ShareProtocol.parseQrUri("nyeios://share/$id#$key/extra"))
        assertNull(ShareProtocol.parseQrUri("nyeios://share/short#$key"))
        assertNull(ShareProtocol.parseQrUri("nyeios://share/$id#short"))
        assertNull(ShareProtocol.parseQrUri("nyeios://share/$id#$key=")) // padding запрещён
        assertNull(ShareProtocol.parseQrUri("nyeios://share/$id#${key.dropLast(1)}+"))
        assertNull(ShareProtocol.parseQrUri("nyeios://other/$id#$key"))
    }

    @Test
    fun parseRejectsKeyThatDecodesToWrongLength() {
        // 42 и 44 символа не дают 32 байта
        assertNull(ShareProtocol.parseQrUri("nyeios://share/$id#${key.dropLast(1)}"))
        assertNull(ShareProtocol.parseQrUri("nyeios://share/$id#${key}A"))
    }

    @Test
    fun strictBase64UrlDecodeRejectsPaddingAndInvalidAlphabet() {
        assertNull(ShareProtocol.base64UrlDecodeStrict("$key="))
        assertNull(ShareProtocol.base64UrlDecodeStrict("$key+"))
        assertNull(ShareProtocol.base64UrlDecodeStrict("$key/"))
        assertNotNull(ShareProtocol.base64UrlDecodeStrict(key))
    }

    @Test
    fun idValidationRejectsBadLengthsAndCharacters() {
        assertTrue(ShareProtocol.isValidId(id))
        assertFalse(ShareProtocol.isValidId(id.dropLast(1)))
        assertFalse(ShareProtocol.isValidId("$id="))
        assertFalse(ShareProtocol.isValidId(id.dropLast(1) + "+"))
        assertFalse(ShareProtocol.isValidId(id.dropLast(1) + " "))
    }
}
