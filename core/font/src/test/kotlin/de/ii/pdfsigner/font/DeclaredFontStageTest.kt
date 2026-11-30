package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolutionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Stage-1 resolution rules and per-contract ResolutionStage evidence (T6). */
class DeclaredFontStageTest {

    private val stage = DeclaredFontStage()
    private val rect = PdfRect(100f, 700f, 716f, 724f)

    private fun context(declared: de.ii.pdfsigner.core.DeclaredFont?) =
        FontResolutionContext(page = 0, fieldRect = rect, declaredFont = declared)

    @Test
    fun `declared name and usable size resolve at stage DECLARED`() {
        val outcome = stage.attempt(context(de.ii.pdfsigner.core.DeclaredFont("Helv", 12f)))
        assertTrue(outcome is Stage1Outcome.Resolved)
        val resolved = outcome as Stage1Outcome.Resolved
        assertEquals(ResolutionStage.DECLARED, resolved.font.stage) // contract evidence
        assertEquals(12f, resolved.font.sizePt, 0f)
        assertEquals("Helv", resolved.font.family)
        assertTrue(resolved.evidence.contains("Helv"))
        assertTrue(resolved.evidence.contains("12"))
    }

    @Test
    fun `no declaration hands off cleanly with NO_DECLARATION`() {
        val outcome = stage.attempt(context(null))
        assertTrue(outcome is Stage1Outcome.Unresolved)
        outcome as Stage1Outcome.Unresolved
        assertEquals(DeclaredFontUnresolvedReason.NO_DECLARATION, outcome.reason)
        assertNull(outcome.partialFamily)
    }

    @Test
    fun `declared name without size preserves the family for stage 2`() {
        val outcome = stage.attempt(context(de.ii.pdfsigner.core.DeclaredFont("Helv", null)))
        outcome as Stage1Outcome.Unresolved
        assertEquals(DeclaredFontUnresolvedReason.MISSING_SIZE, outcome.reason)
        assertEquals("Helv", outcome.partialFamily) // stage 2 may still apply the typeface
    }

    @Test
    fun `zero size (auto-size marker) is unresolved NON_POSITIVE_SIZE`() {
        val outcome = stage.attempt(context(de.ii.pdfsigner.core.DeclaredFont("Helv", 0f)))
        outcome as Stage1Outcome.Unresolved
        assertEquals(DeclaredFontUnresolvedReason.NON_POSITIVE_SIZE, outcome.reason)
        assertEquals("Helv", outcome.partialFamily)
    }

    @Test
    fun `negative size is unresolved NON_POSITIVE_SIZE`() {
        val outcome = stage.attempt(context(de.ii.pdfsigner.core.DeclaredFont("F1", -2f)))
        outcome as Stage1Outcome.Unresolved
        assertEquals(DeclaredFontUnresolvedReason.NON_POSITIVE_SIZE, outcome.reason)
    }

    @Test
    fun `full path from DA string to stage-1 outcome`() {
        val da = AcroFormDaParser.parse("/Helv 10 Tf 0 g")
        val outcome = stage.attempt(context(da.toDeclaredFont()))
        val resolved = outcome as Stage1Outcome.Resolved
        assertEquals(ResolutionStage.DECLARED, resolved.font.stage)
        assertEquals(10f, resolved.font.sizePt, 0f)
        assertEquals(DaColor.Gray(0f), da.fillColor) // cue kept alongside, as evidence
    }

    @Test
    fun `null fieldRect (free text) does not break stage 1`() {
        val ctx = FontResolutionContext(page = 2, fieldRect = null, declaredFont = null)
        assertTrue(stage.attempt(ctx) is Stage1Outcome.Unresolved)
    }

    @Test
    fun `declared size without a name resolves with a null family (OW-15 guard)`() {
        // Unreachable via AcroFormDaParser (a Tf without a name is not a declaration), but
        // direct context callers can construct it — the guard resolves instead of letting
        // a null family masquerade as a declared name.
        val outcome = stage.attempt(context(de.ii.pdfsigner.core.DeclaredFont(null, 11f)))
        val resolved = outcome as Stage1Outcome.Resolved
        assertEquals(ResolutionStage.DECLARED, resolved.font.stage)
        assertEquals(11f, resolved.font.sizePt, 0f)
        assertNull(resolved.font.family) // implementation default face
        assertTrue(resolved.evidence.contains("OW-15"))
    }
}
