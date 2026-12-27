package ru.nya.nyeios.data.share

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import java.io.ByteArrayOutputStream
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.util.concurrent.TimeUnit

sealed interface ShareApiResult<out T> {
    data class Success<T>(val value: T) : ShareApiResult<T>
    data class Failure(
        val kind: ShareApiFailure,
        val httpCode: Int? = null,
        val retryAfterSeconds: Long? = null
    ) : ShareApiResult<Nothing>
}

enum class ShareApiFailure {
    INVALID_ID,
    BAD_REQUEST,
    NOT_FOUND,
    CONFLICT,
    TOO_LARGE,
    UNSUPPORTED_TYPE,
    RATE_LIMITED,
    SERVER_UNAVAILABLE,
    NETWORK,
    UNEXPECTED
}

/** Транспорт blind-drop API: POST/GET/HEAD/DELETE /api/share/{id}. */
interface ShareTransport {
    suspend fun post(id: String, blob: ByteArray): ShareApiResult<Unit>
    suspend fun get(id: String): ShareApiResult<ByteArray>
    /** true — blob ещё ждёт получения; false — 404. Не выжигает blob. */
    suspend fun head(id: String): ShareApiResult<Boolean>
    suspend fun delete(id: String): ShareApiResult<Unit>
}

/**
 * Реализация на OkHttp. Важно: клиент создаётся отдельно от сетевого логгера приложения
 * (URL/содержимое обмена не должны попадать в NetworkLogger), а GET не ретраится —
 * повторный запрос после burn-after-reading смысла не имеет.
 */
class OkHttpShareTransport(
    baseUrl: String,
    private val client: OkHttpClient = createClient()
) : ShareTransport {

    private val baseUrl: String = baseUrl.trim().trimEnd('/')

    override suspend fun post(id: String, blob: ByteArray): ShareApiResult<Unit> =
        withContext(Dispatchers.IO) {
            val url = endpointUrl(id) ?: return@withContext ShareApiResult.Failure(ShareApiFailure.INVALID_ID)
            val request = Request.Builder()
                .url(url)
                .post(blob.toRequestBody(OCTET_STREAM))
                .build()
            execute(request) { response ->
                when (val code = response.code) {
                    201, 204 -> ShareApiResult.Success(Unit)
                    else -> statusFailure(response, code)
                }
            }
        }

    override suspend fun get(id: String): ShareApiResult<ByteArray> =
        withContext(Dispatchers.IO) {
            val url = endpointUrl(id) ?: return@withContext ShareApiResult.Failure(ShareApiFailure.INVALID_ID)
            val request = Request.Builder().url(url).get().build()
            execute(request) { response ->
                when (val code = response.code) {
                    200 -> readBoundedBody(response, code)
                    else -> statusFailure(response, code)
                }
            }
        }

    override suspend fun head(id: String): ShareApiResult<Boolean> =
        withContext(Dispatchers.IO) {
            val url = endpointUrl(id) ?: return@withContext ShareApiResult.Failure(ShareApiFailure.INVALID_ID)
            val request = Request.Builder().url(url).head().build()
            execute(request) { response ->
                when (val code = response.code) {
                    200 -> ShareApiResult.Success(true)
                    404 -> ShareApiResult.Success(false)
                    else -> statusFailure(response, code)
                }
            }
        }

    override suspend fun delete(id: String): ShareApiResult<Unit> =
        withContext(Dispatchers.IO) {
            val url = endpointUrl(id) ?: return@withContext ShareApiResult.Failure(ShareApiFailure.INVALID_ID)
            val request = Request.Builder().url(url).delete().build()
            execute(request) { response ->
                when (val code = response.code) {
                    200, 204 -> ShareApiResult.Success(Unit)
                    else -> statusFailure(response, code)
                }
            }
        }

    /** Читает тело ответа потоково с жёстким лимитом, не доверяя Content-Length. */
    private fun readBoundedBody(response: Response, code: Int): ShareApiResult<ByteArray> {
        val body = response.body ?: return ShareApiResult.Failure(ShareApiFailure.UNEXPECTED, code)
        val declared = body.contentLength()
        if (declared > ShareProtocol.MAX_BLOB_BYTES) {
            return ShareApiResult.Failure(ShareApiFailure.TOO_LARGE, code)
        }
        val source = body.source()
        val initialCapacity = declared.takeIf { it in 1..ShareProtocol.MAX_BLOB_BYTES }
            ?.toInt() ?: 8 * 1024
        val out = ByteArrayOutputStream(initialCapacity)
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val read = source.read(buffer)
            if (read < 0) break
            total += read
            if (total > ShareProtocol.MAX_BLOB_BYTES) {
                return ShareApiResult.Failure(ShareApiFailure.TOO_LARGE, code)
            }
            out.write(buffer, 0, read)
        }
        return ShareApiResult.Success(out.toByteArray())
    }

    private fun endpointUrl(id: String) =
        if (!ShareProtocol.isValidId(id)) null
        else "$baseUrl/api/share/$id".toHttpUrlOrNull()

    private inline fun <T> execute(
        request: Request,
        onResponse: (Response) -> ShareApiResult<T>
    ): ShareApiResult<T> = try {
        client.newCall(request).execute().use(onResponse)
    } catch (e: IOException) {
        ShareApiResult.Failure(ShareApiFailure.NETWORK)
    } catch (e: Exception) {
        ShareApiResult.Failure(ShareApiFailure.UNEXPECTED)
    }

    private fun statusFailure(response: Response, code: Int): ShareApiResult.Failure {
        val retryAfter = response.header("Retry-After")?.trim()?.toLongOrNull()
            ?.takeIf { it >= 0 }
        val kind = when (code) {
            400 -> ShareApiFailure.BAD_REQUEST
            404 -> ShareApiFailure.NOT_FOUND
            409 -> ShareApiFailure.CONFLICT
            413 -> ShareApiFailure.TOO_LARGE
            415 -> ShareApiFailure.UNSUPPORTED_TYPE
            429 -> ShareApiFailure.RATE_LIMITED
            503 -> ShareApiFailure.SERVER_UNAVAILABLE
            else -> ShareApiFailure.UNEXPECTED
        }
        return ShareApiResult.Failure(kind, httpCode = code, retryAfterSeconds = retryAfter)
    }

    companion object {
        private val OCTET_STREAM = "application/octet-stream".toMediaType()

        fun createClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .callTimeout(20, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }
}
