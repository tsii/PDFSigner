package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.core.Uri
import java.io.IOException
import java.io.InputStream

/**
 * Opens a readable byte stream for a document [Uri] (D-F1-import).
 *
 * Core is JVM-only and the engine module (:pdfbox, an android library since the T2R port
 * swap) consumes this interface, so the Android side (app module) supplies the only
 * implementation needed in production: `ContentResolver.openInputStream(...)` wrapped
 * for both entry points of the duty —
 *  - **system file picker (SAF)**: `ActivityResultContracts.OpenDocument` returns a
 *    `content://` Uri;
 *  - **`application/pdf` share intent** (`ACTION_VIEW` / `ACTION_SEND`): `intent.data` /
 *    `EXTRA_STREAM` also resolve to a `content://` Uri through the same resolver.
 *
 * Both feed [PdfBoxDocumentSource] identically — there is exactly one ingestion path, and
 * it is a local stream: no network access is involved anywhere (N4, N7).
 */
fun interface UriStreamOpener {
    /**
     * Opens the content of [uri].
     * @throws IOException if the URI cannot be opened or read (the engine converts this
     * into [de.ii.pdfsigner.core.DocumentOpenException]).
     */
    @Throws(IOException::class)
    fun open(uri: Uri): InputStream
}
