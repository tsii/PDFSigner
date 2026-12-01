package ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Monotonic speed -> width relation (F3: faster = thinner, slower = wider). */
class WidthProfileTest {

    private val params = InkParameters(baseThickness = 10f)
    private val profile = WidthProfile(params)

    @Test
    fun `width is monotonically non-increasing in speed`() {
        var prev = Float.MAX_VALUE
        var v = 0f
        while (v <= 5000f) {
            val w = profile.widthAt(v)
            assertTrue("width must not increase at v=$v", w <= prev + 1e-6f)
            prev = w
            v += 5f
        }
    }

    @Test
    fun `zero speed gives max width, very high speed approaches min width`() {
        assertEquals(10f * 1.90f, profile.widthAt(0f), 1e-4f)
        assertEquals(10f * 0.22f, profile.widthAt(1e9f), 0.05f)
    }

    @Test
    fun `width never leaves the ratio band`() {
        for (v in floatArrayOf(-5f, 0f, 1f, 37.5f, 900f, 5000f, 1e7f, Float.NaN, Float.POSITIVE_INFINITY)) {
            val w = profile.widthAt(v)
            assertTrue("v=$v -> $w out of band", w in (10f * 0.22f)..(10f * 1.90f))
        }
    }

    @Test
    fun `halfWidthSpeed is the midpoint of the band`() {
        val mid = profile.widthAt(params.halfWidthSpeed)
        val expected = 10f * (0.22f + 1.90f) / 2f
        assertEquals(expected, mid, 1e-3f)
    }

    @Test
    fun `scaling base thickness scales width`() {
        val p2 = WidthProfile(params.copy(baseThickness = 20f))
        assertEquals(profile.widthAt(500f) * 2f, p2.widthAt(500f), 1e-4f)
    }
}

/** Velocity filter (EMA) behaviour. */
class VelocityFilterTest {

    @Test
    fun `first sample has speed zero`() {
        val f = VelocityFilter(0.35f)
        assertEquals(0f, f.speedAt(1f, 1f, 0L), 0f)
    }

    @Test
    fun `constant speed converges to it`() {
        val f = VelocityFilter(0.35f)
        var t = 0L
        var x = 0f
        f.speedAt(x, 0f, t)
        var last = 0f
        repeat(100) {
            t += 16_000_000L
            x += 4f // 4px per 16ms = 250 px/s
            last = f.speedAt(x, 0f, t)
        }
        assertEquals(250f, last, 2f)
    }

    @Test
    fun `duplicate timestamps hold previous value and produce no NaN`() {
        val f = VelocityFilter(0.5f)
        var t = 0L
        f.speedAt(0f, 0f, t)
        t += 16_000_000L
        val a = f.speedAt(10f, 0f, t)
        val b = f.speedAt(12f, 0f, t) // dt = 0
        assertTrue(a.isFinite() && b.isFinite())
        assertEquals(a, b, 0f)
    }

    @Test
    fun `EMA reduces variance of a noisy speed signal`() {
        val f = VelocityFilter(0.3f)
        var t = 0L
        f.speedAt(0f, 0f, t)
        val raw = mutableListOf<Float>()
        val smooth = mutableListOf<Float>()
        for (i in 0 until 200) {
            t += 16_000_000L
            val jitter = if (i % 2 == 0) 8f else 2f
            raw.add(jitter / 0.016f)
            smooth.add(f.speedAt(jitter, 0f, t))
        }
        fun spread(l: List<Float>) = l.max() - l.min()
        assertTrue("smoothed spread (${spread(smooth)}) should be below raw (${spread(raw)})",
            spread(smooth) < spread(raw))
    }
}

/** Quadratic-Bézier smoothing invariants. */
class QuadSmootherTest {

    private fun pts(vararg xy: Float): List<StrokePoint> =
        xy.toList().chunked(2).map { StrokePoint(it[0], it[1], 4f) }

