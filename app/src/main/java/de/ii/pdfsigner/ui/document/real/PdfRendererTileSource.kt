package de.ii.pdfsigner.ui.document.real

import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Log
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.ui.document.surface.Fr15TileLog
import de.ii.pdfsigner.ui.document.surface.TileCache
import de.ii.pdfsigner.ui.document.surface.TileGrid
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * REAL tile source (T3, D-F1-multipage): renders page tiles of an opened document on
 * the **platform `android.graphics.pdf.PdfRenderer`** (OW-21 — the pdfbox-android
 * port's `PDFRenderer` is AWT-based and forbidden), implementing the contract's
 * [TileSource] exactly like T3R's [de.ii.pdfsigner.ui.document.fake.FakeTileSource]:
 *
 *  - `requestTile` never blocks the caller (N1); a single background daemon thread
 *    serializes rendering ([PdfRenderer] is not thread-safe and keeps one page open at
 *    a time — the single-thread executor IS that serialization);
 *  - `onReady` fires **exactly once**, on any thread — with null when the request was
 *    cancelled/superseded first ([cancel] semantics per the contract KDoc);
 *  - a **bounded LRU of 32 MiB** caches rendered tiles provider-side (contract: "implementations
 *    maintain a bounded LRU tile cache" — N2; the surface holds its own separate 64 MiB
 *    drawable cache, reports/T3R.md).
 *
 * Tile geometry: the tile grid is user-space math owned by [TileGrid] (T3R) — the
 * surface requests tile (page, tileX, tileY, zoom) and this source renders the
 * corresponding clipped user-space rect at the requested pixel density. The platform
 * renderer draws the WHOLE page through a matrix; the tile is produced by mapping the
 * page so that the tile rect fills the bitmap exactly (no cropping pass, one native
 * render per tile).
 *
 * Render-space policy (T3): render space = the page's MediaBox (the layout geometry this
 * source is constructed with). [PdfRenderer] bakes page rotation into its own space and
 * may use a CropBox-derived size, so every render first cross-checks the platform page
 * dimensions against the MediaBox; on mismatch (rotated / cropped page — no fixture in
 * this project exercises either) the tile is delivered as null with a logged reason:
 * recorded in reports/T3.md + OPEN_QUESTIONS, never silently guessed.
 */
