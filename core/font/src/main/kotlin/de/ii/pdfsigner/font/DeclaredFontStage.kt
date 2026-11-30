package de.ii.pdfsigner.font

import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.ResolvedFont
import de.ii.pdfsigner.core.ResolutionStage

/** Why stage 1 could not resolve the font (evidence for the stage-2 hand-off, T6). */
enum class DeclaredFontUnresolvedReason {
    /** The field/context declares nothing at all — no `/DA`-derived [de.ii.pdfsigner.core.DeclaredFont]. */
    NO_DECLARATION,

    /** A font resource name is declared, but no usable size operand (e.g. `/Helv Tf`). */
    MISSING_SIZE,

    /**
     * The declared size is `0` or negative — the PDF auto-size marker. It names no
     * concrete size, so stage 1 cannot resolve; the typeface (if declared) is preserved
     * as [Stage1Outcome.Unresolved.partialFamily].
     */
    NON_POSITIVE_SIZE,
}

/**
 * Outcome of the stage-1 attempt (duty D-F2-font, stage 1 of 3): either the field's
 * declared font properties resolve the font, or they resolve *nothing* and the
 * unresolved case is handed to stage 2 in a clean, inspectable shape.
 */
sealed class Stage1Outcome {

    /** Stage 1 resolved: [font] always carries [ResolutionStage.DECLARED]. */
    data class Resolved(val font: ResolvedFont, val evidence: String) : Stage1Outcome()

    /**
     * Stage 1 could not resolve. [partialFamily] preserves a declared font resource
     * name (even when the size is unusable) so stage 2/3 can still apply the declared
     * *typeface* and only infer the size. [evidence] names the input that failed.
     */
    data class Unresolved(
        val reason: DeclaredFontUnresolvedReason,
        val partialFamily: String?,
        val evidence: String,
    ) : Stage1Outcome()
}

/**
 * **Stage 1** of the three-stage font resolution (duty D-F2-font): resolve a field's
 * font from its DECLARED properties — the [de.ii.pdfsigner.core.DeclaredFont] the
 * caller derived from the field's AcroForm `/DA` string via [AcroFormDaParser].
 *
 * Resolution rules (per docs/PROJECT_DESCRIPTION.md §F2):
 * - declared name **and** a usable (`> 0`) size → resolved, stage [ResolutionStage.DECLARED];
 * - declared name but no size, or the auto-size marker `0`/negative → unresolved with
 *   the name preserved, so stage 2 (surrounding text runs) only needs to infer the size;
 * - no declaration at all → unresolved, clean hand-off to stage 2.
 *
 * Stages 2 and 3 are **not implemented here** — deferred behind T2R/T4b/T3R
 * (reports/T6.md); they are stubbed in [Stage2SurroundingTextStub.kt].
 */
class DeclaredFontStage {

    /**
     * Attempts stage-1 resolution. Pure function of the context — no engine, no I/O.
     * The [Stage1Outcome.Resolved.evidence] string records which input resolved the
     * font ("which stage resolved, from what input" per the FontResolver contract).
     */
    fun attempt(context: FontResolutionContext): Stage1Outcome {
        val declared = context.declaredFont
            ?: return Stage1Outcome.Unresolved(
                reason = DeclaredFontUnresolvedReason.NO_DECLARATION,
                partialFamily = null,
                evidence = "no declared font properties in context (field/page " +
                    "${context.page}/${context.fieldRect})",
            )

        val size = declared.sizePt
        return when {
            size == null -> Stage1Outcome.Unresolved(
                reason = DeclaredFontUnresolvedReason.MISSING_SIZE,
                partialFamily = declared.name,
                evidence = "declared font '${declared.name}' carries no size operand",
            )
            size <= 0f -> Stage1Outcome.Unresolved(
                reason = DeclaredFontUnresolvedReason.NON_POSITIVE_SIZE,
                partialFamily = declared.name,
                evidence = "declared size $size is the auto-size marker, no concrete size",
            )
            declared.name == null -> Stage1Outcome.Resolved(
                // OW-15 guard: unreachable via AcroFormDaParser (a Tf without a name is not
                // a declaration), but direct context callers can construct it — the size
                // alone still resolves, with a null family (implementation default face).
                font = ResolvedFont(sizePt = size, family = null, stage = ResolutionStage.DECLARED),
                evidence = "declared size=$size without a font name (OW-15 guard)",
            )
            else -> Stage1Outcome.Resolved(
                font = ResolvedFont(sizePt = size, family = declared.name, stage = ResolutionStage.DECLARED),
                evidence = "declared Tf: name=${declared.name} size=$size",
            )
        }
    }
}
