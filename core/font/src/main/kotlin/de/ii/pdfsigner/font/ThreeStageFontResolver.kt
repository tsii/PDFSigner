package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.FontResolver
import de.ii.pdfsigner.core.ResolvedFont

/**
 * The [FontResolver] of duty D-F2-font, composed of the three resolution stages
 * (docs/PROJECT_DESCRIPTION.md §F2):
 *
 * 1. [DeclaredFontStage] — the field's declared font properties (T6);
 * 2. [SurroundingTextRuns] — the text runs around the field rectangle
 *    (T6 stages 2–3; the engine-backed run provider lives in `:pdfbox` —
 *    `PdfBoxTextRuns`);
 * 3. [FieldFitHeuristicFallback] — the field-fit heuristic fallback
 *    (T6 stages 2–3; ONE documented, justified heuristic).
 *
 * Stage-1 `Unresolved` outcomes hand off cleanly: the declared typeface (when present)
 * travels to stages 2–3 as `partialFamily` so only the *size* still needs inferring.
 *
 * **OW-17:** whatever stage produced the result, a `family` that is a raw `/DA` font
 * resource name (`Helv`, `ZaDb`) is mapped to the real face via the optional
 * [faceMapper] (the pdfbox-android `/DR` `COSName` lookup — `PdfBoxFontFaceMapper` in
 * `:pdfbox`); an unmapped name is kept as-is (lenient, evidence-preserving — T9R: a
 * `/DA` name missing from `/DR` leaves the widget appearance-less; T5/T9 decide the
 * rendering policy for that case).
 *
 * The default stages 2–3 remain the throw-loud stubs: a real chain needs a run
 * provider, which only an engine (`:pdfbox`) can supply. Compose the real chain at
 * engine assembly — `FontResolutionChainTest` (in `:pdfbox`) witnesses the full 3-stage
 * chain on the T0a fixtures.
 */
class ThreeStageFontResolver(
    private val declaredStage: DeclaredFontStage = DeclaredFontStage(),
    private val surroundingTextStage: SurroundingTextStage = SURROUNDING_TEXT_STAGE_STUB,
    private val heuristicFallbackStage: HeuristicFallbackStage = HEURISTIC_FALLBACK_STAGE_STUB,
    private val faceMapper: FontFaceMapper? = null,
) : FontResolver {

    override fun resolve(context: FontResolutionContext): ResolvedFont {
        val font = when (val outcome = declaredStage.attempt(context)) {
            is Stage1Outcome.Resolved -> outcome.font
            is Stage1Outcome.Unresolved -> {
                // Clean hand-off: stage 2 gets the context plus whatever the field
                // declared (typeface, even without a usable size).
                surroundingTextStage.inferFromSurroundingText(context, outcome.partialFamily)
                    ?: heuristicFallbackStage.fallback(context, outcome.partialFamily)
            }
        }
        return mapFace(font)
    }

    /** OW-17: map a raw `/DA` resource-name family to the real face, when a mapper exists. */
    private fun mapFace(font: ResolvedFont): ResolvedFont {
        val family = font.family ?: return font
        val mapped = faceMapper?.map(family) ?: return font
        return if (mapped == family) font else font.copy(family = mapped)
    }
}
