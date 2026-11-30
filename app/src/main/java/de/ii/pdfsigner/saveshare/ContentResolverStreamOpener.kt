package de.ii.pdfsigner.saveshare

import android.content.Context
import android.net.Uri
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import java.io.FileNotFoundException
import java.io.InputStream

/**
 * T10 (duty D-F5-share) — the Android side of [UriStreamOpener]: SAF/share/content
 * `Uri` → `ContentResolver.openInputStream` (D-F1-import, the single ingestion path).
 *
 * This is the same 3-line adapter `DocumentEngine` holds privately for document OPEN
 * (T3 wiring seam, untouched by this lane); T10 needs it twice — the exporter re-reads
 * the SOURCE document through it, and the reopened SAVED document (the T10 gate
 * witness) reads through it again. T13 may unify the two copies at wiring time; until
 * then this one stays additive and byte-identical in behaviour.
 */
fun resolverOpener(context: Context): UriStreamOpener = UriStreamOpener { uri: CoreUri ->
    context.contentResolver.openInputStream(Uri.parse(uri.value))
        ?: throw FileNotFoundException("no stream for ${uri.value}")
}
