package de.ii.pdfsigner.ui.document.fake

import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Test-only quiescence seam (duty ledger FR1516-T2-FOLLOWUP): a decorator exposing
 * the ([FakeTileSource]) render pipeline's queue state as read-only counters. No
 * production class is touched — [FakeTileSource] itself and `DocumentSurface` stay
 * byte-identical.
 *
 * WHY: the fake renders on a single serial executor thread and FR-15 fix-5
 * cancellation is only a flag — already-queued, superseded jobs keep being
 * drained long after a pinch storm ends (measured >5 s of post-storm drain under
 * host load 15–18, ~480 requests / ~462 cancels). The T2 witness's old heuristic
 * "cached count unchanged for 5 s" could fire on that still-draining pipeline.
 *
 * Accounting: every [requestTile] handed to the fake increments [enqueuedCount];
 * every onReady invocation (content, null from a cancelled/superseded job, or the
 * invalid-request fast path — the contract's exactly-once delivery, any thread)
 * increments [deliveredCount]. The difference is the backlog plus the currently
 * running job; delivery is the LAST action of each executor task, so
 * [inFlightOrQueued] == 0 also implies no render is in progress.
 *
 * - [inFlightOrQueued] == 0: the whole queue is drained (queued, cancelled and
 *   in-flight work all delivered).
 * - [deliveredOnce]: at least one delivery of a given requested key arrived — the
 *   T2 wait requires one delivery of EVERY currently visible tile before any
 *   stability countdown.
 */
internal class CountingFakeTileSource(private val delegate: TileSource) : TileSource {
    val enqueuedCount = AtomicInteger()
    val deliveredCount = AtomicInteger()
    private val deliveries = ConcurrentHashMap<TileRequest, AtomicInteger>()

    override val pageCount: Int get() = delegate.pageCount

    /** Requests handed to the render pipeline that have not delivered yet. */
    val inFlightOrQueued: Int
        get() = (enqueuedCount.get() - deliveredCount.get()).coerceAtLeast(0)

    /** At least one delivery (any result) recorded for [request]. */
    fun deliveredOnce(request: TileRequest): Boolean = deliveries.containsKey(request)

    override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
        enqueuedCount.incrementAndGet()
        delegate.requestTile(request) { tile ->
            deliveries.computeIfAbsent(request) { AtomicInteger() }.incrementAndGet()
            deliveredCount.incrementAndGet()
            onReady(tile)
        }
    }

    override fun cancel(request: TileRequest) = delegate.cancel(request)
}
