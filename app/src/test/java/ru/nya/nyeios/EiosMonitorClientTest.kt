package ru.nya.nyeios

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import ru.nya.nyeios.data.net.EiosMonitorClient
import ru.nya.nyeios.data.net.EiosMonitorFetch
import ru.nya.nyeios.data.net.EiosMonitorProbe
import ru.nya.nyeios.data.net.EiosMonitorSummary
import ru.nya.nyeios.data.net.EiosPublicStatusProbe

/**
 * Cache / rate-limit-friendliness contract for the monitor client.
 * The public API allows 10 requests per minute per IP (token refill every 6 s),
 * so a successful answer is reused for [EiosMonitorClient.DEFAULT_CACHE_TTL_MS].
 */
class EiosMonitorClientTest {

    private val healthySummary = EiosMonitorSummary.parse(
        """{"status":"up","alive":true,"state":"OK","label":"ШТАТНО","reason":"ok"}"""
    )!!
    private val fetch = EiosMonitorFetch(
        summary = healthySummary,
        endpoint = "https://gwestell.mooo.com/eios/status.json"
    )

    private class FakeProbe(private val result: EiosMonitorFetch?) : EiosMonitorProbe {
        var calls = 0
        var lastForce: Boolean? = null
        var exception: Exception? = null

        override suspend fun probe(force: Boolean): EiosMonitorFetch? {
            calls++
            lastForce = force
            exception?.let { throw it }
            return result
        }
    }

    private fun summary(
        status: String = "up",
        stale: Boolean = false,
        ageSec: Long = 0L,
        alive: Boolean = status == "up" || status == "degraded",
    ) = EiosMonitorSummary(
        status = status,
        stale = stale,
        ageSec = ageSec,
        alive = alive,
    )

    private fun probeFetch(value: EiosMonitorSummary) =
        EiosMonitorFetch(summary = value, endpoint = "https://gwestell.mooo.com/eios/status.json")

    @Test
    fun `caches successful answer within ttl`() = runBlocking {
        var now = 1_000L
        var calls = 0
        val client = EiosMonitorClient(
            probe = EiosMonitorProbe { _ -> calls++; fetch },
            clock = { now },
            cacheTtlMs = 6_000L
        )

        val first = client.fetch()
        now += 5_999L
        val second = client.fetch()

        assertEquals(1, calls)
        assertSame(fetch, first)
        assertSame(first, second)
    }

    @Test
    fun `refetches after ttl expires`() = runBlocking {
        var now = 1_000L
        var calls = 0
        val client = EiosMonitorClient(
            probe = EiosMonitorProbe { _ -> calls++; fetch },
            clock = { now },
            cacheTtlMs = 6_000L
        )

        client.fetch()
        now += 6_001L
        client.fetch()

        assertEquals(2, calls)
    }

    @Test
    fun `force bypasses the cache`() = runBlocking {
        var calls = 0
        val client = EiosMonitorClient(
            probe = EiosMonitorProbe { _ -> calls++; fetch },
            clock = { 1_000L },
            cacheTtlMs = 6_000L
        )

        client.fetch()
        client.fetch(force = true)

        assertEquals(2, calls)
    }

    @Test
    fun `negative-caches failures within ttl and retries after it`() = runBlocking {
        var now = 1_000L
        var calls = 0
        val client = EiosMonitorClient(
            probe = EiosMonitorProbe { _ -> calls++; null },
            clock = { now },
            cacheTtlMs = 6_000L
        )

        assertNull(client.fetch())
        now += 5_999L
        assertNull(client.fetch())
        assertEquals(1, calls)

        now += 2L
        assertNull(client.fetch())
        assertEquals(2, calls)
    }

    @Test
    fun `force bypasses the negative cache`() = runBlocking {
        var calls = 0
        val client = EiosMonitorClient(
            probe = EiosMonitorProbe { _ -> calls++; null },
            clock = { 1_000L },
            cacheTtlMs = 6_000L
        )

        client.fetch()
        client.fetch(force = true)

        assertEquals(2, calls)
    }

