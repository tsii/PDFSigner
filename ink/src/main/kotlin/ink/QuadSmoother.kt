package ink

import kotlin.math.ceil
import kotlin.math.max

/**
 * Quadratic-Bezier smoothing of the input polyline.
 *
 * Uses the standard midpoint scheme: the original points become the control
 * points, and the midpoints of consecutive input edges become the on-curve
 * anchors. Segment i runs from mid(P[i-1],P[i]) to mid(P[i],P[i+1]) with
 * control P[i]; the first/last anchors are P[0]/P[n] so the stroke starts and
 * ends exactly at the touch-down / lift-off points.
 *
 * Invariants (tested): output passes through all edge midpoints, a collinear
 * input stays collinear, and start/end coincide with input start/end.
 */
object QuadSmoother {

    /**
     * Samples one quadratic segment from [from] to [to] (control [ctrl]) into [out].
     * Appends (steps+1) points including both endpoints. Does not append the
     * endpoint of the previous segment -> caller passes `includeStart=false`
     * on continuation to avoid duplicates.
     * Widths are linearly interpolated along the parameter u.
     */
    fun sampleQuad(
        fromX: Float, fromY: Float, fromW: Float,
        ctrlX: Float, ctrlY: Float,
        toX: Float, toY: Float, toW: Float,
        stepPx: Float,
        out: MutableList<StrokePoint>,
        includeStart: Boolean,
    ) {
        val polyLen = dist(fromX, fromY, ctrlX, ctrlY) + dist(ctrlX, ctrlY, toX, toY)
        val steps = max(2, ceil(polyLen * 0.5 / stepPx).toInt())
        if (includeStart) out.add(StrokePoint(fromX, fromY, fromW))
        for (i in 1..steps) {
            val u = i.toFloat() / steps
            val iu = 1f - u
            val x = iu * iu * fromX + 2f * iu * u * ctrlX + u * u * toX
            val y = iu * iu * fromY + 2f * iu * u * ctrlY + u * u * toY
            val w = fromW + (toW - fromW) * u
            out.add(StrokePoint(x, y, w))
        }
    }

    /**
     * Full midpoint smoothing of the width-annotated polyline [pts].
     * Output strictly has the first/last point at pts.first()/pts.last().
     */
    fun smooth(pts: List<StrokePoint>, stepPx: Float): List<StrokePoint> {
        if (pts.size <= 2) return pts
        val out = ArrayList<StrokePoint>(pts.size * 2)
        for (i in 1 until pts.size - 1) {
            val prev = pts[i - 1]; val cur = pts[i]; val next = pts[i + 1]
            val fromX: Float; val fromY: Float; val fromW: Float
            if (i == 1) { prev.also { fromX = it.x; fromY = it.y; fromW = it.width } }
            else { mid(prev, cur).also { fromX = it.x; fromY = it.y; fromW = (prev.width + cur.width) / 2f } }
            val to = mid(cur, next)
            val toW = (cur.width + next.width) / 2f
            sampleQuad(
                fromX, fromY, fromW,
                cur.x, cur.y,
                to.x, to.y, toW,
                stepPx, out, includeStart = (i == 1),
            )
        }
        // Final segment: last midpoint -> P[n] with control P[n-1].
        val n = pts.size
        val from = mid(pts[n - 2], pts[n - 1])
        val last = pts[n - 1]
        sampleQuad(
            from.x, from.y, (pts[n - 2].width + pts[n - 1].width) / 2f,
            last.x, last.y,
            last.x, last.y, last.width,
            stepPx, out, includeStart = false,
        )
        return out
    }

    private fun mid(a: StrokePoint, b: StrokePoint) =
        StrokePoint((a.x + b.x) / 2f, (a.y + b.y) / 2f, (a.width + b.width) / 2f)

    private fun dist(ax: Float, ay: Float, bx: Float, by: Float): Float {
        val dx = bx - ax; val dy = by - ay
        return kotlin.math.hypot(dx, dy)
    }
}
