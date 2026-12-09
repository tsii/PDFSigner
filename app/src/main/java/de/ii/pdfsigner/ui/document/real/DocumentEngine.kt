package de.ii.pdfsigner.ui.document.real

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import de.ii.pdfsigner.applog.AppLog
import de.ii.pdfsigner.core.DocumentOpenException
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.DocumentOpenLimits
import de.ii.pdfsigner.pdfbox.PdfBoxDocument
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * T3 wiring seam (D-F1-import): one open document = one [RealDocumentSession]
 * (engine document + page geometry + the real [PdfRendererTileSource]).
 *
 * The full picker/share-in UI is T13's; this seam only consumes what the system already
 * hands over: the `content://` / `file://` Uri of an ACTION_VIEW / ACTION_SEND intent.
 * Both engine sides open the SAME document independently (this is by design):
 *  - **geometry + parsing** via [PdfBoxDocumentSource] (pdfbox-android port, T2R): the
 *    SAF stream is bounded and PDFBox uses a finite mixed memory/scratch budget
 *    (SF-01 — see PdfBoxDocumentSource KDoc);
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
     * Reads [OpenableColumns.SIZE] only as an early rejection hint. Missing, negative,
     * malformed, or provider-thrown metadata is treated as unknown; the streaming cap
     * in [PdfBoxDocumentSource] remains the actual boundary.
     */
    private fun queryOpenableSize(context: Context, uri: Uri): Long? = try {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            val index = cursor.getColumnIndex(OpenableColumns.SIZE)
            if (index < 0 || cursor.isNull(index)) return@use null
            cursor.getLong(index).takeIf { it >= 0 }
        }
    } catch (_: Exception) {
        null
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

    /** Production overload: the shared SF-01 limits and app-private scratch directory. */
    fun openWithOutcome(context: Context, androidUri: Uri): Outcome =
        openWithOutcome(context, androidUri, DocumentOpenLimits.DEFAULT)

    /** Test/configuration seam: the same production path with a smaller limit policy. */
    internal fun openWithOutcome(
        context: Context,
        androidUri: Uri,
        limits: DocumentOpenLimits,
    ): Outcome {
        val appContext = context.applicationContext
        return openBounded(
            androidUri = androidUri,
            opener = resolverOpener(appContext),
            openPfd = { appContext.contentResolver.openFileDescriptor(androidUri, "r") },
            querySize = { queryOpenableSize(appContext, androidUri) },
            scratchDirectory = File(appContext.cacheDir, PDFBOX_SCRATCH_DIRECTORY),
            limits = limits,
        )
    }

    /**
     * T13 (OW-46 + the masters' error states): the full heavy open — bounded SAF stream
     * read + pdfbox parse + platform `PdfRenderer` construction — as one call the
     * background dispatcher runs, with the failure class the open state machine needs
     * (missing vs corrupt) instead of a null that conflates them.
     *
     * SF-01: the metadata preflight runs before either content-resolver open, parser and
     * page limits are enforced before MediaBox enumeration, and all fresh PFD/source
     * resources are closed on failure. OOM and stack-overflow boundaries map to Corrupt.
     */
    private fun openBounded(
        androidUri: Uri,
        opener: UriStreamOpener,
        openPfd: () -> ParcelFileDescriptor?,
        querySize: () -> Long?,
        scratchDirectory: File,
        limits: DocumentOpenLimits,
    ): Outcome {
        var source: PdfBoxDocumentSource? = null
        var pfd: ParcelFileDescriptor? = null
        return try {
            val declaredSize = querySize()
            if (declaredSize != null && declaredSize > limits.maxDocumentBytes) {
                AppLog.w(TAG, "document_exceeds_configured_byte_limit", null)
                return Outcome.Corrupt
            }
            source = PdfBoxDocumentSource(opener, scratchDirectory, limits)
            val document: PdfBoxDocument = source.openDocument(CoreUri(androidUri.toString()))
            // The source enforces this immediately after PDDocument.load; keep the app
            // seam defensive so a future source implementation cannot enumerate an
            // over-cap page tree.
            if (document.pageCount > limits.maxPages) {
                throw DocumentOpenException("Document exceeds the configured page limit")
            }
            pfd = openPfd()
                ?: throw FileNotFoundException("not seekable: $androidUri")
            val pageGeometries = (0 until document.pageCount).map { document.pageGeometry(it) }
            val mediaBoxes = pageGeometries.map { it.mediaBox }
            val session = RealDocumentSession(
                document = document,
                mediaBoxes = mediaBoxes,
                pfd = pfd,
                pageGeometries = pageGeometries,
            )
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
            runCatching { pfd?.close() }
            runCatching { source?.close() }
            AppLog.w(TAG, "document_open_failed", e)
            // Classification for the masters' error states: a missing/inaccessible file
            // anywhere in the cause chain (the engine wraps read failures) is Missing;
            // anything else (readable but unparseable/unrenderable) is Corrupt.
            val missing = generateSequence<Throwable>(e) { it.cause }.any {
                it is FileNotFoundException || it is SecurityException
            }
            if (missing) Outcome.Missing else Outcome.Corrupt
        } catch (e: OutOfMemoryError) {
            runCatching { pfd?.close() }
            runCatching { source?.close() }
            AppLog.w(TAG, "document_open_exhausted_memory", e)
            Outcome.Corrupt
        } catch (e: StackOverflowError) {
            runCatching { pfd?.close() }
            runCatching { source?.close() }
            AppLog.w(TAG, "document_open_exhausted_stack", e)
            Outcome.Corrupt
        }
    }

    /** Closes the open session, if any (idempotent). */
    fun close() {
        current?.close()
        current = null
    }

    internal const val PDFBOX_SCRATCH_DIRECTORY = "pdfbox-scratch"

    private const val TAG = "DocumentEngine"
}

