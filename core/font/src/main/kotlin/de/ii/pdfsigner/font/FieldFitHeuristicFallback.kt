package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.ResolvedFont
import de.ii.pdfsigner.core.ResolutionStage
import kotlin.math.roundToInt

/**
 * Evidence of a stage-3 attempt (D-F2-font): the inferred size and the geometric input
 * it was derived from.
 */
data class HeuristicEvidence(
    /** The field rectangle height the size was fit to; `null` when no geometry exists. */
    val fieldHeightPt: Float?,
    /** The raw fitted size before clamping. */
    val rawSizePt: Float,
) {
    override fun toString(): String =
        "stage3 field-fit height=${fieldHeightPt?.let { "${it.roundToInt()}pt" } ?: "n/a"} " +
            "raw=${"%.1f".format(rawSizePt)}pt"
}

/**
 * **Stage 3** of the three-stage font resolution (duty D-F2-font, T6 stages 2–3): the
 * heuristic fallback for pages where stage 2 finds nothing — curved "text" (vector
 * outlines, no extractable text runs: the curved-text fixture) or empty pages.
 *
 * ## The ONE heuristic: field-fit auto-size
 *
 * `sizePt = clamp(0.7 × fieldRect.height, 4pt, 28pt)`;
 * `12pt` when the context carries no field rectangle (free text without geometry).
 *
 * **Justification (documented, single heuristic):** after the declaration (stage 1) and
 * the surrounding text (stage 2) are exhausted, the only remaining evidence about the
 * target text is the field rectangle itself. Form viewers conventionally render
 * auto-sized text (the `/DA` size `0` marker this chain resolves at stage 1) at roughly
 * 70% of the widget height: the glyph box (ascent + descent) of typical Latin text is
 * ≈0.7 of the line box, leaving a margin so ascenders/descenders stay inside the widget.
 * Reusing exactly that fit ratio for the no-evidence fallback makes stage-3 output
 * indistinguishable from a viewer-rendered auto-size field. The clamps keep pathological
 * widget sizes (a 2pt-tall sliver, a half-page box) from producing absurd font sizes:
 * 4pt is the smallest size that remains readable in print, 28pt is beyond what any
 * single-line form text should reach. With no geometry at all there is nothing to fit —
 * the de-facto base text size of PDF viewers, 12pt, is the honest default.
 *
 * The **family** is the stage-1 partial family when present (a declared typeface with
 * an unusable size still names the face), else `null` (implementation default face per
 * the contract). The raw `/DA` resource name is mapped to a real face by the resolver's
 * [FontFaceMapper] (OW-17), like for every stage.
 */
class FieldFitHeuristicFallback : HeuristicFallbackStage {

    /** Stage-3 attempt with evidence; pure function of the context. */
    fun fallbackWithEvidence(
        context: FontResolutionContext,
        partialFamily: String?,
    ): Pair<ResolvedFont, HeuristicEvidence> {
        val height = context.fieldRect?.takeIf { it.height > 0f }?.height
        val raw = height?.let { GLYPH_BOX_FACTOR * it } ?: DEFAULT_NO_GEOMETRY_PT
        val size = raw.coerceIn(MIN_SIZE_PT, MAX_SIZE_PT)
        return ResolvedFont(
            sizePt = size,
            family = partialFamily,
            stage = ResolutionStage.HEURISTIC_FALLBACK,
        ) to HeuristicEvidence(fieldHeightPt = height, rawSizePt = raw)
    }

    override fun fallback(context: FontResolutionContext, partialFamily: String?): ResolvedFont =
        fallbackWithEvidence(context, partialFamily).first

    companion object {
        /** Glyph-box share of the line box: viewers fit auto-sized text at ≈70% height. */
        const val GLYPH_BOX_FACTOR = 0.7f

        /** Smallest size that stays readable in print. */
        const val MIN_SIZE_PT = 4f

        /** Beyond what single-line form text should reach. */
        const val MAX_SIZE_PT = 28f

        /** No geometry at all: the de-facto base text size of PDF viewers. */
        const val DEFAULT_NO_GEOMETRY_PT = 12f
    }
}
