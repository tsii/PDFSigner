package de.ii.pdfsigner.ink

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.Choreographer
import android.view.MotionEvent
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.inktest.InkTestActivity
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.Fr6ExpressiveCurve
import de.ii.pdfsigner.ui.document.InkSurfaceTransform
import de.ii.pdfsigner.ui.document.StrokeInputStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.FixMethodOrder
import org.junit.runners.MethodSorters
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * T4b emulator draw test (ledger D-F3-pen / D-F3-styles / D-N1-latency witnesses).
 *
 * - Draws a synthetic stroke (slow + fast segments) through the REAL touch path
 *   (`View.dispatchTouchEvent` — commit is synchronous within the dispatch, so no
 *   latches are needed), verifies rendered pixels (PixelCopy of the window) and the
 *   committed contract-shaped [InkStroke] geometry (user space, per-point
 *   velocity-derived widths, single-transform mapping, baseWidth + page carried).
 * - Records Choreographer frame stats for a synthetic 60 Hz draw sequence
 *   (on-device counterpart of the T4a JVM benchmark) and writes them to the
 *   target-context files dir + logcat for the T4b report.
 */
/*
 * Method order (a-frame, b-draw): defensive against the API-37 emulator defect
 * where system_server dies in the TaskSnapshot persist thread
 * (GoldfishMapper::readFromHost) at activity-close transitions (see
 * reports/T4b.md and the T13a findings). The frame-pacing witness runs first so
 * its numbers are recorded even if a teardown crash aborts the invocation.
 */
@RunWith(AndroidJUnit4::class)
@FixMethodOrder(MethodSorters.NAME_ASCENDING)
class InkSurfaceInstrumentedTest {

    // ---------------------------------------------------------------------
    // Test 2 (runs second, see class comment): draw + render + commit
    // ---------------------------------------------------------------------

