// T2R test shim — NOT production code. Minimal android.graphics.Path for the JVM
// battery and the isolated AWT-block smoke: the port's PDRectangle.transform(Matrix)
// returns one (polygon of the transformed rect corners), and flatten reads its bounds.
//
// Faithful for everything the engine path does with it: polygonal segments (moveTo/
// lineTo/quadTo/cubicTo/close) plus computeBounds(RectF, true) — control points included,
// which is exact for lines and conservative for curves (flatten only transforms
// rectangles, i.e. exact).
package android.graphics

class Path() {

    /** Copy constructor — the port's PDGraphicsState.intersectClippingPath(Path) calls
     *  `new Path(existing)` when a text-extraction clip is intersected (T9R finding). */
    constructor(path: Path) : this() {
        path.points.forEach { points.add(it.copyOf()) }
        started = path.started
    }

    /** Segment endpoints/control points in order; each entry is [x, y] pairs. */
    private val points = ArrayList<FloatArray>()
    private var started = false

    fun reset() {
        points.clear()
        started = false
    }

    fun rewind() = reset()

    fun moveTo(x: Float, y: Float) {
        points.add(floatArrayOf(x, y))
        started = true
    }

    fun lineTo(x: Float, y: Float) {
        points.add(floatArrayOf(x, y))
    }

    fun quadTo(x1: Float, y1: Float, x2: Float, y2: Float) {
        points.add(floatArrayOf(x1, y1, x2, y2))
    }

    fun cubicTo(x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float) {
        points.add(floatArrayOf(x1, y1, x2, y2, x3, y3))
    }

    fun close() {
        // Contour closure does not change the bounds of the recorded points.
    }

    fun isEmpty(): Boolean = points.isEmpty()

    /**
     * Writes the bounds of all recorded points (endpoints and control points) into
     * [bounds]. Matches computeBounds(output, true) for polygons exactly; for curves the
     * control-point hull is a conservative superset of the true bounds.
     */
    fun computeBounds(bounds: RectF, exact: Boolean) {
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (xy in points) {
            var i = 0
            while (i + 1 < xy.size) {
                minX = minOf(minX, xy[i])
                maxX = maxOf(maxX, xy[i])
                minY = minOf(minY, xy[i + 1])
                maxY = maxOf(maxY, xy[i + 1])
                i += 2
            }
        }
        if (points.isEmpty()) {
            bounds.left = 0f; bounds.top = 0f; bounds.right = 0f; bounds.bottom = 0f
        } else {
            bounds.left = minX; bounds.right = maxX
            bounds.top = minY; bounds.bottom = maxY
        }
    }
}
