package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.ResolvedFont

/**
 * **Stage-2 hook** of the three-stage font resolution (duty D-F2-font): infer the font
 * from the text runs surrounding the field rectangle. Returns `null` when the
 * surrounding text yields nothing usable — then stage 3 applies the heuristic fallback.
 *
 * ⛔ **STUB — T6 implements stage 1 only.** Stage 2 (surrounding text runs) is deferred
 * behind T2R/T4b/T3R (see reports/T6.md): it needs the engine's page text runs, which do
 * not exist yet on this branch. The production stub below throws loudly instead of
 * silently pretending; the hand-off *shape* (context + partial family in, nullable
 * [ResolvedFont] out) is final so the follow-up slots in without contract changes.
 */
fun interface SurroundingTextStage {
    fun inferFromSurroundingText(context: FontResolutionContext, partialFamily: String?): ResolvedFont?
}

/**
 * **Stage-3 hook**: the closest available heuristic fallback — the last resort when
 * neither the declaration (stage 1) nor the surrounding text (stage 2) yields a font.
 *
 * ⛔ **STUB — deferred behind T2R/T4b/T3R** like stage 2; shape is final (non-null out).
 */
fun interface HeuristicFallbackStage {
    fun fallback(context: FontResolutionContext, partialFamily: String?): ResolvedFont
}

/** Production stub for stage 2 (see [SurroundingTextStage] — deferred behind T2R/T4b/T3R). */
val SURROUNDING_TEXT_STAGE_STUB: SurroundingTextStage = { _, _ ->
    throw NotImplementedError(
        "T6 stub: stage 2 (surrounding text runs) is deferred behind T2R/T4b/T3R"
    )
}

/** Production stub for stage 3 (see [HeuristicFallbackStage] — deferred behind T2R/T4b/T3R). */
val HEURISTIC_FALLBACK_STAGE_STUB: HeuristicFallbackStage = { _, _ ->
    throw NotImplementedError(
        "T6 stub: stage 3 (heuristic fallback) is deferred behind T2R/T4b/T3R"
    )
}
