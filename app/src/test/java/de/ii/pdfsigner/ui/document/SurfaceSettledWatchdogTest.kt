package de.ii.pdfsigner.ui.document

import android.graphics.Color
import android.os.Looper
import android.view.View
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * FR-12 round 3 (orchestrator, deputy exec-bd043934): the settled-viewport self-heal is
 * DELIVERY-INDEPENDENT. Before this fix the recovery path was reachable only from a tile
 * delivery, so a settled deep-zoom viewport whose request batch had been discarded as stale
 * stayed blank forever (measured on emulator-5560: zero page ink at deep zoom, restored only
 * by a swipe — reports/t14fr121314/orch/FR12_ORCH_FINDING.md). These witnesses pin that a
 * missing visible tile is re-requested with NO delivery ever arriving, that the watchdog
 * stops once the tile is served, and that detaching silences it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SurfaceSettledWatchdogTest {

    /** Answers nothing while [silent] (models a discarded request batch), then serves. */
    private class SilentSource : TileSource {
        override val pageCount = 1
        val counts = mutableMapOf<TileRequest, Int>()
        var silent = true
        val waiting = mutableListOf<(RenderedTile?) -> Unit>()

        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
            counts[request] = (counts[request] ?: 0) + 1
            if (silent) waiting.add(onReady) else onReady(RenderedTile(request, 1, 1, intArrayOf(Color.RED)))
        }

        override fun cancel(request: TileRequest) = Unit
    }

    private fun surface(source: TileSource): DocumentSurface {
        val surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(source, listOf(PdfRect(0f, 0f, 100f, 100f)))
        val size = View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY)
        surface.measure(size, size)
        surface.layout(0, 0, 100, 100)
        shadowOf(Looper.getMainLooper()).idle()
        return surface
    }

    @Test
    fun missingVisibleTileIsReRequestedWithoutAnyDelivery() {
        val source = SilentSource()
        surface(source)
        val initial = source.counts.values.sum()
        assertTrue("attach requested tiles", initial > 0)

        shadowOf(Looper.getMainLooper()).idleFor(2, TimeUnit.SECONDS)
        val later = source.counts.values.sum()
        assertTrue(
            "FR-12: the settled watchdog must re-request visible tiles without any delivery " +
                "(requests $initial -> $later)",
            later > initial,
        )
    }

    @Test
    fun watchdogStopsOnceTilesAreServed() {
        val source = SilentSource()
        surface(source)
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)

        source.silent = false
        // Serve everything that was asked for; then the watchdog must fall silent.
        repeat(3) {
            source.waiting.toList().forEach { cb ->
                val req = source.counts.keys.first()
                cb(RenderedTile(req, 1, 1, intArrayOf(Color.RED)))
            }
            source.waiting.clear()
            shadowOf(Looper.getMainLooper()).idleFor(600, TimeUnit.MILLISECONDS)
        }
        val afterServed = source.counts.values.sum()
        shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS)
        assertEquals(
            "FR-12: no request storm once the visible tiles are cached",
            afterServed, source.counts.values.sum(),
        )
    }

    @Test
    fun detachSilencesTheWatchdog() {
        val source = SilentSource()
        val surface = surface(source)
        surface.detach()
        val afterDetach = source.counts.values.sum()
        shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS)
        assertEquals("no requests after detach", afterDetach, source.counts.values.sum())
    }
}
