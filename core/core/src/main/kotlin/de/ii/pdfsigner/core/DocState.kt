package de.ii.pdfsigner.core

/**
 * The complete fill state of the opened document — the cross-lane heart of the app.
 *
 * **Coordinate contract (binding):** every geometric member of the fill content
 * ([InkStroke], [FreeTextItem], [SignaturePlacement]) is expressed in **PDF user-space
 * coordinates** (units 1/72", origin bottom-left, y up — see [PdfPoint]). Screen-space
 * conversion is owned exclusively by the document surface's single transform matrix.
 *
 * Lanes: the surface renders it (D-F1-multipage), the forms lane edits
 * [fieldValues] (D-F2-fields), the ink lane produces [inkStrokes] (D-F3-pen,
 * D-F3-styles), free text lands in [freeTexts] (D-F4-freetext), signature insertion in
 * [signaturePlacements] (D-F3-store), the session lane persists it (D-F6-session) and
 * the export lane consumes all of it (D-F5-export-flat, D-F5-export-form).
 */
data class DocState(
    /** Total page count of the opened document (fixed after open, D-F1-import). */
    val pageCount: Int,
    /** Currently displayed 0-based page index (quick jump, D-F1-multipage). */
    val currentPage: Int,
    /**
     * Form field values keyed by the field's fully qualified name (D-F2-fields).
     * Signature fields never appear here (D-F2-sigfield routes to the pen).
     */
    val fieldValues: Map<String, FieldValue>,
    /** Freehand ink strokes drawn on the document (D-F3-pen, D-F3-styles). */
    val inkStrokes: List<InkStroke>,
    /** Free-text items typed onto pages (D-F4-freetext). */
    val freeTexts: List<FreeTextItem>,
    /** Placed instances of the saved signature (D-F3-store). */
    val signaturePlacements: List<SignaturePlacement>,
) {
    init {
        require(pageCount >= 0)
        require(currentPage in 0 until maxOf(pageCount, 1)) {
            "currentPage $currentPage out of range for pageCount $pageCount"
        }
    }
}
