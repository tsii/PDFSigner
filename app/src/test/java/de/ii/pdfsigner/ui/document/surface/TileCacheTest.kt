package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * T3R witness: bounded-memory LRU tile cache (D-F1-multipage / N2) — byte-accurate
 * accounting and least-recently-used eviction.
 */
class TileCacheTest {

    private fun cacheOf(maxBytes: Long) =
        TileCache<RenderedTile>(maxBytes, keyOf = { it.request }, costOf = { TileGrid.costBytes(it) })

    private fun tile(page: Int, tileX: Int, tileY: Int, px: Int = 256): RenderedTile {
        val request = TileRequest(page, tileX, tileY, 1f)
        return RenderedTile(request, px, px, IntArray(px * px) { 0xFF000000.toInt() })
    }

    @Test
    fun `evicts least recently used when the byte bound is exceeded`() {
        val cache = cacheOf(24L * 1024L * 1024L)
        val a = tile(0, 0, 0)
        val b = tile(0, 1, 0)
        cache.put(a)
        cache.put(b)
        // Touch A → B becomes the LRU entry.
        assertNotNull(cache.get(a.request))
        cache.put(tile(0, 2, 0)) // pushes total over nothing yet (3 ≈ 786 KB < 24 MiB)…
        // …so force eviction with a big tile: 2048px ⇒ 16 MiB. Two of them overflow 24 MiB.
        val big1 = tile(0, 0, 1, px = 2048)
        val big2 = tile(0, 0, 2, px = 2048)
        cache.put(big1) // 16 MiB + smalls: fits
        cache.put(big2) // 32 MiB > 24 MiB: evicts LRU-first (b, then smalls, then big1 if needed)
        assertNull(cache.get(b.request))
        assertNull(cache.get(a.request))
        assertNotNull(cache.get(big2.request))
        assertTrue("cache must respect its byte bound", cache.bytes <= cache.maxBytes)
    }

    @Test
    fun `byte accounting is exact for contained tiles`() {
        val cache = cacheOf(64L * 1024L * 1024L)
        val t1 = tile(0, 0, 0)
        val t2 = tile(1, 2, 3, px = 128)
        cache.put(t1)
        cache.put(t2)
        assertEquals(TileGrid.costBytes(t1) + TileGrid.costBytes(t2), cache.bytes)
        assertEquals(2, cache.size)
    }

    @Test
    fun `re-put replaces the previous entry without double accounting`() {
        val cache = cacheOf(1L * 1024L * 1024L)
        cache.put(tile(0, 0, 0, px = 128))
        val before = cache.bytes
        cache.put(tile(0, 0, 0, px = 128)) // same request, same cost
        assertEquals(before, cache.bytes)
        assertEquals(1, cache.size)
    }

    @Test
    fun `a tile larger than the whole bound is refused`() {
        val cache = cacheOf(1024L)
        cache.put(tile(0, 0, 0, px = 256)) // 256 KB > 1 KiB bound
        assertEquals(0, cache.size)
        assertEquals(0L, cache.bytes)
    }

    @Test
    fun `clear resets accounting`() {
        val cache = cacheOf(1024L * 1024L)
        cache.put(tile(0, 0, 0, px = 64))
        cache.clear()
        assertEquals(0, cache.size)
        assertEquals(0L, cache.bytes)
        assertNull(cache.get(TileRequest(0, 0, 0, 1f)))
    }
}
