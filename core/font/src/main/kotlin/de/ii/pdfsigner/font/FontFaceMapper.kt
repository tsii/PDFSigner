package de.ii.pdfsigner.font

/**
 * Maps an AcroForm **font resource name** (the `/DA` `Tf` name, e.g. `Helv`, `ZaDb`)
 * to the real typeface face it names (e.g. "Helvetica") — **OW-17**, duty D-F2-font.
 *
 * Stage 1 carries the raw `/DA` resource name through as the family; the mapping to a
 * real face happens at resolution time (T9R feed-forward: the resource name is resolved
 * by `COSName` lookup in the AcroForm `/DR` font dict — `acroForm.defaultResources
 * .getFont(name)` → `PDFont`). This interface is engine-independent: the pdfbox-android
 * implementation lives in `:pdfbox` (`PdfBoxFontFaceMapper`).
 *
 * [map] returns `null` when the name is unmapped (no `/DR`, or the name is missing from
 * it — T9R evidence: a `/DA` name missing from `/DR` leaves the widget appearance-less).
 * Callers keep the raw name in that case (lenient, evidence-preserving).
 */
fun interface FontFaceMapper {
    /** `Helv` → "Helvetica"; `null` when the document declares no such face. */
    fun map(resourceName: String): String?
}
