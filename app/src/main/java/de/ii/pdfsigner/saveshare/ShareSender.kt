package de.ii.pdfsigner.saveshare

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.util.UUID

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
 * **SF-07 isolation:** each share is written below its own
 * `cache/share/<random UUID>/` child. A later share cannot enumerate or overwrite an
 * earlier share's directory; the single FileProvider `<cache-path path="share/"/>`
 * still covers the whole private tree without widening the provider scope.
 *
 * **T13 wiring:** `context.startActivity(Intent.createChooser(share.shareIntent(...), title))`
 * and `share.clearStaged()` after the sheet resolves (housekeeping; staged bytes are
 * share copies, the source of truth stays the saved/exported document). Cold app start
 * performs the same cleanup before any hand-over/restore.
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
     * Stages [bytes] under `cacheDir/<STAGE_PATH>/<random UUID>/` (inside the single
     * FileProvider cache-path scope) and returns the `ACTION_SEND` share intent: type
     * `application/pdf`, the `EXTRA_STREAM` content grant,
     * `FLAG_GRANT_READ_URI_PERMISSION`.
     *
     * The staged file name is the export's suggested name ([ExportNaming] — sanitized,
     * mode-suffixed) when [fileName] has no `.pdf` extension, otherwise [fileName]
     * itself (already a full suggested name from the payload). The random child is
     * created atomically; an existing child or any canonical path escape fails closed
     * rather than overwriting another share.
     */
    fun shareIntent(fileName: String, bytes: ByteArray): Intent {
        val stageRoot = File(context.cacheDir, STAGE_PATH)
        if (!stageRoot.isDirectory && !stageRoot.mkdirs() && !stageRoot.isDirectory) {
            throw IOException("Cannot create private share staging root")
        }
        val canonicalRoot = stageRoot.canonicalFile
        val shareDir = File(canonicalRoot, UUID.randomUUID().toString())
        if (!shareDir.mkdir()) {
            throw IOException("Cannot create isolated share staging directory")
        }

        try {
            val canonicalShareDir = shareDir.canonicalFile
            val staged = File(shareDir, stageName(fileName))
            val canonicalStaged = staged.canonicalFile
            val rootPrefix = canonicalRoot.path + File.separator
            if (!canonicalStaged.path.startsWith(rootPrefix) ||
                canonicalStaged.parentFile != canonicalShareDir
            ) {
                throw IOException("Staged share path escapes its isolated directory")
            }

            staged.writeBytes(bytes)
            return Intent(Intent.ACTION_SEND).apply {
                type = ExportNaming.PDF_MIME
                putExtra(Intent.EXTRA_STREAM, contentUri(staged))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        } catch (e: Exception) {
            // No URI is returned on failure; do not leave an unreachable private copy.
            shareDir.deleteRecursively()
            throw e
        }
    }

    /**
     * Deletes every staged share file. T13 calls this after the share sheet resolves
     * (completed or cancelled); process-scoped app start calls it to remove trees left
     * by process death, when no chooser callback can arrive.
     */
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
