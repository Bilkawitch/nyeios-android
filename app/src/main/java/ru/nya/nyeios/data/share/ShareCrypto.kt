package ru.nya.nyeios.data.share

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Blob-формат обмена:
 *   "NY1" (3) || nonce (12) || AES-256-GCM(ciphertext || tag 16)
 * AAD = ASCII("NYEIOS-SHARE-V1|" + id). Открытый текст перед шифрованием сжимается gzip.
 *
 * Распаковка ограничена [ShareProtocol.MAX_PLAIN_BYTES] жёстким счётчиком (защита от zip-бомбы),
 * без чтения всего потока в память до проверки размера.
 */
object ShareCrypto {

    class FormatException(message: String) : Exception(message)

    private const val GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val MAGIC_BYTES = 3

    fun generateId(random: SecureRandom = SecureRandom()): String =
        ShareProtocol.base64UrlEncode(ByteArray(ShareProtocol.ID_BYTES).also(random::nextBytes))

    fun generateKey(random: SecureRandom = SecureRandom()): ByteArray =
        ByteArray(ShareProtocol.KEY_BYTES).also(random::nextBytes)

    fun encryptBlob(
        id: String,
        key: ByteArray,
        plaintext: ByteArray,
        nonce: ByteArray? = null
    ): ByteArray {
        validateIdAndKey(id, key)
        if (plaintext.size > ShareProtocol.MAX_PLAIN_BYTES) {
            throw FormatException("plaintext too large")
        }
        val compressed = gzipBytes(plaintext)
        if (compressed.size + MAGIC_BYTES + ShareProtocol.NONCE_BYTES + 16 > ShareProtocol.MAX_BLOB_BYTES) {
            throw FormatException("blob too large")
        }
        val effectiveNonce = nonce ?: ByteArray(ShareProtocol.NONCE_BYTES).also(SecureRandom()::nextBytes)
        if (effectiveNonce.size != ShareProtocol.NONCE_BYTES) {
            throw FormatException("malformed nonce")
        }
        return sealCompressed(id, key, compressed, effectiveNonce)
    }

    /** Шифрует уже сжатые байты; отдельно для тестовых векторов и проверки лимитов. */
    internal fun sealCompressed(
        id: String,
        key: ByteArray,
        compressed: ByteArray,
        nonce: ByteArray
    ): ByteArray {
        validateIdAndKey(id, key)
        if (nonce.size != ShareProtocol.NONCE_BYTES) throw FormatException("malformed nonce")
        val ciphertext = try {
            Cipher.getInstance(GCM_TRANSFORMATION).run {
                init(
                    Cipher.ENCRYPT_MODE,
                    SecretKeySpec(key, "AES"),
                    GCMParameterSpec(ShareProtocol.GCM_TAG_BITS, nonce)
                )
                updateAAD(ShareProtocol.aad(id))
                doFinal(compressed)
            }
        } catch (e: GeneralSecurityException) {
            throw FormatException("encryption failed")
        }
        val out = ByteArray(MAGIC_BYTES + ShareProtocol.NONCE_BYTES + ciphertext.size)
        ShareProtocol.BLOB_MAGIC.toByteArray(Charsets.US_ASCII).copyInto(out, 0)
        nonce.copyInto(out, MAGIC_BYTES)
        ciphertext.copyInto(out, MAGIC_BYTES + ShareProtocol.NONCE_BYTES)
        if (out.size > ShareProtocol.MAX_BLOB_BYTES) throw FormatException("blob too large")
        return out
    }

    fun decryptBlob(id: String, key: ByteArray, blob: ByteArray): ByteArray {
        validateIdAndKey(id, key)
        if (blob.size < MAGIC_BYTES + ShareProtocol.NONCE_BYTES + 16) {
            throw FormatException("blob too short")
        }
        if (blob.size > ShareProtocol.MAX_BLOB_BYTES) throw FormatException("blob too large")
        val magic = blob.copyOfRange(0, MAGIC_BYTES).toString(Charsets.US_ASCII)
        if (magic != ShareProtocol.BLOB_MAGIC) throw FormatException("bad magic")

        val nonce = blob.copyOfRange(MAGIC_BYTES, MAGIC_BYTES + ShareProtocol.NONCE_BYTES)
        val ciphertext = blob.copyOfRange(MAGIC_BYTES + ShareProtocol.NONCE_BYTES, blob.size)
        val compressed = try {
            Cipher.getInstance(GCM_TRANSFORMATION).run {
                init(
                    Cipher.DECRYPT_MODE,
                    SecretKeySpec(key, "AES"),
                    GCMParameterSpec(ShareProtocol.GCM_TAG_BITS, nonce)
                )
                updateAAD(ShareProtocol.aad(id))
                doFinal(ciphertext)
            }
        } catch (e: GeneralSecurityException) {
            throw FormatException("authentication failed")
        }
        return try {
            gunzipBounded(compressed, ShareProtocol.MAX_PLAIN_BYTES)
        } catch (e: FormatException) {
            throw e
        } catch (e: IOException) {
            throw FormatException("corrupted gzip stream")
        }
    }

    internal fun gzipBytes(plaintext: ByteArray): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(plaintext) }
        return out.toByteArray()
    }

    /** Потоковая распаковка с жёстким лимитом; при превышении бросает [FormatException]. */
    internal fun gunzipBounded(
        compressed: ByteArray,
        maxBytes: Int = ShareProtocol.MAX_PLAIN_BYTES
    ): ByteArray {
        GZIPInputStream(ByteArrayInputStream(compressed)).use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(8 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                total += read
                if (total > maxBytes) {
                    throw FormatException("decompressed payload too large")
                }
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun validateIdAndKey(id: String, key: ByteArray) {
        if (!ShareProtocol.isValidId(id)) throw FormatException("malformed id")
        if (key.size != ShareProtocol.KEY_BYTES) throw FormatException("malformed key")
    }
}
