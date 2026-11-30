package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDChoice
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportException
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.pdfbox.T0aFixtures
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * T9 — **editable-mode witnesses** (duty D-F5-export-form): a prefilled, editable PDF
 * where the widgets stay real, the values persist (/V + /AS + /AP), ink/free text/
 * signature ink attach as raw-COS page annotations with hand-built /AP, and OW-54
 * (appearance persistence over save+reload) holds on the stateful form.pdf.
 *
 * Fixtures: the authoritative T0a set (stateful form.pdf `64b1b1c2…`, T0a-fix
 * `b49fab4` — checkbox/radio carry real /AP+/AS+/V), multipage.pdf (6 pages, NO
 * AcroForm). JVM tier on the shims (T2R parity pattern; ART rerun booked).
 */
class EditableExportWitnessTest {

    @BeforeTest
    fun initPort() = ExportTestInit.init()

    /** A fully filled state over form.pdf (all 4 fillable types; sig fields never fill). */
    private fun filledFormState(): DocState = DocState(
        pageCount = 1,
        currentPage = 0,
        fieldValues = mapOf(
            "full_name" to FieldValue.Text("Ada Lovelace"),
            "subscribe" to FieldValue.Checkbox(true),
            "colour" to FieldValue.Radio("red"),
            "country" to FieldValue.Dropdown("France"),
        ),
        inkStrokes = listOf(WitnessSupport.inkStroke(page = 0)),
        freeTexts = listOf(
            FreeTextItem(
                page = 0,
                text = "Exported free text",
                fontSizePt = 11f,
                position = PdfPoint(72f, 120f),
                family = "Times-Roman",
            ),
        ),
        signaturePlacements = listOf(
            SignaturePlacement(page = 0, position = PdfPoint(300f, 200f), scale = 1f, rotationDegrees = 0f),
        ),
    )

    private fun exporter() =
        WitnessSupport.exporter(T0aFixtures.bytes(T0aFixtures.FORM), WitnessSupport.Signature.provider)

    /**
     * Custody: the witnesses run against the authoritative stateful fixture set
     * (form.pdf `64b1b1c2…` — the OW-22-fixed set with real /AP+/AS+/V; multipage.pdf
     * `fce01545…`), not against any local regeneration.
     */
    @Test
    fun `fixtures are the authoritative T0a set`() {
        assertEquals(T0aFixtures.FORM_SHA256, T0aFixtures.sha256(T0aFixtures.FORM))
        assertEquals(T0aFixtures.MULTIPAGE_SHA256, T0aFixtures.sha256(T0aFixtures.MULTIPAGE))
    }

