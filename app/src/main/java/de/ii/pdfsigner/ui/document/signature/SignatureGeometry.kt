package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.PlacementInk
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure placement math for the placed signature ink (D-F3-store; OW-1 natural-size pin;
 * FR-3 per-placement snapshots). No Android types — fully JVM-unit-testable, exactly
 * like the surface's [de.ii.pdfsigner.ui.document.surface.SurfaceTransform] math.
 *
 * **Model:** a placement renders its OWN ink snapshot ([SignaturePlacement.ink],
 * stamped at insertion — FR-3) transformed about the snapshot's natural centre `c0`
 * ([PlacementInk.naturalCenter]) onto the placement position `p`
 * ([SignaturePlacement.position]):
 *
 * `rendered = p + scale · R(rotation) · (strokePoint − c0)`
 *
 * where `R(θ)` is the **clockwise** rotation (as seen on the page, y-up) by
 * [SignaturePlacement.rotationDegrees]. Stroke widths and base widths scale by
 * `scale`; rotation never distorts them (uniform scale only).
 *
 * The [SavedSignature]-based overloads remain as backward-compatible bridges (they
 * wrap the signature as a [PlacementInk]); the placement-snapshot overloads are the
 * FR-3 path every production call site must use.
 */
object SignatureGeometry {

    /**
     * The OW-1 **natural size** of an ink set: the axis-aligned bounding box, in PDF
     * user space, over every stroke point expanded by half that point's own stroke
     * width — the round-cap ink extent of the vector geometry. This is the reference
     * `SignaturePlacement.scale = 1.0` renders at capture size.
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

    /**
     * FR-17 (client order 2026-12-04): the placement ANCHOR
     * ([SignaturePlacement.position] — the ink's natural centre, the very point a
     * tapped placement receives from the hit) for "Place on page" WITHOUT a page tap:
     * the signature appears **centred in the bottom third of the page** —
     *  - `x` = the page's horizontal middle (`left + width / 2`),
     *  - `y` = the middle of the bottom-third band (`bottom + height / 6`; the band
     *    spans `bottom .. bottom + height / 3`).
     *
     * Everything is in the page's own PDF user space, read off its MediaBox
     * ([mediaBox], y-up): a non-zero MediaBox origin is honoured, and the viewport
     * (scroll/zoom) plays no part — the point is page-relative, as the requirement is.
     * Kept as the exact direct formula (not a visual-space round trip) so identity
     * geometry stays bit-identical to the pre-geometry behaviour.
     *
     * **Compatibility-only raw overload (review P3-1):** this formula ignores CropBox
     * and `/Rotate`. New production code must use [autoPlacementPoint] with the page's
     * [PageGeometry]; passing a raw MediaBox for a rotated/cropped page silently
     * reproduces the pre-fix (wrong-visual-position) anchor.
     */
    @Deprecated(
        message = "Raw MediaBox overload is identity-only. Use autoPlacementPoint(PageGeometry) " +
            "for rotated/cropped pages.",
        level = DeprecationLevel.WARNING,
    )
    fun autoPlacementPoint(mediaBox: PdfRect): PdfPoint =
        PdfPoint(
            x = mediaBox.left + mediaBox.width / 2f,
            y = mediaBox.bottom + mediaBox.height / 6f,
        )

    /**
     * FR-17 auto-placement for rotated/cropped pages: the anchor is defined in the
     * VISIBLE page's top-left/y-down space (horizontal centre, middle of the bottom
     * third = `visualHeight * 5/6`) and converted back to RAW user space through the
     * shared [PageGeometry]. The returned raw point is what a tap at that visual
     * location would produce, so placement/ink/export stay in raw coordinates.
     */
    fun autoPlacementPoint(geometry: PageGeometry): PdfPoint {
        // Identity geometry keeps the exact pre-fix direct formula (bit-identical
        // sessions/tests); rotated or cropped pages use the visual round trip.
        if (geometry.rotation == 0 && geometry.cropBox == geometry.mediaBox) {
            return autoPlacementPoint(geometry.mediaBox)
        }
        val visualAnchor = PdfPoint(
            x = geometry.visualWidth / 2f,
            y = geometry.visualHeight * 5f / 6f,
        )
        return geometry.visualToUser(visualAnchor)
    }

    /**
     * Maps one stroke point of the placement's OWN ink snapshot ([placement.ink])
     * into the user space of [placement]'s page (the placement render transform
     * above). Stroke widths are scaled uniformly. FR-3: the snapshot's geometry is
     * the ONLY input — the live saved signature never participates.
     * @throws IllegalStateException the placement carries no ink snapshot (legacy).
     */
    fun mapPoint(point: StrokePoint, ink: PlacementInk, placement: SignaturePlacement): StrokePoint {
        val c0 = ink.naturalCenter
        val dx = point.x - c0.x
        val dy = point.y - c0.y
        val rad = Math.toRadians(placement.rotationDegrees.toDouble())
        val cos = cos(rad).toFloat()
        val sin = sin(rad).toFloat()
        // Clockwise (y-up): x' = cos·dx + sin·dy; y' = −sin·dx + cos·dy
        val rx = cos * dx + sin * dy
        val ry = -sin * dx + cos * dy
        return StrokePoint(
            x = placement.position.x + placement.scale * rx,
            y = placement.position.y + placement.scale * ry,
            width = point.width * placement.scale,
        )
    }