    @Test
    fun bDrawSyntheticStroke_rendersPixels_andCommitsContractStroke() {
        ActivityScenario.launch(InkTestActivity::class.java).use { scenario ->
            val penColor = 0xFFCC0000.toInt() // opaque red
            val baseWidthPx = 16f
            val scale = 0.5f
            val offsetX = 10f
            val offsetY = 20f

            // Everything captured inside onActivity; commit happens synchronously
            // inside dispatchTouchEvent, so the data is final when it returns.
            var measured: InkStroke? = null
            var warmupStats: StrokeInputStats? = null
            var stats: StrokeInputStats? = null
            var commitCallbackCount = 0

            scenario.onActivity { activity ->
                val surface = activity.surface
                surface.setPen(baseWidthPx = baseWidthPx, colorArgb = penColor)
                surface.inkTransform = InkSurfaceTransform(scale = scale, offsetX = offsetX, offsetY = offsetY)
                surface.activatePen() // SurfaceLayer API (D-F2-sigfield seam)
                surface.onStrokeCommitted = { commitCallbackCount++ }

                // JIT / class-load warmup strokes: the first pipeline executions on
                // device are dominated by one-off code loading, not ink cost.
                // Measured separately (logged), excluded from steady-state assertions.
                dispatchSyntheticStroke(surface, WARMUP_Y)
                warmupStats = surface.lastStrokeInput
                repeat(2) { dispatchSyntheticStroke(surface, WARMUP_Y + 60f * (it + 1)) }

                // Measured stroke: slow wide segment, then fast thin segment.
                dispatchSyntheticStroke(surface, STROKE_Y)
                stats = surface.lastStrokeInput
                measured = surface.strokes.last()
            }

            val warmup = warmupStats!!
            Log.i(
                TAG,
                "warmupStroke: samples=${warmup.sampleCount} rebuild mean=${warmup.meanRebuildNanos} ns " +
                    "max=${warmup.maxRebuildNanos} ns (incl. JIT/class-load)",
            )
            assertEquals("commit callback fired once per stroke", 4, commitCallbackCount)

            val stroke = measured
            assertNotNull("measured stroke committed", stroke)
            stroke!!

            // ---- contract shape (D-F3-pen / OW-9) ----
            assertEquals("page carried", 0, stroke.page)
            assertEquals("colour carried", penColor, stroke.colorArgb)
            assertEquals("baseWidth carried in user space", baseWidthPx * scale, stroke.baseWidth, 0.01f)
            assertTrue("visible stroke needs >= 2 points, got ${stroke.points.size}", stroke.points.size >= 2)
            assertEquals(
                "first point = viewToUser(touch-down)",
                offsetX + SLOW_START_X * scale,
                stroke.points.first().x,
                0.5f,
            )
            assertEquals(
                "first point = viewToUser(touch-down)",
                offsetY + STROKE_Y * scale,
                stroke.points.first().y,
                0.5f,
            )
            assertEquals(
                "last point = viewToUser(lift-off)",
                offsetX + FAST_END_X * scale,
                stroke.points.last().x,
                0.5f,
            )

            // ---- velocity sensitivity on device (D-F3-pen): slow zone wide, fast thin ----
            val slowZoneWidths = ArrayList<Float>()
            val fastZoneWidths = ArrayList<Float>()
            val slowX0 = offsetX + (SLOW_START_X + 50f) * scale
            val slowX1 = offsetX + (SLOW_END_X - 50f) * scale
            val fastX0 = offsetX + (FAST_START_X + 60f) * scale
            val fastX1 = offsetX + (FAST_END_X - 60f) * scale
            for (p in stroke.points) {
                when {
                    p.x in slowX0..slowX1 -> slowZoneWidths.add(p.width)
                    p.x in fastX0..fastX1 -> fastZoneWidths.add(p.width)
                }
            }
            assertTrue("slow zone has samples", slowZoneWidths.size >= 3)
            assertTrue("fast zone has samples", fastZoneWidths.size >= 3)
            val slowMean = slowZoneWidths.average().toFloat()
            val fastMean = fastZoneWidths.average().toFloat()
            Log.i(
                TAG,
                "widths user-space: slowMean=%.3f fastMean=%.3f ratio=%.2f base=%.2f"
                    .format(slowMean, fastMean, slowMean / fastMean, stroke.baseWidth),
            )
            assertTrue(
                "velocity sensitivity violated: slow($slowMean) must beat fast($fastMean) by 50%",
                slowMean > fastMean * 1.5f,
            )
            // FR-6 (client 2026-12-01) replaced the original 0.30..1.65 band with the
            // expressive curve 0.22..1.90 (Fr6ExpressiveCurve). The old literals made
            // this witness fail on the intentional 1.90 max (measured width 15.2 at
            // base 8.0) even though the velocity response was correct. Derive the band
            // from the one shared production curve so future curve changes stay in sync.
            val minAllowed = baseWidthPx * scale * Fr6ExpressiveCurve.minWidthRatio
            val maxAllowed = baseWidthPx * scale * Fr6ExpressiveCurve.maxWidthRatio
            for (p in stroke.points) {
                assertTrue("width ${p.width} outside band [$minAllowed, $maxAllowed]", p.width in minAllowed..maxAllowed)
            }

            // ---- on-device pipeline cost (D-N1-latency witness, steady state) ----
            val steady = stats
            assertNotNull("stroke input stats captured", steady)
            val steadyStats: StrokeInputStats = steady ?: StrokeInputStats(0, 0, 0, 0, 1f, 1f, 0)
            assertEquals("1 DOWN + all MOVEs + 1 UP samples consumed", EXPECTED_SAMPLES, steadyStats.sampleCount)
            assertTrue(
                "worst synchronous rebuild ${steadyStats.maxRebuildNanos} ns above 1 ms budget",
                steadyStats.maxRebuildNanos < 1_000_000L,
            )
            Log.i(
                TAG,
                "strokeInput: samples=${steadyStats.sampleCount} moveEvents=${steadyStats.moveEventCount} " +
                    "rebuild mean=${steadyStats.meanRebuildNanos} ns max=${steadyStats.maxRebuildNanos} ns " +
                    "commit=${steadyStats.totalNanos} ns pressure=[${steadyStats.minPressure}..${steadyStats.maxPressure}]",
            )

            // ---- rendered pixels (D-F3-pen on-device render witness) ----
            val screenshot = captureViewPixels(scenario)
            val penPixelsSlow = countPenPixels(screenshot, penColor, (SLOW_START_X + 40).toInt(), (SLOW_END_X - 40).toInt())
            val penPixelsFast = countPenPixels(screenshot, penColor, (FAST_START_X + 60).toInt(), (FAST_END_X - 60).toInt())
            val penPixelsControl = countPenPixels(screenshot, penColor, 10, 90)
            Log.i(
                TAG,
                "pixels: slowZone=$penPixelsSlow fastZone=$penPixelsFast controlZone=$penPixelsControl",
            )
            assertTrue("slow zone must show ink pixels", penPixelsSlow > 1_000)
            // Threshold 1.5x, not the geometric 2.49x width ratio: antialiasing eats
            // a fixed ~2 px of exact-colour core on both zones, so the pixel-count
            // ratio under-reports the width ratio (measured 1.96x for 2.49x widths).
            assertTrue(
                "slow zone ($penPixelsSlow px) must be wider than fast zone ($penPixelsFast px)",
                penPixelsSlow > penPixelsFast * 3 / 2,
            )
            assertEquals("control zone must be free of ink", 0, penPixelsControl)
        }
    }

