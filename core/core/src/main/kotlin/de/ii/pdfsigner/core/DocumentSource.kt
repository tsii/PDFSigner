package de.ii.pdfsigner.core

/**
 * An opaque document URI as handed over by the Android system file picker (SAF) or the
 * `application/pdf` share intent (D-F1-import). Core is JVM-only, so the platform `Uri`
 * crosses this boundary as its string form (e.g. `content://...`, `file://...`);
 * the Android lane maps losslessly both ways.
 */
@JvmInline
value class Uri(val value: String)

/**
 * Contract handle for a successfully opened document (D-F1-import).
 * The implementation lane attaches the engine object (e.g. the PDFBox `PDDocument`)
 * out-of-band; the cross-lane contract only freezes what every lane needs:
 * the page count.
 */
data class OpenedDocument(
    val uri: Uri,
    val pageCount: Int,
)

/**
 * Ingests PDFs into the app from both entry points — system file picker (SAF) and
 * `application/pdf` share intent (D-F1-import). Opening must succeed for local,
 * on-device content without any network access (N4, N7).
 */
interface DocumentSource {
    /**
     * Opens the document at [uri] and returns the minimal handle ([OpenedDocument]).
     * @throws DocumentOpenException if the URI is unreadable or not a parseable PDF.
     */
    fun open(uri: Uri): OpenedDocument
}

/** Failure of [DocumentSource.open]; the user-facing message must be i18n-ready (N6). */
class DocumentOpenException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
