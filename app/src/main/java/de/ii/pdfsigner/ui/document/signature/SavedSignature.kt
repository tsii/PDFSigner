package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect

/**
 * THE single saved signature (D-F3-store): the vector [InkStroke] set committed by the
 * capture sheet on the ink path, plus its **natural size** — the OW-1 pin.
 *
 * **Natural size (OW-1, binding — mirrored in the `SignaturePlacement.scale` contract
 * KDoc):** the natural size of the saved signature is its own ink bounding box in PDF
 * user space **at capture time**: [naturalBounds], the axis-aligned bounding box over
 * every stroke point expanded by half that point's own stroke width (the round-cap ink
 * extent — see [SignatureGeometry.inkBounds]). The captured geometry IS the natural
 * size: no capture-time device density, surface zoom or capture-sheet size
 * participates. A placement with `scale = 1.0` renders these strokes at exactly their
 * capture-time size, centred on the placement position.
 *
 * Storage (via [SignatureStore]): the vector stroke set + natural size only — **no
 * bitmaps** — in a versioned, session-schema-compliant payload. The store holds at most
 * one signature (D-F3-store: "save one signature"); saving again replaces it.
 *
 * The strokes keep the `page` they were captured on (provenance); placements ignore it —
 * a saved signature is insertable on any page of any later document, and
 * [SignatureGeometry.placedStrokes] re-stamps the page onto the placement's page.
 *
 * @param strokes the captured vector ink set, exactly as the ink path committed it
 *        (PDF user space, velocity-modulated widths already baked into the points).
 * @param naturalBounds the capture-time ink bounding box (OW-1 natural size).
 */
data class SavedSignature(
    val strokes: List<InkStroke>,
    val naturalBounds: PdfRect,
) {
    init {
        require(strokes.isNotEmpty()) { "a saved signature needs at least one stroke" }
        require(strokes.all { it.points.size >= 2 }) {
            "every stroke of a saved signature needs at least two points"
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
         * Captures a saved signature from the strokes the ink path committed
         * (D-F3-store capture → store): the strokes' geometry is taken **exactly as
         * committed** — the natural size is derived from it (OW-1), never from the
         * capture sheet's screen state. Saving is a separate step ([SignatureStore.save]).
         */
        fun capture(strokes: List<InkStroke>): SavedSignature =
            SavedSignature(
                strokes = strokes.toList(),
                naturalBounds = SignatureGeometry.inkBounds(strokes),
            )
    }
}
