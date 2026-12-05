package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-16 page-jump stop — the math witness (ACC FR-16 F1, reports/ACC_FR16.md; deputy ruling
 * exec-4c8e7e, option A). Standard: the frozen masters `docs/design/S02_fullwidth_*` — page
 * `<rect x='0' y='88' width='412' height='582'>` with NOTHING above it, and the next page's strip
 * inside the bottom 38 dp band `<rect x='0' y='678' width='412' height='38'>` at 40 %. The page
 * window is y 88–716 (628 dp); every number below is that window in dp at the client density 3.0
 * (1236 × 1884 px), i.e. window-relative dp + 88 = the master frame's y.
 *
 * "Go to page N" must resolve to the ALIGNED STOP the scroll path shows for page N: the page's
 * top edge at the window top. The former rule centred a page shorter than the window (ACC: the
 * previous page's strip at 88.0–99.0, the page at 111.3–692.7 instead of 88–670, a 12 dp peep
 * instead of the 38 dp band).
 */
class Fr16JumpStopMathTest {

    private val density = 3f
    private val viewportW = 1236f // 412 dp
    private val viewportH = 1884f // 628 dp — the master page window y 88–716
    private val windowTopDp = 88f // master frame y of the window top

    private val a4 = PdfRect(0f, 0f, 841.89f, 595.276f) // (left, bottom, top, right)
    private val a4Landscape = PdfRect(0f, 0f, 595.276f, 841.89f)

    private val layout = PageLayout(List(6) { a4 })
    private val t = SurfaceTransform(layout).also {
        it.setViewport(viewportW, viewportH)
        it.reset()
    }

    private fun dp(px: Float) = px / density

    /** Window-relative dp of a document-space y (0 = window top = master y 88). */
    private fun windowDp(docY: Float) = dp((docY - t.scrollY) * t.scale)

    @Test
    fun `every jump target is the page's top edge - the aligned stop`() {
        for (page in 0 until layout.pageCount) {
            assertEquals("target of page ${page + 1}", layout.pageTop[page], t.scrollTargetForPage(page), 0f)
        }
    }

    @Test
    fun `jump to page 2 - the page top sits at the window top, master y 88 - with nothing of page 1 above it`() {
        t.scrollTo(0f, t.scrollTargetForPage(1))
        assertEquals("page 2's top edge (window-relative dp)", 0f, windowDp(layout.pageTop[1]), 0.01f)
        // A4 at 412 dp wide is 582.7 dp; the master ledger rounds it to 582 (y 88–670).
        assertEquals("page 2's bottom edge: the master's 582 dp page", FullWidthDimensions.PageHeight.value, windowDp(layout.docRect(1).bottom), 0.75f)
        assertTrue("page 1 lies entirely above the window — no previous-page strip", windowDp(layout.docRect(0).bottom) < 0f)
        // Discriminates the former centring rule: 628 − 582.7 = 45.3 dp, i.e. 22.65 dp above the page.
        val centredTopDp = (dp(viewportH) - dp(layout.pageHeights[1] * t.scale)) / 2f
        assertEquals(22.65f, centredTopDp, 0.05f)
        assertTrue("the page is not centred", kotlin.math.abs(windowDp(layout.pageTop[1]) - centredTopDp) > 20f)
    }

    @Test
    fun `middle pages land on the same aligned stop - the next page peeps inside the bottom 38 dp band, master y 678-716`() {
        val bandDp = FullWidthDimensions.PeekHeight.value
        assertEquals(38f, bandDp, 0.01f)
        val bandTopDp = dp(viewportH) - bandDp // 590 → master frame y 678
        assertEquals(590f, bandTopDp, 0.01f)
        assertEquals("the band on the master frame", 678f, windowTopDp + bandTopDp, 0.01f)
        for (page in 1..4) { // "Page 2 of 6" … "Page 5 of 6"
            val label = "jump to page ${page + 1}"
            t.scrollTo(0f, t.scrollTargetForPage(page))
            assertEquals("$label: page top at the window top", 0f, windowDp(layout.pageTop[page]), 0.01f)
            assertTrue("$label: nothing above the page", windowDp(layout.docRect(page - 1).bottom) < 0f)
            val nextTopDp = windowDp(layout.docRect(page + 1).top)
            // A4 pitch 582.7 + 11.1 = 593.8 dp (ACC F4): the strip starts INSIDE the 590–628 band …
            assertEquals("$label: the next page's top edge (page pitch)", 593.8f, nextTopDp, 0.1f)
            assertTrue("$label: the strip lies inside the band (nothing of the next page above it)", nextTopDp >= bandTopDp)
            assertEquals("$label: the band's first rows are the inter-page gap", 3.8f, nextTopDp - bandTopDp, 0.1f)
            // … and runs to the window bottom: a 34.2 dp peep (ACC F4: 34.3) where the centred stop left 12 dp.
            assertEquals("$label: peep height", dp(viewportH) - nextTopDp, 34.2f, 0.1f)
        }
    }

    @Test
    fun `the readout names the jumped-to page at every stop`() {
        for (page in 0 until layout.pageCount) {
            t.scrollTo(0f, t.scrollTargetForPage(page))
            assertEquals("readout after the jump to page ${page + 1}", page, t.currentPage())
        }
    }

