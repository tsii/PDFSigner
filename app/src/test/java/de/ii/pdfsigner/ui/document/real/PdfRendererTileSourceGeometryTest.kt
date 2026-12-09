package de.ii.pdfsigner.ui.document.real

import android.graphics.Bitmap
import android.graphics.Matrix
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.ui.document.surface.TileGrid
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Rotated/cropped tile-source witnesses for BOTH renderer-dimension hypotheses:
 *  - CropBox-derived dims (MEASURED on emulator-5560 / Android 17, UserUnit ignored);
 *  - MediaBox-derived dims (defensive cross-version fallback, review P2-1).
 * The fake samples pixels from raw user space through the corresponding renderer frame;
 * a correct matrix must map the normalized y-up crop tile into that frame, and a dims
 * match for neither hypothesis must safe-fail to null.
 */
@RunWith(RobolectricTestRunner::class)
class PdfRendererTileSourceGeometryTest {

    private val media = PdfRect(left = 0f, bottom = 0f, top = 791.968f, right = 611.976f)
    private val crop = PdfRect(left = 36f, bottom = 48f, top = 719.968f, right = 575.976f)

    private fun pixelAt(ux: Float, uy: Float): Int =
        (0xFF shl 24) or
            ((ux.toInt() * 13) and 0xFF shl 16) or
            ((uy.toInt() * 7) and 0xFF shl 8) or
            (((ux + uy).toInt() * 3) and 0xFF)

    private inner class FakeRendererPage(
        override val widthPt: Int,
        override val heightPt: Int,
        private val geometry: PageGeometry,
        mediaSpace: Boolean = false,
    ) : RendererPage {
        // A MediaBox-hypothesis renderer page is the rotated full-media frame; a
        // CropBox-hypothesis page is the rotated crop frame.
        private val sampleGeometry: PageGeometry =
            if (mediaSpace) {
                PageGeometry(geometry.mediaBox, geometry.mediaBox, geometry.rotation, geometry.userUnit)
            } else {
                geometry
            }

        override fun render(bitmap: Bitmap, matrix: Matrix) {
            val v = FloatArray(9)
            matrix.getValues(v)
            val w = bitmap.width
            val h = bitmap.height
            val px = IntArray(w * h)
            for (y in 0 until h) {
                for (x in 0 until w) {
                    // Bitmap pixel -> renderer top-left/y-down visual raw coords.
                    val rx = (x - v[Matrix.MTRANS_X]) / v[Matrix.MSCALE_X]
                    val ry = (y - v[Matrix.MTRANS_Y]) / v[Matrix.MSCALE_Y]
                    val inside = rx >= 0f && rx <= widthPt.toFloat() && ry >= 0f && ry <= heightPt.toFloat()
                    val raw = sampleGeometry.visualToUser(PdfPoint(rx, ry))
                    px[y * w + x] = if (inside) pixelAt(raw.x, raw.y) else 0
                }
            }
            bitmap.setPixels(px, 0, w, 0, 0, w, h)
        }

        override fun close() {}
    }

    private inner class FakeRendererDocument(
        private val geometries: List<PageGeometry>,
        private val dims: List<Pair<Int, Int>> = geometries.map {
            it.visualWidth.toInt() to it.visualHeight.toInt()
        },
        private val mediaSpace: Boolean = false,
    ) : RendererDocument {
        override val pageCount: Int get() = geometries.size
        override fun openPage(pageIndex: Int): RendererPage =
            FakeRendererPage(
                dims[pageIndex].first,
                dims[pageIndex].second,
                geometries[pageIndex],
                mediaSpace,
            )
        override fun close() {}
    }

    private fun awaitTile(src: PdfRendererTileSource, request: TileRequest): RenderedTile? {
        val done = CountDownLatch(1)
        var delivered: RenderedTile? = null
        src.requestTile(request) { tile ->
            delivered = tile
            done.countDown()
        }
        assertTrue("delivery must happen", done.await(10, TimeUnit.SECONDS))
        return delivered
    }

    private fun source(
        geometry: PageGeometry,
        dims: Pair<Int, Int>? = null,
        mediaSpace: Boolean = false,
    ): PdfRendererTileSource {
        val defaultDims = if (mediaSpace) {
            geometry.mediaVisualWidth.toInt() to geometry.mediaVisualHeight.toInt()
        } else {
            geometry.visualWidth.toInt() to geometry.visualHeight.toInt()
        }
        val doc = FakeRendererDocument(
            listOf(geometry),
            dims?.let { listOf(it) } ?: listOf(defaultDims),
            mediaSpace,
        )
        return PdfRendererTileSource(doc, listOf(geometry.mediaBox), listOf(geometry))
    }

