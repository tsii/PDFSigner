package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.OpenedDocument
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage

/**
 * Engine handle for one opened document: the port's [PDDocument] attached out-of-band to
 * the contract's [OpenedDocument] (see the contract KDoc in `core/DocumentSource.kt`).
 * Engine: pdfbox-android port 2.0.27.0 (PDFBox 2.0.27 lineage) — see reports/T2R.md.
 *
 * **Minimal load API for the surface lanes (T2 scope, per plan):** [pageCount] and
 * [mediaBox] — nothing else. Tiles are T3, forms are T5, export is T9.
 */
class PdfBoxDocument internal constructor(
    /** The URI the document was opened from (D-F1-import: SAF picker or share intent). */
    val uri: Uri,
    /** The underlying PDFBox engine object. Ownership sits with [PdfBoxDocumentSource]. */
    val pdf: PDDocument,
) {
    /** Total page count of the open document. */
    val pageCount: Int
        get() = pdf.getNumberOfPages()

    /**
     * The raw `MediaBox` of the 0-based page [pageIndex], expressed in **PDF user-space
     * coordinates** — units of 1/72 inch, origin bottom-left, y-axis pointing up — matching
     * the binding coordinate contract of [PdfRect] exactly (PDF user space *is* that space;
     * no conversion takes place). PDFBox resolves MediaBox inheritance from parent page
     * nodes. Values are pre-CropBox and pre-`/Rotate`: if the surface lane (T3) wants the
     * visible box or a rotated render space, it defines that policy — out of T2 scope.
     */
    fun mediaBox(pageIndex: Int): PdfRect {
        require(pageIndex in 0 until pageCount) {
            "pageIndex $pageIndex out of range for pageCount $pageCount"
        }
        val page: PDPage = pdf.getPage(pageIndex)
        val box = page.mediaBox
        return PdfRect(
            left = box.lowerLeftX,
            bottom = box.lowerLeftY,
            top = box.upperRightY,
            right = box.upperRightX,
        )
    }

    /** The cross-lane contract handle (uri + pageCount — the frozen surface of this doc). */
    fun asOpenedDocument(): OpenedDocument = OpenedDocument(uri, pageCount)

    /**
     * The initial [DocState] after opening (D-F1-import): page count populated, no fill
     * content. `currentPage = 0`; for `pageCount = 0` the contract permits only page 0.
     */
    fun initialDocState(): DocState = DocState(
        pageCount = pageCount,
        currentPage = 0,
        fieldValues = emptyMap(),
        inkStrokes = emptyList(),
        freeTexts = emptyList(),
        signaturePlacements = emptyList(),
    )
}
