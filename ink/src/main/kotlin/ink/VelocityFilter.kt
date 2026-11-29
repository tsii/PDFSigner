package ink

import kotlin.math.hypot

/**
 * Exponential-moving-average velocity filter.
 *
 * Feeds the raw per-sample speed (distance / elapsed time between consecutive
 * samples) through an EMA so the width modulation does not flicker on noisy
 * input. Zero time deltas (duplicate timestamps) hold the previous value.
 */
class VelocityFilter(private val alpha: Float) {

    private var started = false
    private var lastX = 0f
    private var lastY = 0f
    private var lastT = 0L
    private var smoothed = 0f

    /** Feed the next sample, returns the smoothed speed at it (px/s). */
    fun speedAt(x: Float, y: Float, tNanos: Long): Float {
        if (!started) {
            started = true
            lastX = x; lastY = y; lastT = tNanos
            // Touch-down: speed 0 -> widest line start, natural pen feel.
            return 0f
        }
        val dt = (tNanos - lastT) / 1_000_000_000.0
        if (dt <= 0.0) {
            // Duplicate timestamp (historical batch): keep previous speed.
            lastX = x; lastY = y
            return smoothed
        }
        val d = hypot((x - lastX).toDouble(), (y - lastY).toDouble())
        val raw = (d / dt).toFloat()
        smoothed = alpha * raw + (1f - alpha) * smoothed
        lastX = x; lastY = y; lastT = tNanos
        return smoothed
    }

    fun reset() {
        started = false
        smoothed = 0f
    }
}
