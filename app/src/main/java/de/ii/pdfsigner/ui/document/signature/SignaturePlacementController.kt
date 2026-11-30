package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.ui.document.surface.PageHit

/**
 * The placement interaction model (D-F3-store): insert-by-tap, then move (drag) and
 * rescale (pinch/handle) **before finalizing** — a small explicit state machine so the
 * gesture glue (T13 wires the visual handles per the S04b master) can only drive legal
 * transitions.
 *
 * States:
 * - [Phase.Idle] — nothing is being placed;
 * - [Phase.Placing] — exactly ONE unfinalized placement is active; drag/pinch/handle
 *   gestures transform it; [finalize] commits it (DocState via [commitTo]) and returns
 *   to Idle; [deleteActive] discards it.
 *
 * All geometry is PDF user space (the frozen coordinate contract); screen-space
 * conversions stay with the single surface transform — callers feed user-space deltas
 * ([SignaturePlacementInput] converts via [de.ii.pdfsigner.ui.document.surface.SurfaceTransform]).
 */
class SignaturePlacementController {

    /** The interaction phase — the observable state of the machine. */
    sealed class Phase {
        object Idle : Phase()
        data class Placing(val placement: SignaturePlacement) : Phase()
    }

    /** The saved signature currently placed by [insertAt] (set via [use]). */
    var signature: SavedSignature? = null
        private set

    /** Loads the saved signature to place (from the [SignatureStore], via the app wiring). */
    fun use(signature: SavedSignature) {
        this.signature = signature
    }

    var phase: Phase = Phase.Idle
        private set

    /** The active unfinalized placement, if any (sugar over [phase]). */
    val activePlacement: SignaturePlacement?
        get() = (phase as? Phase.Placing)?.placement

    // ------------------------------------------------------------------ insert (tap)

    /**
     * Inserts the saved signature at the tapped position (D-F3-store "insert later by
     * tapping"): [hit] comes from the surface's single transform hit-test
     * (`SurfaceTransform.screenToUser`), so page and position are exactly what the user
     * tapped — page from the hit, position = hit point, `scale = 1.0` (natural size,
     * OW-1), rotation 0.
     *
     * @throws IllegalStateException no signature loaded, or a placement is already active.
     */
    fun insertAt(hit: PageHit): SignaturePlacement {
        val sig = signature ?: error("no saved signature loaded — nothing to insert")
        check(phase is Phase.Idle) { "a placement is already being placed — finalize or delete first" }
        val placement = SignaturePlacement(
            page = hit.page,
            position = hit.user,
            scale = 1f,
            rotationDegrees = 0f,
        )
        phase = Phase.Placing(placement)
        return placement
    }

    // ------------------------------------------------------------------ move (drag)

    /**
     * Moves the active placement by a user-space delta (the drag gesture; screen deltas
     * are converted by the single surface transform before this call).
     * @throws IllegalStateException no active placement.
     */
    fun moveBy(dxUser: Float, dyUser: Float): SignaturePlacement {
        val current = requirePlacing()
        return update(
            current.copy(position = PdfPoint(current.position.x + dxUser, current.position.y + dyUser)),
        )
    }

    // ------------------------------------------------------------------ rescale (pinch / handle)

    /**
     * Begins a pinch/rescale gesture at user-space [focus] (null when the focus does not
     * resolve on the placement's page — the gesture then scales without an anchor).
     * @throws IllegalStateException no active placement.
     */
    fun beginRescale(focus: PdfPoint?) {
        requirePlacing()
        rescaleBegun = true
        rescaleFocus = focus
    }

    /**
     * Applies one incremental rescale step of [factor] (> 0) to the active placement —
     * the pinch driver feeds the detector's incremental factor per event, a handle drag
     * feeds its own ratio. Anchored at the pinch focus (the ink under the focus stays
     * fixed — same contract as the surface's own pinch zoom) when a focus on the
     * placement's page was recorded via [beginRescale]; otherwise the position is kept.
     * @throws IllegalStateException no active placement or no [beginRescale] call.
     */
    fun rescaleBy(factor: Float): SignaturePlacement {
        require(factor > 0f) { "rescale factor must be > 0, was $factor" }
        val current = requirePlacing()
        check(rescaleBegun) { "beginRescale was not called" }
        val focus = rescaleFocus ?: return update(current.copy(scale = current.scale * factor))
        val sig = signature ?: error("no saved signature loaded")
        val newScale = current.scale * factor
        val newPosition = SignatureGeometry.anchoredPosition(sig, current, newScale, focus)
        return update(current.copy(position = newPosition, scale = newScale))
    }

    /** Ends the pinch/rescale gesture (focus anchor forgotten). */
    fun endRescale() {
        rescaleBegun = false
        rescaleFocus = null
    }

    // ------------------------------------------------------------------ finalize / delete

    /**
     * Finalizes the active placement (D-F3-store "before finalizing"): returns the
     * frozen contract placement — the caller commits it into [DocState.signaturePlacements]
     * via [commitTo] — and returns the machine to Idle.
     * @throws IllegalStateException no active placement.
     */
    fun finalize(): SignaturePlacement {
        val placement = requirePlacing()
        phase = Phase.Idle
        rescaleBegun = false
        rescaleFocus = null
        return placement
    }

    /** Discards the active placement without committing (delete before finalize). */
    fun deleteActive() {
        check(phase is Phase.Placing) { "no active placement to delete" }
        phase = Phase.Idle
        rescaleBegun = false
        rescaleFocus = null
    }

    // ------------------------------------------------------------------ placed geometry (rendering / hit-test / T13 handles)

    /** The active placement's rendered ink bounds (hit-testing, handle layout). */
    fun placedBounds(): PdfRect {
        val sig = signature ?: error("no saved signature loaded")
        val placement = requirePlacing()
        return SignatureGeometry.placedBounds(sig, placement)
    }

    // ------------------------------------------------------------------ internals

    private var rescaleBegun: Boolean = false
    private var rescaleFocus: PdfPoint? = null

    private fun requirePlacing(): SignaturePlacement =
        activePlacement ?: error("no placement is being placed (phase=$phase)")

    private fun update(placement: SignaturePlacement): SignaturePlacement {
        phase = Phase.Placing(placement)
        return placement
    }
}

/**
 * Commits a finalized placement into the document state (D-F3-store): appended to
 * [DocState.signaturePlacements], nothing else touched.
 */
fun commitSignaturePlacement(state: DocState, placement: SignaturePlacement): DocState =
    state.copy(signaturePlacements = state.signaturePlacements + placement)

/**
 * Deletes a committed placement from the document state (D-F3-store: "delete placed
 * signature") — removes the first equal entry; a no-op copy when absent.
 */
fun removeSignaturePlacement(state: DocState, placement: SignaturePlacement): DocState =
    state.copy(
        signaturePlacements = state.signaturePlacements.minusElement(placement),
    )
