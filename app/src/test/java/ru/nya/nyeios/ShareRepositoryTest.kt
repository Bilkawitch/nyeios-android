package ru.nya.nyeios

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.nya.nyeios.data.history.ScoreHistoryCodec
import ru.nya.nyeios.data.history.ScoreHistoryPoint
import ru.nya.nyeios.data.share.ShareApiFailure
import ru.nya.nyeios.data.share.ShareApiResult
import ru.nya.nyeios.data.share.ShareClaimError
import ru.nya.nyeios.data.share.ShareClaimResult
import ru.nya.nyeios.data.share.SharePackage
import ru.nya.nyeios.data.share.SharePayload
import ru.nya.nyeios.data.share.SharePayloadCodec
import ru.nya.nyeios.data.share.ShareRepository
import ru.nya.nyeios.data.share.ShareTransport

/**
 * Сценарий отправитель/получатель поверх абстрактного транспорта: публикация, опрос,
 * получение и расшифровка, отмена, маппинг ошибок.
 */
class ShareRepositoryTest {

    private val payload = SharePayload(
        exportedAtMs = 1_800_000_000_000L,
        schedule = null,
        scoreHistory = ScoreHistoryCodec.ExportPayload(
            schema = ScoreHistoryCodec.SCHEMA_VERSION,
            app = ScoreHistoryCodec.APP_NAME,
            exportedAtMs = 1_800_000_000_000L,
            group = "23АН-о-41",
            points = listOf(
                ScoreHistoryPoint(
                    recordedAtMs = 1_700_000_000_000L,
                    group = "23АН-о-41",
                    termNum = 7,
                    subject = "Математика",
                    controlType = "Экзамен",
                    scores = mapOf("finalScore" to "90")
                )
            )
        )
    )

    private class FakeTransport : ShareTransport {
        var stored: ByteArray? = null
        var storedId: String? = null
        var postFailure: ShareApiFailure? = null
        var getOverride: ShareApiResult<ByteArray>? = null
        var headExists: Boolean = true
        var deleted = false
        var getCalls = 0

        override suspend fun post(id: String, blob: ByteArray): ShareApiResult<Unit> {
            postFailure?.let { return ShareApiResult.Failure(it) }
            storedId = id
            stored = blob
            return ShareApiResult.Success(Unit)
        }

        override suspend fun get(id: String): ShareApiResult<ByteArray> {
            getCalls++
            getOverride?.let { return it }
            val blob = stored
            return if (blob != null && id == storedId) {
                stored = null
                ShareApiResult.Success(blob)
            } else {
                ShareApiResult.Failure(ShareApiFailure.NOT_FOUND)
            }
        }

        override suspend fun head(id: String): ShareApiResult<Boolean> {
            return ShareApiResult.Success(headExists && stored != null && id == storedId)
        }

        override suspend fun delete(id: String): ShareApiResult<Unit> {
            deleted = true
            stored = null
            return ShareApiResult.Success(Unit)
        }
    }

    @Test
    fun publishThenClaimRestoresPayload() = runBlocking {
        val transport = FakeTransport()
        val repo = ShareRepository(transport)
        val draft = SharePackage.createDraft(payload)

        assertTrue(draft.id.length == 22)
        assertTrue(draft.key.size == 32)
        assertTrue(draft.qrUri.startsWith("nyeios://share/${draft.id}#"))

        val published = repo.publish(draft)
        assertTrue(published is ShareApiResult.Success)
        assertTrue(repo.checkExists(draft.id) as ShareApiResult.Success<Boolean> == ShareApiResult.Success(true))

        val claimed = repo.claim(draft.qrUri)
        assertTrue(claimed is ShareClaimResult.Success)
        claimed as ShareClaimResult.Success
        assertEquals(draft.id, claimed.id)
        assertEquals(payload, claimed.payload)
        // burn-after-read: повторный GET даёт NOT_FOUND
        val second = repo.claim(draft.qrUri)
        assertEquals(ShareClaimError.NOT_FOUND, (second as ShareClaimResult.Failure).error)
    }

    @Test
    fun claimRejectsBadUriWithoutNetwork() = runBlocking {
        val transport = FakeTransport()
        val repo = ShareRepository(transport)
        val result = repo.claim("https://evil.example/whatever")
        assertEquals(ShareClaimError.INVALID_CODE, (result as ShareClaimResult.Failure).error)
        assertEquals(0, transport.getCalls)
    }

    @Test
    fun claimWrongKeyReportsCorrupted() = runBlocking {
        val transport = FakeTransport()
        val repo = ShareRepository(transport)
        val draft = SharePackage.createDraft(payload)
        repo.publish(draft)
        // Подменяем ключ в QR (same id, другая ссылка)
        val otherKey = SharePackage.createDraft(payload.copy(scoreHistory = null)).key
        val otherDraft = SharePackage.createDraft(payload)
        val tamperedUri = "nyeios://share/${draft.id}#${ru.nya.nyeios.data.share.ShareProtocol.base64UrlEncode(otherDraft.key)}"
        assertTrue(otherKey.isNotEmpty())

        val result = repo.claim(tamperedUri)
        assertEquals(ShareClaimError.CORRUPTED, (result as ShareClaimResult.Failure).error)
    }

