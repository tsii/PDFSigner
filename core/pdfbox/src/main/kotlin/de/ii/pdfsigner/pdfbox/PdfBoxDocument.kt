package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.OpenedDocument
import de.ii.pdfsigner.core.PageGeometry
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
     * nodes. Values are pre-CropBox and pre-`/Rotate`: this compatibility API keeps its
     * original raw semantics; callers that need the visible rotated/cropped space use
     * [pageGeometry].
     */
    fun mediaBox(pageIndex: Int): PdfRect {
        require(pageIndex in 0 until pageCount) {
            "pageIndex $pageIndex out of range for pageCount $pageCount"
        }
        return pdf.getPage(pageIndex).mediaBox.toPdfRect()
    }

    /**
     * The complete page geometry for [pageIndex]: inherited MediaBox, effective inherited
     * CropBox (intersected with the MediaBox), normalized `/Rotate` and `/UserUnit`.
     * This is the single extraction seam for the shared visual mapping.
     */
    fun pageGeometry(pageIndex: Int): PageGeometry {
        require(pageIndex in 0 until pageCount) {
            "pageIndex $pageIndex out of range for pageCount $pageCount"
        }
        return pdf.getPage(pageIndex).toPageGeometry()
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

/** Raw PDRectangle -> contract user-space rect (same y-up convention). */
internal fun com.tom_roush.pdfbox.pdmodel.common.PDRectangle.toPdfRect(): PdfRect =
    PdfRect(
        left = lowerLeftX,
        bottom = lowerLeftY,
        top = upperRightY,
        right = upperRightX,
    )

/**
 * The single PDFBox -> [PageGeometry] extraction path (also used by text-run
 * extraction, so both consumers see exactly the same inherited boxes/rotation/UserUnit).
 * CropBox is inherited by the port's page implementation; PageGeometry applies the
 * PDF-rule intersection with the MediaBox.
 */
internal fun PDPage.toPageGeometry(): PageGeometry =
    PageGeometry(
        mediaBox = mediaBox.toPdfRect(),
        cropBox = cropBox.toPdfRect(),
        rotation = rotation,
        userUnit = userUnit,
    )
