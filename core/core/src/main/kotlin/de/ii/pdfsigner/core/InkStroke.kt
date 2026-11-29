package de.ii.pdfsigner.core

/**
 * One captured point of a freehand ink stroke, in **PDF user-space coordinates**
 * (see [PdfPoint]).
 *
 * [width] is the **velocity-modulated stroke width** at this point, already derived from
 * the finger speed (faster = thinner, slower = wider) by the ink lane's stroke math
 * (historical samples → quadratic-Bézier → width curve, D-F3-pen). The session/export
 * lanes persist and replay this final width; they never redo the velocity derivation.
 */
data class StrokePoint(
    val x: Float,
    val y: Float,
    /** Velocity-derived width at this point, in user-space units (1/72"). */
    val width: Float,
)

/**
 * A completed freehand pen stroke (D-F3-pen, D-F3-styles).
 *
 * Captured with a finger on the display via the document surface; stroke width follows
 * speed (velocity-sensitive, D-F3-pen). User-selectable **pen colour** ([colorArgb]) and
 * **base thickness** ([baseWidth]) modulate the velocity curve (D-F3-styles).
 */
data class InkStroke(
    /** 0-based page the stroke was drawn on. */
    val page: Int,
    /** Ordered stroke points; at least two for a visible stroke. */
    val points: List<StrokePoint>,
    /** Pen colour, packed ARGB in an Int (opaque alpha expected: A=255). */
    val colorArgb: Int,
    /**
     * User-chosen **base thickness** (D-F3-styles) in user-space units (1/72");
     * the velocity modulation applied on top is baked into [StrokePoint.width].
     */
    val baseWidth: Float,
)
