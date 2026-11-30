package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.pdmodel.font.PDType1Font

/**
 * The resolved render face of a free-text item (duty D-F4-freetext family semantics,
 * T7): [de.ii.pdfsigner.core.FreeTextItem.family] carries the RESOLVED/EFFECTIVE
 * typeface (already face-mapped by the free-text resolution, OW-55/OW-56). At export
 * time the family must become a real font object the port can draw with — the standard
 * Type1 faces the port ships metrics for (PDType1Font constants; the /DA face-mapping
 * evidence of OW-17/T6 is upstream of us: family arrives already mapped).
 *
 * Resolution policy (honest, no silent guessing):
 *  - a **standard-14 base name** (case/format-insensitive match on the PostScript
 *    name) maps to the exact face — no warning, whatever its spelling was;
 *  - `null` (unresolved legacy item) maps to Helvetica — the contract's own documented
 *    default-face handling (FreeTextItem KDoc: "consumers use their existing
 *    fallback"), so this is NOT a warning case;
 *  - an unmappable non-null family maps to Helvetica **with a
 *    [ExportWarning.FontFamilyFallback]** (never a guessed face: a family string the
 *    port cannot name is evidence of a resolution the export cannot reproduce
 *    faithfully — it must be visible).
 */
internal object FreeTextFaces {

    /** The resolved face: the port font, its PostScript name, and the warning case. */
    data class Face(
        val font: PDType1Font,
        /** PostScript name of [font] (for AP resource naming and warnings). */
        val name: String,
        /**
         * `true` only when a non-null [FreeTextFaces.resolve] family could not be
         * mapped (the caller raises `ExportWarning.FontFamilyFallback`).
         */
        val unmapped: Boolean,
    )

    /** The standard-14 table: normalized PostScript base name → face. */
    private val table: Map<String, PDType1Font> = mapOf(
        "helvetica" to PDType1Font.HELVETICA,
        "helvetica-bold" to PDType1Font.HELVETICA_BOLD,
        "helvetica-oblique" to PDType1Font.HELVETICA_OBLIQUE,
        "helvetica-boldoblique" to PDType1Font.HELVETICA_BOLD_OBLIQUE,
        "times-roman" to PDType1Font.TIMES_ROMAN,
        "times-bold" to PDType1Font.TIMES_BOLD,
        "times-italic" to PDType1Font.TIMES_ITALIC,
        "times-bolditalic" to PDType1Font.TIMES_BOLD_ITALIC,
        "courier" to PDType1Font.COURIER,
        "courier-bold" to PDType1Font.COURIER_BOLD,
        "courier-oblique" to PDType1Font.COURIER_OBLIQUE,
        "courier-boldoblique" to PDType1Font.COURIER_BOLD_OBLIQUE,
        "symbol" to PDType1Font.SYMBOL,
        "zapfdingbats" to PDType1Font.ZAPF_DINGBATS,
    )

    /** Resolves [family] per the class KDoc policy. */
    fun resolve(family: String?): Face {
        if (family == null) {
            // The contract's documented default-face case — not a warning.
            return Face(PDType1Font.HELVETICA, "Helvetica", unmapped = false)
        }
        val key = family.trim().lowercase().replace('_', '-').replace(' ', '-')
        val font = table[key] ?: return Face(
            PDType1Font.HELVETICA,
            "Helvetica",
            unmapped = true,
        )
        return Face(font, font.name, unmapped = false)
    }
}
