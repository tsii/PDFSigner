package ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-6 witnesses (lane L1.5a): larger thin-vs-thick width contrast.
 * Curve: ratio(v) = min + (max - min) / (1 + (v / halfWidthSpeed)^contrastExponent).
 * New defaults: min 0.22, max 1.90, speedSmoothing 0.50, contrastExponent 1.0
 * (1.0 = old behaviour preserved for callers that do not opt in).
 */
class WidthContrastTest {

    // ---- 1. New defaults are pinned ------------------------------------------

    @Test
    fun `FR-6 defaults are pinned`() {
        val p = InkParameters()
        assertEquals(0.22f, p.minWidthRatio, 0f)
        assertEquals(1.90f, p.maxWidthRatio, 0f)
        assertEquals(0.50f, p.speedSmoothing, 0f)
        assertEquals(1f, p.contrastExponent, 0f)
    }

    @Test
    fun `contrastExponent must be positive`() {
        try {
            InkParameters(contrastExponent = 0f)
            throw AssertionError("contrastExponent = 0 must be rejected (breaks monotonicity)")
        } catch (e: IllegalArgumentException) {
            // expected
        }
    }

    // ---- 2. Curve shape with exponent 1.5 ------------------------------------

    private val expressive = WidthProfile(
        InkParameters(baseThickness = 10f, halfWidthSpeed = 630f, contrastExponent = 1.5f)
    )

    @Test
    fun `monotonicity holds at exponent 1-5`() {
        var prev = Float.MAX_VALUE
        var v = 0f
        while (v <= 5000f) {
            val w = expressive.widthAt(v)
            assertTrue("width must not increase at v=$v", w <= prev + 1e-6f)
            prev = w
            v += 5f
        }
    }

    @Test
    fun `zero and infinite speed limits at exponent 1-5`() {
        assertEquals(10f * 1.90f, expressive.widthAt(0f), 1e-4f)
        assertEquals(10f * 0.22f, expressive.widthAt(1e9f), 0.05f)
    }

    @Test
    fun `midpoint of the band at v = halfWidthSpeed for exponent 1-5`() {
        val mid = expressive.widthAt(630f)
        assertEquals(10f * (0.22f + 1.90f) / 2f, mid, 1e-3f)
    }

    @Test
    fun `NaN and non-finite speeds stay in band at exponent 1-5`() {
        for (v in floatArrayOf(Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, -100f)) {
            val w = expressive.widthAt(v)
            assertTrue("v=$v -> $w out of band", w.isFinite() && w in (10f * 0.22f)..(10f * 1.90f))
        }
        // non-finite input is treated as stationary - widest
        assertEquals(expressive.widthAt(0f), expressive.widthAt(Float.NaN), 0f)
    }

    // ---- 3. The FR-6 headline: larger spread in the physical signing band ----

    @Test
    fun `spread at least 2_8x between 189 dps and 1575 dps for exponent 1_5`() {
        val slow = expressive.widthAt(189f)
        val fast = expressive.widthAt(1575f)
        // expected ratios ~1.663 (slow) and ~0.559 (fast) -> spread ~2.97x
        assertEquals(10f * 1.663f, slow, 5e-3f)
        assertEquals(10f * 0.559f, fast, 5e-3f)
        assertTrue(
            "thin-vs-thick spread ${slow / fast}x must be >= 2.8x",
            slow / fast >= 2.8f
        )
    }

    @Test
    fun `exponent 1-5 spread beats exponent 1-0 spread in the signing band`() {
        val flat = WidthProfile(
            InkParameters(baseThickness = 10f, halfWidthSpeed = 630f, contrastExponent = 1f)
        )
        fun spread(p: WidthProfile): Float {
            val s = p.widthAt(189f)
            val f = p.widthAt(1575f)
            return s / f
        }
        assertTrue(
            "expressive spread ${spread(expressive)}x must beat classic ${spread(flat)}x",
            spread(expressive) > spread(flat)
        )
    }

    // ---- 4. Backward compatibility -------------------------------------------

    @Test
    fun `exponent 1-0 reproduces the classic hyperbolic curve`() {
        val p = InkParameters(baseThickness = 10f)
        val classic = WidthProfile(p.copy(contrastExponent = 1f))
        // the pre-FR-6 closed form: min + span / (1 + v / halfWidthSpeed)
        for (v in floatArrayOf(0f, 1f, 100f, 630f, 1575f, 5000f, 90000f)) {
            val oldForm = 10f * 0.22f + 10f * (1.90f - 0.22f) / (1f + v / p.halfWidthSpeed)
            assertEquals("v=$v diverges from the classic curve", oldForm, classic.widthAt(v), 1e-4f)
        }
    }

    // ---- 5. EMA step response at alpha 0.50 (faster response, LESS smoothing) --

    @Test
    fun `EMA step response at 0-50 follows the exact geometric ladder`() {
        val f = VelocityFilter(0.50f)
        var t = 0L
        f.speedAt(0f, 0f, t)
        val raw = 1000f
        val d = raw * 0.016f
        // after n moving samples at constant speed: smoothed = raw * (1 - (1-alpha)^n)
        for (n in 1..4) {
            t += 16_000_000L
            val got = f.speedAt(n * d, 0f, t)
            assertEquals(raw * (1f - Math.pow(0.5, n.toDouble()).toFloat()), got, 1e-3f)
        }
    }

    @Test
    fun `alpha 0-50 responds faster than 0-35 to a speed step`() {
        fun stepsUntil90Percent(alpha: Float): Int {
            val f = VelocityFilter(alpha)
            var t = 0L
            f.speedAt(0f, 0f, t)
            val raw = 1000f
            val d = raw * 0.016f
            var n = 0
            while (n < 100) {
                n++
                t += 16_000_000L
                if (f.speedAt(n * d, 0f, t) >= 0.9f * raw) return n
            }
            return n
        }
        assertTrue(
            "alpha 0.50 needs ${stepsUntil90Percent(0.50f)} steps, must beat 0.35's ${stepsUntil90Percent(0.35f)}",
            stepsUntil90Percent(0.50f) < stepsUntil90Percent(0.35f)
        )
    }
}
