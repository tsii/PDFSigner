package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolutionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Stage-2 logic (T6 stages 2–3): the ONE nearest-run metric ([SurroundingTextRuns.separation])
 * and the selection rules over synthetic runs. The engine-backed extraction is witnessed in
 * `:pdfbox` (`FontResolutionChainTest`) — this class pins the pure logic.
 */
class SurroundingTextRunsTest {

    private fun run(
        text: String,
        left: Float,
        bottom: Float,
        right: Float,
        top: Float,
        sizePt: Float,
        family: String? = "Helvetica",
    ) = TextRun(text, PdfRect(left, bottom, top, right), sizePt, family)

    private fun stage(runs: List<TextRun>): SurroundingTextRuns =
        SurroundingTextRuns { runs }

    private val field = PdfRect(150f, 610f, 640f, 400f) // (left, bottom, top, right)

    private fun context(rect: PdfRect? = field, page: Int = 0) =
        FontResolutionContext(page = page, fieldRect = rect, declaredFont = null)

    // ---- The ONE metric: rectangle-to-rectangle minimum Euclidean separation ----

    @Test
    fun `metric is 0 for intersecting rectangles`() {
        val a = PdfRect(0f, 0f, 10f, 10f)
        val b = PdfRect(5f, 5f, 15f, 15f)
        assertEquals(0f, SurroundingTextRuns.separation(a, b), 0f)
    }

    @Test
    fun `metric is 0 for a rectangle nested inside the other`() {
        val a = PdfRect(0f, 0f, 100f, 100f)
        val b = PdfRect(40f, 40f, 60f, 60f)
        assertEquals(0f, SurroundingTextRuns.separation(a, b), 0f)
    }

    @Test
    fun `metric is 0 for edge-touching rectangles`() {
        val a = PdfRect(0f, 0f, 10f, 10f)
        val b = PdfRect(10f, 0f, 10f, 20f)
        assertEquals(0f, SurroundingTextRuns.separation(a, b), 1e-6f)
    }

    @Test
    fun `metric measures a pure horizontal gap`() {
        val a = PdfRect(0f, 0f, 10f, 10f)
        val b = PdfRect(13f, 0f, 10f, 20f)
        assertEquals(3f, SurroundingTextRuns.separation(a, b), 1e-6f)
    }

    @Test
    fun `metric measures a pure vertical gap`() {
        val a = PdfRect(0f, 0f, 10f, 10f)
        val b = PdfRect(0f, 25f, 40f, 10f)
        assertEquals(15f, SurroundingTextRuns.separation(a, b), 1e-6f)
    }

    @Test
    fun `metric is the Euclidean diagonal for offset boxes (3-4-5)`() {
        val a = PdfRect(0f, 0f, 10f, 10f)
        val b = PdfRect(13f, 14f, 20f, 20f) // gapX=3, gapY=4 -> 5
        assertEquals(5f, SurroundingTextRuns.separation(a, b), 1e-6f)
    }

    @Test
    fun `metric is symmetric`() {
        val a = PdfRect(0f, 0f, 10f, 10f)
        val b = PdfRect(13f, 14f, 20f, 20f)
        assertEquals(
            SurroundingTextRuns.separation(a, b),
            SurroundingTextRuns.separation(b, a),
            1e-6f,
        )
    }

    // ---- Selection rules ----

    @Test
    fun `nearest run supplies the size, not the first or the biggest`() {
        val runs = listOf(
            run("Far above", 150f, 790f, 400f, 805f, 18f),   // far, but larger
            run("Right below", 100f, 590f, 460f, 602f, 11f),  // nearest: 8pt vertical gap
            run("Far below", 72f, 550f, 200f, 558f, 8f),
        )
        val outcome = stage(runs).inferWithEvidence(context(), null)
        assertTrue(outcome is Stage2Outcome.Inferred)
        outcome as Stage2Outcome.Inferred
        assertEquals(11f, outcome.font.sizePt, 0f)
        assertEquals(ResolutionStage.SURROUNDING_TEXT, outcome.font.stage)
        assertEquals("Right below", outcome.evidence.nearestRun?.text)
        assertEquals(8f, outcome.evidence.nearestDistancePt!!, 0.5f)
        assertEquals(3, outcome.evidence.candidateRuns)
    }

