package de.ii.pdfsigner.export

import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.forms.FillReceipt

/**
 * The detailed outcome of one export run — **additive on the implementation**
 * (`PdfBoxExporter.exportDetailed`), NOT on the frozen `Exporter` interface: the frozen
 * `export()` returns exactly [output]; everything else here is evidence the export lane
 * owes its callers (T10 share/save, T13 wiring) without touching the contract.
 */
data class ExportResult(
    /** The exported PDF bytes — identical to what the frozen `export()` returns. */
    val output: ByteArray,
    /** The mode the document was exported in (evidence). */
    val mode: ExportMode,
    /** One receipt per applied field fill (from the :forms engine, incl. OW-38 flags). */
    val fills: List<FillReceipt>,
    /** Honest-loss markers: content the export could not render the standard way. */
    val warnings: List<ExportWarning>,
) {
    override fun equals(other: Any?): Boolean =
        other is ExportResult && other.mode == mode && other.fills == fills &&
            other.warnings == warnings && other.output.contentEquals(output)

    override fun hashCode(): Int =
        31 * (31 * mode.hashCode() + fills.hashCode()) + warnings.hashCode() +
            output.contentHashCode()
}

/**
 * Something in the state could not be exported the standard way and was handled with a
 * documented, non-silent fallback. Every variant names WHAT was degraded and WHY
 * (evidence rule) — the share lane can surface these to the user before the document
 * leaves the app.
 */
sealed interface ExportWarning {

    /**
     * **OW-38 decision (T9):** a text fill whose /DA is unusable for appearance
     * generation (no `Tf` operator — the :forms engine's raw-/V fallback fired,
     * `FillReceipt.rawValueFallback == true`) is **not bakeable in flatten mode**:
     * the value is kept as `/V` on the field (which stays in the AcroForm as data,
     * with its widget detached so no editable widget survives in the final PDF),
     * nothing is drawn, and this warning marks the field. Alternative rejected with
     * evidence: a manual text bake would have to INVENT a face (the declared /DA has
     * no font to render with), which corrupts export fidelity — the same reason the
     * :forms engine records deferrals instead of pretending a resolved font
     * (reports/T9R.md feed-forward #2: "surface a fallback or ExportException instead
     * of silent loss"; keep/skip/mark chosen per the seam's own honesty rule).
     */
    data class ValueNotBaked(
        /** Fully qualified name of the field whose value survives only as /V data. */
        val qualifiedName: String,
        /** Why nothing was baked (verbatim, evidence rule). */
        val reason: String,
    ) : ExportWarning

    /**
     * A free-text item's resolved [de.ii.pdfsigner.core.FreeTextItem.family] is not one
     * of the port's standard-14 Type1 faces, so it was rendered with Helvetica (the
     * standard viewer base face). Known standard-14 families map exactly; `null`
     * (unresolved, legacy items) is the contract-documented default-face case and also
     * maps to Helvetica — but silently, since the contract defines that fallback
     * (FreeTextItem KDoc); only an unmappable NON-null family raises this warning.
     */
    data class FontFamilyFallback(
        /** 0-based page of the item (with the resolved family in [family]). */
        val page: Int,
        /** The unresolvable family, verbatim. */
        val family: String,
        /** The face actually rendered with. */
        val renderedWith: String,
    ) : ExportWarning
}