    @Test
    fun claimMapsNotFoundAndNetworkInterruption() = runBlocking {
        val transport = FakeTransport()
        transport.getOverride = ShareApiResult.Failure(ShareApiFailure.NOT_FOUND)
        val repo = ShareRepository(transport)
        val uri = SharePackage.createDraft(payload).qrUri

        assertEquals(
            ShareClaimError.NOT_FOUND,
            (repo.claim(uri) as ShareClaimResult.Failure).error
        )

        transport.getOverride = ShareApiResult.Failure(ShareApiFailure.NETWORK)
        assertEquals(
            ShareClaimError.INTERRUPTED,
            (repo.claim(uri) as ShareClaimResult.Failure).error
        )

        transport.getOverride = ShareApiResult.Failure(ShareApiFailure.RATE_LIMITED, retryAfterSeconds = 3)
        val limited = repo.claim(uri) as ShareClaimResult.Failure
        assertEquals(ShareClaimError.RATE_LIMITED, limited.error)
        assertEquals(3L, limited.retryAfterSeconds)

        transport.getOverride = ShareApiResult.Failure(ShareApiFailure.SERVER_UNAVAILABLE, retryAfterSeconds = 5)
        val overloaded = repo.claim(uri) as ShareClaimResult.Failure
        assertEquals(ShareClaimError.OVERLOADED, overloaded.error)
        assertEquals(5L, overloaded.retryAfterSeconds)
    }

    @Test
    fun claimRejectsDifferentRegisteredGroup() = runBlocking {
        val transport = FakeTransport()
        val repo = ShareRepository(transport)
        val draft = SharePackage.createDraft(payload)

        transport.getOverride = ShareApiResult.Success(draft.blob)
        val mismatch = repo.claim(draft.qrUri, ownGroup = "22АН-о-41")
        assertEquals(ShareClaimError.GROUP_MISMATCH, (mismatch as ShareClaimResult.Failure).error)

        transport.getOverride = ShareApiResult.Success(draft.blob)
        val same = repo.claim(draft.qrUri, ownGroup = " 23ан-о-41 ")
        assertTrue(same is ShareClaimResult.Success)

        transport.getOverride = ShareApiResult.Success(draft.blob)
        val unknown = repo.claim(draft.qrUri, ownGroup = null)
        assertTrue(unknown is ShareClaimResult.Success)
    }

    @Test
    fun claimRejectsOversizedOrUnsupportedPayload() = runBlocking {
        val transport = FakeTransport()
        val repo = ShareRepository(transport)
        val draft = SharePackage.createDraft(payload)
        repo.publish(draft)

        val bomb = ru.nya.nyeios.data.share.ShareCrypto.gzipBytes(ByteArray(4 * 1024 * 1024))
        val sealedBomb = ru.nya.nyeios.data.share.ShareCrypto.sealCompressed(
            draft.id, draft.key, bomb, ByteArray(12) { 1 }
        )
        transport.getOverride = ShareApiResult.Success(sealedBomb)
        assertEquals(
            ShareClaimError.TOO_LARGE,
            (repo.claim(draft.qrUri) as ShareClaimResult.Failure).error
        )

        val badJson = SharePayloadCodec.encode(payload).let { "{\"schema\":1,\"app\":\"Other\"}" }
        val badBlob = ru.nya.nyeios.data.share.ShareCrypto.encryptBlob(
            draft.id, draft.key, badJson.toByteArray(Charsets.UTF_8)
        )
        transport.getOverride = ShareApiResult.Success(badBlob)
        assertEquals(
            ShareClaimError.UNSUPPORTED,
            (repo.claim(draft.qrUri) as ShareClaimResult.Failure).error
        )
    }

    @Test
    fun publishMapsFailureAndCancelDelegates() = runBlocking {
        val transport = FakeTransport()
        transport.postFailure = ShareApiFailure.CONFLICT
        val repo = ShareRepository(transport)
        val draft = SharePackage.createDraft(payload)
        val publish = repo.publish(draft) as ShareApiResult.Failure
        assertEquals(ShareApiFailure.CONFLICT, publish.kind)

        val cancel = repo.cancel(draft.id)
        assertTrue(cancel is ShareApiResult.Success)
        assertTrue(transport.deleted)
    }

    @Test
    fun claimNetworkErrorIsInterruption() = runBlocking {
        val repo = ShareRepository(object : ShareTransport {
            override suspend fun post(id: String, blob: ByteArray) = ShareApiResult.Success(Unit)
            override suspend fun get(id: String): ShareApiResult<ByteArray> =
                ShareApiResult.Failure(ShareApiFailure.NETWORK)
            override suspend fun head(id: String) = ShareApiResult.Success(false)
            override suspend fun delete(id: String) = ShareApiResult.Success(Unit)
        })
        val uri = SharePackage.createDraft(payload).qrUri
        assertEquals(ShareClaimError.INTERRUPTED, (repo.claim(uri) as ShareClaimResult.Failure).error)
    }

}
