package ink

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The complete ink pipeline:
 * touch samples (incl. historical batches) -> sanitizing -> velocity filter
 * -> per-point width -> quadratic-Bezier smoothing -> variable-width polygon.
 *
 * Pure JVM, no Android dependency.
 */
object StrokeBuilder {

    /** Build a full stroke from an unordered batch of samples. */
    fun build(samples: List<TouchSample>, p: InkParameters): StrokeGeometry {
        val centre = centreline(samples, p)
        if (centre.isEmpty()) return emptyGeometry(p)
        if (centre.size == 1) return dotGeometry(centre[0].x, centre[0].y, centre[0].width, p)
        return stripGeometry(centre, p)
    }

    /**
     * The same pipeline [build] renders, exposed as its intermediate product: the
     * sanitized -> velocity-filtered -> width-mapped -> quadratic-Bézier-smoothed
     * **centreline with per-point widths** (view-space px). Additive accessor (T4b):
     * the document surface commits contract-shaped stroke data (per-point width) from
     * this and must not re-derive velocities or parse [StrokeGeometry].
     *
     * Stationary press -> single point carrying the zero-speed width;
     * empty input -> empty list. Behaviour-identical to [build].
     */
    fun centreline(samples: List<TouchSample>, p: InkParameters): List<StrokePoint> {
        val clean = sanitize(samples)
        if (clean.isEmpty()) return emptyList()

        val filter = VelocityFilter(p.speedSmoothing)
        val profile = WidthProfile(p)

        val centres = ArrayList<StrokePoint>(clean.size)
        for (s in clean) {
            val speed = filter.speedAt(s.x, s.y, s.t)
            centres.add(StrokePoint(s.x, s.y, profile.widthAt(speed)))
        }

        // Stationary press (tap): single point with the zero-speed width.
        if (!hasMovement(clean)) return listOf(centres[0])

        return QuadSmoother.smooth(centres, p.curveStepPx)
    }

    /** Sort by time, drop non-finite coordinates, drop duplicate timestamps. */
    private fun sanitize(samples: List<TouchSample>): List<TouchSample> {
        val list = ArrayList<TouchSample>(samples.size)
        for (s in samples) {
            if (!s.x.isFinite() || !s.y.isFinite()) continue
            list.add(s)
        }
        list.sortBy { it.t }
        val dedup = ArrayList<TouchSample>(list.size)
        for (s in list) {
            if (dedup.isEmpty() || s.t != dedup.last().t) dedup.add(s)
        }
        return dedup
    }

    private fun hasMovement(pts: List<TouchSample>): Boolean {
        if (pts.size == 1) return false
        val first = pts[0]
        var prevX = first.x; var prevY = first.y
        for (i in 1 until pts.size) {
            val s = pts[i]
            if (s.x != prevX || s.y != prevY) return true
            prevX = s.x; prevY = s.y
        }
        return false
    }

