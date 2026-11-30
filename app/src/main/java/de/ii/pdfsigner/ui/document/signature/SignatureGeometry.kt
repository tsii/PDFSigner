package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import kotlin.math.cos
import kotlin.math.sin

/**
 * Pure placement math for the saved signature (D-F3-store; OW-1 natural-size pin).
 * No Android types — fully JVM-unit-testable, exactly like the surface's
 * [de.ii.pdfsigner.ui.document.surface.SurfaceTransform] math.
 *
 * **Model:** a placement renders the stored strokes transformed about the natural
 * centre `c0` ([SavedSignature.naturalCenter]) onto the placement position `p`
 * ([SignaturePlacement.position]):
 *
 * `rendered = p + scale · R(rotation) · (strokePoint − c0)`
 *
 * where `R(θ)` is the **clockwise** rotation (as seen on the page, y-up) by
 * [SignaturePlacement.rotationDegrees]. Stroke widths and base widths scale by
 * `scale`; rotation never distorts them (uniform scale only).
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
     * Maps one stroke point of [signature] into the user space of [placement]'s page
     * (the placement render transform above). Stroke widths are scaled uniformly.
     */
    fun mapPoint(point: StrokePoint, signature: SavedSignature, placement: SignaturePlacement): StrokePoint {
        val c0 = signature.naturalCenter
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

    /**
     * The ink bounding box of [signature] **as rendered by [placement]**: the natural
     * bounds' four corners pushed through the placement transform, axis-aligned bbox.
     * (Hit-testing and T13's visual handle layout consume this.)
     */
    fun placedBounds(signature: SavedSignature, placement: SignaturePlacement): PdfRect {
        val c0 = signature.naturalCenter
        val corners = listOf(
            PdfPoint(signature.naturalBounds.left, signature.naturalBounds.bottom),
            PdfPoint(signature.naturalBounds.right, signature.naturalBounds.bottom),
            PdfPoint(signature.naturalBounds.right, signature.naturalBounds.top),
            PdfPoint(signature.naturalBounds.left, signature.naturalBounds.top),
        )
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (corner in corners) {
            val mapped = mapPoint(
                StrokePoint(corner.x, corner.y, 0f),
                signature,
                placement,
            )
            if (mapped.x < minX) minX = mapped.x
            if (mapped.y < minY) minY = mapped.y
            if (mapped.x > maxX) maxX = mapped.x
            if (mapped.y > maxY) maxY = mapped.y
        }
        return PdfRect(left = minX, bottom = minY, top = maxY, right = maxX)
    }

    /**
     * **Export-readiness (T9 hand-over):** the stored vector ink set as rendered by
     * [placement], as contract [InkStroke]s in the **target page's user space** —
     * page re-stamped to [SignaturePlacement.page], points transformed about the
     * natural centre, widths and base widths scaled by [SignaturePlacement.scale],
     * colour unchanged. T9 embeds exactly this shape as a raw-COS ink annotation with
     * a hand-built /AP; the placement's position/scale/rotation are already baked in,
     * so no signature-store knowledge leaks into the export lane.
     */
    fun placedStrokes(signature: SavedSignature, placement: SignaturePlacement): List<InkStroke> =
        signature.strokes.map { stroke ->
            InkStroke(
                page = placement.page,
                points = stroke.points.map { mapPoint(it, signature, placement) },
                colorArgb = stroke.colorArgb,
                baseWidth = stroke.baseWidth * placement.scale,
            )
        }

    /**
     * The new placement **position** that keeps the ink point under [focus] fixed
     * while the scale changes from [placement]'s to [newScale] (pinch/handle anchor —
     * the same contract as the surface's own `zoomAt`): `p_f = c0 + R(θ)⁻¹(focus −
     * position)/scale`, then `position' = focus − newScale · R(θ)(p_f − c0)`.
     * With no rotation this collapses to `focus − (newScale/scale)·(focus − position)`.
     */
    fun anchoredPosition(
        signature: SavedSignature,
        placement: SignaturePlacement,
        newScale: Float,
        focus: PdfPoint,
    ): PdfPoint {
        val c0 = signature.naturalCenter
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
}
