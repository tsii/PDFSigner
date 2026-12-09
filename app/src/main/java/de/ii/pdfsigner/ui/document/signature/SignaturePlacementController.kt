package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform

/**
 * The placement interaction model (D-F3-store): insert-by-tap, then move (drag) and
 * rescale (pinch/handle) **before finalizing** — a small explicit state machine so the
 * gesture glue (T13 wires the visual handles per the S04b master) can only drive legal
 * transitions.
 *
 * FR-17 (client order 2026-12-04): "Place on page" inserts WITHOUT a page tap —
 * [insertAuto] lands the signature centred in the bottom third of the current page
 * through the same insert path; the tap insert ([insertAt]) is unchanged and remains
 * the fallback when the page geometry is unknown.
 *
 * States:
 * - [Phase.Idle] — nothing is being placed;
 * - [Phase.Placing] — exactly ONE unfinalized placement is active; drag/pinch/handle
 *   gestures transform it; [finalize] commits it (DocState via [commitTo]) and returns
 *   to Idle; [deleteActive] discards it.
 *
 * Two guard rails (RV-S T8 review, P2-1 — fixed in T8-R1):
 * - the placement's [SignaturePlacement.scale] is clamped to a band
 *   ([minPlacementScale]..[maxPlacementScale], defaulting to a mirror of the surface's
 *   own zoom band — the surface is NOT modified), so a pinch can neither collapse the
 *   ink to invisible nor blow it up; insert stays `scale = 1.0` (OW-1 natural size);
 * - moves, rescales and inserts clamp the placement's rendered ink bounds
 *   ([placedBounds]) to stay inside the touched page's effective RAW CropBox
 *   ([PageGeometry.cropBox], with the legacy MediaBox-only path as fallback), so a
 *   drag cannot park ink in the cropped-out MediaBox margin. Export stays raw.
 *
 * All geometry is PDF user space (the frozen coordinate contract); screen-space
 * conversions stay with the single surface transform — callers feed user-space deltas
 * ([SignaturePlacementInput] converts via [de.ii.pdfsigner.ui.document.surface.SurfaceTransform]).
 */
