package ru.nya.nyeios.data.net

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.nya.nyeios.data.update.AppVersionProvider

/**
 * Client for the read-only EIOS monitor status snapshot (`gwestell.mooo.com/eios/status.json`).
 *
 * Production wiring (`createDefault`) probes the public status feed directly through
 * [EiosPublicStatusProbe] — no LAN address pokes, so an off-LAN refresh or settings check does
 * not lose seconds on unreachable private IPs. The legacy [EiosMonitorFailover] /
 * [EiosMonitorStatusChain] classes remain available for multi-source setups and tests.
 *
 * Design constraints:
 * - fail-open: every failure (no route, timeout, non-200, garbage body) becomes `null`, never an
 *   exception;
 * - cheap: a successful answer is cached for [DEFAULT_CACHE_TTL_MS] = 6 s, matching the monitor's
 *   token-bucket refill rate (10 req/min, one token per 6 s), so repeated refresh taps cannot
 *   exhaust the budget; failures are negative-cached for the same short window for the same reason;
 * - short total deadline: a gate attempt is bounded by [EiosStatusFeed.GATE_TIMEOUT_MS] (4 s) via
 *   OkHttp `callTimeout` (covers DNS, connect, write and read of the whole call); a forced
 *   settings check uses the documented 10 s per attempt / 15 s overall deadline.
 */
class EiosMonitorClient internal constructor(
    private val probe: EiosMonitorProbe,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val cacheTtlMs: Long = DEFAULT_CACHE_TTL_MS,
) {

    private val mutex = Mutex()

    @Volatile
    private var cached: EiosMonitorFetch? = null

    @Volatile
    private var cachedAtMs: Long = 0L

    @Volatile
    private var failedAtMs: Long = 0L

    /**
     * Returns the latest monitor verdict, or null when the monitor gave no usable answer.
     * Never throws. Set [force] to bypass the short cache (settings "check via server").
     */
    suspend fun fetch(force: Boolean = false): EiosMonitorFetch? = mutex.withLock {
        val now = clock()
        val snapshot = cached
        if (!force && snapshot != null && now - cachedAtMs < cacheTtlMs) {
            if (isTrustedVerdict(snapshot)) {
                return@withLock snapshot
            }
            cached = null
        }
        if (!force && snapshot == null && failedAtMs != 0L && now - failedAtMs < cacheTtlMs) {
            return@withLock null
        }

        val fresh = try {
            probe.probe(force)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
        if (fresh != null) {
            // A forced settings check may legitimately receive stale/expired/unknown
            // snapshots for display; never let those poison the 6-second gate cache.
            if (isTrustedVerdict(fresh)) {
                cached = fresh
                cachedAtMs = clock()
            }
        } else {
            failedAtMs = clock()
        }
        fresh
    }

    private fun isTrustedVerdict(fetch: EiosMonitorFetch): Boolean {
        val summary = fetch.summary
        return EiosMonitorFreshness.isTrusted(summary) &&
            summary.status != EiosMonitorSummary.STATUS_UNKNOWN
    }

    companion object {
        const val DEFAULT_CACHE_TTL_MS = 6_000L

        @Volatile
        private var INSTANCE: EiosMonitorClient? = null

        fun getInstance(context: Context): EiosMonitorClient =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: createDefault(context.applicationContext).also { INSTANCE = it }
            }

        private fun createDefault(context: Context): EiosMonitorClient {
            val transport = EiosMonitorHttpTransport(
                userAgent = "NyEIOS/" + AppVersionProvider.getVersionName(context)
            )
            val statusFeed = EiosStatusFeed(
                store = PrefsEiosStatusFeedStore(context),
                fetchBody = transport::fetchGetBody,
            )
            return EiosMonitorClient(probe = EiosPublicStatusProbe(statusFeed))
        }
    }
}

/**
 * Direct probe of the public status snapshot at `gwestell.mooo.com/eios/status.json`.
 *
 * `force = true` (explicit settings check) returns the feed result as-is — including snapshots
 * flagged `stale`, older than 15/30 minutes or carrying `status = unknown` — so the settings
 * digest can display their age or the "report overdue" error.
 *
 * `force = false` (interactive refresh gate) keeps the 15-minute fail-open rule: only a trusted,
 * non-`unknown` verdict may reach the warning popup; everything else becomes `null`, and the
 * refresh proceeds silently.
 */
internal class EiosPublicStatusProbe(
    private val source: EiosMonitorProbe,
) : EiosMonitorProbe {

    override suspend fun probe(force: Boolean): EiosMonitorFetch? {
        val fetch = try {
            source.probe(force)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } ?: return null
        if (force) return fetch
        val summary = fetch.summary
        val usable = EiosMonitorFreshness.isTrusted(summary) &&
            summary.status != EiosMonitorSummary.STATUS_UNKNOWN
        return if (usable) fetch else null
    }
}