    // ---------------------------------------------------------------------
    // Test 1 (runs first, see class comment): frame pacing witness
    // ---------------------------------------------------------------------

    @Test
    fun aFramePacing_synthetic60HzSequence() {
        ActivityScenario.launch(InkTestActivity::class.java).use { scenario ->
            val frames = FRAME_COUNT
            val timesNanos = LongArray(frames)
            val done = CountDownLatch(1)

            scenario.onActivity { activity ->
                val surface = activity.surface
                val choreographer = Choreographer.getInstance()
                var index = 0
                // Self-chaining frame callback: one invalidate of a moving dirty
                // region per vsync -> a continuous 60 Hz draw sequence on the
                // same hardware-accelerated view the ink path draws into.
                val callback = object : Choreographer.FrameCallback {
                    override fun doFrame(frameTimeNanos: Long) {
                        timesNanos[index] = frameTimeNanos
                        index++
                        if (index >= frames) {
                            done.countDown()
                            return
                        }
                        val w = if (surface.width > 0) surface.width else 1080
                        val x = (index * 3) % (w - 200)
                        surface.invalidate(Rect(x, 300, x + 160, 460))
                        choreographer.postFrameCallback(this)
                    }
                }
                choreographer.postFrameCallback(callback)
            }

            assertTrue("frame sequence did not finish", done.await(30, TimeUnit.SECONDS))

            val deltas = LongArray(frames - 1) { i -> timesNanos[i + 1] - timesNanos[i] }
            deltas.sort()
            val meanMs = deltas.average() / 1e6
            val p50 = percentile(deltas, 0.50) / 1e6
            val p90 = percentile(deltas, 0.90) / 1e6
            val p95 = percentile(deltas, 0.95) / 1e6
            val p99 = percentile(deltas, 0.99) / 1e6
            val maxMs = deltas.last() / 1e6
            val over16_9 = deltas.count { it > 16_900_000L }
            val over33 = deltas.count { it > 33_000_000L }
            val summary =
                ("frames=${deltas.size + 1} meanMs=%.2f p50=%.2f p90=%.2f p95=%.2f p99=%.2f maxMs=%.2f " +
                    "over16.9ms=$over16_9 over33ms=$over33")
                    .format(meanMs, p50, p90, p95, p99, maxMs)
            Log.i(TAG, "framePacing: $summary")

            writeStatsFile("t4b_frame_stats.txt", summary + "\n")

            assertTrue("mean frame interval %.2f ms too high (60 Hz = 16.67 ms)".format(meanMs), meanMs < 25.0)
            assertTrue("severe jank too frequent: $over33 frames above 33 ms of ${deltas.size}", over33 <= deltas.size / 20)
        }
    }

