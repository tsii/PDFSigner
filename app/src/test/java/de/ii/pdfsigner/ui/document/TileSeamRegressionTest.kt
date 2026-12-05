package de.ii.pdfsigner.ui.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.ui.document.surface.TileGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * D1 / OWED-FR15-SEAM regression witness (Robolectric NATIVE graphics, production
 * [DocumentSurface.drawPages] path).
 *
 * The classified defect: at fit-width the 256 pt tile pitch maps to a FRACTIONAL
 * device-pixel pitch (e.g. 256 × 2.02 = 517.12 px). Skia gives each of two abutting
 * opaque tile draws only partial coverage of the boundary pixel, leaving a one-pixel
 * bright impulse (emulator-5560: rows 781/1298/828, columns 517/1034/531).
 *
 * These tests render real tile bitmaps through the production compositor at the same
 * scale/phase and require the abutment rows/columns to be indistinguishable from
 * natural rows/columns — no impulse, no replacement peak. They fail on the pre-fix
 * fractional-destination path and pass with device-pixel-snapped abutments.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TileSeamRegressionTest {

    private val page = PdfRect(left = 0f, bottom = 0f, top = 792f, right = 612f)
    private val boxes = List(3) { page } // 3 pages so a mid-page scroll is legal
    private val viewportW = 1236
    private val viewportH = 1884
    private val scale = 2.02f

    /** Serves solid-colour tiles with exactly the TileGrid geometry (no renderer edge effects). */
    private class SolidTileSource(
        private val boxes: List<PdfRect>,
        private val argb: Int,
    ) : TileSource {
        override val pageCount: Int get() = boxes.size

        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
            val rect = TileGrid.userRect(request, boxes[request.page])
            val (w, h) = TileGrid.tilePx(rect, request.zoom)
            onReady(RenderedTile(request, w, h, IntArray(w * h) { argb }))
        }

        override fun cancel(request: TileRequest) {}
    }

    private fun buildSurface(argb: Int): DocumentSurface {
        val surface = DocumentSurface(org.robolectric.RuntimeEnvironment.getApplication())
        surface.attach(SolidTileSource(boxes, argb), boxes)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        // Fit-width is 1236/612 = 2.0196; pin 2.02 so the 256 pt pitch has a
        // fractional device phase (517.12 px) — the classified seam regime.
        surface.surfaceTransform!!.setScale(scale)
        // Fractional scroll phase: a doc-space-only snap would still leave a
        // fractional DEVICE edge here (and this test would catch it).
        surface.surfaceTransform!!.scrollTo(0f, 99.812f)
        surface.panSurfaceBy(0f, 0f) // refresh requests/observers after the direct scroll
        shadowOf(Looper.getMainLooper()).idle()
        return surface
    }

    private fun draw(surface: DocumentSurface): Bitmap {
        val bmp = Bitmap.createBitmap(viewportW, viewportH, Bitmap.Config.ARGB_8888)
        surface.draw(Canvas(bmp))
        return bmp
    }

    private fun green(bmp: Bitmap, x: Int, y: Int): Int = (bmp.getPixel(x, y) shr 8) and 0xFF

    /**
     * Equal-neighbour bright-impulse count ON a row: at each x the row above and
     * below must be equal and the row itself >10 levels brighter (the D1 horizontal
     * seam signature, reports/close_d1/D1_CLASSIFICATION.md §4.1).
     */
    private fun rowImpulse(bmp: Bitmap, y: Int, x0: Int, x1: Int): Int {
        var count = 0
        for (x in x0 until x1) {
            val g = green(bmp, x, y)
            val a = green(bmp, x, y - 1)
            val b = green(bmp, x, y + 1)
            if (a == b && g - maxOf(a, b) > 10) count++
        }
        return count
    }

    /**
     * Equal-neighbour bright-impulse count ON a column (review P2-1): at each y the
     * column left and right must be equal and the column itself >10 levels brighter.
     */
    private fun colImpulse(bmp: Bitmap, x: Int, y0: Int, y1: Int): Int {
        var count = 0
        for (y in y0 until y1) {
            val g = green(bmp, x, y)
            val a = green(bmp, x - 1, y)
            val b = green(bmp, x + 1, y)
            if (a == b && g - maxOf(a, b) > 10) count++
        }
        return count
    }

    private fun rowMax(bmp: Bitmap, y: Int, x0: Int, x1: Int): Int {
        var max = 0
        for (x in x0 until x1) max = maxOf(max, green(bmp, x, y))
        return max
    }

    private fun colMax(bmp: Bitmap, x: Int, y0: Int, y1: Int): Int {
        var max = 0
        for (y in y0 until y1) max = maxOf(max, green(bmp, x, y))
        return max
    }

    @Test
    fun `solid tile abutments have no bright impulse in rows or columns`() {
        val surface = buildSurface(argb = 0xFF000000.toInt())
        val bmp = draw(surface)
        val t = surface.surfaceTransform!!

        val x0 = 2
        val x1 = viewportW - 6 // stay inside the 612 pt page (right edge ≈1236.24 px)
        val y0 = 2
        val y1 = ((page.height - t.scrollY) * t.scale).toInt() - 4 // page-0 bottom

        val seamRows = listOf(256f, 512f).map { ((it - t.scrollY) * t.scale).toInt() }
        val seamCols = listOf(256f, 512f).map { ((it - t.scrollX) * t.scale).toInt() }
        assertEquals("test must exercise the fractional-pitch regime", 315, seamRows[0])
        assertEquals(517, seamCols[0])

        // The abutments must be exactly as dark as the surrounding content: no
        // bright impulse at all (the pre-fix path measures ~62 / ~58 / 26 / ~42).
        for (y in seamRows) {
            assertEquals("row $y must be pure black (no bright seam)", 0, rowMax(bmp, y, x0, x1))
            assertEquals("row $y impulse", 0, rowImpulse(bmp, y, x0, x1))
        }
        for (x in seamCols) {
            assertEquals("col $x must be pure black (no bright seam)", 0, colMax(bmp, x, y0, y1))
            assertEquals("col $x impulse", 0, colImpulse(bmp, x, y0, y1))
        }

        // No replacement peak anywhere else on the page (all-row / all-column scan).
        var worstRow = 0
        var worstRowY = -1
        for (y in y0 until y1) {
            val v = rowImpulse(bmp, y, x0, x1)
            if (v > worstRow) { worstRow = v; worstRowY = y }
        }
        var worstCol = 0
        var worstColX = -1
        for (x in x0 until x1) {
            val v = colImpulse(bmp, x, y0, y1)
            if (v > worstCol) { worstCol = v; worstColX = x }
        }
        assertTrue("no row may carry the seam signature (worst=$worstRow at $worstRowY)", worstRow <= 3)
        assertTrue("no column may carry the seam signature (worst=$worstCol at $worstColX)", worstCol <= 3)
    }

    @Test
    fun `patterned tile abutments keep natural row and column statistics`() {
        // A continuous user-space checkerboard: every tile samples the SAME function,
        // so any abutment artifact is compositing, not source content. The pattern
        // also makes a blur/duplicate/moved-seam fix visible as a changed statistic.
        val checker = object : TileSource {
            override val pageCount: Int get() = boxes.size
            override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
                val rect = TileGrid.userRect(request, boxes[request.page])
                val (w, h) = TileGrid.tilePx(rect, request.zoom)
                val px = IntArray(w * h)
                for (py in 0 until h) {
                    val userY = rect.top - (py + 0.5f) / request.zoom
                    for (pxx in 0 until w) {
                        val userX = rect.left + (pxx + 0.5f) / request.zoom
                        val cell = (Math.floor((userX / 30f).toDouble()).toInt() +
                            Math.floor((userY / 30f).toDouble()).toInt()) and 1
                        px[py * w + pxx] = if (cell == 0) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
                    }
                }
                onReady(RenderedTile(request, w, h, px))
            }
            override fun cancel(request: TileRequest) {}
        }
        val surface = DocumentSurface(org.robolectric.RuntimeEnvironment.getApplication())
        surface.attach(checker, boxes)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        surface.surfaceTransform!!.setScale(scale)
        surface.surfaceTransform!!.scrollTo(0f, 99.812f)
        surface.panSurfaceBy(0f, 0f) // refresh requests/observers after the direct scroll
        shadowOf(Looper.getMainLooper()).idle()
        val bmp = draw(surface)
        val t = surface.surfaceTransform!!

        val x0 = 2
        val x1 = viewportW - 6
        val y0 = 2
        val y1 = ((page.height - t.scrollY) * t.scale).toInt() - 4
        val seamRows = listOf(256f, 512f).map { ((it - t.scrollY) * t.scale).toInt() }
        val seamCols = listOf(256f, 512f).map { ((it - t.scrollX) * t.scale).toInt() }

        // Abutment rows/columns must not stand out from their immediate neighbours.
        for (y in seamRows) {
            val at = rowImpulse(bmp, y, x0, x1)
            val above = rowImpulse(bmp, y - 1, x0, x1)
            val below = rowImpulse(bmp, y + 1, x0, x1)
            assertTrue(
                "row $y abutment impulse $at must be within the natural neighbourhood " +
                    "($above/$below)",
                at <= 3 && at <= maxOf(above, below),
            )
        }
        for (x in seamCols) {
            val at = colImpulse(bmp, x, y0, y1)
            val left = colImpulse(bmp, x - 1, y0, y1)
            val right = colImpulse(bmp, x + 1, y0, y1)
            assertTrue(
                "col $x abutment impulse $at must be within the natural neighbourhood " +
                    "($left/$right)",
                at <= 3 && at <= maxOf(left, right),
            )
        }
    }
}