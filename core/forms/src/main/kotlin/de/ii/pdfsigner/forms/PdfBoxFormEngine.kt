package de.ii.pdfsigner.forms

import com.tom_roush.pdfbox.cos.COSInteger
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDNonTerminalField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FontResolutionContext
import de.ii.pdfsigner.core.FontResolver
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SurfaceLayer
import de.ii.pdfsigner.font.AcroFormDaParser
import de.ii.pdfsigner.font.DeclaredFontStage
import de.ii.pdfsigner.font.Stage1Outcome
import de.ii.pdfsigner.font.ThreeStageFontResolver
import de.ii.pdfsigner.pdfbox.PdfBoxDocument
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.round
import kotlin.math.roundToInt

/**
 * The AcroForm field engine (duty D-F2-fields + D-F2-sigfield) on the adopted
 * pdfbox-android port, reached through the [PdfBoxDocument] engine handle.
 *
 * Scope:
 *  - **Enumeration:** all AcroForm fields of the open document, flattened to
 *    fully-qualified-name keys, with widget geometry in PDF user space for the
 *    document-surface overlay (hit-testing stays the surface's single-transform job).
 *  - **Fill per type:** text (value set + stage-1 font resolution evidence via the
 *    merged [FontResolver]), checkbox (set + clear), radio (per-option select),
 *    dropdown (option select; the port's `PDChoice.getValueAsString()` bracket quirk
 *    `[Mrs]` is handled at this seam — the UI layer only ever sees unbracketed
 *    option strings, reports/T2R.md quirk (a)).
 *  - **Signature fields:** [onFieldTapped] routes a signature-field tap to the
 *    [SurfaceLayer.activatePen] contract call (D-F2-sigfield; T13 wires the real
 *    surface, T5 delivers the hook + test-double proof).
 *  - **Write-back for export:** [applyFieldValues] re-applies a filled
 *    [de.ii.pdfsigner.core.DocState.fieldValues] map to the PDDocument — the T9
 *    exporter consumes exactly this (reports/T9R.md feed-forward honored: qualified-name
 *    keys, appearance states kept export-ready).
 *  - **Text size (FR-13):** [resolvedTextSize] resolves a text field's default font
 *    size in PDF points (declared /DA size → surrounding-field inference → the design
 *    rule clamp); `fill`/`applyFieldValues` accept the retained editor size (A-/A+
 *    ladder over [TextSizeLadder], in-memory only per [FormTextSizes]) and bake it
 *    into the generated /AP appearance streams.
 *
 * T9R empirically proven traps wired into every fill (reports/T9R.md):
 *  1. `NeedAppearances=true` makes fill setters skip appearance generation → the
 *     engine forces `setNeedAppearances(false)` before any fill.
 *  2. A state-less checkbox (no /AP — the OW-22 form.pdf case) records /V but bakes
 *     nothing → the engine synthesizes on/off appearance states itself.
 *  3. Flatten bakes the widget's *current* appearance state, not /V → the engine
 *     refreshes each radio kid's /AS after selection and mirrors /D-only state dicts
 *     (some generators put states under /D) into /N.
 *  4. The choice bracket quirk stays inside this seam.
 */
