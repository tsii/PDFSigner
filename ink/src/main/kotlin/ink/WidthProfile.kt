package ink

/**
 * Speed -> width mapping. Strictly monotonically decreasing in speed:
 * faster = thinner, slower = wider (F3).
 *
 * ratio(v) = min + (max - min) / (1 + v / halfWidthSpeed)
 *
 * - v = 0          -> maxRatio (slowest / stationary = widest)
 * - v -> infinity  -> minRatio (fastest = thinnest)
 * - v = halfWidthSpeed -> midpoint between min and max
 */
class WidthProfile(private val p: InkParameters) {

    private val minW = p.baseThickness * p.minWidthRatio
    private val span = p.baseThickness * (p.maxWidthRatio - p.minWidthRatio)

    /** Width in pixels for the given smoothed speed (px/s). Never NaN, never negative. */
    fun widthAt(speedPxPerSec: Float): Float {
        val s = if (speedPxPerSec.isFinite() && speedPxPerSec > 0f) speedPxPerSec else 0f
        val f = 1f / (1f + s / p.halfWidthSpeed)
        val w = minW + span * f
        return w.coerceAtLeast(0.05f)
    }
}
