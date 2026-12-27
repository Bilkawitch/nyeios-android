package ru.nya.nyeios

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import ru.nya.nyeios.data.share.OkHttpShareTransport
import ru.nya.nyeios.data.share.ShareApiFailure
import ru.nya.nyeios.data.share.ShareApiResult
import ru.nya.nyeios.data.share.ShareProtocol

/**
 * HTTP-контракт blind-drop: пути /api/share/{id}, метод, Content-Type, коды статусов.
 */
class ShareTransportTest {

    private lateinit var server: MockWebServer
    private lateinit var transport: OkHttpShareTransport
    private val id = ShareProtocol.base64UrlEncode(ByteArray(16) { 0x44 })

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        transport = OkHttpShareTransport(server.url("/").toString().trimEnd('/'))
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun defaultClientDisablesRedirectsAndRetries() {
        val client = OkHttpShareTransport.createClient()
        assertTrue(!client.retryOnConnectionFailure)
        assertTrue(!client.followRedirects)
        assertTrue(!client.followSslRedirects)
    }

    @Test
    fun postSendsBinaryBodyToContractPath() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(201))
        val blob = byteArrayOf(1, 2, 3, 4)

        val result = transport.post(id, blob)

        assertTrue(result is ShareApiResult.Success)
        val request = server.takeRequest()
        assertEquals("POST", request.method)
        assertEquals("/api/share/$id", request.path)
        assertEquals("application/octet-stream", request.getHeader("Content-Type"))
        assertArrayEquals(blob, request.body.readByteArray())
    }

    @Test
    fun postMapsErrorStatuses() = runBlocking {
        assertPostFailure(400, ShareApiFailure.BAD_REQUEST)
        assertPostFailure(409, ShareApiFailure.CONFLICT)
        assertPostFailure(413, ShareApiFailure.TOO_LARGE)
        assertPostFailure(415, ShareApiFailure.UNSUPPORTED_TYPE)
        assertPostFailure(500, ShareApiFailure.UNEXPECTED)
    }

    @Test
    fun rateLimitCarriesRetryAfter() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(429).setHeader("Retry-After", "7"))
        val result = transport.post(id, byteArrayOf(1))
        val failure = result as ShareApiResult.Failure
        assertEquals(ShareApiFailure.RATE_LIMITED, failure.kind)
        assertEquals(7L, failure.retryAfterSeconds)
    }

    @Test
    fun getReturnsExactBytesAndMapsNotFound() = runBlocking {
        val blob = ByteArray(1024) { (it % 251).toByte() }
        server.enqueue(MockResponse().setResponseCode(200).setBody(okio.Buffer().write(blob)))
        val ok = transport.get(id)
        assertEquals(blob.toList(), (ok as ShareApiResult.Success).value.toList())
        assertEquals("GET", server.takeRequest().method)

        server.enqueue(MockResponse().setResponseCode(404))
        val missing = transport.get(id) as ShareApiResult.Failure
        assertEquals(ShareApiFailure.NOT_FOUND, missing.kind)
    }

    @Test
    fun getRejectsOversizedResponseWithoutBufferingIt() = runBlocking {
        server.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody(okio.Buffer().write(ByteArray(ShareProtocol.MAX_BLOB_BYTES + 1)))
        )
        val result = transport.get(id)
        assertEquals(ShareApiFailure.TOO_LARGE, (result as ShareApiResult.Failure).kind)
    }

    @Test
    fun getNetworkFailureIsReportedAndNotRetried() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AT_START))
        val result = transport.get(id)
        assertTrue(result is ShareApiResult.Failure)
        assertEquals(ShareApiFailure.NETWORK, (result as ShareApiResult.Failure).kind)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun headMapsExistsAndMissingWithoutBody() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(200))
        val exists = transport.head(id)
        assertTrue(exists is ShareApiResult.Success)
        assertEquals(true, (exists as ShareApiResult.Success).value)
        val headRequest = server.takeRequest()
        assertEquals("HEAD", headRequest.method)
        assertEquals("/api/share/$id", headRequest.path)

        server.enqueue(MockResponse().setResponseCode(404))
        val missing = transport.head(id) as ShareApiResult.Success
        assertEquals(false, missing.value)
    }

    @Test
    fun deleteIsIdempotent204() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        val result = transport.delete(id)
        assertTrue(result is ShareApiResult.Success)
        val request = server.takeRequest()
        assertEquals("DELETE", request.method)
        assertEquals("/api/share/$id", request.path)
    }

    @Test
    fun invalidIdIsRejectedBeforeNetwork() = runBlocking {
        val result = transport.get("bad-id")
        assertEquals(ShareApiFailure.INVALID_ID, (result as ShareApiResult.Failure).kind)
        assertEquals(0, server.requestCount)
    }

    private suspend fun assertPostFailure(code: Int, expected: ShareApiFailure) {
        server.enqueue(MockResponse().setResponseCode(code))
        val result = transport.post(id, byteArrayOf(1))
        assertEquals(expected, (result as ShareApiResult.Failure).kind)
        server.takeRequest()
    }
}
