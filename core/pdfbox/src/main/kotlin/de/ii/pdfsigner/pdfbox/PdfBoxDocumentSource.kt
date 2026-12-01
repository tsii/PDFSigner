package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.core.DocumentOpenException
import de.ii.pdfsigner.core.DocumentSource
import de.ii.pdfsigner.core.OpenedDocument
import de.ii.pdfsigner.core.Uri
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.IOException

/**
 * [DocumentSource] implementation on the **pdfbox-android port** (D-F1-import).
 *
 * Engine (T2R swap, evidence reports/T2R.md): `com.tom-roush:pdfbox-android:2.0.27.0` —
 * the Tom Roush Android port of Apache PDFBox 2.0.27, Apache-2.0, AWT-free bytecode
 * (the port replaces java.awt with its own shims). T2 proved plain PDFBox 3.0.8 cannot
 * even load a PDF on Android (`NoClassDefFoundError: java/awt/Point` in
 * `PDDocument.<clinit>`).
 *
 * **Android startup requirement of the port (production):** the app must call
 * `com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(appContext)` once at startup
 * — the port loads its font resources (standard-14 AFM metrics, glyph lists) exclusively
 * through the Android AssetManager. This class stays free of any android.* reference: the
 * init call belongs to the app module (documented here so T13/T14 wiring knows).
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
 * Loading strategy (N2): the stream is read fully into memory and handed to the port;
 * `MemoryUsageSetting.setupMainMemoryOnly()` is the default. Documents accessed via
 * SAF/share are typically form-sized; if T9 export ever needs scratch-file loading for
 * huge documents, swap `PDDocument.load(ByteArray)` for the `MemoryUsageSetting`-backed
 * variant — single call site here.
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
            PDDocument.load(bytes)
        } catch (e: IOException) {
            throw DocumentOpenException("Document at ${uri.value} is not a readable PDF", e)
        }
        // Defense-in-depth best-effort replacement cleanup (R-F2-DOCLOSE, review loop 1
        // honest re-labelling): production NEVER reaches this close with a stale handle
        // — DocumentEngine.openWithOutcome builds a FRESH PdfBoxDocumentSource per open
        // (DocumentEngine.kt:66), so `currentDocument` is always null here on entry. The
        // on-device F2 double-close was NOT here (the original lane a2 misdiagnosis): it
        // was the SECOND RealDocumentSession.close() on the stale DocumentEngine.current
        // — releaseDocument closes the session without clearing the engine reference —
        // fixed at the session (closed-flag, DocumentEngine.kt). This runCatching stays
        // as harmless tolerance for SAME-SOURCE reuse only (JVM witnesses, D-F6-era
        // wiring): a stale already-closed previous document may never abort a fresh open
        // (the new document is already loaded above).
        runCatching { currentDocument?.pdf?.close() }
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
