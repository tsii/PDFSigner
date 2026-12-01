package de.ii.pdfsigner.core

/**
 * A signature placement's OWN ink snapshot (FR-3): the vector stroke set the
 * placement froze at **insertion time** — a deep, immutable copy of the saved
 * signature's ink as it was when the user tapped the page — plus its **natural
 * size** (the OW-1 capture-time ink bounding box, `naturalBounds`).
 *
 * **Why (FR-3, binding):** the store holds ONE saved signature and recapture
 * REPLACES it. A placement that renders from the live store would silently change
 * its ink after a recapture — altering a signature the user already placed. Each
 * placement therefore carries its own snapshot taken at insertion
 * ([SignaturePlacement.ink]); consumers (surface render, export, session restore)
 * read the placement's snapshot, never the live store. A recapture only affects
 * placements inserted afterwards.
 *
 * Structural twin of the app layer's `SavedSignature` (strokes + naturalBounds,
 * same invariants) — but it is core contract state: it persists with the
 * [SignaturePlacement] in the WIP session (PssCodec payload v3) and survives
 * cold restarts independent of the signature store.
 *
 * @param strokes the frozen vector ink set (PDF user space, velocity-modulated
 *        widths already baked into the points) — at least one stroke, every
 *        stroke at least two points.
 * @param naturalBounds the OW-1 natural size of [strokes] (the round-cap ink
 *        extent — see [inkBounds]); non-degenerate (positive width and height).
 */
data class PlacementInk(
    val strokes: List<InkStroke>,
    val naturalBounds: PdfRect,
) {
    init {
        require(strokes.isNotEmpty()) { "a placement ink snapshot needs at least one stroke" }
        require(strokes.all { it.points.size >= 2 }) {
            "every stroke of a placement ink snapshot needs at least two points"
        }
        require(naturalBounds.width > 0f && naturalBounds.height > 0f) {
            "degenerate natural bounds: $naturalBounds"
        }
    }

    /** Centre of [naturalBounds] — the point a placement's position anchors. */
    val naturalCenter: PdfPoint
        get() = PdfPoint(
            (naturalBounds.left + naturalBounds.right) / 2f,
            (naturalBounds.bottom + naturalBounds.top) / 2f,
        )

    companion object {
        /**
         * The OW-1 **natural size** of an ink set: the axis-aligned bounding box, in
         * PDF user space, over every stroke point expanded by half that point's own
         * stroke width (the round-cap ink extent of the vector geometry). Core-side
         * twin of the app layer's `SignatureGeometry.inkBounds` — the session codec
         * validates persisted natural bounds against it (a derived property, never a
         * free-form field — same discipline as the signature store's payload check).
         */
        fun inkBounds(strokes: List<InkStroke>): PdfRect {
            require(strokes.isNotEmpty()) { "no strokes — no natural size" }
            var minX = Float.MAX_VALUE
            var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE
            var maxY = -Float.MAX_VALUE
            for (stroke in strokes) {
                for (pt in stroke.points) {
                    val half = pt.width / 2f
                    if (pt.x - half < minX) minX = pt.x - half
                    if (pt.y - half < minY) minY = pt.y - half
                    if (pt.x + half > maxX) maxX = pt.x + half
                    if (pt.y + half > maxY) maxY = pt.y + half
                }
            }
            return PdfRect(left = minX, bottom = minY, top = maxY, right = maxX)
        }
    }
}
