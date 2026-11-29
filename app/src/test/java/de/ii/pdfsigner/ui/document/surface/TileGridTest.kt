package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3R witness: tile grid math — MediaBox clipping (incl. non-zero origins, OW-13),
 * viewport intersection and the zoom ladder that keeps the LRU cache effective.
 */
class TileGridTest {

    @Test
    fun `zoom ladder snaps up to the next power of two`() {
        assertEquals(1f, TileGrid.snapZoom(0.5f))
        assertEquals(1f, TileGrid.snapZoom(1f))
        assertEquals(2f, TileGrid.snapZoom(1.3f))
        assertEquals(4f, TileGrid.snapZoom(2.5f))
        assertEquals(8f, TileGrid.snapZoom(5f))
        assertEquals(8f, TileGrid.snapZoom(100f)) // capped at the top step
    }

    @Test
    fun `tile rect clips to a zero-origin mediabox`() {
        val mb = FakeDocumentPages.MEDIA_BOXES[0] // A4 portrait (0,0,841.89,595.276) in (l,b,t,r)
        val r = TileGrid.userRect(TileRequest(0, 2, 3, 1f), mb)
        assertEquals(512f, r.left, 1e-3f)
        assertEquals(595.276f, r.right, 1e-3f) // clipped at the right edge
        assertEquals(73.89f, r.top, 1e-3f)    // mb.top - 3*256
        assertEquals(0f, r.bottom, 1e-3f)     // clipped at the bottom edge
    }

    @Test
    fun `tile rect honours a non-zero mediabox origin`() {
        // OW-13: page 8 has MediaBox (36, 24, 631.276, 865.89).
        val mb = FakeDocumentPages.MEDIA_BOXES[8]
        val r = TileGrid.userRect(TileRequest(8, 0, 0, 1f), mb)
        assertEquals(36f, r.left, 1e-3f)          // origin-aware, not 0
        assertEquals(36f + 256f, r.right, 1e-3f)
        assertEquals(865.89f, r.top, 1e-3f)
        assertEquals(865.89f - 256f, r.bottom, 1e-3f)
    }

    @Test
    fun `full A4 page needs 3x4 tiles at any density`() {
        val mb = FakeDocumentPages.MEDIA_BOXES[0]
        val tiles = TileGrid.visibleTiles(
            0, mb,
            PdfRect(mb.left, mb.bottom, mb.top, mb.right),
            1f,
        )
        assertEquals("3 columns x 4 rows", 12, tiles.size)
        // Union covers the page with no overlap.
        val area = tiles.sumOf { (it.second.width * it.second.height).toDouble() }
        assertEquals(mb.width.toDouble() * mb.height, area, 1.0)
    }

    @Test
    fun `partial viewport requests only intersecting tiles`() {
        val mb = FakeDocumentPages.MEDIA_BOXES[0]
        // Bottom-left quarter of the page in user space.
        val visible = PdfRect(0f, 0f, 420.945f, 297.638f)
        val tiles = TileGrid.visibleTiles(0, mb, visible, 1f)
        assertTrue(tiles.isNotEmpty())
        assertTrue(tiles.size < 12)
        for ((request, rect) in tiles) {
            assertTrue(
                "tile $request must intersect the visible rect",
                rect.left < visible.right && rect.right > visible.left &&
                    rect.bottom < visible.top && rect.top > visible.bottom,
            )
        }
    }

    @Test
    fun `tile pixel dimensions scale with requested density`() {
        val mb = FakeDocumentPages.MEDIA_BOXES[0]
        val r = TileGrid.userRect(TileRequest(0, 0, 0, 4f), mb)
        val (w, h) = TileGrid.tilePx(r, 4f)
        assertEquals(1024, w)
        assertEquals(1024, h)
    }
}