    // ---------------------------------------------------------------------
    // helpers
    // ---------------------------------------------------------------------

    /** Slow, wide segment followed by a fast, thin segment along y = [y]. */
    private fun dispatchSyntheticStroke(surface: DocumentSurface, y: Float) {
        val base = SystemClock.uptimeMillis()
        var t = base
        var x = SLOW_START_X
        var ev = MotionEvent.obtain(base, t, MotionEvent.ACTION_DOWN, x, y, 0)
        surface.dispatchTouchEvent(ev)
        ev.recycle()

        // Slow segment: ~400 px/s (10 px every 25 ms).
        while (x < SLOW_END_X) {
            x += 10f
            t += 25
            ev = MotionEvent.obtain(base, t, MotionEvent.ACTION_MOVE, x, y, 0)
            surface.dispatchTouchEvent(ev)
            ev.recycle()
        }
        // Fast segment: ~8300 px/s (~33.3 px every 4 ms).
        val step = (FAST_END_X - FAST_START_X) / FAST_STEPS
        repeat(FAST_STEPS) {
            x += step
            t += 4
            ev = MotionEvent.obtain(base, t, MotionEvent.ACTION_MOVE, x, y, 0)
            surface.dispatchTouchEvent(ev)
            ev.recycle()
        }

        t += 20
        ev = MotionEvent.obtain(base, t, MotionEvent.ACTION_UP, x, y, 0)
        surface.dispatchTouchEvent(ev)
        ev.recycle()
    }

    /**
     * In-process software-draw capture of the surface (T13a finding: window readback
     * via PixelCopy/screencap is broken on this API-37 image — goldfish gralloc
     * readback crashes system_server). `View.draw` renders the exact same onDraw
     * path synchronously into a software canvas; no window readback involved.
     */
    private fun captureViewPixels(scenario: ActivityScenario<InkTestActivity>): Bitmap {
        val bitmap = arrayOfNulls<Bitmap>(1)
        scenario.onActivity { activity ->
            val surface = activity.surface
            val b = Bitmap.createBitmap(surface.width, surface.height, Bitmap.Config.ARGB_8888)
            surface.draw(Canvas(b))
            bitmap[0] = b
        }
        return bitmap[0]!!
    }

    /** Count pixels of exactly the pen colour inside the stroke band (y ±20 px). */
    private fun countPenPixels(bitmap: Bitmap, penColor: Int, x0: Int, x1: Int): Int {
        var count = 0
        val y0 = (STROKE_Y - 25f).toInt()
        val y1 = (STROKE_Y + 25f).toInt()
        for (y in y0..y1) {
            for (x in x0..x1) {
                if (bitmap.getPixel(x, y) == penColor) count++
            }
        }
        return count
    }

    private fun percentile(sorted: LongArray, q: Double): Long {
        val idx = ((sorted.size - 1) * q).toInt()
        return sorted[idx]
    }

    private fun writeStatsFile(name: String, content: String) {
        val filesDir = InstrumentationRegistry.getInstrumentation().targetContext.filesDir
        File(filesDir, name).appendText(content)
    }

    private companion object {
        const val TAG = "T4bInk"
        const val STROKE_Y = 400f
        const val WARMUP_Y = 1200f
        const val SLOW_START_X = 200f
        const val SLOW_END_X = 500f
        const val FAST_START_X = 500f
        const val FAST_END_X = 900f
        const val FAST_STEPS = 12
        const val EXPECTED_SAMPLES = 1 + 30 + FAST_STEPS + 1
        const val FRAME_COUNT = 240
    }
}