/**
 * One open real document for the surface: page count + RAW MediaBoxes (T2R compatibility
 * API) + full [PageGeometry] per page (rotated/cropped visual mapping) plus the
 * platform-renderer tile source (OW-21). Everything closes together ([close]).
 */
class RealDocumentSession(
    val document: PdfBoxDocument,
    /** One RAW MediaBox per page (PDF user space) — compatibility surface (T3R). */
    val mediaBoxes: List<PdfRect>,
    /** Seekable descriptor for the platform renderer; owned here, closed with the session. */
    private val pfd: ParcelFileDescriptor,
    /**
     * T13 test seam: the Robolectric tier has no platform `PdfRenderer` (native
     * methods only); the unit tests inject a [de.ii.pdfsigner.ui.document.fake.FakeTileSource]
     * here so the REAL engine document + geometry drive the wiring tests.
     */
    tileSourceOverride: de.ii.pdfsigner.core.TileSource? = null,
    /**
     * Full per-page geometry (production). Null builds identity geometry from
     * [mediaBoxes] — the compatibility path for existing tests/fixtures.
     */
    pageGeometries: List<PageGeometry>? = null,
) {
    val pageCount: Int get() = document.pageCount

    /** Full per-page geometry (identity for compatibility-constructed sessions). */
    val pageGeometries: List<PageGeometry> =
        pageGeometries ?: mediaBoxes.map { PageGeometry.identity(it) }

    init {
        require(this.pageGeometries.size == pageCount) {
            "pageGeometries (${this.pageGeometries.size}) and pageCount ($pageCount) disagree"
        }
    }

    /** The REAL tile source for this session (created once, with the session's geometry). */
    val tileSource: de.ii.pdfsigner.core.TileSource = tileSourceOverride ?: PdfRendererTileSource(
        document = PlatformRendererDocument(pfd),
        mediaBoxes = mediaBoxes,
        pageGeometries = this.pageGeometries,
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
