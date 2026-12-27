package ru.nya.nyeios.data.share

import java.util.Base64

/**
 * Контракт QR-обмена: канонические представления id/key, AAD и URI.
 *
 * id  — 16 случайных байт в Base64url без padding (22 ASCII-символа).
 * key — 32 случайных байта в Base64url без padding (43 ASCII-символа).
 * AAD — ASCII-байты "NYEIOS-SHARE-V1|" + канонический id.
 */
object ShareProtocol {

    const val PROTOCOL_VERSION = 1
    const val AAD_PREFIX = "NYEIOS-SHARE-V1|"
    const val BLOB_MAGIC = "NY1"
    const val ID_BYTES = 16
    const val ID_CHARS = 22
    const val KEY_BYTES = 32
    const val KEY_CHARS = 43
    const val NONCE_BYTES = 12
    const val GCM_TAG_BITS = 128
    const val MAX_BLOB_BYTES = 512 * 1024
    const val MAX_PLAIN_BYTES = 2 * 1024 * 1024
    const val TTL_SECONDS = 180
    const val QR_URI_PREFIX = "nyeios://share/"

    val ID_REGEX = Regex("^[A-Za-z0-9_-]{22}$")
    val KEY_REGEX = Regex("^[A-Za-z0-9_-]{43}$")
    private val QR_URI_REGEX = Regex("^nyeios://share/([A-Za-z0-9_-]{22})#([A-Za-z0-9_-]{43})$")
    private val BASE64URL_REGEX = Regex("^[A-Za-z0-9_-]+$")

    data class ShareQrCode(val id: String, val key: ByteArray) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other !is ShareQrCode) return false
            return id == other.id && key.contentEquals(other.key)
        }

        override fun hashCode(): Int = 31 * id.hashCode() + key.contentHashCode()
    }

    fun isValidId(id: String): Boolean = ID_REGEX.matches(id)

    fun base64UrlEncode(bytes: ByteArray): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    /** Строгий Base64url без padding; при любом отклонении возвращает null. */
    fun base64UrlDecodeStrict(text: String): ByteArray? {
        if (text.isEmpty() || !BASE64URL_REGEX.matches(text)) return null
        if (text.length % 4 == 1) return null
        return try {
            Base64.getUrlDecoder().decode(text)
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun aad(id: String): ByteArray {
        require(isValidId(id)) { "Malformed share id" }
        return (AAD_PREFIX + id).toByteArray(Charsets.US_ASCII)
    }

    fun buildQrUri(id: String, key: ByteArray): String {
        require(isValidId(id)) { "Malformed share id" }
        require(key.size == KEY_BYTES) { "Malformed share key" }
        return QR_URI_PREFIX + id + "#" + base64UrlEncode(key)
    }

    fun parseQrUri(raw: String): ShareQrCode? {
        val text = raw.trim()
        val match = QR_URI_REGEX.matchEntire(text) ?: return null
        val id = match.groupValues[1]
        val keyText = match.groupValues[2]
        val key = base64UrlDecodeStrict(keyText) ?: return null
        if (key.size != KEY_BYTES) return null
        return ShareQrCode(id = id, key = key)
    }
}
