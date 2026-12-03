package de.ii.pdfsigner.ui.document

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/**
 * FR-15 surface witnesses (reports/FR15_DIAG_COMPARISON.md §5) on [DocumentSurface] +
 * deterministic tile sources: the `FR15TileAudit` line contract (T8), eviction
 * recovery at the client defect band (T2, fix 4), the one-step density fallback
 * (T5, fix 3), pinch-storm backpressure (T6, fix 5) and the null-exhausted heal gap
 * (T7, fix 6). Every one of these is expected RED on the pre-fix base (verified in
 * the pre-fix worktree run, reports/FR15_FIX.md) except where noted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Fr15SurfaceWitnessTest {

    /** Synchronous deterministic source: content per request, null on demand, silence on demand. */
    private class RecordingSource(
        override val pageCount: Int = 1,
        /** Request keys that are answered with null instead of content. */
        private val failKeys: MutableSet<TileRequest> = java.util.concurrent.ConcurrentHashMap.newKeySet(),
    ) : TileSource {
        val counts = java.util.concurrent.ConcurrentHashMap<TileRequest, Int>()
        val cancelCalls = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()
        /** Keys that are never answered (model a discarded/stuck batch). */
        val silentKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()
        /** Outstanding (requested, not yet answered) requests. */
        val inFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()

        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
            counts.merge(request, 1, Int::plus)
            if (request in silentKeys) {
                inFlight.add(request)
                return
            }
            inFlight.add(request)
            try {
                onReady(
                    if (request in failKeys) null
                    else RenderedTile(request, 4, 4, IntArray(16) { 0xFF404040.toInt() }),
                )
            } finally {
                inFlight.remove(request)
            }
        }

        override fun cancel(request: TileRequest) {
            cancelCalls.add(request)
            inFlight.remove(request)
        }
    }

    @Before
    fun resetLog() {
        ShadowLog.reset()
    }

    private fun auditLines(): List<String> =
        ShadowLog.getLogs().filter { it.tag == "FR15TileAudit" }.map { it.msg }

    private fun looper() = shadowOf(Looper.getMainLooper())

    private fun surface(source: TileSource, mediaBoxes: List<PdfRect>): DocumentSurface {
        val surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(source, mediaBoxes)
        return surface
    }

    /** Lays the surface out at [w]×[h] px (the E2E plan's viewport geometries). */
    private fun layout(surface: DocumentSurface, w: Int, h: Int): DocumentSurface {
        val size = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
        val sizeH = View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        surface.measure(size, sizeH)
        surface.layout(0, 0, w, h)
        looper().idle()
        return surface
    }

    // ------------------------------------------------------------------ T8: audit line contract

    @Test
    fun `T8 settled viewport emits the FR15TileAudit line with the agreed fields`() {
        // One page 500×400pt, viewport 200×200px → fit-width scale clamps to minScale 0.5
        // → 4 visible 256-pt tiles at zoom 1; tile (0,0) is never answered → the
        // viewport never fully settles and the watchdog ticks must emit audit
        // snapshots (E2E Phase R/V read exactly these lines).
        val source = RecordingSource()
        source.silentKeys.add(TileRequest(0, 0, 0, 1f))
        val box = PdfRect(0f, 0f, 400f, 500f)
        layout(surface(source, listOf(box)), 200, 200)
        looper().idleFor(3, TimeUnit.SECONDS)
        val lines = auditLines()
        assertTrue("audit lines must be emitted for a viewport with a missing tile", lines.isNotEmpty())
        // The last snapshot is the settled one (pending = 1 stuck request).
        val line = lines.last()
        assertTrue("line <$line> must carry the agreed fields", listOf(
            "gen=", "zoom=1.0", "scale=", "visible=4", "cachedVisible=3",
            "pending=1", "healRounds=", "cacheBytes=",
        ).all { line.contains(it) })
    }

    @Test
    fun `T8 a fully served settle emits an audit line with pending=0`() {
        val source = RecordingSource()
        val box = PdfRect(0f, 0f, 400f, 500f)
        layout(surface(source, listOf(box)), 200, 200)
        looper().idleFor(1, TimeUnit.SECONDS)
        val lines = auditLines()
        assertTrue("healthy settle must be audited too", lines.isNotEmpty())
        assertTrue(
            "the settled line must show all visible tiles cached and nothing pending",
            lines.any { it.contains("visible=4") && it.contains("cachedVisible=4") && it.contains("pending=0") },
        )
    }
}