class PdfRendererTileSource(
    private val document: RendererDocument,
    /** One MediaBox per page, PDF user space — the surface's layout geometry (T2R load API). */
    private val mediaBoxes: List<PdfRect>,
) : TileSource {

    init {
        require(mediaBoxes.size == document.pageCount) {
            "geometry (${mediaBoxes.size}) and renderer (${document.pageCount}) disagree on page count"
        }
    }

    override val pageCount: Int get() = document.pageCount

    /** Single-threaded render executor ([PdfRenderer] serialization — see KDoc); a raw
     * [ThreadPoolExecutor] so the FR-15 diagnostic queue depth is observable. */
    private val executor: ThreadPoolExecutor =
        ThreadPoolExecutor(
            1, 1, 0L, TimeUnit.MILLISECONDS,
            LinkedBlockingQueue(),
        ) { r ->
            Thread(r, "pdf-tile-render").apply { isDaemon = true }
        }

    private val cancelled = ConcurrentHashMap.newKeySet<TileRequest>()

    /** Bounded LRU cache of the provider itself (N2) — 32 MiB, as documented in reports/T3R.md. */
    private val lru = TileCache<RenderedTile>(
        PROVIDER_CACHE_BYTES,
        keyOf = { it.request },
        costOf = { TileGrid.costBytes(it) },
    )

    override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
        // Out-of-range pages deliver null exactly once (defensive; the surface never
        // requests them — but the contract must hold either way).
        if (request.page !in 0 until pageCount) {
            onReady(null)
            return
        }
        try {
            executor.execute {
                deliverExactlyOnce(renderOrNull(request), onReady)
            }
        } catch (_: RejectedExecutionException) {
            // Executor already shut down (document closed): null delivery, exactly once.
            deliverExactlyOnce(null, onReady)
        }
    }

    override fun cancel(request: TileRequest) {
        cancelled.add(request)
    }

    /** FR-15 diagnostics: work still queued behind the render thread at log time. */
    private fun queueDepth(): Int = executor.queue.size

    /**
     * Renders or fetches the tile; null when the request was cancelled first, the page
     * geometry mismatches the renderer space (rotate/crop policy), or rendering failed.
     * Runs on the single render thread only.
     *
     * FR-15 diagnostics: one `FR15TileRender` line per actual render (never per LRU
     * hit) — outcome ok / dims / exception:<class> (blank arrives with fix 2).
     */
    private fun renderOrNull(request: TileRequest): RenderedTile? {
        if (cancelled.remove(request)) return null
        lru.get(request)?.let { return it }
        val mb = mediaBoxes[request.page]
        val (pxW, pxH) = TileGrid.tilePx(TileGrid.userRect(request, mb), request.zoom)
        val startedAt = System.nanoTime()
        val tile = try {
            render(request, startedAt)
        } catch (e: Exception) {
            Fr15TileLog.render(
                request, pxW, pxH, Fr15TileLog.outcomeException(e),
                renderMs(startedAt), queueDepth(),
            )
            Log.w(TAG, "tile render failed for $request: ${e.message}")
            null
        } ?: return null
        Fr15TileLog.render(
            request, tile.widthPx, tile.heightPx, Fr15TileLog.OUTCOME_OK,
            renderMs(startedAt), queueDepth(),
        )
        // Superseded while the native render was running: null delivery (the tile is
        // not cached — a later request for it re-renders).
        if (cancelled.remove(request)) return null
        lru.put(tile)
        return tile
    }

    /** One native full-page render, matrix-cropped to the tile. Render thread only. */
    private fun render(request: TileRequest, startedAt: Long): RenderedTile? {
        val mb = mediaBoxes[request.page]
        val rect = TileGrid.userRect(request, mb)
        val (w, h) = TileGrid.tilePx(rect, request.zoom)
        document.openPage(request.page).use { page ->
            // Render-space policy: MediaBox must match the platform page space, else the
            // tile would map into rotated/cropped content — deliver null + log (see KDoc).
            if (abs(page.widthPt - mb.width) > DIM_TOLERANCE_PT ||
                abs(page.heightPt - mb.height) > DIM_TOLERANCE_PT
            ) {
                Log.w(
                    TAG,
                    "page ${request.page}: renderer space ${page.widthPt}x${page.heightPt} != " +
                        "MediaBox ${mb.width}x${mb.height} (rotate/crop not in T3 scope) — tile skipped",
                )
                Fr15TileLog.render(
                    request, w, h, Fr15TileLog.OUTCOME_DIMS,
                    renderMs(startedAt), queueDepth(),
                )
                return null
            }
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            // PDF page background is conventionally white and the platform renderer leaves
            // uncovered areas transparent — prime the tile with white (the surface draws
            // white page sheets under the tiles, so this matches the display exactly).
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, Matrix().apply { setValues(tileMatrixValues(mb, rect, request.zoom)) })
            val argb = IntArray(w * h)
            bitmap.getPixels(argb, 0, w, 0, 0, w, h)
            return RenderedTile(request, w, h, argb)
        }
    }

    private fun deliverExactlyOnce(tile: RenderedTile?, onReady: (RenderedTile?) -> Unit) {
        try {
            onReady(tile)
        } catch (_: RuntimeException) {
            // A throwing consumer is outside this contract's control; do not rethrow on
            // the render thread (it would kill the single-threaded executor).
        }
    }

    /** Closes the underlying renderer document (MainActivity calls this on session end). */
    fun shutdown() {
        executor.shutdownNow()
        document.close()
        lru.clear()
    }

    companion object {
        private const val TAG = "PdfRendererTileSource"

        /** Render wall time (ms) from a [System.nanoTime] start stamp. */
        private fun renderMs(startedAt: Long): Long = (System.nanoTime() - startedAt) / 1_000_000L


        /** Provider-side bounded LRU (N2), bound recorded in reports/T3R.md. */
        const val PROVIDER_CACHE_BYTES: Long = 32L * 1024L * 1024L

        /** Renderer-vs-MediaBox dimension tolerance (points): float MediaBox vs int renderer. */
        const val DIM_TOLERANCE_PT = 1f

        private fun abs(v: Float): Float = if (v < 0f) -v else v

        /**
         * The 9 [Matrix.setValues] entries mapping RENDERER page space (top-left origin,
         * y down, points — the user-space page rebased, see [RendererDocument]) to tile
         * bitmap pixels, so that the user-space tile [rect] fills the bitmap exactly:
         * the tile's top-left maps to (0,0), its bottom-right to (w,h) at density [zoom].
         *
         * Pure math — JVM-unit-testable ([PdfRendererTileSourceTest]).
         */
        fun tileMatrixValues(mb: PdfRect, rect: PdfRect, zoom: Float): FloatArray {
            require(zoom > 0f)
            val leftPx = (rect.left - mb.left) * zoom
            val topPx = (mb.top - rect.top) * zoom
            return floatArrayOf(
                zoom, 0f, -leftPx,   // scaleX, skewX, translateX
                0f, zoom, -topPx,    // skewY, scaleY, translateY
                0f, 0f, 1f,          // perspective (identity)
            )
        }
    }
}