    @Test
    fun `the last page clamps at the document end - no overscroll, its bottom at the window bottom, no peep`() {
        val last = layout.pageCount - 1
        val pageDp = dp(layout.pageHeights[last] * t.scale)
        t.scrollTo(0f, t.scrollTargetForPage(last))
        assertEquals("clamped at maxScrollY", t.maxScrollY(), t.scrollY, 0f)
        assertTrue("no overscroll: the scroll never exceeds the bounds", t.scrollY <= t.maxScrollY())
        assertTrue("the page (582.7 dp) is shorter than the window, so it rests bottom-aligned", t.scrollY < layout.pageTop[last])
        assertEquals("its bottom edge at the window bottom (master frame y 716)", dp(viewportH), windowDp(layout.docRect(last).bottom), 0.01f)
        assertEquals("… i.e. the 45.3 dp slack of window − page above it", dp(viewportH) - pageDp, windowDp(layout.docRect(last).top), 0.01f)
        assertEquals(last, t.currentPage())
        assertEquals("the last page has no successor to peep", last, layout.pageCount - 1)
    }

    @Test
    fun `a landscape page at fit-width lands top-aligned too and the readout stays on it - also for the smooth jump's doc-point landing`() {
        // Mixed document: the fit scale follows the widest (landscape) page; the landscape page
        // then spans the full 412 dp width and is 291.3 dp tall — too short to reach the window
        // centre (314 dp) even when pinned to the top (291.3 + 7.8 < 314).
        val mixed = PageLayout(listOf(a4, a4Landscape, a4, a4))
        val m = SurfaceTransform(mixed).also {
            it.setViewport(viewportW, viewportH)
            it.reset()
        }
        assertEquals(291.3f, dp(mixed.pageHeights[1] * m.scale), 0.05f)
        assertTrue("precondition: a short page", mixed.pageHeights[1] + mixed.gapPt < m.visibleDocH / 2f)

        assertEquals(mixed.pageTop[1], m.scrollTargetForPage(1), 0f)
        m.scrollTo(0f, m.scrollTargetForPage(1))
        assertEquals(0f, dp((mixed.pageTop[1] - m.scrollY) * m.scale), 0.001f)
        assertEquals("the readout names the landscape page", 1, m.currentPage())

        // scrollToPage feeds the OverScroller integer DOCUMENT coordinates, so its final landing
        // is the page top rounded to a whole doc point — at most half a point off, not half a px.
        val landed = mixed.pageTop[1].roundToInt().toFloat()
        val landingErrorPt = abs(landed - mixed.pageTop[1])
        assertTrue("OverScroller landing error is doc-point-quantised", landingErrorPt <= 0.5f)
        m.scrollTo(0f, landed)
        assertEquals(1, m.currentPage())
        // C2 manual-path re-pin: one whole document point of content pulled DOWN puts the
        // short page's top below the viewport top. The centre is already on page 3, but the
        // aligned-stop hold keeps page 2 until its top reaches the viewport; otherwise a
        // forward sweep would read page 3 here and flip BACK to page 2 at the aligned stop.
        m.scrollTo(0f, mixed.pageTop[1] - 1f)
        assertEquals(1, m.currentPage())
    }

    @Test
    fun `smooth jump onto a short landscape page keeps the readout on it - OverScroller doc-point slack`() {
        // OWED-F16-P2-1 fail-before/green-after witness. At scale 2.0763 px/pt the old
        // px-converted slack was only 0.501 / scale = 0.2413 pt, while scrollToPage rounds the
        // OverScroller start and target in DOCUMENT POINTS: the landing error is up to 0.5 pt.
        // The page below is chosen so the real landing error is 0.498 pt = 1.034 px: outside the
        // old slack but inside the correct 0.501 pt doc-point slack. Page 7 (index 6) is short
        // and follows a tall page, so the old readout announced its successor, page 8 (index 7).
        val mixed = PageLayout(listOf(a4, a4, a4Landscape, a4Landscape, a4Landscape, a4, a4Landscape, a4))
        val m = SurfaceTransform(mixed).also {
            it.setViewport(1748f, 2665f) // same aspect as the master window, at the review's scale
            it.reset()
        }
        val target = 6
        val exactTop = mixed.pageTop[target]
        val landed = exactTop.roundToInt().toFloat() // OverScroller final currY
        val landingErrorPt = abs(landed - exactTop)
        val landingErrorPx = landingErrorPt * m.scale
        val oldSlackPt = 0.501f / m.scale

        assertEquals(2.0763f, m.scale, 0.001f)
        assertEquals(0.2413f, oldSlackPt, 0.001f)
        assertTrue("precondition: a short page", mixed.pageHeights[target] + mixed.gapPt < m.visibleDocH / 2f)
        assertTrue("precondition: the page above is tall", mixed.pageHeights[target - 1] + mixed.gapPt >= m.visibleDocH / 2f)
        assertTrue(
            "the landing error ($landingErrorPt pt / $landingErrorPx px) must discriminate the old slack ($oldSlackPt pt)",
            landingErrorPt > oldSlackPt && landingErrorPt <= 0.5f,
        )
        assertEquals(0.4980f, landingErrorPt, 0.001f)
        assertEquals(1.0341f, landingErrorPx, 0.001f)

        m.scrollTo(0f, landed)
        assertEquals(
            "no successor announcement after the smooth jump (landing error $landingErrorPt pt, old slack $oldSlackPt pt)",
            target,
            m.currentPage(),
        )
    }
}
