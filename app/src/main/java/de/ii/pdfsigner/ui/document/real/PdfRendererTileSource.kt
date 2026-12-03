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
                // FR-15 fix 2 (H-C): the WHOLE task body is Throwable-safe. An `Error`
                // (e.g. OutOfMemoryError inside page.render) previously escaped the
                // Exception-only catch, killed the single render thread SILENTLY, and
                // the dead executor accepted every later task forever — permanent,
                // unlogged pipeline death. Now: log the class, deliver null, survive.
                val tile = try {
                    renderOrNull(request)
                } catch (t: Throwable) {
                    try {
                        logRenderFailure(request, t)
                    } catch (_: Throwable) {
                        // Best-effort logging must never kill the render thread.
                    }
                    null
                }
                deliverExactlyOnce(tile, onReady)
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
     * hit) — outcome ok / blank / dims / exception:<class>.
     *
     * FR-15 fix 2 (H5, DSPRO): a native render can return SUCCESS with an untouched,
     * all-white bitmap (blank-success tile). A cell fully inside a page margin is
     * LEGITIMATELY white, so a naive all-white⇒null would break those tiles — the
     * detection is CONTENT-VERIFIED: on a suspected blank at the top ladder density
     * (8), the SAME user-space rect is rendered once more at the fallback density (4).
     * Content there ⇒ the density-8 render failed: the density-4 result is delivered
     * under the REQUESTED key (the draw path upscales ≤2× by design, fix 3). Still
     * blank ⇒ genuinely blank: cached and delivered normally — no retry loop.
     */
    private fun renderOrNull(request: TileRequest): RenderedTile? {
        if (cancelled.remove(request)) return null
        lru.get(request)?.let { return it }
        val mb = mediaBoxes[request.page]
        val rect = TileGrid.userRect(request, mb)
        val (pxW, pxH) = TileGrid.tilePx(rect, request.zoom)
        val startedAt = System.nanoTime()
        val tile = try {
            render(request, rect, pxW, pxH, startedAt)
        } catch (t: Throwable) {
            Fr15TileLog.render(
                request, pxW, pxH, Fr15TileLog.outcomeException(t),
                renderMs(startedAt), queueDepth(),
            )
            Log.w(TAG, "tile render failed for $request: ${t.message}")
            null
        } ?: return null
        if (request.zoom >= BLANK_DETECT_MIN_ZOOM && tile.argb.all { it == COLOR_WHITE }) {
            Fr15TileLog.render(
                request, pxW, pxH, Fr15TileLog.OUTCOME_BLANK,
                renderMs(startedAt), queueDepth(),
            )
            val recovered = verifyBlankAtFallbackDensity(request, rect)
            if (recovered != null) {
                // Cache under the REQUESTED key (fix 3: rendered density is recorded in
                // the log line; the surface draws the smaller bitmap upscaled).
                if (cancelled.remove(request)) return null
                lru.put(recovered)
                return recovered
            }
            // Genuinely blank: cached + delivered under the requested key (the blank
            // outcome line above is this render's diagnosis — no ok line, no retry).
            if (cancelled.remove(request)) return null
            lru.put(tile)
            return tile
        }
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

    /**
     * FR-15 fix 2: content verification of a suspected blank density-8 tile — one
     * render of the SAME user-space rect at [FALLBACK_RENDER_ZOOM]. Non-null result =
     * the density-4 tile to deliver under the requested (density-8) key; null =
     * genuinely blank (the caller keeps the blank tile) or the verification render
     * also failed.
     */
    private fun verifyBlankAtFallbackDensity(request: TileRequest, rect: PdfRect): RenderedTile? {
        val verifyRequest = TileRequest(request.page, request.tileX, request.tileY, FALLBACK_RENDER_ZOOM)
        val (vw, vh) = TileGrid.tilePx(rect, FALLBACK_RENDER_ZOOM)
        val startedAt = System.nanoTime()
        val verified = try {
            render(verifyRequest, rect, vw, vh, startedAt)
        } catch (t: Throwable) {
            Fr15TileLog.render(
                verifyRequest, vw, vh, Fr15TileLog.outcomeException(t),
                renderMs(startedAt), queueDepth(),
            )
            return null
        } ?: return null // dims-policy skip: treat like a failed verification (already logged)
        val outcome = if (verified.argb.all { it == COLOR_WHITE }) Fr15TileLog.OUTCOME_BLANK else Fr15TileLog.OUTCOME_OK
        Fr15TileLog.render(verifyRequest, vw, vh, outcome, renderMs(startedAt), queueDepth())
        if (outcome == Fr15TileLog.OUTCOME_BLANK) return null
        // Delivered under the REQUESTED key: density-8 request, density-4 pixels.
        return RenderedTile(request, verified.widthPx, verified.heightPx, verified.argb)
    }

    /** One native full-page render, matrix-cropped to the tile. Render thread only. */
    private fun render(request: TileRequest, rect: PdfRect, pxW: Int, pxH: Int, startedAt: Long): RenderedTile? {
        val mb = mediaBoxes[request.page]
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
                    request, pxW, pxH, Fr15TileLog.OUTCOME_DIMS,
                    renderMs(startedAt), queueDepth(),
                )
                return null
            }
            val bitmap = Bitmap.createBitmap(pxW, pxH, Bitmap.Config.ARGB_8888)
            // PDF page background is conventionally white and the platform renderer leaves
            // uncovered areas transparent — prime the tile with white (the surface draws
            // white page sheets under the tiles, so this matches the display exactly).
            bitmap.eraseColor(android.graphics.Color.WHITE)
            page.render(bitmap, Matrix().apply { setValues(tileMatrixValues(mb, rect, request.zoom)) })
            val argb = IntArray(pxW * pxH)
            bitmap.getPixels(argb, 0, pxW, 0, 0, pxW, pxH)
            return RenderedTile(request, pxW, pxH, argb)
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

    /**
     * FR-15 fix 2 (H-C): logs an Error that escaped the render pipeline from OUTSIDE
     * [renderOrNull] (task-body safety net) and delivers null instead of dying.
     */
    private fun logRenderFailure(request: TileRequest, t: Throwable) {
        val mb = mediaBoxes[request.page]
        val (pxW, pxH) = TileGrid.tilePx(TileGrid.userRect(request, mb), request.zoom)
        Fr15TileLog.render(
            request, pxW, pxH, Fr15TileLog.outcomeException(t), 0, queueDepth(),
        )
        Log.w(TAG, "render task failed for $request: ${t.message}")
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

        /** FR-15 fix 2: suspected-blank detection starts at this ladder density (H5 band). */
        const val BLANK_DETECT_MIN_ZOOM = 8f

        /** FR-15 fix 2/3: verification/fallback render density (one step down the ladder). */
        const val FALLBACK_RENDER_ZOOM = 4f

        /** The primed tile background — an untouched "successful" render is exactly this. */
        private const val COLOR_WHITE = -0x1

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
