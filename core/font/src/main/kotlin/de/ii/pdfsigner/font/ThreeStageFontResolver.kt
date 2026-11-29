package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.FontResolver
import de.ii.pdfsigner.core.ResolvedFont

/**
 * The [FontResolver] of duty D-F2-font, composed of the three resolution stages
 * (docs/PROJECT_DESCRIPTION.md §F2):
 *
 * 1. [DeclaredFontStage] — the field's declared font properties (T6, this lane);
 * 2. [SurroundingTextStage] — the text runs around the field rectangle
 *    (**stub** — deferred behind T2R/T4b/T3R);
 * 3. [HeuristicFallbackStage] — the closest available heuristic
 *    (**stub** — deferred behind T2R/T4b/T3R).
 *
 * Stage-1 `Unresolved` outcomes hand off cleanly: the declared typeface (when present)
 * travels to stages 2–3 as `partialFamily` so only the *size* still needs inferring.
 * Because the stubs throw, `resolve` today completes only on stage-1 hits — by design:
 * pretending a heuristic default would corrupt the export evidence.
 */
class ThreeStageFontResolver(
    private val declaredStage: DeclaredFontStage = DeclaredFontStage(),
    private val surroundingTextStage: SurroundingTextStage = SURROUNDING_TEXT_STAGE_STUB,
    private val heuristicFallbackStage: HeuristicFallbackStage = HEURISTIC_FALLBACK_STAGE_STUB,
) : FontResolver {

    override fun resolve(context: FontResolutionContext): ResolvedFont {
        when (val outcome = declaredStage.attempt(context)) {
            is Stage1Outcome.Resolved -> return outcome.font
            is Stage1Outcome.Unresolved -> {
                // Clean hand-off: stage 2 gets the context plus whatever the field
                // declared (typeface, even without a usable size).
                return surroundingTextStage.inferFromSurroundingText(context, outcome.partialFamily)
                    ?: heuristicFallbackStage.fallback(context, outcome.partialFamily)
            }
        }
    }
}
