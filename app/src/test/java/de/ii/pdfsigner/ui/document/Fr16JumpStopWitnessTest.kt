package de.ii.pdfsigner.ui.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.SystemClock
import android.view.View
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.saveshare.PortAssetsShadow
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * FR-16 page-jump stop witness (ACC FR-16 F1, reports/ACC_FR16.md; deputy ruling exec-4c8e7e,
 * option A): the REAL surface, drawn into a bitmap at the FR-16 page window (1236 × 1884 px =
 * 412 × 628 dp @3x, the master's page window y 88–716) over the REAL `fixtures/out/multipage.pdf`
 * (6 A4 pages), after `DocumentSurface.scrollToPage` — the dock pager's and "Go to page"'s path.
 *
 * Standard: the frozen masters `docs/design/S02_fullwidth_*` — page `<rect x='0' y='88'
 * width='412' height='582'>` with NOTHING above it, and the next page's strip inside the bottom
 * 38 dp band `<rect x='0' y='678' width='412' height='38'>` at 40 %. So a jump onto page N (N ≥ 2)
 * must land the page's top edge at the window top (row 0 = the page's own top outline), show no
 * strip of page N − 1 above it, and leave the next page's strip at 40 % inside the band — row for
 * row the composition the document start shows for page 1. The former centring rule (ACC: page at
 * 111.3–692.7 dp, page N − 1's strip at 88.0–101.3, a 12 dp peep) is what this witness rejects.
 *
 * Tiles are absent on purpose (NoTiles, as in [Fr16PeepWitnessTest]): every visible page area is
 * the placeholder grey, so pages are indistinguishable by content and only their outlines, the
 * background and the peep blend tell them apart. Frame numbers of this fixture at fit-width
 * 2.0763 px/pt: page 1748.1 px, 16 pt gap 33.2 px, page pitch 1781.3 px, band from row 1770.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [PortAssetsShadow::class], qualifiers = "w412dp-h916dp-xxhdpi")
class Fr16JumpStopWitnessTest {

    private val viewportW = 1236
    private val viewportH = 1884
    private val density = 3f
    private val bandPx = (FullWidthDimensions.PeekHeight.value * density).roundToInt() // 114
    private val bandTop = viewportH - bandPx // 1770

    private val sampleX = 618 // page centre — clear of the page outlines at x 0 / 1236
    private val outlineRgb = intArrayOf(0xCA, 0xC4, 0xD0) // `outlineVariant`, light