    /**
     * THE editable witness on form.pdf, all 5 field types, reloaded from the exported
     * bytes: widgets retained, /V + /AS + /AP persisted (OW-54), signature field real
     * and unsigned, ink + free text + signature ink as annotations, NeedAppearances
     * false (the T9R headline trap discipline).
     */
    @Test
    fun `form pdf editable keeps widgets values states and appearances on reload`() {
        val state = filledFormState()
        val result = exporter().exportDetailed(WitnessSupport.uri, state, ExportMode.PREFILLED_EDITABLE_FORM)

        // Evidence: all four fills applied, none hit the raw-/V fallback, no warnings.
        assertEquals(4, result.fills.size)
        assertTrue(result.fills.none { it.rawValueFallback }, "no OW-38 fallback expected on form.pdf")
        assertTrue(result.warnings.isEmpty(), "no warnings expected (Times-Roman is a known family)")

        WitnessSupport.reload(result.output).use { re ->
            val form = re.documentCatalog.acroForm
            assertTrue(form != null, "editable export must keep the AcroForm")
            assertEquals(false, form!!.needAppearances, "stale NeedAppearances would render blank on Android viewers")

            // Text: field real, value readable, widget appearance generated.
            val text = form.getField("full_name") as PDTextField
            assertEquals("Ada Lovelace", text.valueAsString)
            assertTrue(WitnessSupport.normalAppearanceLength(text.widgets.first().cosObject) > 0,
                "text widget /AP must persist over save+reload")

            // Checkbox (OW-54): /V, /AS and BOTH /AP states with non-empty streams
            // persist over save+reload — not just in-memory.
            val checkbox = form.getField("subscribe") as PDCheckBox
            assertTrue(checkbox.isChecked, "checkbox /V must read back checked")
            val cbWidget = checkbox.widgets.first().cosObject
            assertEquals("Yes", (cbWidget.getDictionaryObject(COSName.AS) as com.tom_roush.pdfbox.cos.COSName).name)
            val cbAp = cbWidget.getDictionaryObject(COSName.AP) as COSDictionary
            val cbStates = cbAp.getDictionaryObject(COSName.N) as COSDictionary
            assertEquals(
                setOf("Yes", "Off"),
                cbStates.keySet().map { it.name }.toSet(),
                "both synthesized/fixture checkbox states must persist (OW-54)",
            )
            for (stateName in listOf("Yes", "Off")) {
                val stream = cbStates.getDictionaryObject(COSName.getPDFName(stateName))
                    as com.tom_roush.pdfbox.cos.COSStream
                assertTrue(
                    com.tom_roush.pdfbox.pdmodel.common.PDStream(stream).toByteArray().isNotEmpty(),
                    "OW-54: checkbox '$stateName' appearance stream must survive save+reload",
                )
            }

            // Radio: value + per-kid /AS persisted (selected red, other kid Off).
            val radio = form.getField("colour") as PDRadioButton
            assertEquals("red", radio.valueAsString)
            val kidStates = radio.widgets.map { (it.cosObject.getDictionaryObject(COSName.AS) as com.tom_roush.pdfbox.cos.COSName).name }
            assertEquals(listOf("red", "Off"), kidStates, "selected kid on-state, other kid Off")

            // Dropdown: value list readable WITHOUT the bracket quirk at the engine seam.
            val combo = form.getField("country") as PDChoice
            assertEquals(listOf("France"), combo.getValue())

            // Signature field: still a real, unsigned signature field (D-F2-sigfield).
            val signature = form.getField("signature") as PDSignatureField
            assertEquals(null, signature.signature)

            // Page annotations: the ink strokes (exact round-trip), the free text
            // (contents + hand-built /AP), the signature ink (from the provider).
            val ink = WitnessSupport.inkAnnotsOf(re, 0)
            assertEquals(3, ink.size, "pen ink (1) + signature ink strokes (2) expected")
            val penInk = ink.first { it.rect[0] < 300f } // pen stroke sits left of the signature
            WitnessSupport.inkStroke(page = 0).points.forEachIndexed { i, pt ->
                assertEquals(pt.x, penInk.points[i].first, 0.001f, "ink point $i must round-trip exactly")
                assertEquals(pt.y, penInk.points[i].second, 0.001f, "ink point $i must round-trip exactly")
            }
            assertTrue(penInk.hasAp, "ink annotation needs its hand-built /AP (no port generator)")

            val freeTexts = WitnessSupport.freeTextAnnotsOf(re, 0)
            assertEquals(listOf("Exported free text" to true), freeTexts,
                "free text annotation with contents + hand-built /AP")
        }
    }

    /**
     * Page targeting (T9 scope #4): ink on page 1, free text on page 3, signature ink
     * on page 5 of multipage.pdf — every annotation lands on exactly its own page, the
     * untouched pages stay annotation-free. multipage.pdf has NO AcroForm: ink/text
     * only must export fine (T9R stub finding).
     */
    @Test
    fun `multipage editable routes ink free text and signature ink to their pages`() {
        val state = DocState(
            pageCount = 6,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = listOf(WitnessSupport.inkStroke(page = 1)),
            freeTexts = listOf(
                FreeTextItem(
                    page = 3,
                    text = "Free text on page four",
                    fontSizePt = 12f,
                    position = PdfPoint(72f, 400f),
                    family = null,
                ),
            ),
            signaturePlacements = listOf(
                SignaturePlacement(page = 5, position = PdfPoint(300f, 400f), scale = 1f, rotationDegrees = 0f),
            ),
        )
        val result = WitnessSupport.exporter(
            T0aFixtures.bytes(T0aFixtures.MULTIPAGE),
            WitnessSupport.Signature.provider,
        ).exportDetailed(WitnessSupport.uri, state, ExportMode.PREFILLED_EDITABLE_FORM)

        WitnessSupport.reload(result.output).use { re ->
            assertEquals(null, re.documentCatalog.acroForm, "multipage.pdf has no AcroForm — none may appear")
            assertEquals(1, WitnessSupport.inkAnnotsOf(re, 1).size, "pen ink on 0-based page 1")
            assertEquals(
                listOf("Free text on page four" to true),
                WitnessSupport.freeTextAnnotsOf(re, 3),
                "free text on 0-based page 3",
            )
            assertEquals(2, WitnessSupport.inkAnnotsOf(re, 5).size, "signature ink (2 strokes) on 0-based page 5")
            for (untouched in listOf(0, 2, 4)) {
                assertTrue(
                    WitnessSupport.annotsOf(re, untouched).isEmpty(),
                    "page $untouched must stay annotation-free",
                )
            }
        }
    }

