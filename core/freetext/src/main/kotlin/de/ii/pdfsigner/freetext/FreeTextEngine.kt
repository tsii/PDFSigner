package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.PdfPoint

/**
 * The free-text engine (duty D-F4-freetext): tap-to-place, then type; default size
 * from the surrounding text; user-adjustable per item.
 *
 * **Single-transform discipline (OW-9):** the engine *consumes* the document
 * surface's seam — every placement enters as the (page, user-space point) hit the
 * surface's single transform produced (`SurfaceTransform.screenToUser`). The engine
 * performs no coordinate conversion of its own and never sees screen pixels; the
 * page index comes from the hit (the surface resolves it), never guessed.
 *
 * All operations are pure: they return a NEW [FreeTextPlacement]; nothing is mutated
 * in place. "Re-rendering on size change" is the rebuilt contract item
 * ([FreeTextPlacement.item] always carries the effective size — the surface lane
 * draws from it; T13 wires the final UI affordances and the real view invalidation).
 *
 * The minimal edit path this engine exposes (T13 wires the UI affordances on top):
 * [place] → [commitText] (type / edit text) → [resize]/[resetSize] (adjust size) →
 * [move] (drag — position only).
 */
class FreeTextEngine(private val defaults: FreeTextDefaults) {

    /**
     * Tap-to-place (§F4 "tap a position, then type"): creates an empty free-text
     * item at the hit position and resolves its default font from the surrounding
     * text NOW (the surroundings at placement time are the evidence; they are not
     * re-resolved on later edits, so an item never silently changes face).
     *
     * @param page 0-based page index from the surface hit.
     * @param position the tapped point in PDF user space — it IS the contract anchor
     *        (left edge of the first line's baseline), verbatim.
     * @return the new placement; its contract [de.ii.pdfsigner.core.FreeTextItem]
     *         carries the resolved `family` (OW-55) alongside the effective size.
     */
    fun place(page: Int, position: PdfPoint): FreeTextPlacement {
        require(page >= 0) { "page must be >= 0, was $page" }
        val resolution = defaults.resolveDefault(page, position)
        return FreeTextPlacement(
            item = de.ii.pdfsigner.core.FreeTextItem(
                page = page,
                text = "",
                fontSizePt = resolution.sizePt,
                position = position,
                family = resolution.family, // OW-55: the contract item carries the resolved face
            ),
            family = resolution.family,
            defaultSizePt = resolution.sizePt,
            defaultStage = resolution.stage,
            defaultEvidence = resolution.evidence,
            userSizePt = null,
        )
    }

    /**
     * Edits the item's text (type / re-type; multi-line via '\n' per the contract).
     * Size and position are untouched; a user size override, if set, stays in effect.
     */
    fun commitText(placement: FreeTextPlacement, text: String): FreeTextPlacement =
        placement.copy(item = FreeTextPlacement.rebuildItem(placement, text = text))

    /**
     * The explicit user size adjustment (§F4 "the user can adjust the font size
     * explicitly for each free-text item"): sets the override, re-renders the
     * contract item at the new effective size and records the override as such —
     * the resolved default and its evidence are preserved unchanged.
     */
    fun resize(placement: FreeTextPlacement, sizePt: Float): FreeTextPlacement {
        require(sizePt > 0f && !sizePt.isNaN() && !sizePt.isInfinite()) {
            "sizePt must be a positive finite size, was $sizePt"
        }
        return placement.copy(
            item = FreeTextPlacement.rebuildItem(placement, sizePt = sizePt),
            userSizePt = sizePt,
        )
    }

    /**
     * Drops the user override and re-renders at the recorded default (which was
     * frozen at placement time — no re-resolution, so the item keeps its face).
     */
    fun resetSize(placement: FreeTextPlacement): FreeTextPlacement =
        placement.copy(
            item = FreeTextPlacement.rebuildItem(placement, sizePt = placement.defaultSizePt),
            userSizePt = null,
        )

    /**
     * **Move (S06 drag seam, deputy ruling — position-only):** relocates the item to
     * [newPosition] and changes NOTHING else.
     *
     * The default evidence model is placement-time by design: the surrounding text
     * at the ORIGINAL tap is what the user saw when the item got its face, so the
     * placement-time resolution (default size, family, stage, verbatim evidence) and
     * any explicit user size override are carried over VERBATIM — there is NO
     * re-resolution and NO re-anchoring, even when the move crosses text-run
     * boundaries (approximating a move as place()+commitText()+resize() would re-resolve
     * the default and silently change the item's face mid-drag — rejected by the deputy
     * ruling). Pure like every engine operation: returns a NEW [FreeTextPlacement].
     *
     * **Move invariant:** the moved placement's [FreeTextPlacement.item] carries
     * [newPosition] verbatim (same single-transform discipline as [place]: the caller
     * hands in the surface's user-space hit; the engine converts nothing), text,
     * effective size and family unchanged; the placement wrapper itself has no
     * position member of its own — item-first pairing, so the placement and its item
     * cannot disagree.
     *
     * @param newPosition the target anchor in PDF user space (the contract's
     *        left-edge/first-baseline point), verbatim.
     */
    fun move(placement: FreeTextPlacement, newPosition: PdfPoint): FreeTextPlacement {
        require(newPosition.x.isFinite() && newPosition.y.isFinite()) {
            "newPosition must be finite, was $newPosition"
        }
        return placement.copy(
            item = FreeTextPlacement.rebuildItem(placement, position = newPosition),
        )
    }
}
