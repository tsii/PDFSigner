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
 * **Bound (recorded in reports/T3R.md):** surface cache [DEFAULT_MAX_BYTES] = 64 MiB
 * (bitmap bytes); the fake provider uses 32 MiB. Cost model: [costOf] (see
 * [TileGrid.costBytes] for contract tiles; `Bitmap.byteCount` for the surface).
 * At the top ladder step (density 8 ⇒ 2048² px = 16 MiB/tile) 64 MiB holds 4 tiles —
 * a viewport worth of an A4 page at 400% zoom; at density 2 (512² px = 1 MiB/tile) it
 * holds ~64 tiles ≈ 5+ full pages — fluid page turning without re-render.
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
        const val DEFAULT_MAX_BYTES: Long = 64L * 1024L * 1024L
    }
}
