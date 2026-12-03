package de.ii.pdfsigner.ui.document.real

import android.graphics.Bitmap
import android.graphics.Matrix
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.ui.document.surface.TileGrid
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * T3 unit witness for the REAL tile source's deterministic behaviour (Robolectric):
 * page geometry, scale ladder px mapping, render-matrix math (incl. non-zero MediaBox
 * origin + y-flip), cancellation (before AND during render), the bounded 32 MiB
 * provider LRU, exactly-once delivery, out-of-range pages, the rotate/crop mismatch
 * policy and shutdown.
 *
 * The platform [android.graphics.pdf.PdfRenderer] itself cannot run in this sandbox
 * (native-only) — it runs on ART in `src/androidTest` against the real multipage.pdf.
 */
@RunWith(RobolectricTestRunner::class)
class PdfRendererTileSourceTest {

    // ------------------------------------------------------------------ fake renderer backend

    /**
     * Deterministic renderer fake: "renders" each pixel from the matrix-mapped
     * user-space position via [pixelAt], exactly the way the platform renderer maps
     * page space through the supplied matrix. Optionally blocks inside render() so
     * cancellation DURING a render is testable.
     */
    private inner class FakeRendererPage(
        override val widthPt: Int,
        override val heightPt: Int,
        private val mb: PdfRect,
        private val gate: CountDownLatch?,
    ) : RendererPage {
        var renders = 0

        override fun render(bitmap: Bitmap, matrix: Matrix) {
            renders++
            // Signal arrival, then block until released (cancellation-during-render witness).
            gate?.let {
                it.countDown()
                it.await()
            }
            val v = FloatArray(9)
            matrix.getValues(v)
            val w = bitmap.width
            val h = bitmap.height
            val px = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    // Bitmap pixel → renderer page space → user space.
                    val rx = (x - v[Matrix.MTRANS_X]) / v[Matrix.MSCALE_X]
                    val ry = (y - v[Matrix.MTRANS_Y]) / v[Matrix.MSCALE_Y]
                    val inside = rx in 0f..widthPt.toFloat() && ry in 0f..heightPt.toFloat()
                    px[y * w + x] = if (inside) pixelAt(mb.left + rx, mb.top - ry) else 0
                }
            }
            bitmap.setPixels(px, 0, w, 0, 0, w, h)
        }

        override fun close() {}
    }

    /** Deterministic user-space → colour function (mirrors what a real page is: content position-dependent). */
    private fun pixelAt(ux: Float, uy: Float): Int =
        (0xFF shl 24) or
            ((ux.toInt() * 13) and 0xFF shl 16) or
            ((uy.toInt() * 7) and 0xFF shl 8) or
            (((ux + uy).toInt() * 3) and 0xFF)

    private inner class FakeRendererDocument(
        private val boxes: List<PdfRect>,
        /** Renderer-space dims per page; defaults to the MediaBox dims (the normal case). */
        private val dims: List<Pair<Int, Int>> = boxes.map { it.width.toInt() to it.height.toInt() },
    ) : RendererDocument {
        val pages = ArrayList<FakeRendererPage>()
        private var nextGate: CountDownLatch? = null

        override val pageCount: Int get() = boxes.size

        fun armGate(gate: CountDownLatch) {
            nextGate = gate
        }

        override fun openPage(pageIndex: Int): RendererPage =
            FakeRendererPage(dims[pageIndex].first, dims[pageIndex].second, boxes[pageIndex], nextGate)
                .also {
                    pages.add(it)
                    nextGate = null
                }

        override fun close() {}
    }

    // ------------------------------------------------------------------ helpers

    private val a4 = PdfRect(left = 0f, bottom = 0f, top = 841.8898f, right = 595.27563f)
    private val offsetBox = PdfRect(left = 20f, bottom = 30f, top = 430f, right = 320f) // OW-13 shape

    private fun source(
        boxes: List<PdfRect>,
        gate: CountDownLatch? = null,
    ): Pair<PdfRendererTileSource, FakeRendererDocument> {
        val doc = FakeRendererDocument(boxes)
        gate?.let { doc.armGate(it) }
        return PdfRendererTileSource(doc, boxes) to doc
    }

    /** Requests and awaits delivery (single async hop). */
    private fun awaitTile(src: PdfRendererTileSource, request: TileRequest, seconds: Long = 10): RenderedTile? {
        val done = CountDownLatch(1)
        var delivered: RenderedTile? = null
        src.requestTile(request) { tile ->
            delivered = tile
            done.countDown()
        }
        assertTrue("delivery must happen", done.await(seconds, TimeUnit.SECONDS))
        return delivered
    }

    // ------------------------------------------------------------------ geometry + scale

    @Test
    fun `tile pixel dims match TileGrid math at every ladder zoom`() {
        val (src, _) = source(List(1) { a4 })
        for (zoom in TileGrid.ZOOM_LADDER) {
            val tile = awaitTile(src, TileRequest(0, 0, 0, zoom))
            assertNotNull("zoom $zoom tile", tile)
            val rect = TileGrid.userRect(TileRequest(0, 0, 0, zoom), a4)
            val (w, h) = TileGrid.tilePx(rect, zoom)
            assertEquals("width at zoom $zoom", w, tile!!.widthPx)
            assertEquals("height at zoom $zoom", h, tile.heightPx)
        }
    }

    @Test
    fun `edge tile is clipped to the mediabox and still matches TileGrid px`() {
        val (src, _) = source(List(1) { a4 })
        // Bottom-right corner tile (col 2, row 2 — the last one intersecting the A4 box):
        // clipped by MediaBox on the x axis.
        val request = TileRequest(0, 2, 2, 2f)
        val tile = awaitTile(src, request)
        assertNotNull(tile)
        val rect = TileGrid.userRect(request, a4)
        val (w, h) = TileGrid.tilePx(rect, 2f)
        assertEquals(w, tile!!.widthPx)
        assertEquals(h, tile.heightPx)
        assertTrue("clipped tile is smaller than a full tile", w < 512 || h < 512)
    }

    @Test
    fun `tile of a page with non-zero mediabox origin maps user space correctly`() {
        val (src, _) = source(List(1) { offsetBox })
        val request = TileRequest(0, 0, 0, 2f)
        val tile = awaitTile(src, request)!!
        val rect = TileGrid.userRect(request, offsetBox)
        assertEquals(512, tile.widthPx)
        // Fake pixel centers: pixel (0,0) ↔ user (rect.left, rect.top) ...
        assertEquals(pixelAt(rect.left, rect.top), tile.argb[0])
        // ... and the last pixel ↔ user (rect.left + (w-1)/zoom, rect.top - (h-1)/zoom).
        assertEquals(
            pixelAt(
                rect.left + (tile.widthPx - 1) / 2f,
                rect.top - (tile.heightPx - 1) / 2f,
            ),
            tile.argb[tile.argb.size - 1],
        )
    }

    // ------------------------------------------------------------------ cancellation + delivery contract

    @Test
    fun `cancel with nothing in flight is a no-op - a later request renders normally`() {
        val (src, _) = source(List(1) { a4 })
        val request = TileRequest(0, 0, 0, 2f)
        // FR-15 fix 5 (conscious update of the pre-epoch witness): the old cancelled-SET
        // semantics made a cancel with NOTHING in flight poison the NEXT request for
        // the same key (the stale flag was consumed by an unrelated later render and
        // delivered null to it). The epoch semantics cancel IN-FLIGHT requests only —
        // a cancel before any request exists has nothing to cancel (contract: "Cancels
        // a PENDING request; its onReady may then fire with null or not at all" — there
        // is no onReady yet), and the next request renders normally. Cancel AFTER the
        // request (the real supersede flow) is pinned by the test below.
        src.cancel(request)
        assertNotNull("a later, never-cancelled request must render", awaitTile(src, request))
    }

    @Test
    fun `cancel during render delivers null and does not poison the LRU`() {
        val gate = CountDownLatch(1)
        val (src, _) = source(List(1) { a4 }, gate)
        val request = TileRequest(0, 0, 0, 2f)
        val done = CountDownLatch(1)
        var delivered: RenderedTile? = null
        src.requestTile(request) {
            delivered = it
            done.countDown()
        }
        // Let the render thread reach render() (gate counts down on arrival) and cancel there.
        assertTrue("render thread must reach render()", gate.await(10, TimeUnit.SECONDS))
        src.cancel(request)
        gate.countDown()
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertNull("tile cancelled mid-render must deliver null", delivered)
        // FR-15 fix 5 note: the completed render IS cached (same key, same content — only
        // the cancelled REQUEST is nulled, via the slot epoch), so a fresh request for
        // the same tile is served — from the LRU here, by a re-render otherwise.
        assertNotNull(awaitTile(src, request))
    }

    @Test
    fun `out-of-range page delivers null exactly once`() {
        val (src, _) = source(List(1) { a4 })
        var calls = 0
        src.requestTile(TileRequest(3, 0, 0, 2f)) { assertNull(it); calls++ }
        assertEquals(1, calls)
    }

    @Test
    fun `second request for the same tile is served from the LRU without re-rendering`() {
        val (src, doc) = source(List(1) { a4 })
        val request = TileRequest(0, 0, 0, 2f)
        val first = awaitTile(src, request)!!
        val second = awaitTile(src, request)!!
        assertEquals("no second native render from cache", first, second)
        assertEquals(1, doc.pages.sumOf { it.renders })
    }

    @Test
    fun `provider LRU is bounded at 32 MiB and evicts least-recently-used tiles`() {
        val (src, doc) = source(List(1) { a4 })
        // FR-15 fix 4: zoom 8 tiles are 128-pt cells → 1024×1024 px ≈ 4.2 MiB of pixel
        // data: SEVEN fit into the 32 MiB provider bound, the EIGHTH evicts the LRU.
        // Eight full cells: columns 0..3 × rows 0..1 of the A4 page.
        val keys = (0..1).flatMap { r -> (0..3).map { c -> TileRequest(0, c, r, 8f) } }
        keys.forEach { assertNotNull(awaitTile(src, it)) }        // 8 renders; #1 evicted by #8
        // bigA (render #1) was evicted — a re-request re-renders (render #9).
        val a2 = awaitTile(src, keys[0])
        assertNotNull(a2)
        assertEquals(
            "cache holds at most seven 4.2 MiB tiles at a time — others evicted",
            9,
            doc.pages.sumOf { it.renders },
        )
        // Recency witness with small tiles (zoom 1 → 256-pt cell → 256² px ≈ 0.25 MiB):
        // both stay cached, nothing re-renders.
        val smallA = TileRequest(0, 0, 0, 1f)
        val smallB = TileRequest(0, 1, 0, 1f)
        assertNotNull(awaitTile(src, smallA))
        assertNotNull(awaitTile(src, smallB))
        assertNotNull(awaitTile(src, smallA))
        assertNotNull(awaitTile(src, smallB))
        assertEquals(
            "small tiles stay cached within the bound — no extra renders",
            11,
            doc.pages.sumOf { it.renders },
        )
    }

    // ------------------------------------------------------------------ policy + lifecycle

    @Test
    fun `renderer space mismatching the mediabox delivers null (rotate-crop policy)`() {
        // Renderer reports swapped/rotated dims (e.g. /Rotate 90) → tile skipped + logged,
        // never silently mis-mapped (T3 policy, reports/T3.md).
        val (src, _) = source(List(1) { a4 }, dimsOverride = 841 to 595)
        assertNull(awaitTile(src, TileRequest(0, 0, 0, 2f)))
    }

    @Test
    fun `shutdown stops the render pipeline with null deliveries`() {
        val (src, _) = source(List(1) { a4 })
        src.shutdown()
        var calls = 0
        src.requestTile(TileRequest(0, 0, 0, 2f)) {
            assertNull(it)
            calls++
        }
        assertEquals(1, calls)
    }

    @Test
    fun `page count is the renderer document's page count`() {
        val boxes = List(6) { a4 }
        val (src, _) = source(boxes)
        assertEquals(6, src.pageCount)
        // Geometry/renderer disagreement is a constructor precondition.
        var threw = false
        try {
            PdfRendererTileSource(FakeRendererDocument(boxes), boxes.drop(1))
        } catch (_: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }

    // ------------------------------------------------------------------ matrix math (pure)

    @Test
    fun `tileMatrixValues maps the tile rect onto the full bitmap`() {
        val zoom = 2f
        // A clipped edge tile of the non-zero-origin page (col 1, row 1).
        val rect = TileGrid.userRect(TileRequest(0, 1, 1, zoom), offsetBox)
        val m = Matrix().apply { setValues(PdfRendererTileSource.tileMatrixValues(offsetBox, rect, zoom)) }
        val pts = floatArrayOf(
            rect.left - offsetBox.left, offsetBox.top - rect.top,      // tile top-left (renderer space)
            rect.right - offsetBox.left, offsetBox.top - rect.bottom,  // tile bottom-right
        )
        m.mapPoints(pts)
        val (w, h) = TileGrid.tilePx(rect, zoom)
        assertEquals(0f, pts[0], 0.01f)
        assertEquals(0f, pts[1], 0.01f)
        assertEquals(w.toFloat(), pts[2], 1.01f)
        assertEquals(h.toFloat(), pts[3], 1.01f)
    }

    private fun source(
        boxes: List<PdfRect>,
        dimsOverride: Pair<Int, Int>,
    ): Pair<PdfRendererTileSource, FakeRendererDocument> {
        val doc = FakeRendererDocument(boxes, List(boxes.size) { dimsOverride })
        return PdfRendererTileSource(doc, boxes) to doc
    }
}
