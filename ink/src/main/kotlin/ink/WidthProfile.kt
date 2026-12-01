package ink

import kotlin.math.pow

/**
 * Speed -> width mapping. Strictly monotonically decreasing in speed:
 * faster = thinner, slower = wider (F3 / FR-6).
 *
 * ratio(v) = min + (max - min) / (1 + (v / halfWidthSpeed)^contrastExponent)
 *
 * - v = 0          -> maxRatio (slowest / stationary = widest)
 * - v -> infinity  -> minRatio (fastest = thinnest)
 * - v = halfWidthSpeed -> midpoint between min and max (any exponent)
 *
 * `contrastExponent` (FR-6) reshapes the curve without moving the endpoints or the
 * midpoint: exponent > 1 widens the slow band and steepens the falloff (larger
 * thin-vs-thick contrast), exponent < 1 flattens it. Default 1.0 = the classic
 * hyperbolic curve.
 */
class WidthProfile(private val p: InkParameters) {

    private val minW = p.baseThickness * p.minWidthRatio
    private val span = p.baseThickness * (p.maxWidthRatio - p.minWidthRatio)

    /** Width in pixels for the given smoothed speed (px/s). Never NaN, never negative. */
    fun widthAt(speedPxPerSec: Float): Float {
        val s = if (speedPxPerSec.isFinite() && speedPxPerSec > 0f) speedPxPerSec else 0f
        // s is finite and positive here, so pow stays finite (overflow -> +inf -> f = 0).
        val shape = (s / p.halfWidthSpeed).pow(p.contrastExponent)
        val f = 1f / (1f + shape)
        val w = minW + span * f
        return w.coerceAtLeast(0.05f)
    }
}
