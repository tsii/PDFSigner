package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest

/**
 * Bounded-memory LRU cache for tiles (D-F1-multipage / N2).
 *
 * Generic over the cached item so both cache users share one implementation:
 * - the **surface** caches tiles in drawable form (an android Bitmap wrapper —
 *   pixel bytes counted once, no duplicate arrays);
 * - the **TileSource implementation** (contract KDoc: "implementations maintain a
 *   bounded LRU tile cache") caches contract [RenderedTile]s.
 *
 * **Bound:** surface cache [DEFAULT_MAX_BYTES] (FR-15 fix 4: 128 MiB — see the constant's
 * KDoc for the demand arithmetic that supersedes the T3R 64 MiB note); the fake/real
 * providers use their own 32 MiB bounds. Cost model: [costOf] (see
 * [TileGrid.costBytes] for contract tiles; `Bitmap.byteCount` for the surface).
 * At the top ladder step (density 8 ⇒ 128-pt cells ⇒ 1024² px = 4 MiB/tile) the bound
 * holds the full visible set of every E2E viewport geometry (T1 demand sweep) — at
 * density 2 (512² px = 1 MiB/tile) it holds ~128 tiles ≈ several full pages.
 *
 * Thread model: single-threaded per user (fake: render thread; surface: UI thread).
 */
class TileCache<T>(
    val maxBytes: Long = DEFAULT_MAX_BYTES,
    private val keyOf: (T) -> TileRequest,
    private val costOf: (T) -> Long,
) {
    init {
        require(maxBytes > 0L)
    }

    private val map = object : LinkedHashMap<TileRequest, T>(32, 0.75f, true) {}

    private var totalBytes: Long = 0L

    val size: Int get() = map.size
    val bytes: Long get() = totalBytes

    fun get(request: TileRequest): T? = map[request]

    fun put(item: T) {
        val cost = costOf(item)
        if (cost > maxBytes) {
            // A single item larger than the whole bound: refuse instead of thrashing.
            return
        }
        val key = keyOf(item)
        val previous = map.put(key, item)
        if (previous != null) totalBytes -= costOf(previous)
        totalBytes += cost
        evictToBound()
    }

    fun clear() {
        map.clear()
        totalBytes = 0L
    }

    /** Evicts least-recently-used entries until the byte bound holds. [get] refreshes recency. */
    private fun evictToBound() {
        val it = map.entries.iterator()
        while (totalBytes > maxBytes && it.hasNext()) {
            val e = it.next()
            totalBytes -= costOf(e.value)
            it.remove()
        }
    }

    companion object {
        /**
     * **Bound (FR-15 fix 4, supersedes the T3R 64 MiB note):** the surface cache bound.
     *
     * The consolidated plan's stated 96 MiB is REFUTED by its own T1 demand sweep: with
     * 128-pt cells at density 8 the worst-case page-clipped visible demand of the
     * largest E2E viewport (1236×2748 px, scale 4.1–8 on the fw4 A4 page) is 4 full
     * columns × 7 rows ≈ 24×4.00 MiB + clipped row ≈ **99.0 MiB (= 103.8 MB decimal,
     * the earlier "103.8 MiB" label was decimal) > 96** — at that
     * geometry the invariant "Σ visible cost ≤ bound" would still be violated and the
     * defect would persist in the band (T1 is the machine check; see
     * reports/FR15_FIX.md §fix 4). 128 MiB is the smallest round bound that satisfies
     * the invariant for all three E2E viewports at every scale (worst 99.0 MiB,
     * measured by the T1 sweep once it samples the 4.0–4.25 snap band) with
     * headroom for a neighbouring page's partial row in the shared cache. The
     * E2E plan's V1.3 "cacheBytes ≤ 96 MiB" criterion must be read as "≤ the shipped
     * bound" (flagged in the FR15_FIX report for the E2E owner).
     */
    const val DEFAULT_MAX_BYTES: Long = 128L * 1024L * 1024L
    }
}
