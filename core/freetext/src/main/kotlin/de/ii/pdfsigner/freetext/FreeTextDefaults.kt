package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.font.FieldFitHeuristicFallback
import de.ii.pdfsigner.font.FontFaceMapper
import de.ii.pdfsigner.font.Stage2Outcome
import de.ii.pdfsigner.font.SurroundingTextRuns

/**
 * The resolved default font of one free-text placement (duty D-F4-freetext, §F4:
 * "the default font size is inferred from the surrounding text of the page (same
 * three-stage resolution as F2)").
 *
 * @param sizePt the default size in pt.
 * @param family the typeface the surrounding text is set in; `null` = implementation
 *           default face (the stage found no face evidence).
 * @param stage which resolution stage produced the default (evidence for the
 *           witnesses and the export fidelity checks).
 * @param evidence verbatim evidence line — which stage, from what input (the
 *           winning run, the separation, or the heuristic rationale).
 */
data class FreeTextDefaultResolution(
    val sizePt: Float,
    val family: String?,
    val stage: ResolutionStage,
    val evidence: String,
)

/**
 * The free-text composition of the merged three-stage font resolution (T6 stages
 * 1–3; D-F2-font chain reused verbatim — the stage implementations are the SAME
 * objects the forms engine resolves with, never re-implemented here):
 *
 * 1. **Stage 1 (declared) is structurally N/A for free text** — a declaration is a
 *    property of an AcroForm field (`/DA`); free text is typed by the user onto bare
 *    page, so there is nothing declared to read. Recorded in the evidence line, so
 *    the chain accounting stays complete (no silent skipping).
 * 2. **Stage 2 (surrounding text runs)** — the same ONE nearest-run metric as for
 *    form fields ([SurroundingTextRuns.separation]), with the tapped position as the
 *    anchor: the contract's `FontResolutionContext.fieldRect` "may be null for free
 *    text, where the tapped position approximates it" — the approximation is a
 *    degenerate (zero-area) anchor rect at the tapped point, which under the
 *    rect-to-rect metric is exactly the point-to-run distance.
 * 3. **Stage 3 (heuristic fallback)** — the T6 field-fit heuristic with its
 *    **no-geometry** input (`fieldRect = null`): a free-text item has no field box
 *    to fit, so the honest stage-3 size is the documented viewer base size
 *    (`FieldFitHeuristicFallback.DEFAULT_NO_GEOMETRY_PT` = 12pt), NOT a degenerate
 *    0-height field fit. ONE documented composition rule, mirroring the resolver's
 *    own contract semantics.
 *
 * **OW-17:** like [de.ii.pdfsigner.font.ThreeStageFontResolver], every stage result's
 * `family` is offered to the optional [faceMapper] (resource name → real face); an
 * unmapped name is kept as-is (lenient, evidence-preserving).
 *
 * **Stage-2 geometry:** raw user space supplied by the engine's run provider
 * (`PdfBoxTextRuns` is CropBox- and `/Rotate`-aware; the rotated/cropped real-glyph
 * witness pins the mapping).
 */
class FreeTextDefaults(
    private val surrounding: SurroundingTextRuns,
    private val heuristic: FieldFitHeuristicFallback = FieldFitHeuristicFallback(),
    private val faceMapper: FontFaceMapper? = null,
) {

    /**
     * Resolves the default font for a free-text item placed at [position] on [page].
     * Pure function of the injected run provider and the position — no engine, no I/O.
     */
    fun resolveDefault(page: Int, position: PdfPoint): FreeTextDefaultResolution {
        require(page >= 0) { "page must be >= 0, was $page" }

        // Stage 1: structurally N/A (nothing is declared for user-typed text) — the
        // chain enters at stage 2 with no partial family, exactly like a field
        // whose /DA carries no Tf (T6's NO_DECLARATION hand-off).
        val anchorRect = PdfRect(
            left = position.x,
            bottom = position.y,
            top = position.y,
            right = position.x,
        )
        val stage2Context = FontResolutionContext(
            page = page,
            fieldRect = anchorRect,
            declaredFont = null,
        )

        return when (val outcome = surrounding.inferWithEvidence(stage2Context, partialFamily = null)) {
            is Stage2Outcome.Inferred -> {
                val font = outcome.font
                FreeTextDefaultResolution(
                    sizePt = font.sizePt,
                    family = mapFace(font.family),
                    stage = ResolutionStage.SURROUNDING_TEXT,
                    evidence = "stage 1: nothing declared for free text (no /DA exists for " +
                        "user-typed text); $outcome",
                )
            }
            is Stage2Outcome.NoUsableRuns -> {
                // Stage 3 with the free-text geometry input: no field box to fit.
                val stage3Context = FontResolutionContext(
                    page = page,
                    fieldRect = null,
                    declaredFont = null,
                )
                val (font, heuristicEvidence) = heuristic.fallbackWithEvidence(stage3Context, null)
                FreeTextDefaultResolution(
                    sizePt = font.sizePt,
                    family = mapFace(font.family),
                    stage = ResolutionStage.HEURISTIC_FALLBACK,
                    evidence = "stage 1: nothing declared for free text; $outcome; " +
                        "free text has no field geometry to fit — $heuristicEvidence",
                )
            }
        }
    }

    /** OW-17: map a raw resource-name family to the real face, when a mapper exists. */
    private fun mapFace(family: String?): String? {
        if (family == null) return null
        val mapped = faceMapper?.map(family) ?: return family
        return mapped.ifEmpty { family }
    }
}