    /** Backward-compatible bridge (pre-FR-3 shape): the signature's ink as a snapshot. */
    fun mapPoint(point: StrokePoint, signature: SavedSignature, placement: SignaturePlacement): StrokePoint =
        mapPoint(point, signature.asPlacementInk(), placement)

    /**
     * The ink bounding box of the placement's OWN ink snapshot **as rendered by
     * [placement]**: the snapshot's natural bounds' four corners pushed through the
     * placement transform, axis-aligned bbox. (Hit-testing and T13's visual handle
     * layout consume this.)
     * @throws IllegalStateException the placement carries no ink snapshot (legacy).
     */
    fun placedBounds(ink: PlacementInk, placement: SignaturePlacement): PdfRect {
        val c0 = ink.naturalCenter
        val corners = listOf(
            PdfPoint(ink.naturalBounds.left, ink.naturalBounds.bottom),
            PdfPoint(ink.naturalBounds.right, ink.naturalBounds.bottom),
            PdfPoint(ink.naturalBounds.right, ink.naturalBounds.top),
            PdfPoint(ink.naturalBounds.left, ink.naturalBounds.top),
        )
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (corner in corners) {
            val mapped = mapPoint(
                StrokePoint(corner.x, corner.y, 0f),
                ink,
                placement,
            )
            if (mapped.x < minX) minX = mapped.x
            if (mapped.y < minY) minY = mapped.y
            if (mapped.x > maxX) maxX = mapped.x
            if (mapped.y > maxY) maxY = mapped.y
        }
        return PdfRect(left = minX, bottom = minY, top = maxY, right = maxX)
    }

    /** Backward-compatible bridge (pre-FR-3 shape): the signature's ink as a snapshot. */
    fun placedBounds(signature: SavedSignature, placement: SignaturePlacement): PdfRect =
        placedBounds(signature.asPlacementInk(), placement)

    /**
     * **Export-readiness (T9 hand-over; FR-3):** the placement's OWN vector ink
     * snapshot as rendered by [placement], as contract [InkStroke]s in the **target
     * page's user space** — page re-stamped to [SignaturePlacement.page], points
     * transformed about the snapshot's natural centre, widths and base widths scaled
     * by [SignaturePlacement.scale], colour unchanged. T9 embeds exactly this shape
     * as a raw-COS ink annotation with a hand-built /AP; the placement's
     * position/scale/rotation are already baked in, so no signature-store knowledge
     * leaks into the export lane — and a recapture can never reach an already placed
     * signature (FR-3).
     */
    fun placedStrokes(ink: PlacementInk, placement: SignaturePlacement): List<InkStroke> =
        ink.strokes.map { stroke ->
            InkStroke(
                page = placement.page,
                points = stroke.points.map { mapPoint(it, ink, placement) },
                colorArgb = stroke.colorArgb,
                baseWidth = stroke.baseWidth * placement.scale,
            )
        }

    /** Backward-compatible bridge (pre-FR-3 shape): the signature's ink as a snapshot. */
    fun placedStrokes(signature: SavedSignature, placement: SignaturePlacement): List<InkStroke> =
        placedStrokes(signature.asPlacementInk(), placement)

    /**
     * The new placement **position** that keeps the ink point under [focus] fixed
     * while the scale changes from [placement]'s to [newScale] (pinch/handle anchor —
     * the same contract as the surface's own `zoomAt`): `p_f = c0 + R(θ)⁻¹(focus −
     * position)/scale`, then `position' = focus − newScale · R(θ)(p_f − c0)`.
     * With no rotation this collapses to `focus − (newScale/scale)·(focus − position)`.
     * FR-3: anchored on the placement's OWN ink snapshot.
     */
    fun anchoredPosition(
        ink: PlacementInk,
        placement: SignaturePlacement,
        newScale: Float,
        focus: PdfPoint,
    ): PdfPoint {
        val c0 = ink.naturalCenter
        val rad = Math.toRadians(placement.rotationDegrees.toDouble())
        val cos = cos(rad).toFloat()
        val sin = sin(rad).toFloat()
        // Inverse (counter-clockwise) rotation of the focus offset, un-scaled.
        val fx = focus.x - placement.position.x
        val fy = focus.y - placement.position.y
        val invX = cos * fx - sin * fy
        val invY = sin * fx + cos * fy
        val pfX = c0.x + invX / placement.scale
        val pfY = c0.y + invY / placement.scale
        // Forward-transform pf at the new scale: rotation, then scale, then translate.
        val ddx = pfX - c0.x
        val ddy = pfY - c0.y
        val rx = cos * ddx + sin * ddy
        val ry = -sin * ddx + cos * ddy
        return PdfPoint(
            x = focus.x - newScale * rx,
            y = focus.y - newScale * ry,
        )
    }

    /** Backward-compatible bridge (pre-FR-3 shape): the signature's ink as a snapshot. */
    fun anchoredPosition(
        signature: SavedSignature,
        placement: SignaturePlacement,
        newScale: Float,
        focus: PdfPoint,
    ): PdfPoint = anchoredPosition(signature.asPlacementInk(), placement, newScale, focus)
}

/**
 * FR-3 bridge: the saved signature's ink as a placement snapshot — used by the
 * backward-compatible [SignatureGeometry] overloads and by the restore path that
 * snapshots LEGACY placements once. The stroke list is copied (immutable ink).
 */
fun SavedSignature.asPlacementInk(): PlacementInk =
    PlacementInk(
        strokes = strokes.toList(),
        naturalBounds = naturalBounds,
    )