    @Test
    fun `output starts and ends exactly at input endpoints`() {
        val input = pts(0f, 0f, 10f, 5f, 30f, 20f, 60f, 30f)
        val out = QuadSmoother.smooth(input, 2.5f)
        assertEquals(input.first().x, out.first().x, 1e-4f)
        assertEquals(input.first().y, out.first().y, 1e-4f)
        assertEquals(input.last().x, out.last().x, 1e-4f)
        assertEquals(input.last().y, out.last().y, 1e-4f)
    }

    @Test
    fun `output passes through edge midpoints`() {
        val input = pts(0f, 0f, 10f, 0f, 10f, 10f, 0f, 10f)
        val out = QuadSmoother.smooth(input, 2.5f)
        // interior anchors mid(P1,P2) = (10,5) and mid(P2,P3) = (5,10)
        // (edge P0P1 is bridged by the first segment from P0 itself)
        fun contains(x: Float, y: Float, eps: Float = 1e-3f) =
            out.any { abs(it.x - x) < eps && abs(it.y - y) < eps }
        assertTrue(contains(10f, 5f))
        assertTrue(contains(5f, 10f))
    }

    @Test
    fun `collinear input stays collinear`() {
        val input = pts(0f, 0f, 10f, 10f, 20f, 20f, 30f, 30f, 40f, 40f)
        val out = QuadSmoother.smooth(input, 1f)
        for (p in out) assertEquals("x must equal y on the diagonal", p.x, p.y, 1e-3f)
    }

    @Test
    fun `length invariant - smoothed length close to input length for dense samples`() {
        val input = ArrayList<StrokePoint>()
        var x = 0f
        val dx = 0.5f
        repeat(60) { input.add(StrokePoint(x, 0f, 4f)); x += dx }
        val out = QuadSmoother.smooth(input, 2.5f)
        fun len(l: List<StrokePoint>): Float {
            var s = 0f
            for (i in 1 until l.size) s += kotlin.math.hypot(l[i].x - l[i - 1].x, l[i].y - l[i - 1].y)
            return s
        }
        assertEquals(len(input), len(out), len(input) * 0.02f)
    }

    @Test
    fun `sizes 0,1,2 pass through unchanged`() {
        assertEquals(0, QuadSmoother.smooth(emptyList(), 2.5f).size)
        val one = listOf(StrokePoint(3f, 4f, 2f))
        assertEquals(one, QuadSmoother.smooth(one, 2.5f))
        val two = pts(0f, 0f, 5f, 5f)
        assertEquals(two, QuadSmoother.smooth(two, 2.5f))
    }
}

/** Whole-pipeline tests: degenerate inputs and geometry invariants. */
class StrokeBuilderTest {

    private val params = InkParameters(baseThickness = 8f, color = 0xFF123456.toInt())

    @Test
    fun `empty input gives empty geometry`() {
        val g = StrokeBuilder.build(emptyList(), params)
        assertTrue(g.isEmpty)
        assertEquals(0, g.polygon.size)
    }

    @Test
    fun `single sample gives a round dot`() {
        val g = StrokeBuilder.build(listOf(TouchSample(50f, 60f, 0L)), params)
        assertTrue(g.vertexCount >= 8)
        // dot radius = base * maxRatio / 2 = 8 * 1.9 / 2 = 7.6
        assertEquals(50f - 7.6f, g.minX, 1e-2f)
        assertEquals(50f + 7.6f, g.maxX, 1e-2f)
        assertEquals(60f - 7.6f, g.minY, 1e-2f)
        assertEquals(60f + 7.6f, g.maxY, 1e-2f)
    }

    @Test
    fun `stationary press gives a dot, not a NaN strip`() {
        val t = (0..40).map { TouchSample(10f, 10f, it * 16_000_000L) }
        val g = StrokeBuilder.build(t, params)
        assertTrue(g.vertexCount in 8..64)
        assertTrue(g.polygon.all { it.isFinite() })
    }

