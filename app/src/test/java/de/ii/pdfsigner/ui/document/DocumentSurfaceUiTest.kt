package de.ii.pdfsigner.ui.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import de.ii.pdfsigner.ui.document.fake.FakeTileSource
import java.util.concurrent.CopyOnWriteArrayList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * T3R UI-level witness (Robolectric, fake page provider): the surface View itself —
 * page-jump API + page-observation hook, pan/fling gestures, and the drawing path
 * (fake tiles actually land on the canvas).
 */
@RunWith(RobolectricTestRunner::class)
class DocumentSurfaceUiTest {

    private val viewportW = 1080
    private val viewportH = 1920

    private fun buildSurface(pageLog: MutableList<Pair<Int, Int>> = CopyOnWriteArrayList()): DocumentSurface {
        val surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.onPageChanged = { page, count -> pageLog.add(page to count) }
        surface.attach(FakeTileSource(), FakeDocumentPages.MEDIA_BOXES)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        return surface
    }

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Dispatches a vertical swipe; returns whether the gesture produced motion. */
    private fun swipe(surface: DocumentSurface, fromY: Float, toY: Float, steps: Int): Boolean {
        var dispatched = false
        var t = SystemClock.uptimeMillis()
        surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 540f, fromY, 0))
        var y = fromY
        for (i in 1..steps) {
            SystemClock.sleep(16)
            t = SystemClock.uptimeMillis()
            y = fromY + (toY - fromY) * i / steps
            dispatched = dispatched or surface.dispatchTouchEvent(
                MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, 540f, y, 0),
            )
        }
        SystemClock.sleep(16)
        t = SystemClock.uptimeMillis()
        surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, 540f, y, 0))
        return dispatched
    }

    @Test
    fun `immediate page jump lands on the page and fires the indicator hook`() {
        val log = CopyOnWriteArrayList<Pair<Int, Int>>()
        val surface = buildSurface(log)
        idleMain()
        assertTrue("attach must report a page", log.isNotEmpty())
        assertEquals(0, surface.currentPage)

        surface.scrollToPage(5, smooth = false)
        assertEquals(5, surface.currentPage)
        assertEquals(5, log.last().first)
        assertEquals(10, log.last().second)
    }

    @Test
    fun `pan gesture moves the document under the finger`() {
        val surface = buildSurface()
        val before = surface.docScrollY
        assertTrue(swipe(surface, fromY = 1500f, toY = 1300f, steps = 8))
        // Finger moves up by 200px ⇒ content scrolls down by 200/scale pt (OW-9: the
        // single transform owns the px↔user-space conversion).
        assertTrue("pan must change the scroll position", surface.docScrollY > before)
    }

    @Test
    fun `fling gesture starts an animation and travels further than the pan`() {
        val maxPages = CopyOnWriteArrayList<Int>()
        val surface = buildSurface()
        surface.onPageChanged = { page, _ -> maxPages.add(page) }
        val before = surface.docScrollY

        assertTrue(swipe(surface, fromY = 1700f, toY = 300f, steps = 10))
        val animatingAfterUp = surface.isAnimating
        val afterPan = surface.docScrollY
        assertTrue("pan part of the fling must move the viewport", afterPan > before)

        // Pump the scroller like the framework would (computeScroll each frame).
        var guard = 0
        while (guard++ < 600) {
            if (!surface.stepAnimation()) break
            SystemClock.sleep(16)
        }
        assertTrue(
            "fling must animate (animating=$animatingAfterUp)",
            animatingAfterUp || surface.docScrollY > afterPan,
        )
        assertTrue(
            "fling must travel beyond the bare pan",
            surface.docScrollY > afterPan || maxPages.any { it > 0 },
        )
    }

    @Test
    fun `smooth page jump animates to the target page`() {
        val surface = buildSurface()
        surface.scrollToPage(7, smooth = true)
        assertTrue("jump must start an animation", surface.isAnimating)
        var guard = 0
        while (guard++ < 600) {
            if (!surface.stepAnimation()) break
            SystemClock.sleep(16)
        }
        assertEquals(7, surface.currentPage)
    }

    @Test
    fun `fake tiles arrive and the surface paints page structure`() {
        val surface = buildSurface()
        // Poll until the async fake provider (real render thread + main-handler hop)
        // has delivered the visible tiles into the surface's LRU cache. Robolectric's
        // SystemClock.sleep advances only the shadow clock, so real Thread.sleep is
        // required here to give the render thread wallclock time.
        var waited = 0
        while (surface.cachedTileCount < 21 && waited < 30_000) {
            Thread.sleep(100)
            idleMain()
            waited += 100
        }
        assertTrue("tiles must arrive (got ${surface.cachedTileCount})", surface.cachedTileCount >= 21)
        surface.invalidate()
        val bitmap = Bitmap.createBitmap(viewportW, viewportH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF123456.toInt()) // marker: untouched pixels stay this colour
        surface.draw(canvas)

        // Robolectric native-graphics limitation (recorded in reports/T3R.md): scaled
        // drawBitmap (src=null, dst rect) is a NO-OP in this sandbox — only 1:1 bitmap
        // draws rasterize. The tile *rasterization* witness therefore runs on the
        // emulator (screenshot evidence); here we assert the structural draw path:
        // background repaint, page rects, tile placeholders and borders.
        var touched = 0
        var nonMarker = 0
        for (x in 0 until viewportW step 8) {
            for (y in 0 until viewportH step 8) {
                touched++
                if (bitmap.getPixel(x, y) != 0xFF123456.toInt()) nonMarker++
            }
        }
        assertTrue(
            "the surface must paint over the marker (pages/placeholders drawn); nonMarker=$nonMarker/$touched",
            nonMarker > touched / 4,
        )
        val samples = HashSet<Int>()
        for (x in 0 until viewportW step 16) {
            for (y in 0 until viewportH step 16) samples.add(bitmap.getPixel(x, y))
        }
        // background (#EEEEEE), placeholder (#E8E8E8) and page border (#D0D0D0) at least.
        assertTrue("draw must show background + page structure, distinct=${samples.size}", samples.size >= 3)
    }
}