    private lateinit var surface: DocumentSurface

    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) = onReady(null)
        override fun cancel(request: TileRequest) {}
    }

    @Before
    fun setUp() {
        SaveShareTestSupport.initPortAssets()
        val root = walkToWorktreeRoot()
        val pdf = Path.of(root, "fixtures", "out", "multipage.pdf")
        assertTrue("fixture missing: $pdf", Files.isRegularFile(pdf))
        val source = PdfBoxDocumentSource(
            UriStreamOpener { uri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(uri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(de.ii.pdfsigner.core.Uri(pdf.toUri().toString()))
        assertEquals(6, document.pageCount)
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }

        surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(NoTiles(document.pageCount), mediaBoxes)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        // A black `surface` makes the 40 % blend measurable (see the class note).
        surface.backgroundColourOverride = 0xFF000000.toInt()
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun walkToWorktreeRoot(): String {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (Path.of(dir.path, "fixtures", "out").toFile().isDirectory) return dir.path
            dir = dir.parentFile
        }
        error("worktree root (fixtures/out) not found")
    }

    private fun draw(): Bitmap {
        surface.invalidate()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(viewportW, viewportH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF123456.toInt()) // marker: a pixel the surface never paints stays this
        surface.draw(canvas)
        return bitmap
    }

    private fun rgb(bitmap: Bitmap, y: Int, x: Int = sampleX): IntArray {
        val c = bitmap.getPixel(x, y)
        return intArrayOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    private fun assertNear(label: String, expected: IntArray, actual: IntArray, tolerance: Int) {
        for (i in 0 until 3) {
            assertTrue(
                "$label: channel ${"RGB"[i]} expected $expected ± $tolerance but was ${actual.joinToString(prefix = "[", postfix = "]")}",
                abs(expected[i] - actual[i]) <= tolerance,
            )
        }
    }

    private fun isGrey(c: IntArray, v: Int, tolerance: Int = 3) = c.all { abs(it - v) <= tolerance }

    /**
     * First row from the top whose colour leaves the page body by more than a placeholder tile
     * seam. With tiles absent, neighbouring placeholder rects leave a sub-pixel seam every ~531
     * rows where the white page paint shows through (EE vs E8 = 6 levels — FR-15's tile dst
     * abutment, not this witness's subject); a page outline is 30 levels, its AA blend 13+.
     */
    private fun firstRowOffBody(bmp: Bitmap, body: IntArray): Int =
        (2 until viewportH).first { !isGrey(rgb(bmp, it), body[1], 10) }

    private val black = intArrayOf(0, 0, 0)

    private fun jump(page: Int) {
        surface.scrollToPage(page, smooth = false)
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun transform() = surface.surfaceTransform!!

    /** Window px of a document-space y. */
    private fun px(docY: Float): Float = (docY - transform().scrollY) * transform().scale

    // ---------------------------------------------------------------- aligned stop: pages 2 … 5

    @Test
    fun `jump to page 2 - the page top sits at the window top and nothing of page 1 is above it`() {
        jump(1)
        val t = transform()
        assertEquals("the readout's page", 1, t.currentPage())
        assertEquals("page 2's top edge at the window top (master y 88 = the content origin)", 0f, px(t.layout.pageTop[1]), 0.01f)
        assertTrue("page 1 lies entirely above the window", px(t.layout.docRect(0).bottom) < 0f)

        val bmp = draw()
        // Row 0 is page 2's OWN top outline (1 dp `outlineVariant`, centred on the edge) — under
        // the centring rule row 0 was page 1's paper (its bottom outline at row 67, background
        // 68–101, page 2's top only at row 334 = 111.3 dp).
        assertNear("row 0 = page 2's top outline", outlineRgb, rgb(bmp, 0), 1)
        val body = rgb(bmp, 900) // page 2's body: placeholder grey
        assertTrue("precondition: opaque grey page body, got ${body.joinToString()}", isGrey(body, body[1]))
        assertNear("row 2 = page 2's body", body, rgb(bmp, 2), 1)
        // The first row from the top that is not page 2's body is page 2's own bottom outline,
        // one page height (1748.1 px) down — no foreign outline, no background above it.
        val bottomPx = px(t.layout.docRect(1).bottom)
        assertEquals(1748.1f, bottomPx, 0.1f)
        val firstNonBody = firstRowOffBody(bmp, body)
        assertTrue("first non-body row $firstNonBody vs the page's bottom outline at $bottomPx", firstNonBody in (bottomPx - 3.5f).roundToInt()..(bottomPx - 1f).roundToInt())
        assertNear("… which is the bottom outline", outlineRgb, rgb(bmp, bottomPx.roundToInt() - 1), 1)
        assertEquals("the page ends 582.7 dp below the window top (master: 670 − 88 = 582)", FullWidthDimensions.PageHeight.value, bottomPx / density, 0.75f)
    }

    @Test
    fun `jump to a middle page - the page top at row 0 and the next page at 40 percent inside the bottom 38 dp band`() {
        for (page in 2..4) { // "Page 3 of 6" … "Page 5 of 6"
            val label = "jump to page ${page + 1}"
            jump(page)
            assertAlignedStop(label, page)
        }
    }

    private fun assertAlignedStop(label: String, page: Int, topTolerancePx: Float = 0.01f) {
        val t = transform()
        val layout = t.layout
        assertEquals("$label: the readout's page", page, t.currentPage())
        assertTrue("$label: page top at the window top (${px(layout.pageTop[page])} px)", abs(px(layout.pageTop[page])) <= topTolerancePx)
        assertTrue("$label: nothing of page $page above it", px(layout.docRect(page - 1).bottom) < 0f)

        val bmp = draw()
        assertNear("$label: row 0 = the page's own top outline", outlineRgb, rgb(bmp, 0), 1)
        val body = rgb(bmp, 900)
        assertTrue("$label: precondition: opaque grey page body, got ${body.joinToString()}", isGrey(body, body[1]))
        assertNear("$label: row 2 = the page's body", body, rgb(bmp, 2), 1)
        val bottomPx = px(layout.docRect(page).bottom)
        val firstNonBody = firstRowOffBody(bmp, body)
        assertTrue("$label: first non-body row $firstNonBody is the page's own bottom outline ($bottomPx)", firstNonBody in (bottomPx - 3.5f).roundToInt()..(bottomPx - 1f).roundToInt())

        // The next page's top edge: 1781.3 px down — INSIDE the band (1770), so nothing of the
        // next page is undimmed above it; under the centring rule it came at row 1848 (a 12 dp peep).
        val nextTopPx = px(layout.docRect(page + 1).top)
        assertEquals("$label: page pitch", 1781.3f, nextTopPx, 0.1f + topTolerancePx)
        assertTrue("$label: the next page's top $nextTopPx lies inside the 38 dp band (from $bandTop)", nextTopPx >= bandTop && nextTopPx < viewportH)
        val gapRows = bandTop until (nextTopPx - 2f).roundToInt()
        for (y in gapRows) assertNear("$label: band row $y above the strip is untouched background (the inter-page gap)", black, rgb(bmp, y), 0)
        val dimmedBody = IntArray(3) { (body[it] * FullWidthDimensions.PeekAlpha).roundToInt() }
        // The strip's top outline (centred on the edge at nextTopPx) is dimmed like its content …
        assertNear("$label: next page outline at 40 %", IntArray(3) { (outlineRgb[it] * FullWidthDimensions.PeekAlpha).roundToInt() }, rgb(bmp, nextTopPx.roundToInt()), 3)
        // … and its content runs at 40 % down to the last row of the window: a 34.2 dp peep.
        for (y in (nextTopPx + 2f).roundToInt() until viewportH step 37) {
            assertNear("$label: next page content at 40 % (row $y)", dimmedBody, rgb(bmp, y), 1)
        }
        assertNear("$label: … down to the last row", dimmedBody, rgb(bmp, viewportH - 1), 1)
        assertEquals("$label: peep height", 34.2f, (viewportH - nextTopPx) / density, 0.1f + topTolerancePx / density)
        // Nothing opaque anywhere in the band: every non-background row is a 40 % blend.
        val opaqueFloor = dimmedBody[1] + 4
        for (y in bandTop until viewportH) {
            val c = rgb(bmp, y)
            assertTrue("$label: band row $y is background or a 40 % blend, got ${c.joinToString()}", isGrey(c, 0, 2) || c.all { it <= opaqueFloor })
        }
    }

    @Test
    fun `every aligned stop shows the document start's composition - row for row the frame of page 1`() {
        // The master's judged state 1 (page 1 at the document start) and every jump stop of a
        // middle page are the SAME composition: with content-neutral pages the frames are equal
        // (± one level of float noise) — the previous-page strip of the centring rule is not.
        val start = pixels(draw())
        for (page in 1..4) {
            jump(page)
            assertEquals("readout", page, transform().currentPage())
            val stop = pixels(draw())
            var worst = 0
            for (i in start.indices) {
                val d = maxChannelDelta(start[i], stop[i])
                if (d > worst) worst = d
            }
            assertTrue("jump to page ${page + 1}: the frame differs from the document start by $worst levels", worst <= 1)
        }
    }

    private fun pixels(bmp: Bitmap): IntArray {
        val px = IntArray(viewportW * viewportH)
        bmp.getPixels(px, 0, viewportW, 0, 0, viewportW, viewportH)
        return px
    }

    private fun maxChannelDelta(a: Int, b: Int): Int =
        maxOf(abs(((a shr 16) and 0xFF) - ((b shr 16) and 0xFF)), abs(((a shr 8) and 0xFF) - ((b shr 8) and 0xFF)), abs((a and 0xFF) - (b and 0xFF)))

    // ---------------------------------------------------------------- the last page: the scroll bound

    @Test
    fun `jump to the last page - clamped at the document end without overscroll, its bottom at the window bottom, no peep`() {
        jump(5)
        val t = transform()
        val layout = t.layout
        assertEquals("clamped at maxScrollY", t.maxScrollY(), t.scrollY, 0f)
        assertTrue("no overscroll", t.scrollY <= t.maxScrollY())
        assertEquals("the readout's page", 5, t.currentPage())
        // The last page (582.7 dp) cannot rest top-aligned without scrolling past the document
        // end: it rests with its BOTTOM at the window bottom (master y 716), the 45.3 dp slack
        // of window − page above it showing page 5 and the gap. The master has no variant for
        // the document end; the bound itself is the pinned semantics (PageJumpMathTest).
        assertEquals("bottom edge at the window bottom", viewportH.toFloat(), px(layout.docRect(5).bottom), 0.01f)
        assertEquals("… with the window − page slack above it", (viewportH - layout.pageHeights[5] * t.scale), px(layout.pageTop[5]), 0.01f)
        assertTrue("the page's top is below the window top", px(layout.pageTop[5]) > 0f)
        val bmp = draw()
        val body = rgb(bmp, 900)
        assertTrue("precondition: opaque grey page body, got ${body.joinToString()}", isGrey(body, body[1]))
        assertNear("last page body in the band stays opaque (no peep)", body, rgb(bmp, bandTop + 2), 1)
        assertNear("… down to the last row", body, rgb(bmp, viewportH - 3), 1)
    }

    // ---------------------------------------------------------------- short pages + animated jump

    @Test
    fun `immediate and smooth jumps onto a short landscape page keep the readout on it`() {
        val a4Portrait = PdfRect(0f, 0f, 841.89f, 595.276f)
        val a4Landscape = PdfRect(0f, 0f, 595.276f, 841.89f)
        val mixed = DocumentSurface(RuntimeEnvironment.getApplication())
        mixed.attach(NoTiles(4), listOf(a4Portrait, a4Landscape, a4Portrait, a4Portrait))
        mixed.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        mixed.layout(0, 0, viewportW, viewportH)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val t = mixed.surfaceTransform!!
        assertTrue(
            "precondition: page 2 is short at fit-width",
            t.layout.pageHeights[1] + t.layout.gapPt < t.visibleDocH / 2f,
        )

        mixed.scrollToPage(1, smooth = false)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("immediate jump", 1, t.currentPage())

        mixed.scrollToPage(1, smooth = true)
        assertTrue("the jump must start an animation", mixed.isAnimating)
        var guard = 0
        while (guard++ < 600) {
            if (!mixed.stepAnimation()) break
            SystemClock.sleep(16)
        }
        shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals("smooth jump's doc-point-rounded landing", 1, t.currentPage())
    }

    @Test
    fun `the smooth jump lands on the same aligned stop`() {
        surface.scrollToPage(2, smooth = true)
        assertTrue("the jump must start an animation", surface.isAnimating)
        var guard = 0
        while (guard++ < 600) {
            if (!surface.stepAnimation()) break
            SystemClock.sleep(16)
        }
        // The OverScroller stops on a whole pixel: at most half a pixel off the exact page top.
        assertAlignedStop("smooth jump to page 3", 2, topTolerancePx = 0.5f)
    }
}
