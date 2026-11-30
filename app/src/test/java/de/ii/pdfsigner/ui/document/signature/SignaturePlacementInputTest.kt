package de.ii.pdfsigner.ui.document.signature

import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * The minimal placement witness (D-F3-store; Robolectric — the gesture detectors and
 * MotionEvent synthesis are framework classes): real touch streams drive
 * [SignaturePlacementInput] → [SignaturePlacementController], with every conversion
 * through the single [SurfaceTransform]. Visual handles are T13's; this pins the
 * interaction math end to end.
 */
@RunWith(RobolectricTestRunner::class)
class SignaturePlacementInputTest {

    private val layout = PageLayout(
        listOf(
            PdfRect(left = 0f, bottom = 0f, top = 100f, right = 100f),
            PdfRect(left = 50f, bottom = 20f, top = 150f, right = 120f),
        ),
    )

    private val transform = SurfaceTransform(layout).apply {
        setViewport(200f, 400f)
        setScale(2f)
        scrollTo(0f, 0f)
    }

    private val signature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(StrokePoint(0f, 0f, 2f), StrokePoint(10f, 0f, 2f)),
                colorArgb = 0xFF1A1A1A.toInt(),
                baseWidth = 2f,
            ),
        ),
    )

    private fun controller(): SignaturePlacementController =
        SignaturePlacementController().apply { use(this@SignaturePlacementInputTest.signature) }

    private fun input(controller: SignaturePlacementController): SignaturePlacementInput =
        SignaturePlacementInput(RuntimeEnvironment.getApplication(), transform, controller)

    /**
     * Pinch spans are derived from the framework's own scaling constants: Robolectric
     * runs the REAL ScaleGestureDetector, which only begins a pinch once the span
     * exceeds `scaledMinimumScalingSpan` (and swallows the first touch-slop of span
     * change before it does) — toy spans of ~100px never begin at all (the aborted
     * run's evidence: scale stayed 1.0). With span0 = 4·minSpan and a first step of
     * span0/10 (> span slop), the detector begins on the FIRST MOVE at span0 + step,
     * the begin dispatch itself carries factor 1.0 (mPrevSpan = current span), and
     * every subsequent MOVE's factor telescopes, so the achieved placement scale is
     * exactly `span1 / (span0 + step)` — independent of the concrete constant.
     */
    private val minScalingSpan: Float
        get() = 4f * ViewConfiguration.get(RuntimeEnvironment.getApplication()).scaledMinimumScalingSpan
    private val pinchStep: Float get() = minScalingSpan / 10f

    // ------------------------------------------------------------------ event synthesis

    private fun tap(input: SignaturePlacementInput, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        input.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        input.onTouchEvent(MotionEvent.obtain(t, t + 60, MotionEvent.ACTION_UP, x, y, 0))
    }

    private fun drag(input: SignaturePlacementInput, fromX: Float, fromY: Float, toX: Float, toY: Float, steps: Int) {
        val t0 = SystemClock.uptimeMillis()
        var t = t0
        input.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fromX, fromY, 0))
        for (i in 1..steps) {
            SystemClock.sleep(16)
            t = SystemClock.uptimeMillis()
            input.onTouchEvent(
                MotionEvent.obtain(
                    t0, t, MotionEvent.ACTION_MOVE,
                    fromX + (toX - fromX) * i / steps,
                    fromY + (toY - fromY) * i / steps,
                    0,
                ),
            )
        }
        input.onTouchEvent(MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, toX, toY, 0))
    }

    /** A two-pointer pinch from [span0] to [span1], focus (midpoint) held at ([fx], [fy]). */
    private fun pinch(input: SignaturePlacementInput, fx: Float, fy: Float, span0: Float, span1: Float, steps: Int) {
        val t0 = SystemClock.uptimeMillis()
        var t = t0
        fun coords(span: Float): Array<MotionEvent.PointerCoords> = arrayOf(
            MotionEvent.PointerCoords().apply { x = fx - span / 2f; y = fy; pressure = 1f; size = 1f },
            MotionEvent.PointerCoords().apply { x = fx + span / 2f; y = fy; pressure = 1f; size = 1f },
        )
        val props = arrayOf(
            MotionEvent.PointerProperties().apply {
                id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER
            },
            MotionEvent.PointerProperties().apply {
                id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER
            },
        )

        input.onTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fx - span0 / 2f, fy, 0),
        )
        input.onTouchEvent(
            MotionEvent.obtain(
                t0, t, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2, props, coords(span0), 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
            ),
        )
        for (i in 1..steps) {
            SystemClock.sleep(16)
            t = SystemClock.uptimeMillis()
            val span = span0 + (span1 - span0) * i / steps
            input.onTouchEvent(
                MotionEvent.obtain(
                    t0, t, MotionEvent.ACTION_MOVE,
                    2, props, coords(span), 0, 0, 1f, 1f, 0, 0,
                    android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
                ),
            )
        }
        input.onTouchEvent(
            MotionEvent.obtain(
                t0, t, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2, props, coords(span1), 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
            ),
        )
        input.onTouchEvent(
            MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, fx + span1 / 2f, fy, 0),
        )
    }

    // ------------------------------------------------------------------ witnesses

    @Test
    fun tapInsertsTheSavedSignatureAtTheTransformHit() {
        val controller = controller()
        val input = input(controller)
        // Screen (80, 60) → doc (40, 30) → page 0 user (40, 70) — single-transform math.
        tap(input, 80f, 60f)
        val placement = controller.activePlacement
        assertNotNull(placement)
        assertEquals(0, placement!!.page)
        assertEquals(PdfPoint(40f, 70f), placement.position)
        assertEquals(1f, placement.scale, 0f)
    }

    @Test
    fun pinchWhileIdleDoesNotThrowAndDoesNotStartAPlacement() {
        // P1-1 (RV-S T8): a document pinch with NO active placement is the surface's
        // own zoom — the touch dispatcher must not throw (the unguarded onScaleBegin
        // used to) and must not start a placement.
        val controller = controller()
        val input = input(controller)
        pinch(
            input,
            fx = 100f, fy = 200f,
            span0 = minScalingSpan, span1 = 2f * minScalingSpan,
            steps = 10,
        )
        assertNull(controller.activePlacement)
        assertEquals(SignaturePlacementController.Phase.Idle, controller.phase)
        // The machine is not jammed: the next tap still inserts.
        tap(input, 80f, 60f)
        assertNotNull(controller.activePlacement)
    }

    @Test
    fun pinchBeyondTheScaleBandIsClampedAtBothEnds() {
        // P2-1 end-to-end: the achieved scale of a pinch stream is span1/span_begin
        // (the begin event carries factor 1.0) — a 2× stretch reaches ≈1.82×, a 0.5×
        // pinch-in ≈0.53×; with the injected band [0.6, 1.2] both clamp to the band.
        // (The default band — the surface-band mirror 0.5..24 — is pinned by the
        // controller-level witnesses.)
        val span0 = minScalingSpan
        val up = SignaturePlacementController(minPlacementScale = 0.6f, maxPlacementScale = 1.2f)
            .apply { use(this@SignaturePlacementInputTest.signature) }
        val inputUp = input(up)
        tap(inputUp, 150f, 200f)
        pinch(inputUp, fx = 150f, fy = 200f, span0 = span0, span1 = 2f * span0, steps = 10)
        assertEquals(1.2f, up.activePlacement!!.scale, 0f)
        val down = SignaturePlacementController(minPlacementScale = 0.6f, maxPlacementScale = 1.2f)
            .apply { use(this@SignaturePlacementInputTest.signature) }
        val inputDown = input(down)
        tap(inputDown, 150f, 200f)
        pinch(inputDown, fx = 150f, fy = 200f, span0 = span0, span1 = 0.5f * span0, steps = 10)
        assertEquals(0.6f, down.activePlacement!!.scale, 0f)
    }

    @Test
    fun dragMovesTheActivePlacement() {
        val controller = controller()
        val input = input(controller)
        tap(input, 80f, 60f)
        // Finger +50 screen px right (scale 2 px/pt): user Δx = +25, Δy = 0.
        drag(input, 80f, 60f, 130f, 60f, steps = 10)
        val placement = controller.activePlacement
        assertNotNull(placement)
        assertEquals(PdfPoint(65f, 70f), placement!!.position)
    }

    @Test
    fun pinchRescalesThePlacementAnchoredAtTheFocus() {
        val controller = controller()
        val input = input(controller)
        // Insert exactly at the pinch focus: the anchor must keep it centred.
        val span0 = minScalingSpan
        val span1 = 2f * span0
        tap(input, 150f, 200f)
        val inserted = controller.activePlacement!!
        val hit = transform.screenToUser(150f, 200f)!!
        assertEquals(inserted.position, hit.user)
        pinch(input, fx = 150f, fy = 200f, span0 = span0, span1 = span1, steps = 10)
        val rescaled = controller.activePlacement!!
        assertEquals(span1 / (span0 + pinchStep), rescaled.scale, 1e-3f)
        assertEquals(hit.user, rescaled.position) // ink under the focus stays fixed
    }

    @Test
    fun dragThenPinchThenFinalizeIsTheFullInteractionChain() {
        val controller = controller()
        val input = input(controller)
        tap(input, 80f, 60f)                     // insert by tap
        drag(input, 80f, 60f, 130f, 60f, 5)      // move (drag): user +25 x
        val beforePinch = controller.activePlacement!!
        assertEquals(PdfPoint(65f, 70f), beforePinch.position)
        val span0 = minScalingSpan
        val span1 = 1.5f * span0
        pinch(input, fx = 102.5f, fy = 70f, span0 = span0, span1 = span1, steps = 5) // rescale (pinch)
        val rescaled = controller.activePlacement!!
        assertEquals(span1 / (span0 + pinchStep), rescaled.scale, 1e-3f)
        // Anchor invariant (θ=0, incremental factors compose): position after the pinch
        // is exactly anchoredPosition(before, achievedScale, focus) — the ink point
        // under the pinch focus stays fixed.
        val focus = transform.screenToUser(102.5f, 70f)!!.user
        val expected = SignatureGeometry.anchoredPosition(signature, beforePinch, rescaled.scale, focus)
        assertEquals(expected.x, rescaled.position.x, 1e-3f)
        assertEquals(expected.y, rescaled.position.y, 1e-3f)
        val finalized = controller.finalize()    // finalize
        assertEquals(rescaled, finalized)
        assertNull(controller.activePlacement)
        // Delete path: a fresh placement can be discarded without committing.
        tap(input, 90f, 60f)
        controller.deleteActive()
        assertNull(controller.activePlacement)
    }
}
