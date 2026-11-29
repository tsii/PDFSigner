package de.ii.pdfsigner.font

/**
 * Field-dict cues the AcroForm declares **besides** the `/DA` string (T6, stage 1 of
 * D-F2-font): the widget `Border` array and the `Q` (quadding) entry. They do not
 * determine font size or typeface, but they are declared properties of the field and are
 * captured here — as evidence and as input for stages 2–3 and the export lane (T9).
 *
 * ⚠️ The frozen [de.ii.pdfsigner.core.FontResolutionContext] carries no cue slot; the
 * caller keeps this object next to the [de.ii.pdfsigner.core.DeclaredFont] it derives.
 */
data class DeclaredFieldCues(
    /** `Border[0]`: horizontal corner radius in points, where declared. */
    val cornerRadiusPt: Float?,
    /** `Border[1]`: border width in points, where declared. */
    val borderWidthPt: Float?,
    /** `Q`: text justification; null when absent or out of range. */
    val quadding: FieldQuadding?,
) {
    companion object {
        /**
         * Builds the cues from raw field-dict values the engine lane extracts:
         * `border` = the PDF `Border` array `[r w dash…]`, `q` = the `Q` integer.
         * Unknown/absent/malformed values stay `null` (lenient, like the DA parser).
         */
        fun fromDictValues(border: List<Float>?, q: Int?): DeclaredFieldCues = DeclaredFieldCues(
            cornerRadiusPt = border?.getOrNull(0),
            borderWidthPt = border?.getOrNull(1),
            quadding = when (q) {
                0 -> FieldQuadding.LEFT
                1 -> FieldQuadding.CENTER
                2 -> FieldQuadding.RIGHT
                else -> null
            },
        )
    }
}

/** Text justification declared via the field-dict `Q` entry. */
enum class FieldQuadding {
    /** `Q 0` — left-justified (default when Q is absent). */
    LEFT,

    /** `Q 1` — centered. */
    CENTER,

    /** `Q 2` — right-justified. */
    RIGHT,
}
