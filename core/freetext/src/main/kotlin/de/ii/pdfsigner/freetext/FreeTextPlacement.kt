package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.ResolutionStage

/**
 * ONE free-text item of the document, in the frozen contract shape **plus** the
 * evidence the export/session lanes need (duty D-F4-freetext):
 *
 * - [item] is the contract-shaped [FreeTextItem] (`page`, `text`, `fontSizePt`,
 *   `position`, `family`) that lands in [de.ii.pdfsigner.core.DocState.freeTexts] and is what
 *   the T9 exporter consumes (D-F5-export-flat / D-F5-export-form). Its
 *   `fontSizePt` is always the **effective** size: the user override when one is
 *   set ([userSizePt]), otherwise the resolved default ([defaultSizePt]); its
 *   `family` is the resolved typeface, identical to [family] (OW-55: the contract
 *   item now carries the face itself, so the export/session paths can see it).
 * - [family] is the resolved typeface (completes OW-5) — mirrored into
 *   [FreeTextItem.family] so the export lane no longer needs this wrapper to
 *   reproduce the resolved appearance (OW-55).
 * - [defaultStage]/[defaultEvidence]/[defaultSizePt] record which resolution stage
 *   served the default and from what input (evidence rule — never guessed silently).
 * - [userSizePt] is the explicit user size override ("user-adjustable" letter of
 *   D-F4-freetext); `null` = the default is in use. An override never rewrites the
 *   recorded default or its evidence.
 *
 * The position semantics follow the contract KDoc: [FreeTextItem.position] is the left
 * edge of the text on its first line's baseline — for tap-to-place the tapped
 * user-space point IS that anchor, verbatim (ONE documented placement rule; §F4
 * "tap a position, then type" — the user aims the anchor, not a bounding box).
 */
data class FreeTextPlacement(
    val item: FreeTextItem,
    val family: String?,
    val defaultSizePt: Float,
    val defaultStage: ResolutionStage,
    val defaultEvidence: String,
    val userSizePt: Float?,
) {
    init {
        require(defaultSizePt > 0f && !defaultSizePt.isNaN() && !defaultSizePt.isInfinite()) {
            "defaultSizePt must be a positive finite size, was $defaultSizePt"
        }
        require(userSizePt == null || (userSizePt > 0f && !userSizePt.isNaN() && !userSizePt.isInfinite())) {
            "userSizePt must be null or a positive finite size, was $userSizePt"
        }
    }

    /** The size the item renders with: the user override, else the resolved default. */
    val effectiveSizePt: Float get() = userSizePt ?: defaultSizePt

    /** True when an explicit user size is in use (recorded as such — evidence rule). */
    val hasUserOverride: Boolean get() = userSizePt != null

    companion object {
        /**
         * Re-derives the placement's contract item after a text/size/position edit — the
         * "re-render" of the engine model: same page, new content/size/position, family
         * preserved (the resolved face never changes on edits — OW-55).
         *
         * **OW-66 (fixed, item-first):** the family is taken from
         * `placement.item.family` — the frozen contract item is the authoritative face
         * the export/session lanes consume, so edits keep IT stable even for a
         * placement whose wrapper `family` diverged (only constructible via the public
         * ctor; every engine path sets both identically — see the OW-66 witness tests).
         */
        internal fun rebuildItem(
            placement: FreeTextPlacement,
            text: String = placement.item.text,
            sizePt: Float = placement.effectiveSizePt,
            position: PdfPoint = placement.item.position,
        ): FreeTextItem = FreeTextItem(
            page = placement.item.page,
            text = text,
            fontSizePt = sizePt,
            position = position,
            family = placement.item.family,
        )
    }
}
