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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/**
 * FR-15 provider witnesses (reports/FR15_DIAG_COMPARISON.md §5): the `FR15TileRender`
 * diagnostic line contract (T8), render-thread survival under an injected
 * `OutOfMemoryError` (T3 — pre-fix the Error killed the single render thread and every
 * later request hung), content-verified blank classification (T4) and in-flight
 * request dedupe (fix 5). Runs against a deterministic [RendererDocument] fake — the
 * platform PdfRenderer is ART-only (see RealTileSourceInstrumentedTest).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Fr15ProviderWitnessTest {

    /** Render fake: content pixels by default; [blankAtZoom] leaves the primed white. */
    private class FakePage(
        override val widthPt: Int,
        override val heightPt: Int,
        private val blankAtZoom: Set<Float>,
        /** H1/H-C model: the caller (per-document) decides whether THIS render throws. */
        private val shouldThrow: () -> Boolean,
        private val markThrown: () -> Unit,
    ) : RendererPage {
        var renders = 0

        override fun render(bitmap: Bitmap, matrix: Matrix) {
            renders++
            if (shouldThrow()) {
                markThrown()
                throw OutOfMemoryError("injected FR-15 H-C")
            }
            val v = FloatArray(9)
            matrix.getValues(v)
            val zoom = v[Matrix.MSCALE_X]
            if (zoom in blankAtZoom) return // H5 model: "success", bitmap untouched (all white)
            val w = bitmap.width
            val h = bitmap.height
            val px = IntArray(w * h) { 0xFF202020.toInt() } // deterministic content
            bitmap.setPixels(px, 0, w, 0, 0, w, h)
        }

        override fun close() {}
    }

    private class FakeDoc(
        private val box: PdfRect,
        private val blankAtZoom: Set<Float> = emptySet(),
        private val dimsOverride: Pair<Int, Int>? = null,
        private val oomFirstRender: Boolean = false,
    ) : RendererDocument {
        val pages = ArrayList<FakePage>()

        /** Shared per-document: exactly the FIRST render call throws. */
        private val thrown = java.util.concurrent.atomic.AtomicBoolean(false)

        override val pageCount get() = 1
        override fun openPage(pageIndex: Int): RendererPage =
            FakePage(
                dimsOverride?.first ?: box.width.toInt(),
                dimsOverride?.second ?: box.height.toInt(),
                blankAtZoom,
                shouldThrow = { oomFirstRender && !thrown.get() },
                markThrown = { thrown.set(true) },
            ).also { pages.add(it) }
        override fun close() {}
    }

    private val a4 = PdfRect(left = 0f, bottom = 0f, top = 841.8898f, right = 595.27563f)

    @Before
    fun resetLog() {
        ShadowLog.reset()
    }

    private fun awaitTile(src: PdfRendererTileSource, request: TileRequest): RenderedTile? {
        val done = CountDownLatch(1)
        var delivered: RenderedTile? = null
        src.requestTile(request) {
            delivered = it
            done.countDown()
        }
        assertTrue("delivery must happen", done.await(10, TimeUnit.SECONDS))
        return delivered
    }

    private fun renderLines(): List<String> =
        ShadowLog.getLogs().filter { it.tag == "FR15TileRender" }.map { it.msg }

    // ------------------------------------------------------------------ T8: render line contract

    @Test
    fun `T8 a render emits exactly one FR15TileRender line with outcome ok`() {
        val doc = FakeDoc(a4)
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 2f)
        val tile = awaitTile(src, request)
        assertNotNull(tile)
        val rect = TileGrid.userRect(request, a4)
        val (w, h) = TileGrid.tilePx(rect, 2f)
        val lines = renderLines()
        assertEquals("exactly one render line per render", 1, lines.size)
        val line = lines[0]
        assertTrue(
            "line must start with key zoom px outcome: <$line>",
            line.startsWith("tile=0:0:0 zoom=2.0 px=${w}x${h} outcome=ok ms=") &&
                line.endsWith(" queueDepth=0"),
        )
    }

    @Test
    fun `T8 an LRU cache hit emits no render line`() {
        val doc = FakeDoc(a4)
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 1f)
        assertNotNull(awaitTile(src, request))
        val linesAfterFirst = renderLines().size
        assertNotNull(awaitTile(src, request)) // served from the provider LRU
        assertEquals("cache hits must not log a render", linesAfterFirst, renderLines().size)
        assertEquals("exactly one actual render", 1, doc.pages.sumOf { it.renders })
    }

    @Test
    fun `T8 the rotate-crop policy skip logs outcome dims`() {
        val src = PdfRendererTileSource(
            FakeDoc(a4, dimsOverride = 841 to 595),
            listOf(a4),
        )
        val tile = awaitTile(src, TileRequest(0, 0, 0, 2f))
        assertNull(tile)
        assertEquals(
            "the dims mismatch must be visible in the diagnostics",
            1,
            renderLines().count { it.contains("outcome=dims") },
        )
    }

    // ------------------------------------------------------------------ T3: render-thread survival

    @Test
    fun `T3 an OutOfMemoryError in render delivers null and the render thread survives`() {
        // Pre-fix (H-C): the Error escaped the Exception-only catch, killed the single
        // render thread and the first awaitTile below NEVER completed — every later
        // request hung forever (permanent, unlogged pipeline death).
        val doc = FakeDoc(a4, oomFirstRender = true)
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 2f)
        assertNull("the failing request must deliver null, not hang", awaitTile(src, request))
        assertTrue(
            "the Error class must be visible in the diagnostics",
            renderLines().any { it.contains("outcome=exception:java.lang.OutOfMemoryError") },
        )
        // The render thread SURVIVES: later requests render normally.
        val next = awaitTile(src, TileRequest(0, 0, 1, 2f))
        assertNotNull("thread must still render after an Error", next)
        val retry = awaitTile(src, request)
        assertNotNull("the failed tile must render again on re-request", retry)
    }

    // ------------------------------------------------------------------ T4: blank classification

    @Test
    fun `T4 blank at density 8 with content at density 4 is classified failed - density-4 tile delivered`() {
        val doc = FakeDoc(a4, blankAtZoom = setOf(8f))
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 8f)
        val tile = awaitTile(src, request)
        assertNotNull("a failed density-8 render must be recovered, not dropped", tile)
        // Delivered under the REQUESTED (density-8) key, rendered at density 4.
        assertEquals(request, tile!!.request)
        assertEquals("density-4 pixel width (256pt x 4)", 1024, tile.widthPx)
        assertEquals("density-4 pixel height (256pt x 4)", 1024, tile.heightPx)
        assertTrue("the recovered tile carries content", tile.argb.any { it != WHITE })
        // Log contract (E2E V2.1): blank at zoom 8, then ok at zoom 4 for the same cell.
        val lines = renderLines()
        assertEquals("lines: ${lines.joinToString(" || ")}", 2, lines.size)
        assertTrue(
            "line 1: <${lines[0]}>",
            lines[0].startsWith("tile=0:0:0 zoom=8.0 ") && lines[0].contains("outcome=blank"),
        )
        assertTrue(
            "line 2: <${lines[1]}>",
            lines[1].startsWith("tile=0:0:0 zoom=4.0 ") && lines[1].contains("outcome=ok"),
        )
        // The recovered tile is cached: a re-request re-renders nothing.
        assertSame(tile, awaitTile(src, request))
        assertEquals(2, renderLines().size)
    }

    @Test
    fun `T4 blank at both densities is cached as genuinely blank - no retry loop`() {
        val doc = FakeDoc(a4, blankAtZoom = setOf(4f, 8f))
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 8f)
        val tile = awaitTile(src, request)
        assertNotNull("a legitimately blank margin tile must be delivered, not nulled", tile)
        assertEquals(request, tile!!.request)
        assertEquals("the original density-8 bitmap", 2048, tile.widthPx)
        assertTrue(tile.argb.all { it == WHITE })
        // Blank at 8 AND at the density-4 verification → genuine, logged as such.
        val lines = renderLines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].contains("zoom=8.0") && lines[0].contains("outcome=blank"))
        assertTrue(lines[1].contains("zoom=4.0") && lines[1].contains("outcome=blank"))
        // Cached and never re-rendered (no infinite retry).
        assertSame(tile, awaitTile(src, request))
        assertEquals(2, renderLines().size)
    }

    private companion object {
        private const val WHITE = -0x1
    }
}