    @Test
    fun `overlapping run beats a merely close one`() {
        val runs = listOf(
            run("Close beside", 410f, 610f, 500f, 640f, 9f),  // 10pt horizontal gap
            run("Overlapping label", 380f, 615f, 500f, 645f, 13f), // separation 0
        )
        val outcome = stage(runs).inferWithEvidence(context(), null) as Stage2Outcome.Inferred
        assertEquals(13f, outcome.font.sizePt, 0f)
        assertEquals(0f, outcome.evidence.nearestDistancePt!!, 1e-6f)
    }

    @Test
    fun `equidistant runs resolve deterministically to page order (first wins)`() {
        val runs = listOf(
            run("Left twin", 100f, 610f, 140f, 640f, 10f),   // 10pt horizontal gap
            run("Right twin", 410f, 610f, 450f, 640f, 20f), // same 10pt gap
        )
        val outcome = stage(runs).inferWithEvidence(context(), null) as Stage2Outcome.Inferred
        assertEquals(10f, outcome.font.sizePt, 0f)
    }

    @Test
    fun `runs with unusable sizes are filtered out`() {
        val runs = listOf(
            run("Broken zero-size", 150f, 615f, 400f, 639f, 0f), // overlaps but unusable
            run("Usable further out", 100f, 590f, 460f, 602f, 11f),
        )
        val outcome = stage(runs).inferWithEvidence(context(), null) as Stage2Outcome.Inferred
        assertEquals(11f, outcome.font.sizePt, 0f)
        assertEquals(1, outcome.evidence.candidateRuns)
    }

    @Test
    fun `partial declared family wins over the run family, size comes from the run`() {
        val runs = listOf(run("Above the field", 100f, 660f, 460f, 672f, 11f, family = "Times-Roman"))
        val outcome = stage(runs).inferWithEvidence(context(), partialFamily = "Helv") as Stage2Outcome.Inferred
        assertEquals(11f, outcome.font.sizePt, 0f)
        assertEquals("Helv", outcome.font.family) // declared typeface travels; size inferred
    }

    @Test
    fun `without a partial family the nearest run family is used`() {
        val runs = listOf(run("Above the field", 100f, 660f, 460f, 672f, 11f, family = "Times-Roman"))
        val outcome = stage(runs).inferWithEvidence(context(), null) as Stage2Outcome.Inferred
        assertEquals("Times-Roman", outcome.font.family)
    }

    @Test
    fun `empty page (curved or no text) yields NoUsableRuns and null via the hook`() {
        val s = stage(emptyList())
        assertTrue(s.inferWithEvidence(context(), null) is Stage2Outcome.NoUsableRuns)
        assertNull(s.inferFromSurroundingText(context(), null)) // -> stage 3
    }

    @Test
    fun `null fieldRect cannot locate runs - stage 3 follows`() {
        val s = stage(listOf(run("Somewhere", 100f, 660f, 460f, 672f, 11f)))
        val outcome = s.inferWithEvidence(context(rect = null), null)
        assertTrue(outcome is Stage2Outcome.NoUsableRuns)
        assertNull(s.inferFromSurroundingText(context(rect = null), null))
    }

    @Test
    fun `only runs of the field's page are considered`() {
        val runsByPage = mapOf(
            0 to listOf(run("Page 0 near", 150f, 610f, 400f, 645f, 7f)),
            1 to listOf(run("Page 1 overlapping", 150f, 610f, 400f, 645f, 22f)),
        )
        val s = SurroundingTextRuns { runsByPage[it].orEmpty() }
        val outcome = s.inferWithEvidence(context(page = 0), null) as Stage2Outcome.Inferred
        assertEquals(7f, outcome.font.sizePt, 0f)
    }
}