class PdfBoxFormEngine(
    /** The merged three-stage resolver (T6); default is the production composition. */
    private val fontResolver: FontResolver = ThreeStageFontResolver(),
    /** Stage 1 run separately so its structured outcome becomes evidence. */
    private val declaredFontStage: DeclaredFontStage = DeclaredFontStage(),
) {

    // ------------------------------------------------------------------ enumeration

    /**
     * All AcroForm fields of [document] (D-F2-fields), flattened across the field tree
     * (non-terminal nodes are traversed, terminal fields mapped), each keyed by its
     * fully qualified name. Fields of an unknown/out-of-scope type are skipped, not
     * guessed.
     */
    fun enumerateFields(document: PdfBoxDocument): List<FormField> {
        val acroForm = document.pdf.documentCatalog.acroForm ?: return emptyList()
        val out = mutableListOf<FormField>()
        fun walk(field: PDField) {
            if (field is PDNonTerminalField) {
                field.children.forEach(::walk)
                return
            }
            val type = typeOf(field) ?: return
            out += formField(document, field, type)
        }
        acroForm.fields.forEach(::walk)
        return out
    }

    /**
     * The document's current form values in the frozen contract shape, keyed by fully
     * qualified name (the initial content of [de.ii.pdfsigner.core.DocState.fieldValues]).
     * Signature fields never appear (D-F2-sigfield); fields with no value are absent,
     * except checkboxes, whose checked/unchecked state is always well-defined.
     */
    fun readFieldValues(document: PdfBoxDocument): Map<String, FieldValue> =
        enumerateFields(document)
            .filter { it.type != FormFieldType.SIGNATURE && it.value != null }
            .associate { it.qualifiedName to it.value!! }

    // ------------------------------------------------------------------ fill engine

    /**
     * Applies one contract value to its field (D-F2-fields). The [qualifiedName] must
     * match the field's type (`FieldValue.Text` → text field, etc.); mismatches and
     * unknown names are rejected, never guessed.
     *
     * FR-13 (text fields): when [textSizePt] differs from the field's declared /DA
     * size (or the field declares an auto size), the port-generated /AP appearance
     * streams are re-rendered with the size operand rewritten to [textSizePt] — the
     * field's own /DA string stays untouched, so a document reopen re-resolves the
     * computed default (the in-memory sizes ruling: [FormTextSizes], no /V, no
     * session-format change).
     *
     * @param textSizePt explicit text size in PDF points (A-/A+ ladder result, bounds
     *         [TextSizeLadder.MIN_PT]..[TextSizeLadder.MAX_PT]); `null` = use the
     *         engine-computed value ([resolvedTextSize]) — the additive default.
     * @throws IllegalArgumentException unknown field, type mismatch, an option the
     *         field does not offer (radio on-value / dropdown option), or a non-positive
     *         [textSizePt].
     */
    fun fill(
        document: PdfBoxDocument,
        qualifiedName: String,
        value: FieldValue,
        textSizePt: Float? = null,
    ): FillReceipt {
        val acroForm = requireForm(document)
        // T9R trap 1: with NeedAppearances the fill setters skip appearance generation
        // and a later flatten bakes nothing. Force it off before any fill.
        acroForm.setNeedAppearances(false)
        val field = acroForm.getField(qualifiedName)
            ?: throw IllegalArgumentException("no AcroForm field with qualified name '$qualifiedName'")
        if (textSizePt != null && (textSizePt.isNaN() || textSizePt <= 0f)) {
            throw IllegalArgumentException("textSizePt must be a positive point size, got $textSizePt")
        }
        return when (value) {
            is FieldValue.Text -> fillText(document, field as? PDTextField
                ?: typeMismatch(qualifiedName, value), value,
                textSizePt ?: resolvedTextSizeOf(document.pdf, acroForm, field, qualifiedName))
            is FieldValue.Checkbox -> fillCheckbox(document.pdf, field as? PDCheckBox
                ?: typeMismatch(qualifiedName, value), value)
            is FieldValue.Radio -> fillRadio(field as? PDRadioButton
                ?: typeMismatch(qualifiedName, value), value)
            is FieldValue.Dropdown -> fillDropdown(field as? PDChoice
                ?: typeMismatch(qualifiedName, value), value)
        }
    }

    /**
     * Re-applies a filled [FieldValue] map to the document (write-back for the T9
     * exporter: `DocState.fieldValues` → engine → PDDocument). Keys are fully
     * qualified field names; the same [fill] rules apply per entry.
     */
    fun applyFieldValues(
        document: PdfBoxDocument,
        values: Map<String, FieldValue>,
        textSizes: Map<String, Float> = emptyMap(),
    ): List<FillReceipt> =
        values.map { (qualifiedName, value) ->
            fill(document, qualifiedName, value, textSizes[qualifiedName])
        }

    // ------------------------------------------------------------------ FR-13 text-size API

    /**
     * The RESOLVED default font size of a text field, in **PDF points** (the /DA `Tf`
     * operand's unit — the PDF space of the declaration; screen binding converts with
     * the document surface's single transform, where the widget-rect pt→px scale it
     * already exposes is exactly the conversion factor: px = pt · scale).
     *
     * Resolution chain (FR-13 semantics, UX paper §3):
     *  1. the field's **declared** /DA size — a usable (positive) `Tf` operand wins,
     *     `0`/negative is the PDF auto-size marker and is skipped;
     *  2. else the AcroForm's **default /DA** size (the declared fallback the fill
     *     engine also uses) when usable;
     *  3. else a **surrounding-text inference**: among the other text fields on the
     *     field's page that declare a usable /DA size, the size of the widget whose
     *     rectangle centre is NEAREST to this field's first widget (enumeration order
     *     breaks distance ties) — the deterministic stand-in for stage-2 runs;
     *  4. else the **design rule**: `clamp(round(widgetHeightPt · 0.7), 8, 24)`
     *     (reports/DESIGN_FORM_FIELDS.md §3; a field without a widget falls back to
     *     the 12 pt mid value).
     *
     * Purely a read: nothing in the document is modified.
     *
     * @throws IllegalArgumentException unknown qualified name or a non-text field.
     */
    fun resolvedTextSize(document: PdfBoxDocument, qualifiedName: String): Float {
        val acroForm = requireForm(document)
        val field = acroForm.getField(qualifiedName)
            ?: throw IllegalArgumentException("no AcroForm field with qualified name '$qualifiedName'")
        if (field !is PDTextField) {
            throw IllegalArgumentException(
                "field '$qualifiedName' is not a text field; a text size resolves only for text fields",
            )
        }
        return resolvedTextSizeOf(document.pdf, acroForm, field, qualifiedName)
    }

    // ------------------------------------------------------------------ signature tap hook

    /**
     * Routes a tap on the form field [qualifiedName] (D-F2-fields / D-F2-sigfield):
     * a signature field triggers the [SurfaceLayer.activatePen] contract call — the
     * pen opens directly on the document surface (T13 wires the real surface; the
     * duty's emulator witness lands with that wiring) — and every other field hands
     * back a [TapOutcome.FillInteraction] for the UI to collect the value.
     */
    fun onFieldTapped(
        document: PdfBoxDocument,
        qualifiedName: String,
        surface: SurfaceLayer,
    ): TapOutcome {
        val field = enumerateFields(document).firstOrNull { it.qualifiedName == qualifiedName }
            ?: throw IllegalArgumentException("no AcroForm field with qualified name '$qualifiedName'")
        return if (field.type == FormFieldType.SIGNATURE) {
            surface.activatePen()
            TapOutcome.PenActivated(qualifiedName)
        } else {
            TapOutcome.FillInteraction(field)
        }
    }

    // ------------------------------------------------------------------ per-type fill internals

    private fun fillText(
        document: PdfBoxDocument,
        field: PDTextField,
        value: FieldValue.Text,
        textSizePt: Float,
    ): FillReceipt {
        // Stage-1 font evidence (D-F2-font): parse the field's /DA (falling back to the
        // form's default /DA exactly like the engine does), resolve, record.
        val widget = field.widgets.firstOrNull()
        val da = field.defaultAppearance
        val declared = if (da.isNullOrBlank()) null else AcroFormDaParser.parse(da).toDeclaredFont()
        val context = FontResolutionContext(
            page = widget?.let { pageIndexOf(document.pdf, it) } ?: -1,
            fieldRect = widget?.let { widgetRect(it) },
            declaredFont = declared,
        )
        val evidence = resolveFontEvidence(context)
        // OW-38: true only when the raw-/V fallback below fired — the receipt must
        // distinguish it from a normal fill (incl. normal font deferrals) for T9.
        var rawValueFallback = false
        try {
            field.setValue(value.text)
        } catch (broken: IllegalArgumentException) {
            // A /DA unusable for appearance generation (e.g. colour-only, no Tf — proven
            // by the port: "font is null, check whether /DA entry is incomplete or
            // incorrect"). The VALUE is the user's data and must always apply: record /V
            // directly and set NeedAppearances so viewers regenerate the appearance on
            // open (the standard PDF fallback). T9 note: such a field has nothing to
            // bake in flatten mode — its /V persists for the editable mode. Every fill
            // re-forces NeedAppearances(false) at entry, so later fills keep generating.
            field.cosObject.setItem(COSName.V, COSString(value.text))
            requireAcroForm(field.acroForm).setNeedAppearances(true)
            rawValueFallback = true
        }
        // FR-13: the port generated the /AP from the field's /DA (or its auto-size
        // heuristic when the DA declared 0) — re-render the explicit size by rewriting
        // the `Tf` size operand inside the generated appearance streams. The field's
        // /DA string stays untouched (in-memory sizes ruling: a reopen re-resolves
        // the computed default); flatten later bakes exactly this patched /AP, so the
        // exported size and the editable-mode size cannot disagree.
        if (!rawValueFallback) applyTextSizeToAppearances(field, textSizePt)
        return FillReceipt(field.fullyQualifiedName, value, evidence, rawValueFallback)
    }

    // ------------------------------------------------------------------ FR-13 size internals

    /**
     * The resolved default for [field] ([resolvedTextSize] body; reused by the fill
     * path, which already knows the field and its AcroForm).
     */
    private fun resolvedTextSizeOf(
        pdf: PDDocument,
        acroForm: PDAcroForm,
        field: PDTextField,
        qualifiedName: String,
    ): Float {
        declaredTextSize(field.defaultAppearance)?.let { return it }
        declaredTextSize(acroForm.defaultAppearance)?.let { return it }
        surroundingTextSize(pdf, acroForm, field)?.let { return it }
        return designDefaultTextSize(field)
    }

    /** A usable (positive) `Tf` size declared in a /DA string; `0` = auto marker. */
    private fun declaredTextSize(da: String?): Float? {
        if (da.isNullOrBlank()) return null
        return AcroFormDaParser.parse(da).sizePt?.takeIf { size -> size > 0f }
    }

    /**
     * Surrounding-text inference (FR-13 step 3): the usable /DA size of the nearest
     * declared-size text-field widget on the field's own page, by rectangle-centre
     * distance (enumeration order = AcroForm order breaks ties deterministically).
     */
    private fun surroundingTextSize(pdf: PDDocument, acroForm: PDAcroForm, field: PDTextField): Float? {
        val myWidget = field.widgets.firstOrNull() ?: return null
        val myPage = pageIndexOf(pdf, myWidget)
        val myRect = widgetRect(myWidget)
        val centerX = (myRect.left + myRect.right) / 2f
        val centerY = (myRect.bottom + myRect.top) / 2f
        var bestSize = Float.NaN
        var bestDistance = Float.MAX_VALUE
        var matched = false
        for (other in acroForm.fields) {
            if (other === field || other !is PDTextField) continue
            val size = declaredTextSize(other.defaultAppearance) ?: continue
            for (widget in other.widgets) {
                if (pageIndexOf(pdf, widget) != myPage) continue
                val rect = widgetRect(widget)
                val dx = (rect.left + rect.right) / 2f - centerX
                val dy = (rect.bottom + rect.top) / 2f - centerY
                val distance = dx * dx + dy * dy
                if (!matched || distance < bestDistance) {
                    matched = true
                    bestDistance = distance
                    bestSize = size
                }
            }
        }
        return bestSize.takeIf { matched }
    }

    /**
     * The design rule (reports/DESIGN_FORM_FIELDS.md §3):
     * `clamp(round(widgetHeightPt · 0.7), 8, 24)`. A field without a widget (degenerate
     * AcroForm) falls back to the rule's mid value 12 pt.
     */
    private fun designDefaultTextSize(field: PDTextField): Float {
        val widgetHeightPt = field.widgets.firstOrNull()
            ?.let { widgetRect(it).height }
            ?: return DESIGN_DEFAULT_FALLBACK_PT
        val rounded = round(widgetHeightPt * 0.7f)
        return rounded.coerceIn(DESIGN_DEFAULT_MIN_PT, DESIGN_DEFAULT_MAX_PT)
    }

    /**
     * Rewrites the `size Tf` operand inside every generated appearance stream of
     * [field]'s widgets (normal-appearance entries; multi-widget fields get all of
     * them). Only the stream CONTENT is patched — the field's /DA string, the font
     * resource name and everything else stay verbatim, so the behavioural delta is
     * exactly the chosen point size.
     */
    private fun applyTextSizeToAppearances(field: PDTextField, textSizePt: Float) {
        for (widget in field.widgets) {
            val ap = widget.cosObject.getDictionaryObject(COSName.AP) as? COSDictionary ?: continue
            when (val normal = ap.getDictionaryObject(COSName.N)) {
                is COSStream -> patchTfSize(normal, textSizePt)
                is COSDictionary -> normal.values
                    .filterIsInstance<COSStream>()
                    .forEach { patchTfSize(it, textSizePt) }
            }
        }
    }

    /** The `/Tf` operator with its two operands (font name + size) in a stream. */
    private val TfSizeOperator = Regex("/(\\S+)\\s+[-+0-9.]+\\s+Tf")

    /** Formats a point size like a DA operand would (integral sizes without decimals). */
    private fun sizeOperand(sizePt: Float): String {
        val rounded = sizePt.roundToInt()
        return if (sizePt == rounded.toFloat()) rounded.toString()
        else String.format(java.util.Locale.ROOT, "%g", sizePt)
    }

    /**
     * Replaces the size operand of every `/Name size Tf` occurrence in [stream]'s
     * content. Regenerates the stream data unfiltered (appearance streams are written
     * plain in the port; any stale /Filter entry from a previous encoding is removed
     * alongside the data swap).
     */
    private fun patchTfSize(stream: COSStream, sizePt: Float) {
        val content = ByteArrayOutputStream().also { buffer ->
            stream.createInputStream().use { it.copyTo(buffer) }
        }.toByteArray()
        val text = String(content, Charsets.ISO_8859_1)
        if (TfSizeOperator.find(text) == null) return
        val patched = buildString {
            var cursor = 0
            for (match in TfSizeOperator.findAll(text)) {
                append(text, cursor, match.range.first)
                append("/").append(match.groupValues[1]).append(" ")
                append(sizeOperand(sizePt)).append(" Tf")
                cursor = match.range.last + 1
            }
            append(text, cursor, text.length)
        }
        val bytes = patched.toByteArray(Charsets.ISO_8859_1)
        stream.createRawOutputStream().use { it.write(bytes) }
        stream.setItem(COSName.LENGTH, COSInteger.get(bytes.size.toLong()))
        stream.removeItem(COSName.FILTER)
    }

    /** Stage-1 attempt + merged-resolver call, with the T6 stub deferral recorded. */    private fun resolveFontEvidence(context: FontResolutionContext): FontResolutionEvidence {
        return when (val stage1 = declaredFontStage.attempt(context)) {
            is Stage1Outcome.Resolved ->
                FontResolutionEvidence.Resolved(stage1.font, stage1.evidence)
            is Stage1Outcome.Unresolved -> try {
                // The merged resolver continues into stages 2–3. Today they are the
                // documented T6 stubs (they throw loudly, by design) — record the
                // deferral instead of pretending; when T6 lands them, this call simply
                // resolves and the evidence shape does not change.
                val font = fontResolver.resolve(context)
                FontResolutionEvidence.Resolved(font, "resolved beyond stage 1 by the merged resolver")
            } catch (stub: NotImplementedError) {
                FontResolutionEvidence.DeferredToStages23(
                    stage1Reason = stage1.reason,
                    partialFamily = stage1.partialFamily,
                    evidence = "${stage1.evidence}; stages 2–3 are the documented T6 stubs",
                )
            }
        }
    }

    private fun fillCheckbox(pdf: PDDocument, field: PDCheckBox, value: FieldValue.Checkbox): FillReceipt {
        val widget = field.widgets.firstOrNull()
            ?: throw IllegalArgumentException("checkbox '${field.fullyQualifiedName}' has no widget")
        // T9R trap 2: state-less checkbox (no /AP on/off states — the OW-22 form.pdf
        // case) records /V but bakes nothing. Synthesize the appearance states.
        val onName = ensureCheckboxAppearanceStates(pdf, field, widget)
        if (value.checked) field.check() else field.unCheck()
        // Explicit /AS: the exported/flattened state is the widget's CURRENT appearance
        // state (T9R trap 3 analog), so name it unambiguously after the fill.
        widget.cosObject.setItem(COSName.AS, COSName.getPDFName(if (value.checked) onName else OFF))
        return FillReceipt(field.fullyQualifiedName, value, null)
    }

    private fun fillRadio(field: PDRadioButton, value: FieldValue.Radio): FillReceipt {
        val options = radioOptions(field)
        if (value.onValue !in options) {
            throw IllegalArgumentException(
                "radio '${field.fullyQualifiedName}' offers $options, not '${value.onValue}'",
            )
        }
        // T9R trap 3: some third-party radios keep their on/off states under /D instead
        // of /N; mirror them so the appearance machinery, viewers and flatten find them.
        field.widgets.forEach(::mirrorDownStatesToNormal)
        field.setValue(value.onValue)
        // T9R trap 3: flatten bakes the widget's current appearance state, not /V —
        // refresh every kid's /AS so the selected kid shows its on-state.
        for (widget in field.widgets) {
            val kidOn = onStates(widget).firstOrNull()
            widget.cosObject.setItem(
                COSName.AS,
                COSName.getPDFName(if (kidOn == value.onValue) kidOn ?: OFF else OFF),
            )
        }
        return FillReceipt(field.fullyQualifiedName, value, null)
    }

    private fun fillDropdown(field: PDChoice, value: FieldValue.Dropdown): FillReceipt {
        val options = field.options
        if (options.isNotEmpty() && value.option !in options) {
            throw IllegalArgumentException(
                "dropdown '${field.fullyQualifiedName}' offers $options, not '${value.option}'",
            )
        }
        // T2R quirk (a): setValue takes the plain option; the bracket quirk lives only
        // in getValueAsString() and is handled at the READ seam (see valueOf).
        field.setValue(value.option)
        return FillReceipt(field.fullyQualifiedName, value, null)
    }

    // ------------------------------------------------------------------ enumeration internals

    private fun typeOf(field: PDField): FormFieldType? = when (field) {
        is PDTextField -> FormFieldType.TEXT
        is PDCheckBox -> FormFieldType.CHECKBOX
        is PDRadioButton -> FormFieldType.RADIO
        is PDChoice -> FormFieldType.DROPDOWN // PDComboBox and PDListBox alike (F2 scope)
        is PDSignatureField -> FormFieldType.SIGNATURE
        else -> null
    }

    private fun formField(document: PdfBoxDocument, field: PDField, type: FormFieldType): FormField =
        FormField(
            qualifiedName = field.fullyQualifiedName,
            type = type,
            widgets = field.widgets.map { widget ->
                FormWidget(pageIndex = pageIndexOf(document.pdf, widget), rect = widgetRect(widget))
            },
            options = when (type) {
                FormFieldType.RADIO -> radioOptions(field as PDRadioButton)
                FormFieldType.DROPDOWN -> (field as PDChoice).options
                else -> emptyList()
            },
            value = valueOf(field, type),
        )

    /**
     * The field's current value in the contract shape. The PDChoice read goes through
     * `getValue()` (the value LIST), never `getValueAsString()` — the latter renders
     * the list as `Arrays.toString` and would leak `"[Mrs]"` across the seam
     * (T2R quirk (a) / T9R trap 4; the UI layer never sees bracket format).
     */
    private fun valueOf(field: PDField, type: FormFieldType): FieldValue? = when (type) {
        FormFieldType.TEXT -> {
            val text = (field as PDTextField).valueAsString
            if (text.isNullOrEmpty()) null else FieldValue.Text(text)
        }
        FormFieldType.CHECKBOX -> checkboxValue(field as PDCheckBox)
        FormFieldType.RADIO -> {
            val onValue = (field as PDRadioButton).valueAsString
            if (onValue.isNullOrEmpty() || onValue == OFF) null else FieldValue.Radio(onValue)
        }
        FormFieldType.DROPDOWN ->
            (field as PDChoice).getValue().firstOrNull()?.let { FieldValue.Dropdown(it) }
        FormFieldType.SIGNATURE -> null // D-F2-sigfield: sig fields are never FieldValues
    }

    /**
     * Checkbox value read at COS level. The port's `isChecked()` misreads the OW-22
     * state-less case (`/V` = the NULL name, no /AP) as CHECKED (proven by the T5
     * fixture witness: expected Checkbox(false) but was Checkbox(true)) — the
     * evidence-correct read treats the null name and `Off` as unchecked and only a
     * real on-state name as checked.
     */
    private fun checkboxValue(field: PDCheckBox): FieldValue.Checkbox {
        val valueName = (field.cosObject.getDictionaryObject(COSName.V) as? COSName)?.name
        return FieldValue.Checkbox(valueName != null && valueName.isNotEmpty() && valueName != OFF)
    }

    /** Radio options: /Opt export values where declared, else the kids' on-states. */
    private fun radioOptions(field: PDRadioButton): List<String> {
        val opt = buttonOptValues(field)
        if (opt.isNotEmpty()) return opt
        return field.widgets.flatMap(::onStates).distinct()
    }

    /** `/Opt` of a button-type field read at COS level: string or name entries. */
    private fun buttonOptValues(field: PDField): List<String> {
        val opt = field.cosObject.getDictionaryObject(COSName.OPT) as? COSArray
            ?: return emptyList()
        return (0 until opt.size()).mapNotNull { i ->
            when (val entry = opt.get(i)) {
                is COSString -> entry.string
                is com.tom_roush.pdfbox.cos.COSName -> entry.name
                else -> null
            }
        }
    }

    /** On-state names of a widget: the non-`Off` keys of its /AP /N (then /D) dict. */
    private fun onStates(widget: PDAnnotationWidget): List<String> {
        val ap = widget.cosObject.getDictionaryObject(COSName.AP) as? COSDictionary
            ?: return emptyList()
        for (statesKey in listOf(COSName.N, COSName.D)) {
            val states = ap.getDictionaryObject(statesKey) as? COSDictionary ?: continue
            val on = states.keySet().map { it.name }.filter { it != OFF }
            if (on.isNotEmpty()) return on
        }
        return emptyList()
    }

    /** True when the widget's /AP /N (then /D) dict has an explicit `Off` state. */
    private fun hasOffState(widget: PDAnnotationWidget): Boolean {
        val ap = widget.cosObject.getDictionaryObject(COSName.AP) as? COSDictionary
            ?: return false
        for (statesKey in listOf(COSName.N, COSName.D)) {
            val states = ap.getDictionaryObject(statesKey) as? COSDictionary ?: continue
            if (states.keySet().any { it.name == OFF }) return true
        }
        return false
    }

    /**
     * T9R trap 3 mitigation: a radio kid whose states live only under `/D` gets them
     * mirrored into `/N` (the appearance machinery's lookup) — same dictionary, so no
     * duplication; `Off` keeps its meaning.
     */
    private fun mirrorDownStatesToNormal(widget: PDAnnotationWidget) {
        val ap = widget.cosObject.getDictionaryObject(COSName.AP) as? COSDictionary ?: return
        val down = ap.getDictionaryObject(COSName.D) as? COSDictionary ?: return
        val normal = ap.getDictionaryObject(COSName.N) as? COSDictionary
        if ((normal == null || normal.size() == 0) && down.size() > 0) {
            ap.setItem(COSName.N, down)
        }
    }

    /**
     * T9R trap 2 mitigation: synthesize on/off appearance states for a checkbox whose
     * widget lacks them, in the structure Acrobat writes (ZapfDingbats check glyph
     * under the /DA font, `Off` = empty). Returns the on-state name used.
     */
    private fun ensureCheckboxAppearanceStates(
        pdf: PDDocument,
        field: PDCheckBox,
        widget: PDAnnotationWidget,
    ): String {
        val existingOn = onStates(widget)
        if (existingOn.isNotEmpty() && hasOffState(widget)) return existingOn.first()

        val onName = existingOn.firstOrNull() ?: "Yes"
        // PDButton carries /DA only at COS level in 2.x (the typed getter is a PDVariableText
        // member) — read it directly, falling back to nothing.
        val da = (field.cosObject.getDictionaryObject(COSName.DA) as? COSString)?.string
        val parsed = if (da.isNullOrBlank()) null else AcroFormDaParser.parse(da)
        val fontName = parsed?.fontName?.takeIf { it.isNotBlank() } ?: "Helv"
        val sizePt = parsed?.sizePt?.takeIf { it > 0f }
            ?: (widgetRect(widget).height * 0.8f).coerceAtLeast(1f)

        // Check glyph: the MK/CA content when the DA font is a dingbats face (Acrobat's
        // pattern), else a plain "X" drawn with the declared face.
        val dingbats = fontName.contains("ZaDb", ignoreCase = true) ||
            fontName.contains("Dingbat", ignoreCase = true)
        val caText = checkboxCaption(widget).takeIf { dingbats } ?: "X"
        val font = if (dingbats) PDType1Font.ZAPF_DINGBATS else PDType1Font.HELVETICA
        val margin = (widgetRect(widget).height * 0.15f).coerceAtLeast(1f)

        val onStream = appearanceStream(
            pdf,
            content = "q BT /$fontName $sizePt Tf 0 g $margin $margin Td (${escape(caText)}) Tj ET Q",
            bbox = widgetRect(widget),
            resourceName = fontName,
            font = font,
        )
        val offStream = appearanceStream(pdf, content = "", bbox = widgetRect(widget),
            resourceName = fontName, font = font)

        val states = COSDictionary()
        states.setItem(COSName.getPDFName(onName), onStream)
        states.setItem(COSName.getPDFName(OFF), offStream)
        val appearance = PDAppearanceDictionary().apply {
            setNormalAppearance(PDAppearanceEntry(states))
        }
        widget.cosObject.setItem(COSName.AP, appearance)
        return onName
    }

    /** The widget's /MK /CA caption (Acrobat's check-glyph string), at COS level. */
    private fun checkboxCaption(widget: PDAnnotationWidget): String {
        val mk = widget.cosObject.getDictionaryObject(COSName.MK) as? COSDictionary
            ?: return "4"
        val ca = mk.getDictionaryObject(COSName.getPDFName("CA")) as? COSString
            ?: return "4"
        return ca.string ?: "4"
    }

    private fun appearanceStream(
        pdf: PDDocument,
        content: String,
        bbox: PdfRect,
        resourceName: String,
        font: PDType1Font,
    ): PDAppearanceStream {
        val stream = PDStream(pdf, ByteArrayInputStream(content.toByteArray(Charsets.ISO_8859_1)))
        return PDAppearanceStream(stream.cosObject).apply {
            setBBox(PDRectangle(bbox.left, bbox.bottom, bbox.width, bbox.height))
            resources = com.tom_roush.pdfbox.pdmodel.PDResources().apply {
                put(COSName.getPDFName(resourceName), font)
            }
        }
    }

    // ------------------------------------------------------------------ shared internals

    private fun requireForm(document: PdfBoxDocument): PDAcroForm =
        requireAcroForm(document.pdf.documentCatalog.acroForm)

    private fun requireAcroForm(acroForm: PDAcroForm?): PDAcroForm =
        acroForm ?: throw IllegalArgumentException("document has no AcroForm")

    private fun widgetRect(widget: PDAnnotationWidget): PdfRect {
        val r: PDRectangle = widget.rectangle
        return PdfRect(left = r.lowerLeftX, bottom = r.lowerLeftY, top = r.upperRightY, right = r.upperRightX)
    }

    /**
     * 0-based page index of a widget, resolved by scanning the pages' /Annots by object
     * identity (works for merged field+widget dicts and kid widgets alike; no reliance
     * on a /P entry). `-1` when not determinable.
     */
    private fun pageIndexOf(pdf: PDDocument, widget: PDAnnotationWidget): Int {
        val target = widget.cosObject
        for (i in 0 until pdf.numberOfPages) {
            val page: PDPage = pdf.getPage(i)
            if (page.annotations.any { it.cosObject === target }) return i
        }
        return -1
    }

    /** Escapes a literal for a PDF string operator operand. */
    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")

    private companion object {
        const val OFF = "Off"

        /** Design-rule clamp bounds (reports/DESIGN_FORM_FIELDS.md §3), in pt. */
        const val DESIGN_DEFAULT_MIN_PT = 8f
        const val DESIGN_DEFAULT_MAX_PT = 24f

        /** Widget-less fallback (design rule's mid value), in pt. */
        const val DESIGN_DEFAULT_FALLBACK_PT = 12f
    }
}

/** Throws the type-mismatch error; typed so callers can use it as an elvis expression. */
private fun typeMismatch(qualifiedName: String, value: FieldValue): Nothing =
    throw IllegalArgumentException(
        "value $value does not match the AcroForm type of field '$qualifiedName'",
    )
