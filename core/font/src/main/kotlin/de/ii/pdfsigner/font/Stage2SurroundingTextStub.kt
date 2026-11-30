package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.ResolvedFont

/**
 * **Stage-2 hook** of the three-stage font resolution (duty D-F2-font): infer the font
 * from the text runs surrounding the field rectangle. Returns `null` when the
 * surrounding text yields nothing usable — then stage 3 applies the heuristic fallback.
 *
 * The real implementation is [SurroundingTextRuns] (engine-independent logic over an
 * injected run provider — `PdfBoxTextRuns` in `:pdfbox` produces the runs); the throw-loud
 * [SURROUNDING_TEXT_STAGE_STUB] below remains the *default* for engine-less composition
 * so a mis-wired chain fails loudly instead of silently pretending.
 */
fun interface SurroundingTextStage {
    fun inferFromSurroundingText(context: FontResolutionContext, partialFamily: String?): ResolvedFont?
}

/**
 * **Stage-3 hook**: the closest available heuristic fallback — the last resort when
 * neither the declaration (stage 1) nor the surrounding text (stage 2) yields a font.
 *
 * The real implementation is [FieldFitHeuristicFallback] (field-fit auto-size, ONE
 * documented heuristic); [HEURISTIC_FALLBACK_STAGE_STUB] is the engine-less default.
 */
fun interface HeuristicFallbackStage {
    fun fallback(context: FontResolutionContext, partialFamily: String?): ResolvedFont
}

/** Default stage 2 (throw-loud guard for engine-less composition — see [SurroundingTextRuns]). */
val SURROUNDING_TEXT_STAGE_STUB: SurroundingTextStage = { _, _ ->
    throw NotImplementedError(
        "stage 2 (surrounding text runs) is not wired — compose the chain with a run provider " +
            "(SurroundingTextRuns / PdfBoxTextRuns)"
    )
}

/** Default stage 3 (throw-loud guard for engine-less composition — see [FieldFitHeuristicFallback]). */
val HEURISTIC_FALLBACK_STAGE_STUB: HeuristicFallbackStage = { _, _ ->
    throw NotImplementedError(
        "stage 3 (heuristic fallback) is not wired — compose the chain with " +
            "FieldFitHeuristicFallback"
    )
}
