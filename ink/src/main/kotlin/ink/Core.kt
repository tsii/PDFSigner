package ink

/** One raw touch event sample. [t] is a monotonic timestamp in nanoseconds (any consistent clock). */
data class TouchSample(val x: Float, val y: Float, val t: Long)

/** A point on the smoothed stroke centreline with its interpolated half-independent width. */
data class StrokePoint(val x: Float, val y: Float, val width: Float)

/**
 * Tuning parameters for the ink pipeline. All geometric units are pixels, speeds are px/s.
 */
data class InkParameters(
    /** Base thickness chosen by the user (F3 "pen thickness"). Velocity modulation applies on top. */
    val baseThickness: Float = 8f,
    /** Pen colour chosen by the user (F3). ARGB int; carried through to the geometry unchanged. */
    val color: Int = 0xFF000000.toInt(),
    /** Width at very high speed, as a fraction of the base thickness (FR-6: 0.35 -> 0.22). */
    val minWidthRatio: Float = 0.22f,
    /** Width at zero speed, as a fraction of the base thickness (FR-6: 1.6 -> 1.90). */
    val maxWidthRatio: Float = 1.90f,
    /** Speed (px/s) at which the width is halfway between min and max. */
    val halfWidthSpeed: Float = 900f,
    /** EMA factor for the velocity filter (0 = fully smoothed/frozen, 1 = raw speed). FR-6: 0.35 -> 0.50 = LESS smoothing, faster width response. */
    val speedSmoothing: Float = 0.50f,
    /** FR-6 contrast exponent of the speed->width curve: ratio(v) = min + (max - min) / (1 + (v/halfWidthSpeed)^contrastExponent). 1.0 = classic hyperbolic curve; > 1 = larger thin-vs-thick contrast. */
    val contrastExponent: Float = 1f,
    /** Approximate spacing of centreline samples along each quadratic segment. */
    val curveStepPx: Float = 2.5f,
    /** Emit semicircular caps at both stroke ends instead of butt caps. */
    val roundCaps: Boolean = true,
    /** Number of arc segments per cap (and per half-disc for dots). */
    val capSegments: Int = 8,
) {
    init {
        require(baseThickness > 0f) { "baseThickness must be > 0" }
        require(minWidthRatio in 0.05f..maxWidthRatio) { "minWidthRatio out of range" }
        require(maxWidthRatio > 0f) { "maxWidthRatio must be > 0" }
        require(halfWidthSpeed > 0f) { "halfWidthSpeed must be > 0" }
        require(speedSmoothing in 0f..1f) { "speedSmoothing must be in [0,1]" }
        require(contrastExponent > 0f) { "contrastExponent must be > 0" }
        require(curveStepPx > 0f) { "curveStepPx must be > 0" }
        require(capSegments >= 2) { "capSegments must be >= 2" }
    }
}

/**
 * Variable-width stroke polygon geometry, ready for GPU/fill rendering.
 * [polygon] holds x,y pairs of a single implicitly-closed outline
 * (left edge forward, end cap, right edge backward, start cap).
 */
class StrokeGeometry(
    val polygon: FloatArray,
    val color: Int,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
) {
    val vertexCount: Int get() = polygon.size / 2
    val isEmpty: Boolean get() = polygon.isEmpty()
}
