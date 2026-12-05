package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3R witness: page-jump math on the ≥5-page fixture (fake provider has 10) — the
 * D-F1-multipage quick-jump core, exercised pure-JVM before the UI-level witness.
 */
class PageJumpMathTest {

    private val layout = PageLayout(FakeDocumentPages.MEDIA_BOXES)
    private val transform = SurfaceTransform(layout).apply { setViewport(1080f, 1920f) }

    @Test
    fun `targets are monotonic across all ten pages`() {
        transform.reset()
        var prev = Float.NEGATIVE_INFINITY
        for (p in 0 until layout.pageCount) {
            val target = transform.scrollTargetForPage(p)
            assertTrue("target for page $p must not regress", target >= prev)
            prev = target
        }
    }

    @Test
    fun `immediate jump lands every page in the centre of observation`() {
        // 1:1 zoom: viewport height (26.7pt) is smaller than every page, so the
        // viewport centre always sits inside the jumped-to page.
        transform.reset()
        transform.setScale(6f) // ≈100% on a 420dpi screen
        for (p in 0 until layout.pageCount) {
            transform.scrollTo(0f, transform.scrollTargetForPage(p))
            assertEquals("jump to page $p must make it current", p, transform.currentPage())
        }
    }

    @Test
    fun `short pages top-align at the aligned stop like every other page - and stay the readout's page`() {
        // FR-16 aligned stop (ACC FR-16 F1; frozen master S02_fullwidth: page y 88–670 with NOTHING
        // above it, the next page's strip in the bottom 38 dp band). Page 6 (A4 landscape, 595 pt)
        // at fit-width is shorter than half the viewport (≈1496 pt): its target is STILL its top
        // edge — no centring pull, which left the previous page's strip above the page — and the
        // readout names page 6 (a short page owning the viewport top is the page being read).
        transform.reset()
        assertEquals("the target is the page's top edge", layout.pageTop[6], transform.scrollTargetForPage(6), 0f)
        transform.scrollTo(0f, transform.scrollTargetForPage(6))
        assertEquals("page 6's top at the viewport top", layout.pageTop[6], transform.scrollY, 0f)
        assertEquals("the readout's page", 6, transform.currentPage())
        // C2 manual-path re-pin: half a page of manual scroll is outside the aligned-stop hold,
        // so the readout follows the viewport centre to page 7 (the old top-edge exception kept
        // page 6 for its whole band, which made the readout run behind on all-wide documents).
        transform.panBy(0f, -(layout.pageHeights[6] / 2f) * transform.scale)
        assertEquals("manual scroll resumes the centre rule", 7, transform.currentPage())
        transform.scrollTo(0f, transform.scrollTargetForPage(7))
        assertEquals(7, transform.currentPage())
    }

    @Test
    fun `jump to page 0 clamps at document top`() {
        transform.reset()
        transform.setScale(6f) // ≈100% on a 420dpi screen
        transform.scrollTo(0f, transform.scrollTargetForPage(0))
        assertEquals(0f, transform.scrollY, 0.01f)
        assertEquals(0, transform.currentPage())
    }

    @Test
    fun `jump to the last page lands inside it and hard scroll clamps at bottom`() {
        transform.reset()
        transform.setScale(6f) // ≈100% on a 420dpi screen
        // 1:1 zoom: the jump target is inside the scroll range — no clamp needed.
        transform.scrollTo(0f, transform.scrollTargetForPage(layout.pageCount - 1))
        assertEquals(layout.pageCount - 1, transform.currentPage())
        // A beyond-the-end scroll clamps at the bottom and still observes the last page
        // (viewport centre stays inside it — 1:1 zoom keeps the centre on the page).
        transform.scrollTo(0f, 1e6f)
        assertEquals(transform.maxScrollY(), transform.scrollY, 0.01f)
        assertEquals(layout.pageCount - 1, transform.currentPage())
    }

    @Test
    fun `page tops include the inter-page gap`() {
        assertEquals(0f, layout.pageTop[0], 0f)
        for (p in 1 until layout.pageCount) {
            assertEquals(
                layout.pageTop[p - 1] + layout.pageHeights[p - 1] + layout.gapPt,
                layout.pageTop[p],
                1e-4f,
            )
        }
    }

    @Test
    fun `five page fixture minimum is exceeded`() {
        assertTrue("fake fixture must have ≥5 pages for the ledger witness", layout.pageCount >= 5)
        assertEquals(10, layout.pageCount)
    }
}
