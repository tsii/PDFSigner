package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDField
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.DocumentOpenException
import de.ii.pdfsigner.core.ExportException
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.Exporter
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.Uri
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.forms.FillReceipt
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * The §F5 export engine (duties D-F5-export-flat + D-F5-export-form) on the adopted
 * pdfbox-android port, implementing the FROZEN [Exporter] contract additively:
 * `export()` returns exactly [ExportResult.output]; the detailed
 * [exportDetailed] adds the receipts/warnings evidence the share lane owes the user —
 * the frozen interface itself stays untouched (T0b contract, RV-C reviews it pinned).
 *
 * **Consumed seams (no engine internals are touched or re-implemented):**
 *  - input: [PdfBoxDocumentSource] — the single D-F1-import ingestion path; the
 *    document is re-opened from [uri] bytes through the injected [UriStreamOpener];
 *  - fills: [PdfBoxFormEngine.applyFieldValues] — with every T9R-proven trap
 *    mitigated inside :forms (NeedAppearances forced false BEFORE filling, checkbox
 *    /AP synthesis, radio /AS refresh, /D→/N mirror) and the OW-38 raw-/V fallback
 *    flagged per receipt ([FillReceipt.rawValueFallback]);
 *  - signature ink: [SignatureInkProvider] — the OW-2 hand-over (see its KDoc);
 *  - editable content: [RawCosAnnotations]; flattened content: [PageContentBaker]
 *    + `PDAcroForm.flatten` for the field values (which bakes the widget appearance
 *    STATE /AS→/N — T9R headline finding #2 — never the raw /V).
 *
 * **Mode semantics:**
 *  - [ExportMode.PREFILLED_EDITABLE_FORM] — fields stay real, editable widgets;
 *    ink + free text are page annotations; signature ink likewise. NeedAppearances
 *    ends `false` (stale `true` makes Android viewers render blank, T9R), EXCEPT when
 *    an OW-38 raw-/V fallback fired: then the :forms engine left it `true` on purpose
 *    (the standard viewer fallback for the un-renderable /V) and it is kept.
 *  - [ExportMode.FLATTENED_FINAL] — field values baked via appearance flattening,
 *    ink/text/signature baked into page content, NO widgets survive; OW-38 raw-/V
 *    fields keep their /V as data with the widget detached and are marked
 *    [ExportWarning.ValueNotBaked] (decision documented there).
 */
class PdfBoxExporter(
    private val opener: UriStreamOpener,
    private val signatureInk: SignatureInkProvider,
    /** The fill engine seam (default = the production :forms engine). */
    private val formEngine: PdfBoxFormEngine = PdfBoxFormEngine(),
    private val textSizes: () -> Map<String, Float> = { emptyMap() },
) : Exporter {

    /** The frozen contract call: exactly the exported bytes. */
    override fun export(uri: Uri, state: DocState, mode: ExportMode): ByteArray =
        exportDetailed(uri, state, mode).output

    /**
     * The additive detailed call: same export, plus the fill receipts and the honest
     * fallback warnings (see [ExportResult]).
     *
     * @throws ExportException on unreadable input, state/document mismatches, fill
     *         failures, placements without ink, or any rendering/embedding failure.
     */
    fun exportDetailed(uri: Uri, state: DocState, mode: ExportMode): ExportResult {
        val source = PdfBoxDocumentSource(opener)
        val document = try {
            source.openDocument(uri)
        } catch (e: DocumentOpenException) {
            throw ExportException("cannot open document at ${uri.value} for export", e)
        }
        try {
            val pdf: PDDocument = document.pdf
            if (state.pageCount != pdf.numberOfPages) {
                // DocState is the state of THE open document (frozen contract); a
                // mismatch means the caller exported against a different document —
                // refuse, never bake a state onto foreign pages.
                throw ExportException(
                    "DocState describes ${state.pageCount} pages but the document at ${uri.value} has ${pdf.numberOfPages}",
                )
            }
            val content = resolveFillContent(state, pdf.numberOfPages)
            val receipts = applyFieldValues(document, state)
            val warnings = mutableListOf<ExportWarning>()

            when (mode) {
                ExportMode.PREFILLED_EDITABLE_FORM -> {
                    RawCosAnnotations.attachInk(pdf, content.ink)
                    warnings += RawCosAnnotations.attachFreeText(pdf, content.freeTexts)
                    // Stale NeedAppearances asks viewers to regenerate appearances —
                    // Android viewers often don't → blank (T9R headline trap #1). The
                    // fills already generated appearances; force it off — UNLESS an
                    // OW-38 fallback fired: those fields carry /V with NO /AP, and
                    // viewer regeneration on open is the only way they ever render —
                    // so the flag is set back explicitly (the engine's own fallback
                    // semantics, restored here because a LATER normal fill re-forces
                    // the flag false at every fill entry). Cost for normal fields:
                    // viewers regenerate an equivalent appearance from /DA — standard.
                    val anyRawFallback = receipts.any { it.rawValueFallback }
                    pdf.documentCatalog.acroForm?.setNeedAppearances(anyRawFallback)
                }

                ExportMode.FLATTENED_FINAL -> {
                    warnings += PageContentBaker.bake(pdf, content.ink, content.freeTexts)
                    warnings += flattenKeepingRawValues(pdf, receipts)
                }
            }

            val bytes = try {
                ByteArrayOutputStream().also { pdf.save(it) }.toByteArray()
            } catch (e: IOException) {
                throw ExportException("saving the exported document failed", e)
            }
            return ExportResult(bytes, mode, receipts, warnings)
        } finally {
            source.close() // releases the PDDocument (single ownership, :pdfbox seam)
        }
    }

    // ------------------------------------------------------------------ fill content

    /** Ink + free text with pages validated and signature ink resolved (OW-2/OW-1). */
    private data class FillContent(
        val ink: List<InkStroke>,
        val freeTexts: List<FreeTextItem>,
    )

    private fun resolveFillContent(state: DocState, pageCount: Int): FillContent {
        val ink = state.inkStrokes.toMutableList()
        for (placement in state.signaturePlacements) {
            if (placement.page !in 0 until pageCount) {
                throw ExportException("signature placement targets page ${placement.page} outside the document")
            }
            val strokes = signatureInk.placedInk(placement)
            if (strokes.isEmpty()) {
                // A placement without ink would silently vanish from the export.
                throw ExportException(
                    "no signature ink provided for placement on page ${placement.page} — refusing a silent loss",
                )
            }
            for (stroke in strokes) {
                if (stroke.points.size < 2) {
                    throw ExportException("signature ink stroke with fewer than 2 points cannot be rendered")
                }
                // Defensive re-stamp: the hand-over contract (SignatureInkProvider KDoc)
                // already guarantees page == placement.page.
                ink += stroke.copy(page = placement.page)
            }
        }
        for (stroke in ink) {
            if (stroke.page !in 0 until pageCount) {
                throw ExportException("ink stroke targets page ${stroke.page} outside the document")
            }
            if (stroke.points.size < 2) {
                throw ExportException("ink stroke with fewer than 2 points cannot be rendered")
            }
        }
        for (item in state.freeTexts) {
            if (item.page !in 0 until pageCount) {
                throw ExportException("free-text item targets page ${item.page} outside the document")
            }
        }
        return FillContent(ink, state.freeTexts)
    }

    /** Applies DocState.fieldValues through the :forms engine (receipts for the result). */
    private fun applyFieldValues(
        document: de.ii.pdfsigner.pdfbox.PdfBoxDocument,
        state: DocState,
    ): List<FillReceipt> {
        if (state.fieldValues.isEmpty()) return emptyList()
        if (document.pdf.documentCatalog.acroForm == null) {
            throw ExportException(
                "DocState carries ${state.fieldValues.size} field values but the document has no AcroForm",
            )
        }
        return try {
            formEngine.applyFieldValues(document, state.fieldValues, textSizes())
        } catch (e: IllegalArgumentException) {
            // Unknown field / type mismatch / invalid option — the contract demands
            // ExportException, and the message keeps the evidence.
            throw ExportException("fill failed: ${e.message}", e)
        } catch (e: IOException) {
            throw ExportException("fill failed: ${e.message}", e)
        }
    }

    // ------------------------------------------------------------------ flatten (values)

    /**
     * Flattens the AcroForm so field VALUES bake into page content via each widget's
     * current appearance state — with the OW-38 policy: fields whose fill took the
     * raw-/V fallback (unusable /DA, no appearance to bake) are EXCLUDED from the
     * flatten list (the port's `flatten(List, boolean)` public overload removes exactly
     * the fields handed to it — bytecode evidence: `removeFields(fields)` at the tail,
     * the no-arg `flatten()` gathers the whole tree) and their widgets are DETACHED
     * from the pages: no editable widget survives the final PDF, the value survives as
     * `/V` data, and each such field is marked [ExportWarning.ValueNotBaked].
     *
     * `refreshAppearances = false`: the fills already generated appearances (the
     * :forms engine's discipline); T9R proved flatten bakes those correctly. Signature
     * fields flatten away with nothing baked — "final document" semantics, the
     * documented T9R finding #5.
     */
    private fun flattenKeepingRawValues(
        pdf: PDDocument,
        receipts: List<FillReceipt>,
    ): List<ExportWarning> {
        val acroForm = pdf.documentCatalog.acroForm ?: return emptyList()
        val rawNames = receipts.filter { it.rawValueFallback }.map { it.qualifiedName }.toSet()
        val tree: List<PDField> = acroForm.fieldTree.toList()
        val rawFields = tree.filter { it.fullyQualifiedName in rawNames }

        // Detach the raw fields' widgets from every page's /Annots (identity match).
        val rawWidgetObjects = rawFields.flatMap { field -> field.widgets.map { it.cosObject } }.toSet()
        if (rawWidgetObjects.isNotEmpty()) {
            for (i in 0 until pdf.numberOfPages) {
                val page = pdf.getPage(i)
                val kept = page.annotations.filterNot { it.cosObject in rawWidgetObjects }
                if (kept.size != page.annotations.size) {
                    page.annotations = kept
                }
            }
        }

        val toFlatten = tree.filter { it.fullyQualifiedName !in rawNames }
        try {
            acroForm.flatten(toFlatten, false)
        } catch (e: IOException) {
            throw ExportException("flattening the form failed", e)
        }

        return rawFields.map { field ->
            ExportWarning.ValueNotBaked(
                qualifiedName = field.fullyQualifiedName,
                reason = "unusable /DA (no Tf operator): the fill took the raw-/V fallback — " +
                    "nothing bakeable; /V kept as data, no widget survives (OW-38)",
            )
        }
    }
}
