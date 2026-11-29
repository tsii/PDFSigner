package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3R witness: transform correctness — user-space ↔ screen round-trips through the
 * SINGLE surface transform (OW-9), including pages with non-zero MediaBox origins
 * (OW-13) and pan/zoom state changes.
 */
class SurfaceTransformTest {

    private val layout = PageLayout(FakeDocumentPages.MEDIA_BOXES)
    private val transform = SurfaceTransform(layout).apply { setViewport(1080f, 1920f) }

    private val samplePoints = listOf(
        0 to PdfPoint(0f, 0f),
        0 to PdfPoint(595.276f, 841.89f),
        3 to PdfPoint(100f, 400f),
        // OW-13: non-zero MediaBox origins (pages 8 and 9 of the fake fixture).
        8 to PdfPoint(36f, 24f),
        8 to PdfPoint(631.276f, 865.89f),
        8 to PdfPoint(300f, 500f),
        9 to PdfPoint(18f, 18f),
        9 to PdfPoint(500f, 300f),
    )

    @Test
    fun `round trip screen to user to screen at fit zoom`() {
        transform.reset()
        for ((page, p) in samplePoints) {
            val (sx, sy) = transform.userToScreen(page, p)
            val hit = transform.screenToUser(sx, sy)
            assertNotNull("round-trip must hit page $page", hit)
            assertEquals(page, hit!!.page)
            assertTrue("user x for page $page", abs(hit.user.x - p.x) < 0.01f)
            assertTrue("user y for page $page", abs(hit.user.y - p.y) < 0.01f)
        }
    }

    @Test
    fun `round trip survives pan`() {
        transform.reset()
        transform.panBy(123f, 456f)
        for ((page, p) in samplePoints) {
            val (sx, sy) = transform.userToScreen(page, p)
            val hit = transform.screenToUser(sx, sy)
            assertEquals(page, hit!!.page)
            assertTrue(abs(hit.user.x - p.x) < 0.01f)
            assertTrue(abs(hit.user.y - p.y) < 0.01f)
        }
    }

    @Test
    fun `round trip survives zoom and deep pan`() {
        transform.reset()
        transform.zoomAt(500f, 900f, 200f)
        transform.scrollTo(150f, 3000f)
        for ((page, p) in samplePoints) {
            val (sx, sy) = transform.userToScreen(page, p)
            val hit = transform.screenToUser(sx, sy)
            if (hit == null) continue // panned-off-screen point: clamp may forbid exact scroll
            assertEquals(page, hit.page)
            assertTrue(abs(hit.user.x - p.x) < 0.01f)
            assertTrue(abs(hit.user.y - p.y) < 0.01f)
        }
    }

    @Test
    fun `non-zero mediabox origin maps page top-left to doc space top-left`() {
        // Page 8: MediaBox (36, 24, 631.276, 865.89). Its top-left in user space is
        // (36, 865.89); in doc space it must be exactly (0, pageTop[8]) — origin-aware.
        transform.reset()
        val (sx, sy) = transform.userToScreen(8, PdfPoint(36f, 865.89f))
        val (dx, dy) = Pair(transform.scrollX + sx / transform.scale, transform.scrollY + sy / transform.scale)
        assertEquals(0f, dx, 0.01f)
        assertEquals(layout.pageTop[8], dy, 0.01f)
    }

    @Test
    fun `gap between pages hit-tests to no page`() {
        transform.reset()
        // Bottom of page 0 .. top of page 1 = the 16pt gap.
        val gapTopDoc = layout.pageTop[0] + layout.pageHeights[0]
        val gapBottomDoc = layout.pageTop[1]
        val midGapDocY = (gapTopDoc + gapBottomDoc) / 2f
        val sy = (midGapDocY - transform.scrollY) * transform.scale
        val sx = (0f - transform.scrollX) * transform.scale
        assertNull(transform.screenToUser(sx, sy))
    }

    @Test
    fun `zoomAt keeps the doc point under the screen focus`() {
        transform.reset()
        val focus = Pair(400f, 700f)
        val before = transform.screenToUser(focus.first, focus.second)!!
        transform.zoomAt(focus.first, focus.second, transform.scale * 2.5f)
        val after = transform.screenToUser(focus.first, focus.second)!!
        assertEquals(before.page, after.page)
        assertTrue(abs(before.user.x - after.user.x) < 0.01f)
        assertTrue(abs(before.user.y - after.user.y) < 0.01f)
    }

    @Test
    fun `scroll clamps vertically to the document bounds`() {
        transform.reset()
        transform.scrollTo(0f, 1e6f)
        assertEquals(transform.maxScrollY(), transform.scrollY, 0.01f)
        transform.scrollTo(0f, -1e6f)
        assertEquals(0f, transform.scrollY, 0.01f)
    }

    @Test
    fun `narrow document centres horizontally when zoomed out`() {
        // Zoomed far out: the doc is narrower than the viewport → centered ⇒ negative scrollX.
        transform.setScale(0.5f) // min zoom
        assertTrue(transform.minScrollX() < 0f)
        transform.scrollTo(1e6f, 0f)
        assertEquals(transform.minScrollX(), transform.scrollX, 0.01f)
    }

    @Test
    fun `page layout bands are contiguous and ordered`() {
        var y = 0f
        for (i in 0 until layout.pageCount) {
            assertEquals(y, layout.pageTop[i], 1e-4f)
            y += layout.pageHeights[i] + layout.gapPt
        }
        assertEquals(10, layout.pageCount)
    }

    @Test
    fun `currentPage follows the viewport centre`() {
        transform.reset()
        transform.setScale(6f) // ≈100% on a 420dpi screen (viewport ≈ 320pt tall)
        // Park the viewport centre inside page 4.
        val centerOfPage4 = layout.pageTop[4] + 10f
        transform.scrollTo(0f, centerOfPage4 - transform.visibleDocH / 2f)
        assertEquals(4, transform.currentPage())
        // Centre inside the gap band attributes the page above (band rule, documented).
        val gapCenter = layout.pageTop[5] - layout.gapPt / 2f
        transform.scrollTo(0f, gapCenter - transform.visibleDocH / 2f)
        assertEquals(4, transform.currentPage())
    }
}
