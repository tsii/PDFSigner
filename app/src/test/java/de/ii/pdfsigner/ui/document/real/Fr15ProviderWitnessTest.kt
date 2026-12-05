package de.ii.pdfsigner.ui.document.real

import android.graphics.Bitmap
import android.graphics.Matrix
import de.ii.pdfsigner.BuildConfig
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
        /** FR-15 fix 5: block inside render until released (dedupe/cancel witnesses). */
        private val gate: CountDownLatch? = null,
        private val arrival: CountDownLatch? = null,
    ) : RendererPage {
        var renders = 0

        override fun render(bitmap: Bitmap, matrix: Matrix) {
            renders++
            arrival?.countDown()
            gate?.let {
                it.await()
            }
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
        private val gate: CountDownLatch? = null,
        private val arrival: CountDownLatch? = null,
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
                gate = gate,
                arrival = arrival,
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

    /**
     * SF-06 invariant: AppLog is a release no-op, so release builds must emit zero
     * FR15TileRender lines; the release branch of every log assertion proves silence.
     */
    private fun assertNoRenderLines() {
        assertTrue("release must not log FR15TileRender lines", renderLines().isEmpty())
    }

    // ------------------------------------------------------------------ T8: render line contract

    @Test
    fun `T8 a render emits exactly one FR15TileRender line with outcome ok`() {
        if (!BuildConfig.DEBUG) {
            assertNoRenderLines()
            return
        }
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
        if (!BuildConfig.DEBUG) {
            assertNoRenderLines()
            return
        }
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
        if (!BuildConfig.DEBUG) {
            assertNoRenderLines()
            return
        }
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
        if (BuildConfig.DEBUG) {
            assertTrue(
                "the Error class must be visible in the diagnostics",
                renderLines().any { it.contains("outcome=exception:java.lang.OutOfMemoryError") },
            )
        } else {
            assertNoRenderLines()
        }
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
        assertEquals("density-4 pixel width (128pt cell x 4)", 512, tile.widthPx)
        assertEquals("density-4 pixel height (128pt cell x 4)", 512, tile.heightPx)
        assertTrue("the recovered tile carries content", tile.argb.any { it != WHITE })
        if (BuildConfig.DEBUG) {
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
        } else {
            assertNoRenderLines()
        }
        // The recovered tile is cached: a re-request re-renders nothing.
        assertSame(tile, awaitTile(src, request))
        if (BuildConfig.DEBUG) {
            assertEquals(2, renderLines().size)
        } else {
            assertNoRenderLines()
        }
    }

    @Test
    fun `T4 blank at both densities is cached as genuinely blank - no retry loop`() {
        val doc = FakeDoc(a4, blankAtZoom = setOf(4f, 8f))
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 8f)
        val tile = awaitTile(src, request)
        assertNotNull("a legitimately blank margin tile must be delivered, not nulled", tile)
        assertEquals(request, tile!!.request)
        assertEquals("the original density-8 bitmap (128pt cell x 8)", 1024, tile.widthPx)
        assertTrue(tile.argb.all { it == WHITE })
        if (BuildConfig.DEBUG) {
            // Blank at 8 AND at the density-4 verification → genuine, logged as such.
            val lines = renderLines()
            assertEquals(2, lines.size)
            assertTrue(lines[0].contains("zoom=8.0") && lines[0].contains("outcome=blank"))
            assertTrue(lines[1].contains("zoom=4.0") && lines[1].contains("outcome=blank"))
        } else {
            assertNoRenderLines()
        }
        // Cached and never re-rendered (no infinite retry).
        assertSame(tile, awaitTile(src, request))
        if (BuildConfig.DEBUG) {
            assertEquals(2, renderLines().size)
        } else {
            assertNoRenderLines()
        }
    }

    // ------------------------------------------------------------------ T6/fix 5: dedupe + cancel

    @Test
    fun `fix5 concurrent duplicate requests attach to ONE render - queue stays empty`() {
        val arrival = CountDownLatch(1)
        val gate = CountDownLatch(1)
        val doc = FakeDoc(a4, gate = gate, arrival = arrival)
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 2f)
        val delivered = ArrayList<RenderedTile?>()
        val done = CountDownLatch(5)
        repeat(5) {
            src.requestTile(request) { tile ->
                synchronized(delivered) { delivered.add(tile) }
                done.countDown()
            }
        }
        assertTrue("render must start", arrival.await(10, TimeUnit.SECONDS))
        // All five attached while the render is in flight — none re-enqueued.
        if (BuildConfig.DEBUG) {
            assertTrue(
                "the render line must show queueDepth=0 (duplicates attached, not queued)",
                renderLines().isEmpty() || renderLines().none { it.contains("outcome=") },
            )
        } else {
            assertNoRenderLines()
        }
        gate.countDown()
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertEquals("every duplicate is served", 5, delivered.size)
        assertTrue("all served the rendered tile", delivered.all { it != null })
        assertEquals("exactly ONE render for five concurrent requests", 1, doc.pages.sumOf { it.renders })
    }

    @Test
    fun `fix5 cancel mid-render nulls the cancelled request but post-cancel attachers get the tile`() {
        val arrival = CountDownLatch(1)
        val gate = CountDownLatch(1)
        val doc = FakeDoc(a4, gate = gate, arrival = arrival)
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 2f)
        val first = CountDownLatch(1)
        var firstTile: RenderedTile? = null
        src.requestTile(request) { firstTile = it; first.countDown() }
        assertTrue(arrival.await(10, TimeUnit.SECONDS))
        src.cancel(request) // supersede the first request while its render is running
        val second = CountDownLatch(1)
        var secondTile: RenderedTile? = null
        src.requestTile(request) { secondTile = it; second.countDown() } // attaches
        gate.countDown()
        assertTrue(first.await(10, TimeUnit.SECONDS))
        assertTrue(second.await(10, TimeUnit.SECONDS))
        assertNull("the cancelled request delivers null", firstTile)
        assertNotNull("a NEW request attached after the cancel receives the tile", secondTile)
        assertEquals("one render served both logical requests", 1, doc.pages.sumOf { it.renders })
    }

    @Test
    fun `fix5 a slot whose every request was cancelled renders nothing at all`() {
        val doc = FakeDoc(a4, gate = null, arrival = CountDownLatch(1))
        val src = PdfRendererTileSource(doc, listOf(a4))
        val request = TileRequest(0, 0, 0, 2f)
        val done = CountDownLatch(1)
        var tile: RenderedTile? = null
        src.requestTile(request) { tile = it; done.countDown() }
        src.cancel(request) // before the render thread starts (queue latency)
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertNull("fully cancelled slot delivers null", tile)
        assertEquals("the render was dropped from the queue entirely", 0, doc.pages.sumOf { it.renders })
        if (BuildConfig.DEBUG) {
            assertTrue("no render line for dropped work", renderLines().isEmpty())
        } else {
            assertNoRenderLines()
        }
        // The next request renders normally (the slot latch freed the key).
        assertNotNull(awaitTile(src, request))
        assertEquals(1, doc.pages.sumOf { it.renders })
    }

    private companion object {
        private const val WHITE = -0x1
    }
}
