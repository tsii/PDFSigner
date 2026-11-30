package de.ii.pdfsigner.ui.document

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ActivityScenario
import de.ii.pdfsigner.MainActivity
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T3 end-to-end witness ON ART (emulator): the REAL app — MainActivity startup init
 * (`PDFBoxResourceLoader.init`), ACTION_VIEW hand-over of the real multipage.pdf through
 * the [DocumentEngine] seam, the DocumentRoute surface attach, and then the real tiled
 * surface: fluid page turning by genuine touch flings across the ≥5-page document and
 * the quick page jump ([DocumentSurface.scrollToPage]) — with software-draw
 * rasterization proof (distinct colours + dark text pixels; the API-37 image's
 * PixelCopy/screencap is broken — T13a platform finding — so the witness draws the
 * View itself).
 */
@RunWith(AndroidJUnit4::class)
class MainActivityMultipageWitnessTest {

    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context: Context get() = instrumentation.targetContext

    private fun fixtureFile(): File {
        val file = File(context.cacheDir, "multipage.pdf")
        InstrumentationRegistry.getInstrumentation().context.assets.open("multipage.pdf").use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return file
    }

    private fun launchWithDocument(): ActivityScenario<MainActivity> {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(Uri.fromFile(fixtureFile()), "application/pdf")
        return ActivityScenario.launch<MainActivity>(intent)
    }

    /** First [DocumentSurface] in the activity's view tree (embedded via AndroidView). */
    private fun findSurface(view: View): DocumentSurface? {
        if (view is DocumentSurface) return view
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                findSurface(view.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    private fun Activity.surface(): DocumentSurface {
        val content = findViewById<ViewGroup>(android.R.id.content)
        val found = content?.let { findSurface(it) }
        assertNotNull("DocumentSurface must be attached", found)
        return found!!
    }

    /** Genuine touch fling through the activity's focused window. */
    private fun fling(fromY: Float, toY: Float) {
        val down = SystemClock.uptimeMillis()
        var y = fromY
        instrumentation.sendPointerSync(
            MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, 540f, y, 0),
        )
        var t = down
        val steps = 8
        for (i in 1..steps) {
            SystemClock.sleep(25)
            t = SystemClock.uptimeMillis()
            y = fromY + (toY - fromY) * i / steps
            instrumentation.sendPointerSync(
                MotionEvent.obtain(down, t, MotionEvent.ACTION_MOVE, 540f, y, 0),
            )
        }
        SystemClock.sleep(25)
        instrumentation.sendPointerSync(
            MotionEvent.obtain(down, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, 540f, y, 0),
        )
        instrumentation.waitForIdleSync()
    }

    /** Software rasterization of the surface (safe path on the broken-capture API-37 image). */
    private fun rasterize(scenario: ActivityScenario<MainActivity>): Triple<Int, Int, Int> {
        var result = Triple(0, 0, 0)
        scenario.onActivity { activity ->
            val surface = activity.surface()
            val w = surface.width.coerceAtLeast(1)
            val h = surface.height.coerceAtLeast(1)
            val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            surface.draw(Canvas(bitmap))
            val px = IntArray(w * h)
            bitmap.getPixels(px, 0, w, 0, 0, w, h)
            val distinct = px.distinct().size
            val dark = px.count {
                (it shr 16 and 0xFF) < 100 && (it shr 8 and 0xFF) < 100 && (it and 0xFF) < 100
            }
            val white = px.count { c ->
                (c shr 16 and 0xFF) > 200 && (c shr 8 and 0xFF) > 200 && (c and 0xFF) > 200
            }
            result = Triple(distinct, dark, white)
            bitmap.recycle()
        }
        return result
    }

    private fun waitTiles(scenario: ActivityScenario<MainActivity>, minTiles: Int, timeoutMs: Long = 15000) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        while (SystemClock.uptimeMillis() < deadline) {
            var count = -1
            scenario.onActivity { count = it.surface().cachedTileCount }
            if (count >= minTiles) return
            SystemClock.sleep(100)
        }
        assertTrue("tiles must arrive ($minTiles)", false)
    }

    @Test
    fun `view intent opens the real document and the surface attaches`() {
        DocumentEngine.close()
        launchWithDocument().use { scenario ->
            var pageCount = -1
            scenario.onActivity { activity ->
                val session = DocumentEngine.current
                assertNotNull("engine session must be open", session)
                pageCount = session!!.pageCount
                assertEquals(6, pageCount)
                val surface = activity.surface()
                assertEquals(0, surface.currentPage)
            }
            waitTiles(scenario, 1)
        }
    }

    @Test
    fun `fling turns pages fluidly and the jump lands on the real multipage document`() {
        DocumentEngine.close()
        launchWithDocument().use { scenario ->
            waitTiles(scenario, 1)

            // --- fluid turning: genuine flings walk forward through the 6 pages.
            val visited = ArrayList<Int>()
            var settled = -1
            scenario.onActivity { settled = it.surface().currentPage }
            visited.add(settled)
            repeat(4) {
                fling(fromY = 1700f, toY = 400f)
                SystemClock.sleep(900) // let the OverScroller fling settle
                scenario.onActivity { settled = it.surface().currentPage }
                visited.add(settled)
            }
            assertTrue("turning must advance the page (visited=$visited)", visited.last() >= 1)
            assertTrue(
                "turning must be monotonic forward (visited=$visited)",
                visited.zipWithNext().all { (a, b) -> b >= a },
            )

            // --- quick jump: back to page 0, then straight to the last page (index 5).
            scenario.onActivity { it.surface().scrollToPage(0, smooth = false) }
            scenario.onActivity { assertEquals(0, it.surface().currentPage) }
            scenario.onActivity { it.surface().scrollToPage(5, smooth = false) }
            scenario.onActivity { assertEquals(5, it.surface().currentPage) }
            waitTiles(scenario, 1)

            // --- rasterization: real tiles on screen (text pixels, not placeholders).
            val (distinct, dark, paper) = rasterize(scenario)
            assertTrue("distinct colours on the real render ($distinct)", distinct >= 20)
            assertTrue("dark text pixels on the real render ($dark)", dark > 100)
            assertTrue("white paper pixels on the real render ($paper)", paper > 100)
        }
    }
}
