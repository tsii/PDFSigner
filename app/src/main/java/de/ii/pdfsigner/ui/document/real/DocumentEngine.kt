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
import java.util.concurrent.atomic.AtomicBoolean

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
    fun open(context: Context, androidUri: Uri): RealDocumentSession? =
        (openWithOutcome(context, androidUri) as? Outcome.Opened)?.session

    /** [openWithOutcome] result: the session, or the failure class for the UI state. */
    sealed interface Outcome {
        data class Opened(val session: RealDocumentSession) : Outcome
        data object Missing : Outcome
        data object Corrupt : Outcome
    }

    /**
     * T13 (OW-46 + the masters' error states): the full heavy open — SAF stream read +
     * pdfbox parse + platform `PdfRenderer` construction — as one call the background
     * dispatcher runs, with the failure class the open state machine needs (missing vs
     * corrupt) instead of a null that conflates them.
     */
    fun openWithOutcome(context: Context, androidUri: Uri): Outcome {
        val appContext = context.applicationContext
        val opener = resolverOpener(appContext)
        val source = PdfBoxDocumentSource(opener)
        return try {
            val document: PdfBoxDocument = source.openDocument(CoreUri(androidUri.toString()))
            val pfd: ParcelFileDescriptor =
                appContext.contentResolver.openFileDescriptor(androidUri, "r")
                    ?: throw FileNotFoundException("not seekable: $androidUri")
            val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
            val session = RealDocumentSession(document, mediaBoxes, pfd)
            // F2 (R-F2-DOCLOSE loop-1): this close() may re-close a session that
            // AppGraph.releaseDocument() already closed — release closes `session`
            // but never clears OUR `current`, so the stale reference lands here on
            // the next open. RealDocumentSession.close() is IDEMPOTENT (closed-flag),
            // so this is a silent no-op for such a session, never a second
            // document.pdf.close() (the on-device "Document already closed" throw,
            // logcat 12-01 10:23:25.086, acc3_a37 — which aborted this fresh open
            // and was classified Corrupt before the fix).
            close()
            current = session
            Outcome.Opened(session)
        } catch (e: Exception) {
            source.close()
            android.util.Log.w(TAG, "cannot open document $androidUri: ${e.message}")
            // Classification for the masters' error states: a missing/inaccessible file
            // anywhere in the cause chain (the engine wraps read failures) is Missing;
            // anything else (readable but unparseable/unrenderable) is Corrupt.
            val missing = generateSequence<Throwable>(e) { it.cause }.any {
                it is FileNotFoundException || it is SecurityException
            }
            if (missing) Outcome.Missing else Outcome.Corrupt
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
    /**
     * T13 test seam: the Robolectric tier has no platform `PdfRenderer` (native
     * methods only); the unit tests inject a [de.ii.pdfsigner.ui.document.fake.FakeTileSource]
     * here so the REAL engine document + geometry drive the wiring tests.
     */
    tileSourceOverride: de.ii.pdfsigner.core.TileSource? = null,
) {
    val pageCount: Int get() = document.pageCount

    /** The REAL tile source for this session (created once, with the session's geometry). */
    val tileSource: de.ii.pdfsigner.core.TileSource = tileSourceOverride ?: PdfRendererTileSource(
        PlatformRendererDocument(pfd),
        mediaBoxes,
    )

    /**
     * F2 fix (R-F2-DOCLOSE review loop 1): guards [close] so the SECOND and later
     * close calls are silent no-ops. Production DOES double-close a session:
     * `AppGraph.releaseDocument()` closes it but never clears `DocumentEngine.current`,
     * so the next open's engine close re-closes the stale session.
     */
    private val closed = AtomicBoolean(false)

    /**
     * Releases renderer, descriptor and engine document — IDEMPOTENT (F2 fix, review
     * loop 1): the second and later calls are silent no-ops via the [closed] flag.
     * Before the fix the second call re-ran `document.pdf.close()` on the already-closed
     * engine document — the on-device "Document already closed" throw that aborted
     * the next open and surfaced as the Corrupt classification (logcat 12-01 10:23:25.086,
     * acc3_a37). The flag guards the whole release (renderer shutdown + descriptor +
     * engine document), so no component is released twice on any tier.
     */
    fun close() {
        if (!closed.compareAndSet(false, true)) return
        try {
            (tileSource as? PdfRendererTileSource)?.shutdown()
        } finally {
            try {
                pfd.close()
            } finally {
                document.pdf.close()
            }
        }
    }
}