    @Test
    fun `returns null and does not throw when the probe throws`() = runBlocking {
        val client = EiosMonitorClient(
            probe = EiosMonitorProbe { _ -> throw IllegalStateException("unexpected") },
            clock = { 1_000L },
            cacheTtlMs = 6_000L
        )

        assertNull(client.fetch())
    }

    @Test
    fun `failed probe does not poison a following success`() = runBlocking {
        var now = 1_000L
        var attempt = 0
        val client = EiosMonitorClient(
            probe = EiosMonitorProbe { _ -> attempt++; if (attempt == 1) null else fetch },
            clock = { now },
            cacheTtlMs = 6_000L
        )

        assertNull(client.fetch())
        now += 6_001L
        assertSame(fetch, client.fetch())
    }

    @Test
    fun `documented default cache ttl matches token refill`() {
        assertEquals(6_000L, EiosMonitorClient.DEFAULT_CACHE_TTL_MS)
    }

    @Test
    fun `public status probe passes trusted verdicts to the gate`() = runBlocking {
        for (status in listOf("up", "degraded", "down")) {
            val expected = probeFetch(summary(status = status, ageSec = 60L))
            val source = FakeProbe(expected)
            val probe = EiosPublicStatusProbe(source)

            val result = probe.probe(force = false)

            assertSame(expected, result)
            assertEquals(false, source.lastForce)
        }
    }

    @Test
    fun `public status probe fails open for stale expired and unknown snapshots`() = runBlocking {
        val unusable = listOf(
            summary(status = "down", stale = true),
            summary(status = "down", ageSec = 16 * 60L),
            summary(status = "down", ageSec = 31 * 60L),
            summary(status = "unknown", alive = false),
            summary(status = "unknown", alive = false, ageSec = 20 * 60L),
        )
        for (value in unusable) {
            val probe = EiosPublicStatusProbe(FakeProbe(probeFetch(value)))
            assertNull("gate must ignore $value", probe.probe(force = false))
        }
    }

    @Test
    fun `public status probe force returns stale expired and unknown for the settings check`() = runBlocking {
        val diagnostics = listOf(
            probeFetch(summary(status = "down", stale = true)),
            probeFetch(summary(status = "down", ageSec = 16 * 60L)),
            probeFetch(summary(status = "up", ageSec = 40 * 60L)),
            probeFetch(summary(status = "unknown", alive = false)),
        )
        for (expected in diagnostics) {
            val source = FakeProbe(expected)
            val probe = EiosPublicStatusProbe(source)

            val result = probe.probe(force = true)

            assertSame(expected, result)
            assertEquals(true, source.lastForce)
        }
    }

    @Test
    fun `force fetch returning unknown or stale does not leak into non-force fetch`() = runBlocking {
        val untrusted = listOf(
            probeFetch(summary(status = "down", stale = true)),
            probeFetch(summary(status = "unknown", alive = false)),
            probeFetch(summary(status = "down", ageSec = 31 * 60L)),
        )
        for (forcedResult in untrusted) {
            var calls = 0
            var now = 1_000L
            val client = EiosMonitorClient(
                probe = EiosMonitorProbe { _ ->
                    calls++
                    if (calls == 1) forcedResult else fetch
                },
                clock = { now },
                cacheTtlMs = 6_000L
            )

            assertSame(forcedResult, client.fetch(force = true))
            now += 1_000L
            assertSame(fetch, client.fetch())
            assertEquals(2, calls)
        }
    }

    @Test
    fun `public status probe returns null and never throws when the source fails`() = runBlocking {
        val empty = EiosPublicStatusProbe(FakeProbe(null))
        assertNull(empty.probe(force = false))
        assertNull(empty.probe(force = true))

        val throwing = FakeProbe(probeFetch(summary())).apply {
            exception = IllegalStateException("unexpected")
        }
        val probe = EiosPublicStatusProbe(throwing)
        assertNull(probe.probe(force = false))
        assertNull(probe.probe(force = true))
    }
}
