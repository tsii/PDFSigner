package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfRect
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * C2 readout follow-up (reports/BOARD_C2_READOUT_STANCE.md R1-R4/R6): the MANUAL-path rule on
 * short pages. The board replay used this 412 x 628 dp master page window at density 3
 * (1236 x 1884 px) and 1-dp scroll increments; this class is that replay as a permanent witness.
 *
 * Geometry follows the board tables: mixed A4-portrait / A4-landscape / A4 / A4, the all-short
 * A4-landscape and 16:9-slide documents, and the portrait-A4 / US-Letter-landscape controls.
 * "Short" means `pageHeight + gap < visibleDocH / 2`: at the fit-width resting zoom the A4
 * landscape and 16:9 pages are short, US-Letter landscape is not, and at 200 % none is short.
 */
class C2ReadoutRuleTest {

    private val density = 3f
    private val viewportW = 1236f // 412 dp
    private val viewportH = 1884f // 628 dp

    private val a4Portrait = PdfRect(0f, 0f, 841.89f, 595.276f)
    private val a4Landscape = PdfRect(0f, 0f, 595.276f, 841.89f)
    private val letterLandscape = PdfRect(0f, 0f, 612f, 792f)
    private val slide16x9 = PdfRect(0f, 0f, 841.89f * 9f / 16f, 841.89f)

    private fun transform(boxes: List<PdfRect>, zoomPercent: Int = 100): SurfaceTransform {
        val t = SurfaceTransform(PageLayout(boxes))
        t.setViewport(viewportW, viewportH)
        t.reset()
        if (zoomPercent != 100) t.setScale(t.fitScale * zoomPercent / 100f)
        return t
    }

    /** Window-dp height of the part of [page] inside the viewport (0 when it is off-screen). */
    private fun visiblePageDp(t: SurfaceTransform, page: Int): Float {
        val top = t.layout.pageTop[page]
        val bottom = top + t.layout.pageHeights[page]
        val visiblePt = max(0f, min(bottom, t.scrollY + t.visibleDocH) - max(top, t.scrollY))
        return visiblePt * t.scale / density
    }

    /**
     * R1 + R2: a 1-dp forward sweep never decreases and never names a page with 0 dp visible.
     * When [centreExact] is set this is also the R4 0-%-deviation witness: the chosen rule must
     * equal the plain centre rule at EVERY sampled position (portrait and Letter-landscape
     * controls, and every document at 200 %).
     */
    private fun assertForwardSweep(label: String, boxes: List<PdfRect>, zoomPercent: Int, centreExact: Boolean) {
        val t = transform(boxes, zoomPercent)
        val maxScrollDp = t.maxScrollY() * t.scale / density
        var previous = 0
        var dp = 0f
        var samples = 0
        while (dp <= maxScrollDp + 0.001f) {
            t.scrollTo(0f, dp * density / t.scale)
            val page = t.currentPage()
            assertTrue(
                "$label @${dp}dp (${zoomPercent}%): readout went backwards $previous -> $page",
                page >= previous,
            )
            val visibleDp = visiblePageDp(t, page)
            assertTrue(
                "$label @${dp}dp (${zoomPercent}%): page ${page + 1} has ${visibleDp}dp visible",
                visibleDp > 0.001f,
            )
            if (centreExact) {
                val centre = t.layout.pageAtDocY(t.scrollY + t.visibleDocH / 2f)
                assertEquals("$label @${dp}dp (${zoomPercent}%): centre-rule deviation", centre, page)
            }
            previous = page
            samples++
            dp += 1f
        }
        assertTrue("$label: sweep must cover the document", samples > 100)
    }

    @Test
    fun `R1 R2 manual path - mixed short document is monotonic and visible on a 1-dp fit-width sweep`() {
        assertForwardSweep("mixed A4/A4-landscape", listOf(a4Portrait, a4Landscape, a4Portrait, a4Portrait), 100, centreExact = false)
        assertForwardSweep("mixed A4/16:9-slide", listOf(a4Portrait, slide16x9, a4Portrait, a4Portrait), 100, centreExact = false)
    }

    @Test
    fun `R1 R2 manual path - all-short documents are monotonic and visible on a 1-dp fit-width sweep`() {
        assertForwardSweep("6 x A4 landscape", List(6) { a4Landscape }, 100, centreExact = false)
        assertForwardSweep("6 x 16:9 slide", List(6) { slide16x9 }, 100, centreExact = false)
    }

