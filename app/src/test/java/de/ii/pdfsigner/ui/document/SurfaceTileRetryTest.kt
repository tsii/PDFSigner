package de.ii.pdfsigner.ui.document

import android.graphics.Bitmap
import android.graphics.Canvas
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SurfaceTileRetryTest {
    private class Source(private val failures: Int) : TileSource {
        override val pageCount = 1
        val counts = mutableMapOf<TileRequest, Int>()
        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
            val count = (counts[request] ?: 0) + 1
            counts[request] = count
            onReady(if (count <= failures) null else RenderedTile(request, 1, 1, intArrayOf(Color.RED)))
        }
        override fun cancel(request: TileRequest) = Unit
    }

    private fun surface(source: Source): DocumentSurface {
        val surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(source, listOf(PdfRect(0f, 0f, 100f, 100f)))
        val size = View.MeasureSpec.makeMeasureSpec(100, View.MeasureSpec.EXACTLY)
        surface.measure(size, size)
        surface.layout(0, 0, 100, 100)
        shadowOf(Looper.getMainLooper()).idle()
        return surface
    }

    private fun advance() = shadowOf(Looper.getMainLooper()).idleFor(3, TimeUnit.SECONDS)

    @Test fun nullThenSuccessPaints() {
        val source = Source(1)
        val surface = surface(source)
        advance()
        assertTrue(source.counts.isNotEmpty())
        assertTrue(source.counts.values.all { it == 2 })
        assertEquals(source.counts.size, surface.cachedTileCount)
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        surface.draw(Canvas(bitmap))
        assertEquals(Color.RED, bitmap.getPixel(50, 50))
    }

    @Test fun permanentFailureStopsAtBound() {
        val source = Source(Int.MAX_VALUE)
        surface(source)
        advance()
        assertTrue(source.counts.isNotEmpty())
        assertTrue(source.counts.values.all { it == 5 })
        shadowOf(Looper.getMainLooper()).idleFor(10, TimeUnit.SECONDS)
        // FR-12 round 3: bounded — initial request, six slow-renderer retries, one settled
        // re-request and at most MAX_HEAL_ROUNDS delivery-independent self-heal rounds.
        // Round-2 bound was 8 (initial + 6 retries + 1 settled re-request). FR-12 round 3 may
        // add at most ONE stuck-batch heal for a source that keeps failing; the binding
        // property is that the count is BOUNDED and then stops completely (asserted below),
        // not the exact number.
        // FR-15 fix 6 (conscious update): the watchdog now also heals null-EXHAUSTED
        // visible tiles (empty `pending`, retryCounts >= MAX — the pre-fix gap where a
        // tile stayed a placeholder until an external gesture). Each of the ≤
        // MAX_HEAL_ROUNDS heal rounds costs one heal re-request PLUS one one-shot
        // settled-recheck re-request on its null delivery, so the bounded envelope grows
        // from ≤10 to ≤18 (initial + 6 retries + mid-chain heals + recheck + 2×5 heal
        // rounds). The BINDING property is unchanged: bounded, then complete silence.
        assertTrue(
            "expected a bounded count (<= 18) but saw " + source.counts.values.toSet(),
            source.counts.values.all { it <= 18 },
        )
        val settledCount = source.counts.values.sum()
        shadowOf(Looper.getMainLooper()).idleFor(30, TimeUnit.SECONDS)
        assertEquals(
            "a permanently failing source must not cause a request storm",
            settledCount, source.counts.values.sum(),
        )
    }

    @Test fun viewportChangeResetsBudgetForSameTile() {
        val source = Source(Int.MAX_VALUE)
        val surface = surface(source)
        shadowOf(Looper.getMainLooper()).idleFor(15, TimeUnit.SECONDS)
        val before = source.counts.toMap()
        val size = View.MeasureSpec.makeMeasureSpec(99, View.MeasureSpec.EXACTLY)
        surface.measure(size, size)
        surface.layout(0, 0, 99, 99)
        shadowOf(Looper.getMainLooper()).idleFor(4, TimeUnit.SECONDS)
        assertTrue("before=$before after=${source.counts}", before.keys.any {
            (source.counts[it] ?: 0) >= before.getValue(it) + 4
        })
        surface.detach()
    }

    @Test fun successDoesNotRetry() {
        val source = Source(0)
        surface(source)
        advance()
        assertTrue(source.counts.isNotEmpty())
        assertTrue(source.counts.values.all { it == 1 })
    }

    @Test fun detachCancelsRetry() {
        val source = Source(Int.MAX_VALUE)
        val surface = surface(source)
        surface.detach()
        advance()
        assertTrue(source.counts.values.all { it == 1 })
    }
}
