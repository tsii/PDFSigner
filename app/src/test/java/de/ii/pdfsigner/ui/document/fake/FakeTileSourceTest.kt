package de.ii.pdfsigner.ui.document.fake

import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.ui.document.surface.TileGrid
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3R witness: the fake page provider — deterministic, distinguishable, async
 * (contract: onReady exactly once, any thread; cancel ⇒ null).
 */
class FakeTileSourceTest {

    @Test
    fun `fixture has at least eight pages with known geometry`() {
        val source = FakeTileSource()
        assertEquals(10, source.pageCount)
        assertTrue(source.pageCount >= 8)
        assertEquals(10, FakeDocumentPages.MEDIA_BOXES.size)
    }

    @Test
    fun `rendering is deterministic across calls`() {
        val source = FakeTileSource()
        val request = TileRequest(4, 1, 1, 2f)
        val a = source.render(request)
        val b = source.render(request)
        assertEquals(a.widthPx, b.widthPx)
        assertEquals(a.heightPx, b.heightPx)
        assertTrue("same request must render byte-identically", a.argb.contentEquals(b.argb))
    }

    @Test
    fun `tile pixel dimensions match the grid math`() {
        val source = FakeTileSource()
        val request = TileRequest(8, 0, 0, 2f) // non-zero-origin page (OW-13)
        val tile = source.render(request)
        val rect = TileGrid.userRect(request, source.mediaBox(8))
        val (w, h) = TileGrid.tilePx(rect, request.zoom)
        assertEquals(w, tile.widthPx)
        assertEquals(h, tile.heightPx)
        assertEquals(w * h, tile.argb.size)
    }

    @Test
    fun `pages are distinguishable by content`() {
        val source = FakeTileSource()
        val t0 = source.render(TileRequest(0, 0, 2, 1f))
        val t1 = source.render(TileRequest(1, 0, 2, 1f))
        assertNotEquals("page 0 vs page 1 content", t0.argb.toList(), t1.argb.toList())
        val page0Header = source.render(TileRequest(0, 0, 0, 1f))
        val page5Header = source.render(TileRequest(5, 0, 0, 1f))
        // Column ~100 of the top tile row: past the 10px corner marker, inside the header band.
        assertNotEquals("header bands must differ per page", page0Header.argb[100], page5Header.argb[100])
    }

    @Test
    fun `tiles of one page are distinguishable by corner markers`() {
        val source = FakeTileSource()
        val a = source.render(TileRequest(2, 0, 0, 1f))
        val b = source.render(TileRequest(2, 1, 0, 1f))
        // Top-left 10x10 corner encodes (tileX, tileY) — the first pixel differs.
        assertNotEquals(a.argb[0], b.argb[0])
    }

    @Test
    fun `async delivery fires exactly once with the deterministic content`() {
        val source = FakeTileSource()
        val request = TileRequest(3, 0, 0, 1f)
        val deliveries = AtomicInteger(0)
        val latch = CountDownLatch(1)
        source.requestTile(request) { tile ->
            deliveries.incrementAndGet()
            val expected = source.render(request)
            assertEquals(expected.widthPx, tile!!.widthPx)
            assertTrue(tile.argb.contentEquals(expected.argb))
            latch.countDown()
        }
        assertTrue("delivery must arrive within 10s", latch.await(10, TimeUnit.SECONDS))
        assertEquals(1, deliveries.get())
    }

    @Test
    fun `cancelled request delivers null`() {
        val source = FakeTileSource()
        val request = TileRequest(6, 0, 0, 1f)
        val latch = CountDownLatch(1)
        source.requestTile(request) { tile ->
            assertNull("cancelled request must deliver null", tile)
            latch.countDown()
        }
        source.cancel(request)
        assertTrue(latch.await(10, TimeUnit.SECONDS))
    }

    @Test
    fun `out-of-range page delivers null exactly once`() {
        val source = FakeTileSource()
        val deliveries = AtomicInteger(0)
        val latch = CountDownLatch(1)
        source.requestTile(TileRequest(99, 0, 0, 1f)) { tile ->
            deliveries.incrementAndGet()
            assertNull(tile)
            latch.countDown()
        }
        assertTrue(latch.await(10, TimeUnit.SECONDS))
        assertEquals(1, deliveries.get())
    }
}