    /**
     * Assemble the closed outline: left offsets forward, right offsets backward,
     * with round caps bridging the two edges at each end.
     */
    private fun stripGeometry(centre: List<StrokePoint>, p: InkParameters): StrokeGeometry {
        val n = centre.size
        val leftX = FloatArray(n); val leftY = FloatArray(n)
        val rightX = FloatArray(n); val rightY = FloatArray(n)

        var lastNx = 1f; var lastNy = 0f
        for (i in 0 until n) {
            val c = centre[i]
            val a = centre[maxOf(0, i - 1)]
            val b = centre[minOf(n - 1, i + 1)]
            var tx = b.x - a.x; var ty = b.y - a.y
            val len = kotlin.math.hypot(tx, ty)
            var nx: Float; var ny: Float
            if (len < 1e-6f) {
                nx = lastNx; ny = lastNy // zero-length segment: keep previous normal
            } else {
                nx = -ty / len; ny = tx / len
                lastNx = nx; lastNy = ny
            }
            val h = c.width / 2f
            leftX[i] = c.x + nx * h; leftY[i] = c.y + ny * h
            rightX[i] = c.x - nx * h; rightY[i] = c.y - ny * h
        }

        val out = ArrayList<Float>(n * 4 + p.capSegments * 4 + 8)
        for (i in 0 until n) { out.add(leftX[i]); out.add(leftY[i]) }
        // Tail cap: arc around the end, bulging along the outward tangent.
        val tailOutX = centre[n - 1].x - centre[n - 2].x
        val tailOutY = centre[n - 1].y - centre[n - 2].y
        addCap(centre[n - 1], leftX[n - 1], leftY[n - 1], rightX[n - 1], rightY[n - 1], tailOutX, tailOutY, p, out)
        for (i in n - 1 downTo 0) { out.add(rightX[i]); out.add(rightY[i]) }
        // Head cap: arc around the start, bulging against the stroke direction.
        addCap(centre[0], rightX[0], rightY[0], leftX[0], leftY[0], -tailHeadX(centre), -tailHeadY(centre), p, out)

        val arr = out.toFloatArray()
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (i in arr.indices step 2) {
            if (arr[i] < minX) minX = arr[i]
            if (arr[i] > maxX) maxX = arr[i]
            if (arr[i + 1] < minY) minY = arr[i + 1]
            if (arr[i + 1] > maxY) maxY = arr[i + 1]
        }
        return StrokeGeometry(arr, p.color, minX, minY, maxX, maxY)
    }

    private fun tailHeadX(c: List<StrokePoint>): Float {
        val i = firstDistinctNeighbour(c) ?: return 1f
        return c[i].x - c[0].x
    }

    private fun tailHeadY(c: List<StrokePoint>): Float {
        val i = firstDistinctNeighbour(c) ?: return 0f
        return c[i].y - c[0].y
    }

    /** First index whose point differs from point 0, or null if the polyline is degenerate. */
    private fun firstDistinctNeighbour(c: List<StrokePoint>): Int? {
        for (i in 1 until c.size) if (c[i].x != c[0].x || c[i].y != c[0].y) return i
        return null
    }

    /**
     * Semicircular cap arc from (fromX,fromY) to (toX,toY) around centre [c],
     * bulging towards the outward direction (outX,outY).
     */
    private fun addCap(
        c: StrokePoint,
        fromX: Float, fromY: Float,
        toX: Float, toY: Float,
        outX: Float, outY: Float,
        p: InkParameters,
        out: MutableList<Float>,
    ) {
        val r = c.width / 2f
        val a0 = kotlin.math.atan2(fromY - c.y, fromX - c.x)
        val aOut = kotlin.math.atan2(outY, outX)
        val delta = wrapPi(aOut - a0)
        val sweep = 2f * delta
        val segs = if (p.roundCaps) p.capSegments else 0
        for (i in 1..segs) {
            val a = a0 + sweep * i / segs
            out.add(c.x + r * cos(a))
            out.add(c.y + r * sin(a))
        }
        if (!p.roundCaps) {
            // Butt cap: jump straight across the stroke end.
            out.add(toX); out.add(toY)
        }
    }

    private fun wrapPi(a: Float): Float {
        var x = a
        while (x > PI) x -= 2f * PI.toFloat()
        while (x < -PI) x += 2f * PI.toFloat()
        return x
    }

    private fun dotGeometry(x: Float, y: Float, w: Float, p: InkParameters): StrokeGeometry {
        val r = w / 2f
        val segs = maxOf(8, p.capSegments * 2)
        val arr = FloatArray(segs * 2)
        for (i in 0 until segs) {
            val a = 2.0 * PI * i / segs
            arr[i * 2] = x + (r * cos(a)).toFloat()
            arr[i * 2 + 1] = y + (r * sin(a)).toFloat()
        }
        return StrokeGeometry(arr, p.color, x - r, y - r, x + r, y + r)
    }

    private fun emptyGeometry(p: InkParameters) =
        StrokeGeometry(FloatArray(0), p.color, 0f, 0f, 0f, 0f)
}