    @Test
    fun `R1 R4 portrait-only and US-Letter-landscape documents stay on the centre rule at fit-width`() {
        assertForwardSweep("6 x A4 portrait", List(6) { a4Portrait }, 100, centreExact = true)
        assertForwardSweep("6 x US-Letter landscape", List(6) { letterLandscape }, 100, centreExact = true)
    }

    @Test
    fun `R1 R4 at 200 percent every document stays on the centre rule`() {
        assertForwardSweep("mixed A4/A4-landscape", listOf(a4Portrait, a4Landscape, a4Portrait, a4Portrait), 200, centreExact = true)
        assertForwardSweep("6 x A4 landscape", List(6) { a4Landscape }, 200, centreExact = true)
        assertForwardSweep("6 x 16:9 slide", List(6) { slide16x9 }, 200, centreExact = true)
        assertForwardSweep("6 x A4 portrait", List(6) { a4Portrait }, 200, centreExact = true)
        assertForwardSweep("6 x US-Letter landscape", List(6) { letterLandscape }, 200, centreExact = true)
    }

    @Test
    fun `R2 the old zero-visible mixed-document positions now name a visible centre-rule page`() {
        val t = transform(listOf(a4Portrait, a4Landscape, a4Portrait, a4Portrait))
        for (atDp in listOf(410f, 700f, 712f, 718f)) {
            t.scrollTo(0f, atDp * density / t.scale)
            val page = t.currentPage()
            assertTrue("mixed @${atDp}dp: page ${page + 1} must be visible", visiblePageDp(t, page) > 0.001f)
            if (atDp >= 700f) {
                assertEquals("mixed @${atDp}dp: centre page after the short-page hold", 2, page)
            }
        }
        // The all-wide document end used to read page 4 while pages 5 and 6 filled the window.
        val wide = transform(List(6) { a4Landscape })
        wide.scrollTo(0f, wide.maxScrollY())
        assertEquals("all-wide document end follows the centre rule", 4, wide.currentPage())
        assertTrue("page 5 visible", visiblePageDp(wide, 4) > 0.001f)
        assertTrue("page 6 visible", visiblePageDp(wide, 5) > 0.001f)
    }

    @Test
    fun `R3 aligned stops - short and tall pages, exact and doc-point-rounded landings, keep the jumped page`() {
        val documents = listOf(
            "mixed short" to listOf(a4Portrait, a4Landscape, a4Portrait, a4Portrait),
            "all short" to List(6) { a4Landscape },
            "portrait control" to List(6) { a4Portrait },
            "Letter-landscape control" to List(6) { letterLandscape },
        )
        for ((label, boxes) in documents) {
            val t = transform(boxes)
            for (page in 0 until t.layout.pageCount) {
                val exact = t.scrollTargetForPage(page)
                // The last page of an all-short document has a bottom-aligned rest, not a
                // reachable top-aligned stop (OWED-F16-P3-LASTPAGE, separate design item).
                if (exact > t.maxScrollY() + SurfaceTransform.TOP_EDGE_SLACK_PX) continue
                for ((landingKind, landing) in listOf(
                    "exact" to exact,
                    "doc-point-rounded" to exact.roundToInt().toFloat(),
                )) {
                    t.scrollTo(0f, landing)
                    assertEquals(
                        "$label page ${page + 1} ($landingKind landing)",
                        page,
                        t.currentPage(),
                    )
                }
            }
        }
    }

    @Test
    fun `the aligned-stop hold is local - one dp past a short page's stop the centre rule resumes`() {
        val t = transform(listOf(a4Portrait, a4Landscape, a4Portrait, a4Portrait))
        val top = t.layout.pageTop[1]
        t.scrollTo(0f, top)
        assertEquals(1, t.currentPage())
        // One dp of forward manual scroll moves the page top above the window by more than the
        // half-point landing slack; the centre page (the successor) owns the readout again.
        t.scrollTo(0f, top + density / t.scale)
        assertEquals(2, t.currentPage())
        assertTrue(abs(t.scrollY - top) > SurfaceTransform.TOP_EDGE_SLACK_PX)
    }
}