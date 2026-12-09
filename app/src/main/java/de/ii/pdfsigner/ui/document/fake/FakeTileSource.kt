package de.ii.pdfsigner.ui.document.fake

import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.ui.document.surface.TileCache
import de.ii.pdfsigner.ui.document.surface.TileGrid
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Deterministic fake page provider (T3R item 1) implementing the contract's
 * [TileSource]: ≥8 pages of known MediaBox geometry ([FakeDocumentPages]), rendered
 * as pure-software ARGB tiles **without any PDF engine** — the pixel function is a
 * pure function of the request, so every run produces byte-identical tiles.
 *
 * Distinguishable content per page/tile (T3R evidence for tile stitching):
 * - a per-page tint and header band whose colour derives from the page index;
 * - the 1-based page number drawn as a large 5×7-font glyph centred on the page —
 *   adjacent tiles carry matching fragments, so a mis-stitched grid is visible;
 * - a fine user-space grid (every 64 pt) crossing tile borders;
 * - a corner marker per tile encoding (tileX, tileY).
 *
 * Async model: single background daemon thread ([latencyMs] fixed delay to emulate
 * engine cost); [cancel] marks the request superseded and the delivery fires with
 * null exactly once. No android.graphics — pure Kotlin, JVM-testable.
 */
class FakeTileSource(
    override val pageCount: Int = FakeDocumentPages.PAGE_COUNT,
    /** Fixed artificial render latency (ms) — deterministic, no RNG anywhere. */
    private val latencyMs: Long = 5L,
    /**
     * Optional full page geometry (rotated/cropped witnesses). Null keeps the historic
     * identity geometry derived from [FakeDocumentPages.MEDIA_BOXES] — same normalized
     * visual boxes, same cache keys and same pixels for identity pages.
     */
    private val pageGeometries: List<PageGeometry>? = null,
) : TileSource {

    init {
        require(pageCount in 1..FakeDocumentPages.MEDIA_BOXES.size)
        require(pageGeometries == null || pageGeometries.size == pageCount) {
            "geometry (${pageGeometries?.size}) and fake page count ($pageCount) disagree"
        }
    }

    private val executor: ExecutorService =
        Executors.newSingleThreadExecutor { r ->
            Thread(r, "fake-tile-render").apply { isDaemon = true }
        }

    private val cancelled = ConcurrentHashMap.newKeySet<TileRequest>()

    /** Contract KDoc: "implementations maintain a bounded LRU tile cache" — 32 MiB here. */
    private val lru = TileCache<RenderedTile>(PROVIDER_CACHE_BYTES, keyOf = { it.request }, costOf = { TileGrid.costBytes(it) })

    override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
        // Deliver exactly once, also for invalid requests (defensive; surface never
        // requests out-of-range pages, but the contract must hold either way).
        if (request.page !in 0 until pageCount) {
            onReady(null)
            return
        }
        try {
            executor.execute {
                try {
                    Thread.sleep(latencyMs)
                } catch (_: InterruptedException) {
                    onReady(null)
                    return@execute
                }
                val deliver = if (cancelled.remove(request)) null else provide(request)
                deliverExactlyOnce(deliver, onReady)
            }
        } catch (_: RejectedExecutionException) {
            onReady(null)
        }
    }

    override fun cancel(request: TileRequest) {
        cancelled.add(request)
    }

    private fun deliverExactlyOnce(tile: RenderedTile?, onReady: (RenderedTile?) -> Unit) {
        // The render itself never throws in practice; guard anyway to keep the
        // "exactly once" contract under any failure mode.
        try {
            onReady(tile)
        } catch (_: RuntimeException) {
            // A throwing consumer is outside this contract's control; do not rethrow
            // on the render thread (it would kill the single-threaded executor).
        }
    }

    /** Cache-first delivery; renders and caches on miss (deterministic either way). */
    private fun provide(request: TileRequest): RenderedTile {
        lru.get(request)?.let { return it }
        return render(request).also { lru.put(it) }
    }

    /** Pure pixel synthesis — deterministic for identical requests. */
    fun render(request: TileRequest): RenderedTile {
        val visualBox = visualBox(request.page)
        val rect = TileGrid.userRect(request, visualBox)
        val (w, h) = TileGrid.tilePx(rect, request.zoom)
        val argb = IntArray(w * h)
        val rectW = rect.width
        val rectH = rect.height
        for (y in 0 until h) {
            val uy = rect.top - (y + 0.5f) * (rectH / h)
            for (x in 0 until w) {
                val ux = rect.left + (x + 0.5f) * (rectW / w)
                argb[y * w + x] = pixel(ux, uy, request, x, y)
            }
        }
        return RenderedTile(request, w, h, argb)
    }

    /** RAW MediaBox (compatibility) — visual geometry is [visualBox]. */
    fun mediaBox(page: Int): PdfRect = geometry(page).mediaBox

    /** Normalized y-up visual box used by TileGrid/pixel synthesis. */
    fun visualBox(page: Int): PdfRect = geometry(page).visualBox

    /** Full geometry for [page] (identity unless [pageGeometries] was supplied). */
    fun geometry(page: Int): PageGeometry =
        pageGeometries?.get(page) ?: PageGeometry.identity(FakeDocumentPages.MEDIA_BOXES[page])

    // ------------------------------------------------------------------ pixel function

    private fun pixel(ux: Float, uy: Float, request: TileRequest, localX: Int, localY: Int): Int {
        val vb = visualBox(request.page)
        val px = ux - vb.left        // from visual page left edge
        val pyFromTop = vb.top - uy  // from visual page top edge (visualBox is y-up)

        // Per-tile corner marker: encodes (tileX, tileY).
        if (localX < 10 && localY < 10) {
            return rgb(
                (40 + request.tileX * 37) and 0xFF,
                (40 + request.tileY * 53) and 0xFF,
                90,
            )
        }

        // Per-page header band (top 40pt of the page), colour from page index.
        if (pyFromTop < 40f) {
            return rgb(50 + ((request.page * 18) and 0x7F), 110, 210 - ((request.page * 12) and 0x7F))
        }

        // Fine user-space grid every 64pt, ~1.2pt thick — stitching witness.
        val gridX = (px % 64f) < 1.2f
        val gridY = (pyFromTop % 64f) < 1.2f
        if (gridX || gridY) return rgb(196, 200, 208)

        // Large page number (1-based), centred, drawn from a 5×7 font so adjacent
        // tiles carry matching fragments of the same glyph.
        val digits = (request.page + 1).toString()
        val cellH = minOf(vb.width, vb.height) * 0.5f
        val cellW = cellH * 5f / 7f
        val totalW = cellW * digits.length
        val startX = (vb.width - totalW) / 2f
        val startY = (vb.height - cellH) / 2f
        if (px in startX..(startX + totalW) && pyFromTop in startY..(startY + cellH)) {
            val digitIdx = ((px - startX) / cellW).toInt().coerceAtMost(digits.length - 1)
            val col = (((px - startX) % cellW) / cellW * 5f).toInt().coerceAtMost(4)
            val row = ((pyFromTop - startY) / cellH * 7f).toInt().coerceAtMost(6)
            val glyph = DIGITS[digits[digitIdx] - '0']
            if (glyph[row] and (0x10 shr col) != 0) return rgb(48, 48, 56)
        }

        // Paper background, lightly tinted per page.
        return rgb(250 - ((request.page * 2) and 0x0F), 249, 244)
    }

    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    companion object {
        /** Bounded LRU cache of the provider itself (N2); bound recorded in reports/T3R.md. */
        const val PROVIDER_CACHE_BYTES: Long = 32L * 1024L * 1024L

        /** 5×7 pixel font for digits 0–9; bit 4 (0x10) = leftmost column of the glyph row. */
        private val DIGITS: Array<IntArray> = arrayOf(
            // 0
            intArrayOf(0x0E, 0x11, 0x13, 0x15, 0x19, 0x11, 0x0E),
            // 1
            intArrayOf(0x04, 0x0C, 0x04, 0x04, 0x04, 0x04, 0x0E),
            // 2
            intArrayOf(0x0E, 0x11, 0x01, 0x02, 0x04, 0x08, 0x1F),
            // 3
            intArrayOf(0x1F, 0x02, 0x04, 0x02, 0x01, 0x11, 0x0E),
            // 4
            intArrayOf(0x02, 0x06, 0x0A, 0x12, 0x1F, 0x02, 0x02),
            // 5
            intArrayOf(0x1F, 0x10, 0x1E, 0x01, 0x01, 0x11, 0x0E),
            // 6
            intArrayOf(0x06, 0x08, 0x10, 0x1E, 0x11, 0x11, 0x0E),
            // 7
            intArrayOf(0x1F, 0x01, 0x02, 0x04, 0x08, 0x08, 0x08),
            // 8
            intArrayOf(0x0E, 0x11, 0x11, 0x0E, 0x11, 0x11, 0x0E),
            // 9
            intArrayOf(0x0E, 0x11, 0x11, 0x0F, 0x01, 0x02, 0x0C),
        )
    }
}
