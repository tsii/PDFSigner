package de.ii.pdfsigner.core

/**
 * The two export modes (D-F5-export-*):
 * - [FLATTENED_FINAL] — filled values and drawings are baked into the page content and
 *   are no longer editable form fields (D-F5-export-flat);
 * - [PREFILLED_EDITABLE_FORM] — text/checkbox values remain real, editable form fields;
 *   freehand signatures and free text are embedded as page annotations/content
 *   (D-F5-export-form).
 */
enum class ExportMode {
    FLATTENED_FINAL,
    PREFILLED_EDITABLE_FORM,
}

/**
 * Produces the exported PDF from the open document and the current fill state
 * (D-F5-export-flat, D-F5-export-form). Export is fully on-device (N4, N7).
 */
interface Exporter {
    /**
     * Exports the document at [uri] with all fill content from [state] applied, in the
     * given [mode], and returns the resulting PDF bytes. The caller (share/save lane,
     * D-F5-share) owns writing them to storage or the share sheet.
     * @throws ExportException on any rendering/embedding failure.
     */
    fun export(uri: Uri, state: DocState, mode: ExportMode): ByteArray
}

/** Failure of [Exporter.export]; the user-facing message must be i18n-ready (N6). */
class ExportException(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)