    @Test
    fun `duplicate timestamps and zero-dt batches do not produce NaN`() {
        val s = listOf(
            TouchSample(0f, 0f, 100L),
            TouchSample(5f, 5f, 100L),
            TouchSample(10f, 10f, 100L),
            TouchSample(20f, 12f, 116_000_000L),
            TouchSample(30f, 15f, 132_000_000L),
        )
        val g = StrokeBuilder.build(s, params)
        assertTrue(g.polygon.isNotEmpty())
        assertTrue(g.polygon.all { it.isFinite() })
    }

    @Test
    fun `historical batch order does not matter`() {
        val s = listOf(
            TouchSample(0f, 0f, 0L),
            TouchSample(10f, 2f, 32_000_000L),
            TouchSample(20f, 6f, 64_000_000L),
            TouchSample(5f, 1f, 16_000_000L),
            TouchSample(15f, 4f, 48_000_000L),
        )
        val a = StrokeBuilder.build(s, params)
        val b = StrokeBuilder.build(s.shuffled().reversed(), params)
        assertTrue(a.polygon.contentEquals(b.polygon))
    }

    @Test
    fun `non-finite samples are skipped`() {
        val s = listOf(
            TouchSample(Float.NaN, 0f, 0L),
            TouchSample(0f, 0f, 16_000_000L),
            TouchSample(Float.POSITIVE_INFINITY, 5f, 32_000_000L),
            TouchSample(20f, 5f, 48_000_000L),
        )
        val g = StrokeBuilder.build(s, params)
        assertTrue(g.polygon.isNotEmpty())
        assertTrue(g.polygon.all { it.isFinite() })
        // caps may extend at most half the max width (7.6) beyond the endpoints
        assertTrue(g.minX >= -7.6f - 1e-3f)
        assertTrue(g.maxX <= 20f + 7.6f + 1e-3f)
        assertTrue(g.minY >= -7.6f - 1e-3f)
        assertTrue(g.maxY <= 5f + 7.6f + 1e-3f)
    }

    @Test
    fun `bounds contain all input points`() {
        val s = (0..100).map {
            TouchSample(it * 2f, (it % 7) * 3f, it * 16_000_000L)
        }
        val g = StrokeBuilder.build(s, params)
        assertTrue(g.minX <= 0f + 1e-3f)
        assertTrue(g.maxX >= 200f - 1e-3f)
        assertTrue(g.minY <= 0f + 1e-3f)
        assertTrue(g.maxY >= 18f - 1e-3f)
    }

    @Test
    fun `colour and base thickness are carried through`() {
        val s = (0..20).map { TouchSample(it * 3f, 5f, it * 16_000_000L) } // horizontal stroke: y-extent is pure width
        val p = params.copy(color = 0xFF00FF00.toInt(), baseThickness = 12f)
        val g = StrokeBuilder.build(s, p)
        assertEquals(0xFF00FF00.toInt(), g.color)
        // max half-width = 12 * 1.9 / 2 = 11.4; stroke cannot be thinner than min
        val width = g.maxY - g.minY
        assertTrue(width in (12f * 0.22f)..(12f * 1.90f + 0.5f))
    }

    @Test
    fun `slow stroke is wider than fast stroke`() {
        fun midBandWidth(vPxPerS: Float): Float {
            val dt = 16_000_000L
            val d = vPxPerS * 0.016f
            val s = (0..120).map { TouchSample(it * d, 0f, it * dt) }
            val g = StrokeBuilder.build(s, params)
            val poly = g.polygon
            // measure vertical extent of the strip in the middle band of the
            // stroke (25%-75% of x range), away from the wide touch-down cap
            val x0 = g.minX; val x1 = g.maxX
            val lo = x0 + 0.25f * (x1 - x0)
            val hi = x0 + 0.75f * (x1 - x0)
            var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            for (i in poly.indices step 2) {
                if (poly[i] in lo..hi) {
                    if (poly[i + 1] < minY) minY = poly[i + 1]
                    if (poly[i + 1] > maxY) maxY = poly[i + 1]
                }
            }
            return maxY - minY
        }
        val slow = midBandWidth(20f)
        val fast = midBandWidth(2000f)
        assertTrue("slow ($slow) must be wider than fast ($fast)", slow > fast * 1.5f)
    }
}
