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
    fun `short pages centre instead of top-aligning`() {
        // Page 6 (A4 landscape, 595pt) at fit-width zoom is shorter than the viewport
        // (≈1496pt): the target must pull the page towards the viewport centre.
        transform.reset()
        val t6 = transform.scrollTargetForPage(6)
        val top6 = layout.pageTop[6]
        assertTrue("page 6 target must precede its top edge", t6 < top6)
        val centreDocY = t6 + transform.visibleDocH / 2f
        assertTrue(
            "centre must land inside page 6",
            centreDocY in layout.pageTop[6]..(layout.pageTop[6] + layout.pageHeights[6]),
        )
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