class SignaturePlacementController(
    /** Lower end of the placement scale band (P2-1) — see class KDoc. */
    private val minPlacementScale: Float = DEFAULT_MIN_PLACEMENT_SCALE,
    /** Upper end of the placement scale band (P2-1) — see class KDoc. */
    private val maxPlacementScale: Float = DEFAULT_MAX_PLACEMENT_SCALE,
    /**
     * Compatibility/fallback page geometry: the RAW MediaBox rect of the page with the
     * given index (PDF user space), or null when unknown. Used for the clamp only when
     * [pageGeometry] is not wired; raw ink-bounds clamping deliberately stays in raw
     * user space.
     */
    private val pageMediaBox: (page: Int) -> PdfRect? = { null },
    /**
     * Full page geometry for FR-17 auto-placement (visual bottom-third anchor converted
     * to raw user space) and for the placement clamp: [PageGeometry.cropBox] is the
     * effective raw CropBox. When null, an identity geometry is derived from
     * [pageMediaBox] (compatibility path).
     */
    private val pageGeometry: (page: Int) -> PageGeometry? = { null },
) {

    init {
        require(minPlacementScale > 0f && minPlacementScale <= maxPlacementScale) {
            "invalid placement scale band [$minPlacementScale, $maxPlacementScale]"
        }
    }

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

    /**
     * FR-1/FR-2 (place-edit): reseeds the machine with an ALREADY COMMITTED
     * placement — tapping a finalized signature in Browse re-enters S04b with THAT
     * placement active. The placement's OWN ink snapshot ([SignaturePlacement.ink],
     * FR-3) is the geometry source for every gesture of the edit session — the live
     * saved signature NEVER participates (no re-stamp: `copy` retained the snapshot
     * through every committed move/rescale). No clamp is applied: the committed
     * position/scale are already legal (they were clamped when first placed).
     * @throws IllegalStateException a draft placement is already active.
     */
    fun resume(placement: SignaturePlacement): SignaturePlacement {
        check(phase is Phase.Idle) { "a placement is already being placed — finalize or delete first" }
        phase = Phase.Placing(placement)
        return placement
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
     * OW-1), rotation 0. **FR-3:** the placement freezes its OWN ink snapshot of the
     * saved signature at this moment — a later recapture (which replaces the ONE
     * saved signature) can never alter this placement. When page geometry is provided,
     * the position is clamped the minimal amount so the natural ink bounds stay inside
     * the page's effective raw CropBox (P2-1 / review P2-3); export stays raw.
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
            // FR-3: stamp the placement's OWN ink snapshot at insertion — the saved
            // signature's geometry frozen NOW; recapture must not reach back in here.
            ink = sig.asPlacementInk(),
        )
        phase = Phase.Placing(clampInsidePage(placement))
        return (phase as Phase.Placing).placement
    }

    // ------------------------------------------------------------------ insert (auto, FR-17)

    /**
     * FR-17 (client order 2026-12-04): inserts the saved signature WITHOUT a page tap
     * — "Place on page" lands it centred in the bottom third of the VISIBLE page
     * ([SignatureGeometry.autoPlacementPoint] over that page's [PageGeometry], converted
     * from visual to raw user space). The point is then inserted through the machine's
     * ONE insert path ([insertAt], as the page hit the user would have given): page,
     * position, `scale = 1.0` (OW-1 natural size), rotation 0, the placement's OWN ink
     * snapshot stamped now (FR-3), the raw CropBox clamp (P2-1 / review P2-3) — so
     * drag, pinch/handle rescale and finalize behave exactly as for a tapped placement.
     *
     * @return the new active placement, or `null` when the page's geometry is unknown
     *   ([pageGeometry]/[pageMediaBox]): there is no page frame to derive the position
     *   from. The machine then stays [Phase.Idle] (nothing inserted) and the caller
     *   keeps the tap-to-insert available — never a guess, never a crash.
     * @throws IllegalStateException no signature loaded, or a placement is already active.
     */
    fun insertAuto(page: Int): SignaturePlacement? {
        signature ?: error("no saved signature loaded — nothing to insert")
        check(phase is Phase.Idle) { "a placement is already being placed — finalize or delete first" }
        val geometry = pageGeometry(page)
            ?: pageMediaBox(page)?.let { PageGeometry.identity(it) }
            ?: return null
        return insertAt(PageHit(page, SignatureGeometry.autoPlacementPoint(geometry)))
    }

    // ------------------------------------------------------------------ move (drag)

    /**
     * Moves the active placement by a user-space delta (the drag gesture; screen deltas
     * are converted by the single surface transform before this call), clamped so the
     * rendered ink bounds stay inside the page's effective raw CropBox (P2-1 — a drag
     * cannot park the ink off-page or in the cropped-out margin).
     * @throws IllegalStateException no active placement.
     */
    fun moveBy(dxUser: Float, dyUser: Float): SignaturePlacement {
        val current = requirePlacing()
        return update(
            clampInsidePage(
                current.copy(
                    position = PdfPoint(current.position.x + dxUser, current.position.y + dyUser),
                ),
            ),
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
     * feeds its own ratio. The resulting scale is clamped to the placement scale band
     * (P2-1). Anchored at the pinch focus (the ink under the focus stays
     * fixed — same contract as the surface's own pinch zoom) when a focus on the
     * placement's page was recorded via [beginRescale]; otherwise the position is kept.
     * In both cases the ink bounds are clamped back inside the page's effective raw
     * CropBox (P2-1).
     * @throws IllegalStateException no active placement or no [beginRescale] call.
     */
    fun rescaleBy(factor: Float): SignaturePlacement {
        require(factor > 0f) { "rescale factor must be > 0, was $factor" }
        val current = requirePlacing()
        check(rescaleBegun) { "beginRescale was not called" }
        // FR-2 (place-edit): the geometry comes from the placement's OWN ink snapshot
        // (FR-3) — an edit-reseeded placement (via [resume]) carries its snapshot and
        // needs NO loaded saved signature (the live store never participates; it may
        // even be absent after a cold restore). A placement without a snapshot is
        // refused loudly (the FR-3 invariant).
        current.ink ?: error("active placement carries no ink snapshot — FR-3 invariant broken")
        // P2-1: the pinch cannot collapse the ink to invisible or blow it up — the
        // scale band defaults to a mirror of the surface's own zoom band.
        val newScale = (current.scale * factor).coerceIn(minPlacementScale, maxPlacementScale)
        val newPosition = rescaleFocus
            ?.let { SignatureGeometry.anchoredPosition(activeInk(), current, newScale, it) }
            ?: current.position
        return update(clampInsidePage(current.copy(position = newPosition, scale = newScale)))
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

    /**
     * Deletes a committed placement from the document state **by its list index**
     * (RV-S T8 P3-3, fixed in T8-R1): structurally identical placements are
     * indistinguishable by value — a value-based removal (`minusElement`) would drop
     * an arbitrary one of them — so the selection state owns the index (no contract
     * change). This is the stable delete path; [removeSignaturePlacement] remains for
     * structurally distinct placements only.
     * @throws IllegalArgumentException [index] out of range.
     */
    fun deleteCommittedAt(state: DocState, index: Int): DocState {
        require(index in state.signaturePlacements.indices) {
            "no committed placement at index $index (have ${state.signaturePlacements.size})"
        }
        return state.copy(
            signaturePlacements = state.signaturePlacements.filterIndexed { i, _ -> i != index },
        )
    }

    // ------------------------------------------------------------------ placed geometry (rendering / hit-test / T13 handles)

    /** The active placement's rendered ink bounds (hit-testing, handle layout). */
    fun placedBounds(): PdfRect {
        val placement = requirePlacing()
        return SignatureGeometry.placedBounds(activeInk(), placement)
    }

    // ------------------------------------------------------------------ internals

    private var rescaleBegun: Boolean = false
    private var rescaleFocus: PdfPoint? = null

    private fun requirePlacing(): SignaturePlacement =
        activePlacement ?: error("no placement is being placed (phase=$phase)")

    /**
     * The active placement's OWN ink snapshot (FR-3) — the geometry source for every
     * transform in the machine. Unreachable to be null (placements in [Phase.Placing]
     * are born in [insertAt], which stamps the snapshot), but checked loudly anyway:
     * a null-ink placement in the machine would mean the FR-3 invariant is broken.
     */
    private fun activeInk(): de.ii.pdfsigner.core.PlacementInk =
        requirePlacing().ink ?: error("active placement carries no ink snapshot — FR-3 invariant broken")

    /**
     * P2-1 / review P2-3: shifts the placement the minimal amount that keeps its
     * rendered ink bounds ([SignatureGeometry.placedBounds]) inside the touched page's
     * effective RAW CropBox ([PageGeometry.cropBox]) — all four edges (an ink larger
     * than the page clamps to the nearer violated pair, left/bottom priority). Both the
     * ink bounds and the clamp rect are RAW user space; this must NOT be switched to
     * visual bounds, and export remains raw. Clamping to the crop (not the MediaBox)
     * keeps manual drags out of the invisible cropped-out margin. Without page geometry
     * ([pageGeometry] then [pageMediaBox] fallback) the placement passes through
     * unchanged.
     */
    private fun clampInsidePage(placement: SignaturePlacement): SignaturePlacement {
        val rect = pageGeometry(placement.page)?.cropBox
            ?: pageMediaBox(placement.page)
            ?: return placement
        // FR-3: the clamp bounds derive from the placement's OWN ink snapshot — the
        // live saved signature never participates in a placement's geometry.
        val ink = placement.ink ?: return placement
        val bounds = SignatureGeometry.placedBounds(ink, placement)
        var dx = 0f
        var dy = 0f
        if (bounds.left < rect.left) dx = rect.left - bounds.left
        else if (bounds.right > rect.right) dx = rect.right - bounds.right
        if (bounds.bottom < rect.bottom) dy = rect.bottom - bounds.bottom
        else if (bounds.top > rect.top) dy = rect.top - bounds.top
        if (dx == 0f && dy == 0f) return placement
        return placement.copy(
            position = PdfPoint(placement.position.x + dx, placement.position.y + dy),
        )
    }

    companion object {
        /**
         * The placement scale band defaults (P2-1) mirror the surface's own zoom band
         * ([SurfaceTransform.MIN_SCALE]/[MAX_SCALE] — the surface is not modified);
         * the wiring may inject its own band via the constructor.
         */
        const val DEFAULT_MIN_PLACEMENT_SCALE: Float = SurfaceTransform.MIN_SCALE
        const val DEFAULT_MAX_PLACEMENT_SCALE: Float = SurfaceTransform.MAX_SCALE
    }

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
 *
 * **Ambiguity note (RV-S T8 P3-3):** with two structurally identical placements this
 * drops an arbitrary one — the stable delete for that case is the index-based
 * [SignaturePlacementController.deleteCommittedAt]; this value-based variant is only
 * for structurally distinct placements.
 */
fun removeSignaturePlacement(state: DocState, placement: SignaturePlacement): DocState =
    state.copy(
        signaturePlacements = state.signaturePlacements.minusElement(placement),
    )
