package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolvedFont
import de.ii.pdfsigner.core.ResolutionStage
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Evidence of a stage-2 attempt (D-F2-font): which runs were considered and which one
 * won — "evidence of which runs" for the chain witnesses.
 */
data class SurroundingTextEvidence(
    /** Page (0-based) whose runs were inspected. */
    val page: Int,
    /** Usable runs (`sizePt > 0`) found on the page. */
    val candidateRuns: Int,
    /** The run nearest to the field rectangle; `null` when none exists. */
    val nearestRun: TextRun?,
    /** Rectangle-to-rectangle separation of [nearestRun] from the field rect, in pt. */
    val nearestDistancePt: Float?,
) {
    override fun toString(): String =
        "stage2 page=$page candidates=$candidateRuns nearest=" +
            (nearestRun?.let { r ->
                "'${r.text}' ${r.sizePt}pt ${r.family ?: "?"} @ ${"%.1f".format(nearestDistancePt)}pt"
            } ?: "none")
}

/** Stage-2 outcome with inspectable evidence (see [SurroundingTextRuns]). */
sealed class Stage2Outcome {

    /** A run was found; [font] carries [ResolutionStage.SURROUNDING_TEXT]. */
    data class Inferred(val font: ResolvedFont, val evidence: SurroundingTextEvidence) : Stage2Outcome()

    /** No usable run (empty/curved-text page, or no field rectangle to locate them). */
    data class NoUsableRuns(val evidence: SurroundingTextEvidence) : Stage2Outcome()
}

/**
 * **Stage 2** of the three-stage font resolution (duty D-F2-font, T6 stages 2–3): infer
 * the field's font from the text runs surrounding its rectangle.
 *
 * Engine-independent by design: the runs are supplied by [runsOn] (the pdfbox-android
 * implementation `PdfBoxTextRuns` in `:pdfbox` produces them via `PDFTextStripper`).
 *
 * ## Nearest-run metric (ONE documented metric)
 *
 * The chosen run is the one with the smallest **rectangle-to-rectangle minimum
 * Euclidean separation** from the field rectangle ([separation]):
 * `0` when the boxes intersect (or touch), otherwise
 * `√(gapX² + gapY²)` with `gapX`/`gapY` the per-axis gaps between the boxes.
 * Justification (why this one metric): it is *rotation-of-axes-agnostic* (labels can sit
 * above, below, left or right of a field — a Manhattan or per-axis metric would bias
 * toward one direction), it treats a run that *overlaps* the field (common: labels set
 * inside/atop the widget box, see the OW-26 fixture overlap) as "nearest possible", and
 * it is insensitive to run length (only true box extents matter). Tie-break: the first
 * run in page order wins (stable, deterministic).
 *
 * ## Resolution rules
 *
 * - runs with `sizePt <= 0` or NaN are not usable evidence and are filtered out;
 * - the **size** comes from the nearest run;
 * - the **family** is the stage-1 [FontResolutionContext.declaredFont] family when the
 *   declaration named a typeface but no usable size (that partial declaration is
 *   stronger evidence for the *face* than the surroundings; only the size needed
 *   inferring) — otherwise the nearest run's family;
 * - no usable run, or no field rectangle to locate runs with → stage 3.
 */
class SurroundingTextRuns(
    private val runsOn: (page: Int) -> List<TextRun>,
) : SurroundingTextStage {

    /**
     * Stage-2 attempt with full evidence. Pure function of the context and the runs —
     * no engine, no I/O (the engine lives behind [runsOn]).
     */
    fun inferWithEvidence(context: FontResolutionContext, partialFamily: String?): Stage2Outcome {
        val fieldRect = context.fieldRect
            ?: return Stage2Outcome.NoUsableRuns(
                SurroundingTextEvidence(context.page, 0, null, null),
            )

        val candidates = runsOn(context.page).filter { it.sizePt > 0f && !it.sizePt.isNaN() }
        if (candidates.isEmpty()) {
            return Stage2Outcome.NoUsableRuns(
                SurroundingTextEvidence(context.page, 0, null, null),
            )
        }

        var nearest = candidates.first()
        var nearestDistance = separation(nearest.rect, fieldRect)
        for (run in candidates.drop(1)) {
            val d = separation(run.rect, fieldRect)
            if (d < nearestDistance) {
                nearest = run
                nearestDistance = d
            }
        }

        val family = partialFamily ?: nearest.family
        return Stage2Outcome.Inferred(
            font = ResolvedFont(
                sizePt = nearest.sizePt,
                family = family,
                stage = ResolutionStage.SURROUNDING_TEXT,
            ),
            evidence = SurroundingTextEvidence(
                page = context.page,
                candidateRuns = candidates.size,
                nearestRun = nearest,
                nearestDistancePt = nearestDistance,
            ),
        )
    }

    override fun inferFromSurroundingText(
        context: FontResolutionContext,
        partialFamily: String?,
    ): ResolvedFont? = when (val outcome = inferWithEvidence(context, partialFamily)) {
        is Stage2Outcome.Inferred -> outcome.font
        is Stage2Outcome.NoUsableRuns -> null
    }

    companion object {
        /**
         * The ONE nearest-run metric (documented above): minimum Euclidean separation of
         * two axis-aligned rectangles — `0` when they intersect, else `√(gapX²+gapY²)`.
         */
        fun separation(a: PdfRect, b: PdfRect): Float {
            val gapX = max(0f, max(a.left - b.right, b.left - a.right))
            val gapY = max(0f, max(a.bottom - b.top, b.bottom - a.top))
            return sqrt(gapX * gapX + gapY * gapY)
        }
    }
}