    @Test
    fun `rotated and cropped pages render non-null tiles at crop-rotated raw dims`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = PageGeometry(media, crop, rotation)
            val src = source(g)
            val request = TileRequest(0, 0, 0, 2f)
            val tile = awaitTile(src, request)
            assertNotNull("rotation $rotation must not be null-tiled", tile)
            val rect = TileGrid.userRect(request, g.visualBox)
            val (w, h) = TileGrid.tilePx(rect, request.zoom)
            assertEquals(w, tile!!.widthPx)
            assertEquals(h, tile.heightPx)
            // First bitmap pixel = visual tile top-left -> raw user space.
            val rawTopLeft = g.visualToUser(
                PdfPoint(rect.left, g.visualHeight - rect.top),
            )
            assertEquals(
                "rotation $rotation first pixel must sample raw visual top-left",
                pixelAt(rawTopLeft.x, rawTopLeft.y),
                tile.argb[0],
            )
        }
    }

    @Test
    fun `rotation 180 with unchanged dimensions is not a mismatch`() {
        val g = PageGeometry(media, media, 180)
        val src = source(g)
        assertNotNull(awaitTile(src, TileRequest(0, 0, 0, 2f)))
    }

    @Test
    fun `UserUnit is metadata and renderer raw dims are accepted (safe fallback)`() {
        val g = PageGeometry(media, media, 0, userUnit = 1.5f)
        assertEquals(1.5f, g.userUnit)
        assertEquals(media.width, g.visualWidth, 1e-4f)
        assertEquals(media.height, g.visualHeight, 1e-4f)
        val src = source(g) // renderer reports 611x791, same raw dims, ignoring UserUnit
        assertNotNull(awaitTile(src, TileRequest(0, 0, 0, 2f)))
    }

    @Test
    fun `media-box-derived renderer dims use the fallback matrix and still render`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = PageGeometry(media, crop, rotation)
            val src = source(g, mediaSpace = true)
            val request = TileRequest(0, 0, 0, 2f)
            val tile = awaitTile(src, request)
            assertNotNull("rotation $rotation media-space renderer must not blank", tile)
            val rect = TileGrid.userRect(request, g.visualBox)
            // First bitmap pixel must still sample the crop's visual top-left, not the
            // MediaBox origin: the fallback matrix translates the crop inside media.
            val rawTopLeft = g.visualToUser(PdfPoint(rect.left, g.visualHeight - rect.top))
            assertEquals(
                "rotation $rotation fallback first pixel",
                pixelAt(rawTopLeft.x, rawTopLeft.y),
                tile!!.argb[0],
            )
        }
    }

    @Test
    fun `renderer dims matching neither crop nor media are refused`() {
        val g = PageGeometry(media, crop, 0)
        val src = source(g, dims = 123 to 456)
        assertNull(awaitTile(src, TileRequest(0, 0, 0, 2f)))
    }

    @Test
    fun `media-space fallback matrix maps crop tile into rotated media frame`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = PageGeometry(media, crop, rotation)
            val zoom = 2f
            val rect = TileGrid.userRect(TileRequest(0, 1, 1, zoom), g.visualBox)
            val m = Matrix().apply {
                setValues(PdfRendererTileSource.mediaSpaceTileMatrixValues(g, rect, zoom))
            }
            // Crop visual top-left/bottom-right in renderer media top-left/y-down space.
            val cropTopLeftMedia = g.visualToMediaVisual(PdfPoint(rect.left, rect.top))
            val cropBottomRightMedia = g.visualToMediaVisual(PdfPoint(rect.right, rect.bottom))
            val pts = floatArrayOf(
                cropTopLeftMedia.x, g.mediaVisualHeight - cropTopLeftMedia.y,
                cropBottomRightMedia.x, g.mediaVisualHeight - cropBottomRightMedia.y,
            )
            m.mapPoints(pts)
            val (w, h) = TileGrid.tilePx(rect, zoom)
            assertEquals(0f, pts[0], 0.01f)
            assertEquals(0f, pts[1], 0.01f)
            assertEquals(w.toFloat(), pts[2], 1.01f)
            assertEquals(h.toFloat(), pts[3], 1.01f)
        }
    }

    @Test
    fun `tile matrix maps normalized y-up visual tile into renderer y-down space`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            val g = PageGeometry(media, crop, rotation)
            val zoom = 2f
            val rect = TileGrid.userRect(TileRequest(0, 1, 1, zoom), g.visualBox)
            val m = Matrix().apply {
                setValues(PdfRendererTileSource.tileMatrixValues(g.visualBox, rect, zoom))
            }
            // Renderer top-left/y-down coords of the tile's visual top-left/bottom-right.
            val pts = floatArrayOf(
                rect.left, g.visualHeight - rect.top,
                rect.right, g.visualHeight - rect.bottom,
            )
            m.mapPoints(pts)
            val (w, h) = TileGrid.tilePx(rect, zoom)
            assertEquals(0f, pts[0], 0.01f)
            assertEquals(0f, pts[1], 0.01f)
            assertEquals(w.toFloat(), pts[2], 1.01f)
            assertEquals(h.toFloat(), pts[3], 1.01f)
        }
    }
}
