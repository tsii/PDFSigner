package de.ii.pdfsigner.forms

import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.ResolvedFont
import de.ii.pdfsigner.font.DeclaredFontUnresolvedReason

/**
 * One AcroForm field as the forms engine exposes it (duty D-F2-fields): the field's
 * identity, type, widget geometry (for the document-surface overlay), selectable
 * options and current value in the frozen [FieldValue] contract.
 */
data class FormField(
    /**
     * The field's **fully qualified name** (e.g. `form1.person.firstName`) — the exact
     * key [de.ii.pdfsigner.core.DocState.fieldValues] uses, per the FieldValue contract
     * (T9R feed-forward: qualified names are the contract keys, so re-apply and export
     * are lossless).
     */
    val qualifiedName: String,

    /** The AcroForm type, mapped onto the F2 scope. */
    val type: FormFieldType,

    /**
     * The field's widget rectangles in **PDF user-space coordinates** (coordinate
     * contract, see [PdfRect]) plus the 0-based page index each widget lives on.
     * The document surface's single transform matrix owns hit-testing — the engine
     * only provides this geometry (`-1` = page not determinable).
     */
    val widgets: List<FormWidget>,

    /**
     * Selectable options: a radio group's per-kid on-values (or /Opt export values),
     * a dropdown's option list; empty for text/checkbox/signature.
     */
    val options: List<String>,

    /**
     * The field's current value in the contract shape. `null` = unset (empty text, no
     * radio selection, no choice value). Signature fields always carry `null` — they
     * are never filled via [FieldValue]; tapping them opens the pen (D-F2-sigfield).
     */
    val value: FieldValue?,
)

/** The AcroForm field types in F2 scope (docs/PROJECT_DESCRIPTION.md §F2). */
enum class FormFieldType {
    TEXT,
    CHECKBOX,
    RADIO,
    DROPDOWN,
    SIGNATURE,
}

/** One widget of a [FormField]: page index + rectangle in PDF user space. */
data class FormWidget(
    val pageIndex: Int,
    val rect: PdfRect,
)

/**
 * Font-resolution evidence recorded for a **text** fill (duty D-F2-font stage 1,
 * "which stage resolved, from what input"). Text rendering must blend into the page:
 * the engine resolves via the merged [de.ii.pdfsigner.core.FontResolver] and records
 * the outcome; it never invents a fallback.
 */
sealed interface FontResolutionEvidence {

    /** A stage produced a font — [font.stage] carries the [de.ii.pdfsigner.core.ResolutionStage]. */
    data class Resolved(
        val font: ResolvedFont,
        /** Which input resolved it, verbatim from the stage (evidence rule). */
        val evidence: String,
    ) : FontResolutionEvidence

    /**
     * Stage 1 did not resolve (no usable declaration) and the merged resolver's
     * stages 2–3 are the documented T6 stubs (they throw — reports/T6.md). The engine
     * records the deferral with the stage-1 reason and hands the evidence on; it does
     * NOT pretend a heuristic font (that would corrupt export fidelity evidence).
     * When T6 lands stages 2–3, the same call path returns [Resolved] — no engine change.
     */
    data class DeferredToStages23(
        val stage1Reason: DeclaredFontUnresolvedReason,
        /** The declared typeface preserved from the field's /DA, if any (clean hand-off). */
        val partialFamily: String?,
        /** Why stage 1 failed, verbatim (evidence rule). */
        val evidence: String,
    ) : FontResolutionEvidence
}

/**
 * The record of one applied fill (evidence for tests and the T9 export lane): which
 * field got which contract value, plus font evidence for text fills.
 */
data class FillReceipt(
    val qualifiedName: String,
    val value: FieldValue,
    /** Text fills only; `null` for checkbox/radio/dropdown. */
    val fontResolution: FontResolutionEvidence?,
    /**
     * True only for a text fill that hit the **Tf-less-DA raw-/V fallback**: the
     * port's appearance generator rejected the field's /DA (no `Tf` font operator,
     * "font is null"), so the value was recorded raw as /V at COS level and
     * NeedAppearances(true) was set for viewers to regenerate the appearance
     * (reports/OW38.md, OW-38 / REVIEW_T5_forms finding 3). The T9 exporter treats
     * such fills as **nothing bakeable** in flatten mode — this flag is the seam
     * that distinguishes them.
     *
     * False (the default) = a normal applied fill, including normal font-resolution
     * deferrals ([FontResolutionEvidence.DeferredToStages23] concerns font evidence
     * only and says nothing about value application). Additive with a default, so
     * existing callers keep their current meaning unchanged.
     */
    val rawValueFallback: Boolean = false,
)

/**
 * Result of routing a tap on a form field (D-F2-fields / D-F2-sigfield): a signature
 * field opens the pen via the [de.ii.pdfsigner.core.SurfaceLayer.activatePen] contract
 * call; every other field hands the interaction back to the UI for value entry.
 */
sealed interface TapOutcome {

    /** The tap hit a signature field: the surface was told to open the pen. */
    data class PenActivated(val qualifiedName: String) : TapOutcome

    /** The tap hit a fillable field: the UI collects the value and calls the fill engine. */
    data class FillInteraction(val field: FormField) : TapOutcome
}
