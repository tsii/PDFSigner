package de.ii.pdfsigner.forms

import de.ii.pdfsigner.pdfbox.PdfBoxDocument

/**
 * In-memory, per-editor-session A-/A+ text sizes for AcroForm text fields, keyed by
 * the fully qualified name (FR-13, wallclock ruling exec-9833d113 (a)):
 *
 *  - **IN-MEMORY ONLY.** The sizes live with the editor state of the open document;
 *    they are NOT part of [de.ii.pdfsigner.core.FieldValue] (that contract is
 *    untouched), NOT session-persisted and NO PSSE v4 state — nothing here changes
 *    any session or field-value format.
 *  - **Reopen resets.** When the document is closed, the editor calls [clearAll];
 *    on reopen every label shows the engine-computed default
 *    ([PdfBoxFormEngine.resolvedTextSize]) until the user steps A-/A+ again.
 *  - The retained size is applied through [PdfBoxFormEngine.fill]'s `textSizePt`
 *    parameter (the engine re-renders the /AP at the size and leaves the field's
 *    /DA untouched, so the document itself stays reset-clean).
 *
 * Pure Kotlin, no Android dependency; confined to the editor thread like the rest
 * of the fill state (not thread-safe — the UI owns mutation).
 */
class FormTextSizes {

    private val sizes = mutableMapOf<String, Float>()

    /** The size the user stepped to for [qualifiedName], or null before any tap. */
    fun retainedSizePt(qualifiedName: String): Float? = sizes[qualifiedName]

    /**
     * The editor-facing current size: the retained custom size when the user stepped
     * already, else the engine's computed default. This is what the S08 "N pt" label
     * shows on focus.
     */
    fun currentSizePt(
        document: PdfBoxDocument,
        qualifiedName: String,
        engine: PdfBoxFormEngine,
    ): Float = sizes[qualifiedName] ?: engine.resolvedTextSize(document, qualifiedName)

    /**
     * Records one A-/A+ step result. Non-sensical sizes are coerced into the ladder's
     * hard range ([TextSizeLadder.clamp]) rather than stored raw.
     */
    fun retain(qualifiedName: String, sizePt: Float) {
        sizes[qualifiedName] = TextSizeLadder.clamp(sizePt)
    }

    /** Removes one field's retained size (e.g. after a Done on an empty field). */
    fun remove(qualifiedName: String) {
        sizes.remove(qualifiedName)
    }

    /** Drops ALL retained sizes — the close/reopen reset (in-memory ruling). */
    fun clearAll() {
        sizes.clear()
    }
}
