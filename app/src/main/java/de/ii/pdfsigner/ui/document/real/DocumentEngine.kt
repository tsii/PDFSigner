package de.ii.pdfsigner.ui.document.real

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.PdfBoxDocument
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * T3 wiring seam (D-F1-import): one open document = one [RealDocumentSession]
 * (engine document + page geometry + the real [PdfRendererTileSource]).
 *
 * The full picker/share-in UI is T13's; this seam only consumes what the system already
 * hands over: the `content://` / `file://` Uri of an ACTION_VIEW / ACTION_SEND intent.
 * Both engine sides open the SAME document independently (this is by design):
 *  - **geometry + parsing** via [PdfBoxDocumentSource] (pdfbox-android port, T2R): the
 *    SAF stream is read fully into memory (N2 — see PdfBoxDocumentSource KDoc);
 *  - **tile rendering** via the platform `PdfRenderer` (OW-21) on a seekable
 *    [ParcelFileDescriptor] from the SAME Uri.
 *
 * The session is owned by the activity lifecycle: [close] on the previous session when
 * a new document opens, and on `onDestroy` when finishing.
 */
object DocumentEngine {

    /** The one open session, or null (no document handed over yet — T13 adds the picker UI). */
    @Volatile
    var current: RealDocumentSession? = null
        private set

    /** Adapter: SAF/content Uri → [UriStreamOpener] for the PDFBox engine (single ingestion path). */
    private fun resolverOpener(context: Context): UriStreamOpener = UriStreamOpener { uri ->
        context.contentResolver.openInputStream(Uri.parse(uri.value))
            ?: throw FileNotFoundException("no stream for ${uri.value}")
    }

    /**
     * Opens the document at [androidUri] and replaces any open session. Returns the new
     * session, or null when the Uri cannot be opened (caller surfaces an error state;
     * the exception is logged, not silently swallowed).
     */
    fun open(context: Context, androidUri: Uri): RealDocumentSession? {
        val appContext = context.applicationContext
        val opener = resolverOpener(appContext)
        val source = PdfBoxDocumentSource(opener)
        return try {
            val document: PdfBoxDocument = source.openDocument(CoreUri(androidUri.toString()))
            val pfd: ParcelFileDescriptor = appContext.contentResolver.openFileDescriptor(
                androidUri,
                "r",
            ) ?: throw FileNotFoundException("not seekable: $androidUri")
            val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
            val session = RealDocumentSession(document, mediaBoxes, pfd)
            close()
            current = session
            session
        } catch (e: Exception) {
            source.close()
            android.util.Log.w(TAG, "cannot open document $androidUri: ${e.message}")
            null
        }
    }

    /** Closes the open session, if any (idempotent). */
    fun close() {
        current?.close()
        current = null
    }

    private const val TAG = "DocumentEngine"
}

/**
 * One open real document for the surface: page count + MediaBoxes (T2R load API) plus
 * the platform-renderer tile source (OW-21). Everything closes together ([close]).
 */
class RealDocumentSession(
    val document: PdfBoxDocument,
    /** One MediaBox per page (PDF user space) — consumed by the surface layout (T3R). */
    val mediaBoxes: List<PdfRect>,
    /** Seekable descriptor for the platform renderer; owned here, closed with the session. */
    private val pfd: ParcelFileDescriptor,
) {
    val pageCount: Int get() = document.pageCount

    /** The REAL tile source for this session (created once, with the session's geometry). */
    val tileSource: PdfRendererTileSource = PdfRendererTileSource(
        PlatformRendererDocument(pfd),
        mediaBoxes,
    )

    /** Releases renderer, descriptor and engine document. Idempotent. */
    fun close() {
        try {
            tileSource.shutdown()
        } finally {
            try {
                pfd.close()
            } finally {
                document.pdf.close()
            }
        }
    }
}
