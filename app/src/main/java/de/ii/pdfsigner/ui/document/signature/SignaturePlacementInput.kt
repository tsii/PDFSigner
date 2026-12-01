package de.ii.pdfsigner.ui.document.signature

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform

/**
 * Gesture glue of the placement interaction model (D-F3-store): converts raw
 * [MotionEvent]s into controller state-machine calls, with **every** screen → user-space
 * conversion going through the single surface transform ([SurfaceTransform] — OW-9;
 * there is no second conversion path).
 *
 *  - **Tap** ([GestureDetector.onSingleTapUp]; a scroll cancels the tap) →
 *    [SurfaceTransform.screenToUser] hit-test → [SignaturePlacementController.insertAt]
 *    (page from the hit, position = hit point, scale 1.0 — insert by tap).
 *  - **Drag** (single pointer scroll; the detector reports the negated finger delta —
 *    same convention the surface's own pan path documents) → user-space delta via
 *    `scale` → [SignaturePlacementController.moveBy].
 *  - **Pinch** (two pointers) → incremental [ScaleGestureDetector] factor, anchored at
 *    the focus (ink under the focus stays fixed) → [SignaturePlacementController.rescaleBy].
 *
 * T13 wires this driver's touch dispatch and the S04b visual handles into the chrome;
 * the handles drive [SignaturePlacementController.beginRescale]/[rescaleBy] directly.
 */
class SignaturePlacementInput(
    context: Context,
    private val transform: SurfaceTransform,
    private val controller: SignaturePlacementController,
) {

    private val gestureDetector = GestureDetector(context, PlacementGestureListener()).apply {
        // FR-1 fix (found via the L2 salvage debugging): SimpleOnGestureListener
        // implements OnDoubleTapListener, so the detector ran double-tap detection:
        // a drag starting at the placing tap's position within DOUBLE_TAP_TIMEOUT
        // was classified as a double tap — every MOVE went to onDoubleTapEvent
        // (no-op) and onScroll NEVER fired ("place then immediately adjust" died).
        // Placement mode has no double-tap semantic (a second tap = another insert,
        // via onSingleTapUp, which fires regardless) — detection is disabled.
        setOnDoubleTapListener(null)
    }
    private val scaleDetector = ScaleGestureDetector(context, PlacementScaleListener())

    /**
     * RV-R2 P1/P2: once a stream contained a second pointer, the gesture detector's
     * single-pointer tap/scroll state is STALE (its anchor is the pre-pinch DOWN —
     * GestureDetector cannot be reset mid-stream). Feeding it the remainder would
     * fire onSingleTapUp on a pinch's UP (accidental insert, P1) and a one-shot
     * onScroll jump (drag-after-pinch, P2). The remainder is therefore handed through
     * untouched until the next fresh ACTION_DOWN (which re-anchors the detector).
     */
    private var sawMultiPointer = false

    /**
     * Feed one touch event; true when a placement gesture consumed it.
     *
     * DR-3 arbitration (D-R1, R2 brief — probe-pinned on the real API-37 detectors):
     * the framework's `ScaleGestureDetector.onTouchEvent` returns TRUE for
     * `ACTION_POINTER_DOWN` even when `onScaleBegin` rejects (verified: a
     * no-placement pointer-down reported scale=true) — the old
     * `scaleConsumed || gestureConsumed` therefore CLAIMED-AND-DROPPED the pinch
     * both with and without an active placement: no rescale ran, and the surface
     * never saw the stream, so a pinch had NO effect at all (client: "place ✓,
     * move ✓, resize ✗").
     *
     * The arbitration rule the R2 brief pins:
     *  - **No active placement** → multi-pointer events are the SURFACE's zoom: the
     *    router returns FALSE for them (never feeds its scale detector, never
     *    claims) so `DocumentSurface`'s own pinch zooms the document. Single-pointer
     *    events keep the tap-insert path (onDown claims the single-pointer stream —
     *    unless the stream contained a second finger: see [sawMultiPointer]).
     *  - **Active placement** → the multi-pointer stream belongs to the placement:
     *    claimed from the FIRST `ACTION_POINTER_DOWN` (before onScaleBegin's span
     *    slop passes) so the surface's zoom never starts on the same gesture; the
     *    scale detector rescales the placement once the span passes the framework's
     *    begin conditions.
     *  - `ACTION_CANCEL` is fed to the scale detector (scale ends → `endRescale`) and
     *    not claimed — cancel stays clean for both consumers. */
    fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> sawMultiPointer = false
            MotionEvent.ACTION_CANCEL -> {
                scaleDetector.onTouchEvent(event)
                sawMultiPointer = false
                return false
            }
        }
        val multiPointer = event.pointerCount > 1 || scaleDetector.isInProgress
        if (controller.activePlacement == null) {
            // No selection: hand multi-pointer events to the surface (doc zoom).
            if (multiPointer) {
                sawMultiPointer = true
                return false
            }
            if (sawMultiPointer) return false // dead tap stream: hand the remainder through
            return gestureDetector.onTouchEvent(event)
        }
        if (multiPointer) {
            scaleDetector.onTouchEvent(event)
            sawMultiPointer = true
            return true
        }
        if (sawMultiPointer) return false // post-pinch remainder: no stale-anchor drag
        return gestureDetector.onTouchEvent(event)
    }

    /** The pinch focus as a hit on the placement's page, or null (gap / other page). */
    private fun pinchFocus(): PdfPoint? {
        val placement = controller.activePlacement ?: return null
        val hit: PageHit = transform.screenToUser(
            scaleDetector.focusX,
            scaleDetector.focusY,
        ) ?: return null
        return if (hit.page == placement.page) hit.user else null
    }

    private inner class PlacementGestureListener : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        /** Insert by tap (D-F3-store): position via the single transform, page from the hit. */
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            // The UP of a pinch's last finger is no insert tap — only an idle machine
            // starts a placement.
            if (controller.phase !is SignaturePlacementController.Phase.Idle) return false
            val hit = transform.screenToUser(e.x, e.y) ?: return false
            controller.insertAt(hit)
            return true
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            if (controller.activePlacement == null) return false
            if (scaleDetector.isInProgress) return false
            // A second finger makes this a pinch, not a drag — never move on it.
            if (e2.pointerCount > 1) return false
            // GestureDetector reports the CONTENT distance (negated finger delta —
            // same convention DocumentSurface's pan path documents): finger Δ =
            // (−dx, −dy) screen px. User space is y-up: Δy flips again.
            val userDx = -dx / transform.scale
            val userDy = dy / transform.scale
            controller.moveBy(userDx, userDy)
            return true
        }
    }

    private inner class PlacementScaleListener :
        ScaleGestureDetector.SimpleOnScaleGestureListener() {

        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            // P1-1 (RV-S T8): a document pinch while NO placement is active is the
            // surface's own zoom, never a placement rescale — the touch dispatcher
            // must not throw (beginRescale → requirePlacing) and must not start a
            // placement. onScale/onScroll already guard; this was the missing one.
            if (controller.activePlacement == null) return false
            controller.beginRescale(pinchFocus())
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            if (controller.activePlacement == null) return false
            controller.rescaleBy(detector.scaleFactor)
            return true
        }

        override fun onScaleEnd(detector: ScaleGestureDetector) {
            controller.endRescale()
        }
    }
}
