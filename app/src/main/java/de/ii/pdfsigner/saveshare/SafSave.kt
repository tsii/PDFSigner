package de.ii.pdfsigner.saveshare

import android.content.Context
import android.content.Intent
import android.net.Uri
import de.ii.pdfsigner.applog.AppLog
import java.io.FileNotFoundException
import java.io.OutputStream

/**
 * T10 (duty D-F5-share, save half) — saves exported PDF bytes to a **user-chosen**
 * location through the Storage Access Framework, with **no storage permission**:
 * `ACTION_CREATE_DOCUMENT` returns a `content://` Uri that is read/writable purely by
 * grant (N7: the app declares NO permission at all — the manifest audit witness pins
 * that).
 *
 * **Re-save overwrite semantics (same Uri):** [save] takes the persistable permission
 * on the destination (`takePersistableUriPermission` — the CreateDocument grant is
 * persistable, the SAF contract) and remembers the target; [reSave] then overwrites
 * the SAME Uri without the picker. Writes open the destination in mode `"wt"`
 * (write + TRUNCATE): a re-save fully replaces the previous export, it never
 * appends or merges (evidence: `SaveShareWitnessTest` — the second mode's bytes
 * replace the first's byte-for-byte).
 *
 * **T13 wiring (the entry point this lane owes the wiring lane):**
 * ```
 * val launcher = activity.registerForActivityResult(
 *     ActivityResultContracts.CreateDocument(ExportNaming.PDF_MIME)) { uri -> uri?.let { engine.save(it, payload) } }
 * launcher.launch(payload.suggestedFileName)   // or engine.createDocumentIntent(...) for manual Intents
 * ```
 */
class SafSave(private val context: Context) {

    /**
     * The destination the last [save] wrote; the [reSave] target. Survives within the
     * engine's lifetime; the persistable permission keeps the grant valid across
     * reboots (SAF semantics) — no stored-path, no permission needed (N7).
     */
    var savedTarget: Uri? = null
        private set

    /**
     * OW-77 (T13 session wiring): the remembered target as a string for the session —
     * persisted with the WIP so re-save survives a cold process restart.
     */
    fun savedTargetString(): String? = savedTarget?.toString()

    /** Restores the persisted save target (the OW-77 cold-restart re-save path). */
    fun restoreSavedTarget(target: Uri) {
        savedTarget = target
    }

    /**
     * SF-02: explicitly drops any in-memory target before a document is opened.
     * A freshly built engine starts null; this is the guard for the reusable-engine
     * case so a previous document's target can never authorise a write.
     */
    fun clearSavedTarget() {
        savedTarget = null
    }

    /**
     * The `ACTION_CREATE_DOCUMENT` intent for the suggested file name — T13 launches
     * it (directly or through `ActivityResultContracts.CreateDocument`).
     */
    fun createDocumentIntent(suggestedName: String): Intent =
        Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            type = ExportNaming.PDF_MIME
            putExtra(Intent.EXTRA_TITLE, suggestedName)
        }

    /**
     * Writes [bytes] to [target] (the CreateDocument result) and takes the persistable
     * grant so the SAME Uri stays writable later. Returns [target] (the new
     * [savedTarget]).
     *
     * @throws FileNotFoundException if the destination cannot be opened for writing;
     * @throws IOException if writing fails (the destination is left in an unspecified
     *         partial state — SAF gives no atomicity guarantees; the caller resurfaces
     *         the failure, never drops it silently).
     */
    fun save(target: Uri, bytes: ByteArray): Uri {
        writeTruncating(target, bytes)
        try {
            context.contentResolver.takePersistableUriPermission(
                target,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            // The save itself SUCCEEDED; only the long-term re-save grant is missing
            // (a non-persistable grant, e.g. a third-party target that opted out).
            // Not swallowed silently: logged here, and reSave fails loudly when the
            // grant has actually lapsed (the honest-loss rule).
            AppLog.w(TAG, "persistable_permission_refused", e)
        }
        savedTarget = target
        return target
    }

    /**
     * Overwrites the remembered [savedTarget] with [bytes] (no picker — the same
     * document, exported again, lands in the same place).
     *
     * @throws IllegalStateException if no [save] happened yet in this engine's lifetime;
     *         the caller must not guess a location.
     */
    fun reSave(bytes: ByteArray): Uri {
        val target = savedTarget ?: error("no saved target yet — call save(uri, bytes) first")
        writeTruncating(target, bytes)
        return target
    }

    /** `"wt"` = write + truncate: every save replaces the destination content. */
    private fun writeTruncating(target: Uri, bytes: ByteArray) {
        val stream: OutputStream = context.contentResolver.openOutputStream(target, WRITE_TRUNCATE)
            ?: throw FileNotFoundException("no writable stream for $target")
        stream.use {
            it.write(bytes)
            it.flush()
        }
    }

    private companion object {
        const val TAG = "SafSave"
        const val WRITE_TRUNCATE = "wt"
    }
}
