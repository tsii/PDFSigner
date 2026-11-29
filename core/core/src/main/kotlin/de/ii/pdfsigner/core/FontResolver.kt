package de.ii.pdfsigner.core

/**
 * The font properties declared by an AcroForm field, where present — **stage 1** of the
 * three-stage resolution (D-F2-font). Either component may be missing (null); a wholly
 * null [DeclaredFont] means the field carries no usable declaration and resolution
 * proceeds to stage 2.
 */
data class DeclaredFont(
    val name: String?,
    val sizePt: Float?,
)

/**
 * Input to a [FontResolver.resolve] call. [fieldRect] locates the field on the page so
 * stage 2 can inspect the nearest surrounding text runs; it is non-null for form
 * fields and may be null for free text, where the tapped position approximates it.
 */
data class FontResolutionContext(
    val page: Int,
    /** Widget/anchor rectangle in user-space coordinates; null if unknown. */
    val fieldRect: PdfRect?,
    /** Stage-1 input; null if the field declares nothing at all. */
    val declaredFont: DeclaredFont?,
)

/** Which stage of the three-stage resolution produced the result (D-F2-font). */
enum class ResolutionStage {
    /** 1. The field's declared font properties, where present. */
    DECLARED,

    /** 2. Inferred from the text runs surrounding the field rectangle. */
    SURROUNDING_TEXT,

    /** 3. Closest available heuristic fallback. */
    HEURISTIC_FALLBACK,
}

/**
 * The result of the three-stage font resolution (D-F2-font): the size and typeface the
 * filled text uses, plus the [stage] that produced them (kept as evidence for tests
 * and export fidelity checks).
 */
data class ResolvedFont(
    val sizePt: Float,
    /** Typeface family for rendering; null = implementation default face. */
    val family: String?,
    val stage: ResolutionStage,
)

/**
 * Three-stage font resolution so filled text blends into the page (D-F2-font,
 * D-F4-freetext):
 * 1. the field's declared font properties, where present ([DeclaredFont]);
 * 2. otherwise inferred from the **text runs surrounding the field rectangle**
 *    (nearest text objects on the page);
 * 3. otherwise the closest available heuristic fallback.
 */
interface FontResolver {
    fun resolve(context: FontResolutionContext): ResolvedFont
}
