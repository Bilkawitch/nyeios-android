package ru.nya.nyeios.data.share

/**
 * Готовый пакет отправителя: id, ключ, URI для QR и шифротекст для POST.
 */
data class ShareDraft(
    val id: String,
    val key: ByteArray,
    val qrUri: String,
    val blob: ByteArray
)

object SharePackage {
    fun createDraft(
        payload: SharePayload,
        id: String = ShareCrypto.generateId(),
        key: ByteArray = ShareCrypto.generateKey(),
        nonce: ByteArray? = null
    ): ShareDraft {
        val json = SharePayloadCodec.encode(payload)
        val blob = ShareCrypto.encryptBlob(id, key, json.toByteArray(Charsets.UTF_8), nonce)
        return ShareDraft(
            id = id,
            key = key,
            qrUri = ShareProtocol.buildQrUri(id, key),
            blob = blob
        )
    }
}

enum class ShareClaimError {
    INVALID_CODE,
    NOT_FOUND,
    INTERRUPTED,
    NETWORK,
    RATE_LIMITED,
    OVERLOADED,
    SERVER_ERROR,
    CORRUPTED,
    TOO_LARGE,
    UNSUPPORTED,
    GROUP_MISMATCH
}

sealed interface ShareClaimResult {
    data class Success(val id: String, val payload: SharePayload) : ShareClaimResult
    data class Failure(
        val error: ShareClaimError,
        val retryAfterSeconds: Long? = null
    ) : ShareClaimResult
}

/**
 * Операции получателя/отправителя поверх [ShareTransport].
 * GET на сервере выжигает blob, поэтому сетевой обрыв трактуется как [ShareClaimError.INTERRUPTED].
 */
class ShareRepository(private val transport: ShareTransport) {

    suspend fun publish(draft: ShareDraft): ShareApiResult<Unit> =
        transport.post(draft.id, draft.blob)

    suspend fun checkExists(id: String): ShareApiResult<Boolean> =
        transport.head(id)

    suspend fun cancel(id: String): ShareApiResult<Unit> =
        transport.delete(id)

    /**
     * Забирает и расшифровывает пакет. Если [ownGroup] — уже зарегистрированная группа
     * получателя и она не совпадает с группой отправителя, возвращается
     * [ShareClaimError.GROUP_MISMATCH] (импорт не выполняется).
     */
    suspend fun claim(rawQrUri: String, ownGroup: String? = null): ShareClaimResult {
        val qr = ShareProtocol.parseQrUri(rawQrUri)
            ?: return ShareClaimResult.Failure(ShareClaimError.INVALID_CODE)

        val blob = when (val result = transport.get(qr.id)) {
            is ShareApiResult.Success -> result.value
            is ShareApiResult.Failure -> return ShareClaimResult.Failure(
                error = when (result.kind) {
                    ShareApiFailure.INVALID_ID -> ShareClaimError.INVALID_CODE
                    ShareApiFailure.NOT_FOUND -> ShareClaimError.NOT_FOUND
                    ShareApiFailure.NETWORK -> ShareClaimError.INTERRUPTED
                    ShareApiFailure.RATE_LIMITED -> ShareClaimError.RATE_LIMITED
                    ShareApiFailure.SERVER_UNAVAILABLE -> ShareClaimError.OVERLOADED
                    ShareApiFailure.UNEXPECTED,
                    ShareApiFailure.BAD_REQUEST,
                    ShareApiFailure.CONFLICT,
                    ShareApiFailure.TOO_LARGE,
                    ShareApiFailure.UNSUPPORTED_TYPE -> ShareClaimError.SERVER_ERROR
                },
                retryAfterSeconds = result.retryAfterSeconds
            )
        }

        val plaintext = try {
            ShareCrypto.decryptBlob(qr.id, qr.key, blob)
        } catch (e: ShareCrypto.FormatException) {
            val error = if (e.message.orEmpty().contains("too large")) {
                ShareClaimError.TOO_LARGE
            } else {
                ShareClaimError.CORRUPTED
            }
            return ShareClaimResult.Failure(error)
        } catch (e: Exception) {
            return ShareClaimResult.Failure(ShareClaimError.CORRUPTED)
        }

        val payload = SharePayloadCodec.decode(plaintext.toString(Charsets.UTF_8))
            ?: return ShareClaimResult.Failure(ShareClaimError.UNSUPPORTED)
        if (ShareGroupPolicy.isMismatch(payload, ownGroup)) {
            return ShareClaimResult.Failure(ShareClaimError.GROUP_MISMATCH)
        }
        return ShareClaimResult.Success(id = qr.id, payload = payload)
    }
}
