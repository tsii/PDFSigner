package de.ii.pdfsigner.saveshare

import android.content.Context
import android.content.Intent
import android.net.Uri
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.export.ExportResult
import de.ii.pdfsigner.export.ExportWarning
import de.ii.pdfsigner.export.PdfBoxExporter

/**
 * T10 (duty D-F5-share) — the plumbing facade: **caller picks the mode → the export
 * engine produces the bytes → the bytes reach the SAF destination or the share
 * sheet.** Both modes flow through the same path; only the file-name suffix and the
 * destination differ:
 *
 * ```
 * DocState + mode ──► PdfBoxExporter.exportDetailed ──► SaveSharePayload
 *                                                        (bytes + warnings + suggested name)
 *                          │ save(uri, payload)  → SAF write (ContentResolver, "wt")
 *                          │ reSave(payload)     → SAF overwrite of the SAME Uri
 *                          │ shareIntent(payload)→ staged file + ACTION_SEND grant
 * ```
 *
 * The payload carries the export's [ExportWarning]s so the wiring lane (T13) can
 * surface honest-loss markers to the user **before the document leaves the app**
 * (e.g. OW-38 `ValueNotBaked` fields that survive only as `/V` data).
 *
 * **T13 wiring (the entry points this lane owes):**
 *  - S07 export dialog: mode radio → `engine.export(state, mode)`;
 *  - save: `ActivityResultContracts.CreateDocument(ExportNaming.PDF_MIME)` launched
 *    with `payload.suggestedFileName` → `engine.save(resultUri, payload)`;
 *    repeated saves of the same document go through `engine.reSave(payload)` (no
 *    picker — same Uri, overwrite semantics);
 *  - share: `startActivity(Intent.createChooser(engine.shareIntent(payload), title))`,
 *    then `shareSender.clearStaged()`.
 */
class SaveShareEngine(
    context: Context,
    private val exporter: PdfBoxExporter,
    /** The Uri of the OPEN document (D-F1-import source; the exporter re-reads it). */
    private val sourceUri: CoreUri,
    /** Display name of the open document (drives the suggested file names). */
    private val displayName: String,
    /** Test seam: the share staging (Robolectric tier injects the content-Uri factory —
     * the production default resolves through the FileProvider manifest entry, which
     * needs PackageManager resources this tier cannot serve; see [ShareSender]). */
    private val shareSender: ShareSender = ShareSender(context),
) {
    private val safSave = SafSave(context)

    /** OW-77: the remembered SAF target as a string (persisted with the session). */
    fun savedTargetString(): String? = safSave.savedTargetString()

    /** OW-77: restore the persisted SAF target after a cold process restart. */
    fun restoreSavedTarget(target: String) = safSave.restoreSavedTarget(Uri.parse(target))

    /** SF-02: no-target state before any document-bound restore (see AppGraph.onOpened). */
    fun clearSavedTarget() = safSave.clearSavedTarget()

    /** The remembered SAF target, if a save already happened (re-save without picker). */
    val hasSavedTarget: Boolean get() = safSave.savedTarget != null

    /** The full export result + the suggested destination file name for this mode. */
    fun export(state: DocState, mode: ExportMode): SaveSharePayload {
        val result = exporter.exportDetailed(sourceUri, state, mode)
        return SaveSharePayload(result, suggestedFileName(mode))
    }

    /** `original stem + mode suffix + .pdf` (ExportNaming; S07: `contract-signed.pdf`). */
    fun suggestedFileName(mode: ExportMode): String =
        ExportNaming.suggestedFileName(displayName, mode)

    /** The `ACTION_CREATE_DOCUMENT` intent for [payload]'s suggested name. */
    fun createDocumentIntent(payload: SaveSharePayload): Intent =
        safSave.createDocumentIntent(payload.suggestedFileName)

    /**
     * Writes [payload] to [target] (the CreateDocument result) via the ContentResolver
     * and takes the persistable grant; the SAME Uri is remembered for [reSave].
     */
    fun save(target: Uri, payload: SaveSharePayload): Uri = safSave.save(target, payload.bytes)

    /** Overwrites the remembered SAF destination (see [SafSave.reSave]). */
    fun reSave(payload: SaveSharePayload): Uri = safSave.reSave(payload.bytes)

    /** The system-share-sheet intent for [payload] (see [ShareSender.shareIntent]). */
    fun shareIntent(payload: SaveSharePayload): Intent =
        shareSender.shareIntent(payload.suggestedFileName, payload.bytes)

    /** Housekeeping after the share sheet resolves (see [ShareSender.clearStaged]). */
    fun clearStagedShares() = shareSender.clearStaged()
}

/**
 * One exported document ready to leave the app through either destination.
 * `bytes == result.output` byte-for-byte (the frozen `Exporter.export` contract).
 */
data class SaveSharePayload(
    /** The T9 detailed export result (additive API on the implementation). */
    val result: ExportResult,
    /** The suggested destination file name (original + mode suffix). */
    val suggestedFileName: String,
) {
    val mode: ExportMode get() = result.mode
    val bytes: ByteArray get() = result.output
    val warnings: List<ExportWarning> get() = result.warnings

    override fun equals(other: Any?): Boolean =
        other is SaveSharePayload &&
            other.suggestedFileName == suggestedFileName &&
            other.result == result

    override fun hashCode(): Int = 31 * suggestedFileName.hashCode() + result.hashCode()
}