    /**
     * OW-1 geometry consumption (natural-bounds × scale): the exported ink annotation
     * of a scale-1.0 placement spans EXACTLY the capture-time natural size, and a
     * scale-2.0 placement spans double — the exporter embeds the provider's
     * pre-transformed strokes as-is (the hand-over contract), so the pinned natural
     * size semantics surface 1:1 in the exported PDF.
     */
    @Test
    fun `signature placement geometry follows OW-1 scale semantics`() {
        val natural = WitnessSupport.Signature.naturalBounds()
        val state = DocState(
            pageCount = 6,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = emptyList(),
            freeTexts = emptyList(),
            signaturePlacements = listOf(
                SignaturePlacement(page = 5, position = PdfPoint(300f, 400f), scale = 1f, rotationDegrees = 0f),
                SignaturePlacement(page = 5, position = PdfPoint(300f, 200f), scale = 2f, rotationDegrees = 0f),
            ),
        )
        val result = WitnessSupport.exporter(
            T0aFixtures.bytes(T0aFixtures.MULTIPAGE),
            WitnessSupport.Signature.provider,
        ).exportDetailed(WitnessSupport.uri, state, ExportMode.PREFILLED_EDITABLE_FORM)

        WitnessSupport.reload(result.output).use { re ->
            val annots = WitnessSupport.inkAnnotsOf(re, 5).sortedBy { it.rect[1] } // bottom asc
            assertEquals(4, annots.size, "2 strokes per placement × 2 placements")
            // The natural size spans the WHOLE stroke set: union the rects of each
            // placement's two stroke annotations (lower pair = scale 2 at y=200,
            // upper pair = scale 1 at y=400).
            fun union(rects: List<FloatArray>): FloatArray = floatArrayOf(
                rects.minOf { it[0] }, rects.minOf { it[1] },
                rects.maxOf { it[2] }, rects.maxOf { it[3] },
            )
            val scaleTwo = union(annots.take(2).map { it.rect })
            val scaleOne = union(annots.drop(2).map { it.rect })
            // /Rect = [llx, lly, urx, ury]: union width/height vs the natural bounds.
            assertEquals(natural.width, scaleOne[2] - scaleOne[0], 0.01f,
                "OW-1: scale 1.0 must span the capture-time natural width")
            assertEquals(natural.height, scaleOne[3] - scaleOne[1], 0.01f,
                "OW-1: scale 1.0 must span the capture-time natural height")
            assertEquals(2f * natural.width, scaleTwo[2] - scaleTwo[0], 0.01f,
                "OW-1: scale 2.0 must scale the natural size uniformly")
            assertEquals(2f * natural.height, scaleTwo[3] - scaleTwo[1], 0.01f,
                "OW-1: scale 2.0 must scale the natural size uniformly")
        }
    }

