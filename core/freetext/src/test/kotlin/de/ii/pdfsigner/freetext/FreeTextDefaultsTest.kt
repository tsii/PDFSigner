package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.font.FontFaceMapper
import de.ii.pdfsigner.font.SurroundingTextRuns
import de.ii.pdfsigner.font.TextRun
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * T7 — the free-text default-size composition over the merged :font stages
 * (D-F4-freetext): stage 1 structurally N/A, stage 2 via the tap-point anchor on the
 * ONE nearest-run metric, stage 3 with the free-text no-geometry input (12pt).
 * Engine-backed end-to-end witnesses live in :pdfbox (FreeTextDefaultsChainTest);
 * these pin the composition rules pure, per the :font battery pattern.
 */
class FreeTextDefaultsTest {

    /** A runs provider serving the same list on every page (fixture-like geometry). */
    private fun defaultsOf(vararg runs: TextRun, mapper: FontFaceMapper? = null) =
        FreeTextDefaults(
            surrounding = SurroundingTextRuns { _ -> runs.toList() },
            faceMapper = mapper,
        )

    private fun run(
        text: String,
        left: Float,
        bottom: Float,
        right: Float,
        top: Float,
        sizePt: Float,
        family: String? = "Helvetica",
    ) = TextRun(text, PdfRect(left, bottom, top, right), sizePt, family)

    @Test
    fun `default near an 11pt run is 11pt from stage 2 with run evidence`() {
        // Mirror of the font-undeclared.pdf geometry: 11pt runs around the tap, decoys far.
        val defaults = defaultsOf(
            run("Above the field: 11 pt.", 100f, 660f, 380f, 671f, 11f),
            run("Left: 11 pt.", 40f, 630f, 100f, 641f, 11f),
            run("Below the field: 11 pt.", 100f, 590f, 380f, 601f, 11f),
            run("Title at 18 pt, far away.", 72f, 720f, 320f, 738f, 18f),
            run("Small print at 8 pt, far away.", 72f, 550f, 250f, 558f, 8f),
        )
        val resolution = defaults.resolveDefault(page = 0, position = PdfPoint(150f, 600f))
        assertEquals(11f, resolution.sizePt, 0f)
        assertEquals(ResolutionStage.SURROUNDING_TEXT, resolution.stage)
        assertEquals("Helvetica", resolution.family)
        // Evidence rule: the winning run is named, the N/A stage 1 is recorded.
        assertTrue(resolution.evidence.contains("Below the field: 11 pt."))
        assertTrue(resolution.evidence.contains("stage 1"))
        assertTrue(resolution.evidence.contains("candidates=5"))
    }

    @Test
    fun `nearest run wins - a tap by the 18pt title defaults to 18pt`() {
        val defaults = defaultsOf(
            run("Above the field: 11 pt.", 100f, 660f, 380f, 671f, 11f),
            run("Title at 18 pt, far away.", 72f, 720f, 320f, 738f, 18f),
            run("Small print at 8 pt, far away.", 72f, 550f, 250f, 558f, 8f),
        )
        val resolution = defaults.resolveDefault(page = 0, position = PdfPoint(80f, 712f))
        assertEquals(18f, resolution.sizePt, 0f)
        assertEquals(ResolutionStage.SURROUNDING_TEXT, resolution.stage)
        assertTrue(resolution.evidence.contains("Title at 18 pt"))
    }

    @Test
    fun `no usable runs - stage 3 with the no-geometry 12pt viewer base`() {
        val defaults = defaultsOf() // page without text (curved-text.pdf case)
        val resolution = defaults.resolveDefault(page = 2, position = PdfPoint(300f, 400f))
        assertEquals(12f, resolution.sizePt, 0f) // FieldFitHeuristicFallback.DEFAULT_NO_GEOMETRY_PT
        assertEquals(ResolutionStage.HEURISTIC_FALLBACK, resolution.stage)
        assertNull(resolution.family)
        assertTrue(resolution.evidence.contains("no field geometry"))
    }

    @Test
    fun `zero-size runs are not usable evidence - stage 3 serves`() {
        val defaults = defaultsOf(run("degenerate", 100f, 600f, 200f, 610f, 0f))
        val resolution = defaults.resolveDefault(page = 0, position = PdfPoint(150f, 600f))
        assertEquals(ResolutionStage.HEURISTIC_FALLBACK, resolution.stage)
        assertEquals(12f, resolution.sizePt, 0f)
    }

    @Test
    fun `OW-17 - a resource-name family is mapped through the face mapper`() {
        val defaults = defaultsOf(
            run("Helv-set run", 100f, 600f, 200f, 611f, 11f, family = "Helv"),
            mapper = FontFaceMapper { "Helvetica" },
        )
        val resolution = defaults.resolveDefault(page = 0, position = PdfPoint(150f, 605f))
        assertEquals("Helvetica", resolution.family)
    }

    @Test
    fun `unmapped family is kept as-is - lenient, evidence-preserving`() {
        val defaults = defaultsOf(
            run("Helv-set run", 100f, 600f, 200f, 611f, 11f, family = "Helv"),
            mapper = FontFaceMapper { null },
        )
        val resolution = defaults.resolveDefault(page = 0, position = PdfPoint(150f, 605f))
        assertEquals("Helv", resolution.family)
    }

    @Test
    fun `negative page is rejected - never guessed`() {
        try {
            defaultsOf().resolveDefault(page = -1, position = PdfPoint(0f, 0f))
            fail("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
        }
    }
}
