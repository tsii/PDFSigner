package de.ii.pdfsigner.saveshare

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * T10 (duty D-F5-share, share half) — hands exported PDF bytes to the **system share
 * sheet** (`ACTION_SEND` + `application/pdf`), with **no permission** (N7): the bytes
 * are staged into the app's PRIVATE cache and exposed through a
 * [FileProvider] `content://` grant (`grantUriPermissions`), never through a
 * world-readable file path.
 *
 * **FileProvider wiring (additive manifest entries, this lane):**
 *  - manifest: `<provider android:name="androidx.core.content.FileProvider"
 *    android:authorities="${applicationId}.fileprovider" android:exported="false"
 *    android:grantUriPermissions="true">` with the
 *    `android.support.FILE_PROVIDER_PATHS` meta-data → `res/xml/file_paths.xml`;
 *  - `file_paths.xml` declares exactly one `<cache-path name="share" path="share/"/>`
 *    — the staging directory [STAGE_DIR_NAME]/[STAGE_PATH] below (the path-validity
 *    witness pins the XML ↔ staging-dir agreement);
 *  - the share intent carries `FLAG_GRANT_READ_URI_PERMISSION` so the receiving app
 *    can read the grant WITHOUT any permission of ours or of theirs.
 *
 * **T13 wiring:** `context.startActivity(Intent.createChooser(share.shareIntent(...), title))`
 * and `share.clearStaged()` after the sheet resolves (housekeeping; staged bytes are
 * share copies, the source of truth stays the saved/exported document).
 *
 * **Test seam:** [contentUri] is injectable because the app-module Robolectric tier
 * runs with resources OFF (T3R evidence: the merged minSdk-37 manifest cannot be
 * parsed by the Robolectric sandbox with resources included) — `FileProvider`
 * resolution needs the manifest provider entry through `PackageManager`, which that
 * tier cannot serve. The production default is exercised on the emulator tier
 * (T13/T14); the Robolectric witness pins everything else (staging location, intent
 * contract, file_paths.xml consistency — `SaveShareWitnessTest`).
 */
class ShareSender(
    private val context: Context,
    private val contentUri: (File) -> Uri = { staged ->
        FileProvider.getUriForFile(context, defaultAuthority(context), staged)
    },
) {

    /**
     * Stages [bytes] under `cacheDir/<STAGE_PATH>` (the FileProvider cache-path scope)
     * and returns the `ACTION_SEND` share intent: type `application/pdf`, the
     * `EXTRA_STREAM` content grant, `FLAG_GRANT_READ_URI_PERMISSION`.
     *
     * The staged file name is the export's suggested name ([ExportNaming] — sanitized,
     * mode-suffixed) when [fileName] has no `.pdf` extension, otherwise [fileName]
     * itself (already a full suggested name from the payload).
     */
    fun shareIntent(fileName: String, bytes: ByteArray): Intent {
        val stageDir = File(context.cacheDir, STAGE_PATH).apply { mkdirs() }
        val staged = File(stageDir, stageName(fileName)).apply { writeBytes(bytes) }
        return Intent(Intent.ACTION_SEND).apply {
            type = ExportNaming.PDF_MIME
            putExtra(Intent.EXTRA_STREAM, contentUri(staged))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    /** Deletes every staged share file (T13 calls after the share sheet resolves). */
    fun clearStaged() {
        File(context.cacheDir, STAGE_PATH).deleteRecursively()
    }

    /** The staged file must always be a .pdf with a sane name (share target UIs show it). */
    private fun stageName(fileName: String): String {
        val cleaned = fileName.trim().ifEmpty { ExportNaming.DEFAULT_STEM }
        val lowered = cleaned.lowercase()
        return if (lowered.endsWith(ExportNaming.PDF_EXTENSION)) cleaned else cleaned + ExportNaming.PDF_EXTENSION
    }

    companion object {
        /** The `<provider>` authority in the manifest: `${applicationId}.fileprovider`. */
        fun defaultAuthority(context: Context): String = context.packageName + AUTHORITY_SUFFIX

        /** Authority suffix of the FileProvider declaration (additive manifest entry). */
        const val AUTHORITY_SUFFIX = ".fileprovider"

        /** `name` attribute of the `<cache-path>` entry in `res/xml/file_paths.xml`. */
        const val STAGE_DIR_NAME = "share"

        /** `path` attribute of the `<cache-path>` entry in `res/xml/file_paths.xml`. */
        const val STAGE_PATH = "share/"
    }
}