    /**
     * Free-text family semantics (T7, OW-55/OW-56): a known standard-14 family renders
     * silently; `null` (the contract's documented default-face case) renders silently;
     * an unmappable non-null family is rendered with the base face and WARNED — never
     * a silent guess.
     */
    @Test
    fun `unmapped free text family warns and known families render silently`() {
        fun state(family: String?): DocState = DocState(
            pageCount = 6,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = emptyList(),
            freeTexts = listOf(
                FreeTextItem(page = 0, text = "T", fontSizePt = 12f, position = PdfPoint(72f, 400f), family = family),
            ),
            signaturePlacements = emptyList(),
        )
        val exporter = WitnessSupport.exporter(T0aFixtures.bytes(T0aFixtures.MULTIPAGE))

        val known = exporter.exportDetailed(WitnessSupport.uri, state("Times-Roman"), ExportMode.PREFILLED_EDITABLE_FORM)
        assertTrue(known.warnings.isEmpty(), "standard-14 family must map exactly — no warning")

        val legacy = exporter.exportDetailed(WitnessSupport.uri, state(null), ExportMode.PREFILLED_EDITABLE_FORM)
        assertTrue(legacy.warnings.isEmpty(), "null family is the contract's documented default-face case")

        val unknown = exporter.exportDetailed(WitnessSupport.uri, state("SomeCustomFace"), ExportMode.PREFILLED_EDITABLE_FORM)
        val warning = unknown.warnings.filterIsInstance<ExportWarning.FontFamilyFallback>().single()
        assertEquals("SomeCustomFace", warning.family)
        assertEquals("Helvetica", warning.renderedWith)
    }

    /**
     * Failure honesty: a DocState describing a different page count than the document
     * is refused (never bake a state onto foreign pages), and a signature placement
     * whose provider delivers no ink is refused (never a silent loss).
     */
    @Test
    fun `state document mismatch and missing signature ink are refused`() {
        val mismatch = DocState(
            pageCount = 5, // multipage.pdf has 6
            currentPage = 0,
            fieldValues = emptyMap(), inkStrokes = emptyList(), freeTexts = emptyList(),
            signaturePlacements = emptyList(),
        )
        val e1 = assertFailsWith<ExportException> {
            WitnessSupport.exporter(T0aFixtures.bytes(T0aFixtures.MULTIPAGE))
                .export(WitnessSupport.uri, mismatch, ExportMode.PREFILLED_EDITABLE_FORM)
        }
        assertTrue("pages" in (e1.message ?: ""))

        val noInk = DocState(
            pageCount = 6,
            currentPage = 0,
            fieldValues = emptyMap(), inkStrokes = emptyList(), freeTexts = emptyList(),
            signaturePlacements = listOf(
                SignaturePlacement(page = 0, position = PdfPoint(300f, 400f), scale = 1f, rotationDegrees = 0f),
            ),
        )
        val e2 = assertFailsWith<ExportException> {
            WitnessSupport.exporter(T0aFixtures.bytes(T0aFixtures.MULTIPAGE))
                .export(WitnessSupport.uri, noInk, ExportMode.PREFILLED_EDITABLE_FORM)
        }
        assertTrue("no signature ink" in (e2.message ?: ""), "the refusal must name the missing ink")
    }

    /**
     * OW-38 in EDITABLE mode: the raw-/V fallback is the intended path — /V persists,
     * the widget stays, and NeedAppearances stays `true` (the standard viewer fallback
     * the :forms engine set for exactly this case; only a fallback-free export forces
     * it false).
     */
    @Test
    fun `raw value fallback editable keeps V widget and viewer regeneration`() {
        val bytes = WitnessSupport.rawFallbackPdf()
        val exporter = WitnessSupport.exporter(bytes)
        val result = exporter.exportDetailed(
            WitnessSupport.uri,
            WitnessSupport.rawFallbackState("Plain value"),
            ExportMode.PREFILLED_EDITABLE_FORM,
        )

        val bareReceipt = result.fills.first { it.qualifiedName == "Bare" }
        assertTrue(bareReceipt.rawValueFallback, "the Tf-less /DA fill must be flagged (OW-38 seam)")

        WitnessSupport.reload(result.output).use { re ->
            val form = re.documentCatalog.acroForm!!
            val bare = form.getField("Bare") as PDTextField
            assertEquals("Plain value", bare.valueAsString, "the raw /V must persist in editable mode")
            assertEquals(true, form.needAppearances,
                "the engine's viewer-regeneration fallback must be kept for the raw-/V field")
            val good = form.getField("Good") as PDTextField
            assertEquals("Good value", good.valueAsString)
        }
    }
}
