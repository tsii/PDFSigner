package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.core.DocumentOpenException
import de.ii.pdfsigner.core.DocumentSource
import de.ii.pdfsigner.core.OpenedDocument
import de.ii.pdfsigner.core.Uri
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import java.io.IOException

/**
 * [DocumentSource] implementation on Apache PDFBox 3 (D-F1-import).
 *
 * Both entry points of the duty — the system file picker (SAF, `content://` Uri) and the
 * `application/pdf` share intent (`ACTION_VIEW`/`ACTION_SEND`) — deliver content-resolver
 * streams through the injected [UriStreamOpener]; there is exactly one ingestion path
 * (`openDocument`) and it is purely local (N4, N7: no network permission anywhere).
 *
 * **Ownership model:** the app opens one document at a time (single [DocState] session),
 * so this source owns the engine object: each [openDocument] closes the previously open
 * document, and [close] releases it. Other lanes reach the engine out-of-band via
 * [current] (contract: the implementation attaches the PDDocument out-of-band, only the
 * page count is frozen cross-lane).
 *
 * Loading strategy (N2): the stream is read fully into memory and handed to PDFBox; PDFBox
 * 3 keeps its scratch buffers in RAM by default. Documents accessed via SAF/share are
 * typically form-sized; if T9 export ever needs scratch-file loading for huge documents,
 * swap `Loader.loadPDF(ByteArray)` for a file-backed variant — single call site here.
 */
class PdfBoxDocumentSource(
    private val opener: UriStreamOpener,
) : DocumentSource {

    private var currentDocument: PdfBoxDocument? = null

    /**
     * The currently open document (engine object, out-of-band attachment per the contract),
     * or null if none is open.
     */
    val current: PdfBoxDocument?
        get() = currentDocument

    /**
     * Primary entry point: opens the document at [uri] as a [PdfBoxDocument]. Closes and
     * replaces any previously opened document. The returned handle is owned by this source
     * (see [close]).
     *
     * @throws DocumentOpenException if the URI is unreadable or not a parseable PDF.
     */
    fun openDocument(uri: Uri): PdfBoxDocument {
        val bytes = try {
            opener.open(uri).use { it.readBytes() }
        } catch (e: IOException) {
            throw DocumentOpenException("Cannot read document at ${uri.value}", e)
        }
        val pdf: PDDocument = try {
            Loader.loadPDF(bytes)
        } catch (e: IOException) {
            throw DocumentOpenException("Document at ${uri.value} is not a readable PDF", e)
        }
        currentDocument?.pdf?.close()
        val document = PdfBoxDocument(uri, pdf)
        currentDocument = document
        return document
    }

    /**
     * Contract facade ([DocumentSource.open]): same open path, frozen cross-lane handle.
     * The engine object stays reachable via [current].
     */
    override fun open(uri: Uri): OpenedDocument {
        val document = openDocument(uri)
        return document.asOpenedDocument()
    }

    /** Releases the currently open document, if any (D-F6-session will call this on close). */
    fun close() {
        currentDocument?.pdf?.close()
        currentDocument = null
    }
}
