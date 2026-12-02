package de.ii.pdfsigner.ui.document.signature

import androidx.compose.ui.geometry.Offset
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.ui.chrome.PlacementHandleCorner
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform

/**
 * FR-10 (L2, deputy ruling option A): the S04b corner-handle drag → rescale glue —
 * the handle counterpart of [SignaturePlacementInput]'s pinch path. The painted
 * handles were VISUAL-ONLY (PlacementFrame.kt drew discs with no pointerInput; the
 * input's KDoc and the sheet hint promised this wiring) — this class maps a handle
 * drag onto the SAME state machine the pinch drives:
 *
 *  - [begin] anchors the gesture at the user-space point of the corner OPPOSITE the
 *    dragged one, converted through the SAME single surface transform the pinch
 *    focus uses ([SurfaceTransform.screenToUser], OW-9 — no second conversion path).
 *    Like `pinchFocus`, the anchor drops to null (unanchored rescale) when the corner
 *    does not resolve on the placement's page. Keeping that opposite corner fixed is
 *    what "corner-anchored scaling from the dragged corner" means: the dragged corner
 *    follows the finger, the opposite one stays put — the same contract the pinch
 *    honors at its focus.
 *  - [dragBy] feeds INCREMENTAL factors to [SignaturePlacementController.rescaleBy]
 *    (the machine clamps to the placement scale band and the page MediaBox — both
 *    untouched). The factor is the growth of the finger's distance from the anchored
 *    corner since the previous event — in SCREEN px, which equals the user-space
 *    ratio because the transform is a uniform scale.
 *  - [end] releases the gesture ([SignaturePlacementController.endRescale]).
 *
 * All per-gesture state lives here; the caller (PdfSignerApp's PlacementFrameOverlay)
 * passes the frame rect in screen px it already maps for drawing — no second source
 * of geometry.
 */
class PlacementHandleRescale(
    private val transform: SurfaceTransform,
    private val controller: SignaturePlacementController,
) {

    /** The frame rect in SCREEN px (the overlay's own mapped placement bounds). */
    class FrameRect(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    ) {
        /** The screen-px position of one frame corner (y-down, like the overlay). */
        fun corner(corner: PlacementHandleCorner): Offset = when (corner) {
            PlacementHandleCorner.TopLeft -> Offset(left, top)
            PlacementHandleCorner.TopRight -> Offset(right, top)
            PlacementHandleCorner.BottomLeft -> Offset(left, bottom)
            PlacementHandleCorner.BottomRight -> Offset(right, bottom)
        }
    }

    private var anchorScreen = Offset.Zero
    private var startCornerScreen = Offset.Zero
    private var startDistance = 0f
    private var previousDrag = Offset.Zero
    private var active = false

    /**
     * Starts a handle drag on [corner]: anchors the rescale at the OPPOSITE corner's
     * user-space point (same seam + same null semantics as the pinch focus).
     * @throws IllegalStateException no active placement (the handles only render
     *   with one — the machine's own contract).
     */
    fun begin(corner: PlacementHandleCorner, frame: FrameRect, page: Int) {
        val anchorCorner = frame.corner(corner.opposite)
        val anchor: PdfPoint? = transform.screenToUser(anchorCorner.x, anchorCorner.y)
            ?.takeIf { it.page == page }
            ?.user
        controller.beginRescale(anchor)
        anchorScreen = anchorCorner
        startCornerScreen = frame.corner(corner)
        startDistance = (startCornerScreen - anchorScreen).getDistance()
        previousDrag = Offset.Zero
        active = true
    }

    /**
     * One drag step: [cumulativePx] is the finger's total offset from the gesture
     * start (screen px, the frame reports it). The incremental factor is the growth
     * of the finger's distance from the anchored corner since the previous step.
     */
    fun dragBy(corner: PlacementHandleCorner, cumulativePx: Offset) {
        if (!active || startDistance <= 0f) return
        val finger = startCornerScreen + cumulativePx
        val distanceNow = (finger - anchorScreen).getDistance()
        val distanceBefore = (startCornerScreen + previousDrag - anchorScreen).getDistance()
        previousDrag = cumulativePx
        if (distanceBefore <= 0f) return
        val factor = distanceNow / distanceBefore
        if (factor > 0f) controller.rescaleBy(factor)
    }

    /** Ends the gesture (idempotent — a cancel after an end must not throw). */
    fun end() {
        if (!active) return
        active = false
        controller.endRescale()
    }
}
