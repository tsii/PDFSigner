package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolutionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Stage-3 heuristic (T6 stages 2–3): the field-fit auto-size rule — ONE documented,
 * justified heuristic (see [FieldFitHeuristicFallback]).
 */
class FieldFitHeuristicFallbackTest {

    private val fallback = FieldFitHeuristicFallback()

    private fun context(rect: PdfRect?) =
        FontResolutionContext(page = 0, fieldRect = rect, declaredFont = null)

    @Test
    fun `size fits 0_7 of the field height`() {
        val (font, evidence) = fallback.fallbackWithEvidence(context(PdfRect(150f, 600f, 620f, 400f)), null)
        assertEquals(ResolutionStage.HEURISTIC_FALLBACK, font.stage) // contract evidence
        assertEquals(14f, font.sizePt, 0f) // 0.7 * 20
        assertEquals(20f, evidence.fieldHeightPt!!, 0f)
        assertEquals(14f, evidence.rawSizePt, 0f)
    }

    @Test
    fun `typical field height 20-24pt yields viewer-like body sizes`() {
        val (font, _) = fallback.fallbackWithEvidence(context(PdfRect(0f, 600f, 624f, 100f)), null)
        assertEquals(16.8f, font.sizePt, 0f) // 0.7 * 24 - inside the clamp band
    }

    @Test
    fun `pathological tiny field clamps to the 4pt floor`() {
        val (font, evidence) = fallback.fallbackWithEvidence(context(PdfRect(0f, 600f, 602f, 100f)), null)
        assertEquals(4f, font.sizePt, 0f)
        assertEquals(1.4f, evidence.rawSizePt, 1e-4f) // raw fit recorded as evidence
    }

    @Test
    fun `pathological huge field clamps to the 28pt ceiling`() {
        val (font, evidence) = fallback.fallbackWithEvidence(context(PdfRect(0f, 500f, 620f, 100f)), null)
        assertEquals(28f, font.sizePt, 0f)
        assertEquals(84f, evidence.rawSizePt, 0f)
    }

    @Test
    fun `no geometry at all defaults to 12pt`() {
        val (font, evidence) = fallback.fallbackWithEvidence(context(rect = null), null)
        assertEquals(12f, font.sizePt, 0f)
        assertNull(evidence.fieldHeightPt)
    }

    @Test
    fun `degenerate zero-height rect is treated as no geometry`() {
        val (font, evidence) = fallback.fallbackWithEvidence(context(PdfRect(0f, 600f, 600f, 100f)), null)
        assertEquals(12f, font.sizePt, 0f)
        assertNull(evidence.fieldHeightPt)
    }

    @Test
    fun `partial declared family travels through the heuristic`() {
        val (font, _) = fallback.fallbackWithEvidence(context(PdfRect(0f, 600f, 620f, 100f)), "Helv")
        assertEquals("Helv", font.family) // raw name; OW-17 mapping happens in the resolver
    }

    @Test
    fun `no declared family means implementation default face`() {
        val (font, _) = fallback.fallbackWithEvidence(context(PdfRect(0f, 600f, 620f, 100f)), null)
        assertNull(font.family)
    }
}
