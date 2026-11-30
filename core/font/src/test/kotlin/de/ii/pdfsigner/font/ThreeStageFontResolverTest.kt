package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.DeclaredFont
import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolvedFont
import de.ii.pdfsigner.core.ResolutionStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

/**
 * Fallback hand-off shape: the composed resolver wires stages 1→2→3, passes the stage-1
 * partial family along, and today's production stage-2/3 stubs throw loudly because those
 * stages are deferred behind T2R/T4b/T3R (T6 stage-1-only scope).
 */
class ThreeStageFontResolverTest {

    private val rect = PdfRect(10f, 100f, 110f, 124f)

    private fun context(declared: DeclaredFont?) =
        FontResolutionContext(page = 0, fieldRect = rect, declaredFont = declared)

    @Test
    fun `stage-1 hit returns DECLARED without invoking stage 2`() {
        var stage2Calls = 0
        val resolver = ThreeStageFontResolver(
            surroundingTextStage = { _, _ -> stage2Calls++; throw AssertionError("stage 2 must not run") },
        )
        val font = resolver.resolve(context(DeclaredFont("Helv", 11f)))
        assertEquals(ResolutionStage.DECLARED, font.stage)
        assertEquals(11f, font.sizePt, 0f)
        assertEquals(0, stage2Calls)
    }

    @Test
    fun `unresolved stage 1 hands off to stage 2 with the partial family`() {
        var received: String? = "sentinel"
        val resolver = ThreeStageFontResolver(
            surroundingTextStage = { _, partialFamily ->
                received = partialFamily
                ResolvedFont(9f, partialFamily, ResolutionStage.SURROUNDING_TEXT)
            },
        )
        val font = resolver.resolve(context(DeclaredFont("Helv", 0f)))
        assertEquals("Helv", received) // auto-size declaration: typeface travels, size inferred
        assertEquals(ResolutionStage.SURROUNDING_TEXT, font.stage)
        assertEquals(9f, font.sizePt, 0f)
    }

    @Test
    fun `stage 2 returning null falls through to the heuristic stage`() {
        val resolver = ThreeStageFontResolver(
            surroundingTextStage = { _, _ -> null },
            heuristicFallbackStage = { _, partialFamily ->
                ResolvedFont(10f, partialFamily, ResolutionStage.HEURISTIC_FALLBACK)
            },
        )
        val font = resolver.resolve(context(null))
        assertEquals(ResolutionStage.HEURISTIC_FALLBACK, font.stage)
        assertNull(font.family) // nothing was declared at all
    }

    @Test
    fun `production stubs throw loudly when stages are not wired`() {
        val resolver = ThreeStageFontResolver() // default = stub stage 2/3
        val thrown = assertThrows(NotImplementedError::class.java) {
            resolver.resolve(context(null))
        }
        assertEquals(
            "stage 2 (surrounding text runs) is not wired — compose the chain with a run provider " +
                "(SurroundingTextRuns / PdfBoxTextRuns)",
            thrown.message,
        )
    }

    // ---- OW-18: hand-off test gaps closed (context equality + stage-3 stub throws) ----

    @Test
    fun `stage-2 hand-off receives the original context (OW-18)`() {
        var received: FontResolutionContext? = null
        val resolver = ThreeStageFontResolver(
            surroundingTextStage = { ctx, _ ->
                received = ctx
                null
            },
            heuristicFallbackStage = { _, partialFamily ->
                ResolvedFont(10f, partialFamily, ResolutionStage.HEURISTIC_FALLBACK)
            },
        )
        val input = context(null)
        resolver.resolve(input)
        org.junit.Assert.assertSame(input, received) // the very context object, unmodified
    }

    @Test
    fun `stage-3 production stub throws when stage 2 finds nothing (OW-18)`() {
        val resolver = ThreeStageFontResolver(
            surroundingTextStage = { _, _ -> null }, // stage 3 left at the default stub
        )
        val thrown = assertThrows(NotImplementedError::class.java) {
            resolver.resolve(context(null))
        }
        assertEquals(
            "stage 3 (heuristic fallback) is not wired — compose the chain with " +
                "FieldFitHeuristicFallback",
            thrown.message,
        )
    }

    // ---- OW-17: /DA resource-name -> face mapping applies to every stage result ----

    @Test
    fun `faceMapper maps a DECLARED resource name to the real face (OW-17)`() {
        val resolver = ThreeStageFontResolver(
            faceMapper = { if (it == "Helv") "Helvetica" else null },
        )
        val font = resolver.resolve(context(DeclaredFont("Helv", 11f)))
        assertEquals(ResolutionStage.DECLARED, font.stage)
        assertEquals("Helvetica", font.family)
        assertEquals(11f, font.sizePt, 0f)
    }

    @Test
    fun `unmapped resource name stays raw (lenient, evidence-preserving)`() {
        val resolver = ThreeStageFontResolver(
            faceMapper = { null }, // e.g. no /DR entry — T9R: appearance-less widget
        )
        val font = resolver.resolve(context(DeclaredFont("ZaDb", 9f)))
        assertEquals("ZaDb", font.family)
    }

    @Test
    fun `faceMapper maps SURROUNDING_TEXT results too`() {
        val resolver = ThreeStageFontResolver(
            surroundingTextStage = { _, partialFamily ->
                ResolvedFont(9f, partialFamily, ResolutionStage.SURROUNDING_TEXT)
            },
            faceMapper = { if (it == "Helv") "Helvetica" else null },
        )
        val font = resolver.resolve(context(DeclaredFont("Helv", 0f)))
        assertEquals(ResolutionStage.SURROUNDING_TEXT, font.stage)
        assertEquals("Helvetica", font.family)
    }

    @Test
    fun `null family and absent mapper pass through untouched`() {
        val resolver = ThreeStageFontResolver(
            surroundingTextStage = { _, _ -> null },
            heuristicFallbackStage = { _, _ -> ResolvedFont(12f, null, ResolutionStage.HEURISTIC_FALLBACK) },
        )
        val font = resolver.resolve(context(null))
        assertNull(font.family)
        assertEquals(12f, font.sizePt, 0f)
    }

}
