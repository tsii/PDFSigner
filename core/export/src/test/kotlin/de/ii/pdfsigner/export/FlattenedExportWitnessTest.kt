package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.pdfbox.T0aFixtures
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T9 — **flattened-mode witnesses** (duty D-F5-export-flat): a final PDF with the
 * values baked (appearance flattening: /AS state, not /V), free text/ink/signature
 * drawn into the page content, NO widgets and NO fields surviving, values extractable
 * — plus the OW-38 keep-/V decision and the multipage bake routing.
 *
 * JVM tier on the shims (T2R parity pattern; the ART rerun of this battery stays
 * booked per reports/T9R.md feed-forward #6 — the shims ARE the offline measurement).
 */
class FlattenedExportWitnessTest {

    @BeforeTest
    fun initPort() = ExportTestInit.init()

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
                text = "Baked free text",
                fontSizePt = 11f,
                position = PdfPoint(72f, 120f),
                family = "Times-Roman",
            ),
        ),
        signaturePlacements = listOf(
            SignaturePlacement(page = 0, position = PdfPoint(300f, 200f), scale = 1f, rotationDegrees = 0f),
        ),
    )

    /**
     * THE flattened witness on form.pdf, all 5 field types: after flatten, the
     * reloaded document has NO AcroForm fields and NO widget annotations; the text and
     * dropdown values are in the page content and extractable; the button/choice
     * widgets baked as appearance Form XObjects on the page (the T9R-proven flatten
     * mechanics: it bakes the widget's CURRENT /AS state, which the :forms engine kept
     * in sync with the value).
     */
    @Test
    fun `form pdf flattened bakes values and removes every widget`() {
        val result = WitnessSupport.exporter(
            T0aFixtures.bytes(T0aFixtures.FORM),
            WitnessSupport.Signature.provider,
        ).exportDetailed(WitnessSupport.uri, filledFormState(), ExportMode.FLATTENED_FINAL)

        assertTrue(result.fills.none { it.rawValueFallback })
        assertTrue(result.warnings.isEmpty())

        WitnessSupport.reload(result.output).use { re ->
            val fields = re.documentCatalog.acroForm?.fields ?: emptyList()
            assertEquals(0, fields.size, "a final PDF must not keep editable fields")

            val widgets = WitnessSupport.annotsOf(re, 0)
                .filter { it.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.SUBTYPE)?.let { s -> (s as? com.tom_roush.pdfbox.cos.COSName)?.name == "Widget" } == true }
            assertEquals(0, widgets.size, "no widget annotation may survive flatten")
            // The baked content annotations of ours are gone too in flatten mode:
            assertTrue(WitnessSupport.annotsOf(re, 0).isEmpty(), "no annotations at all may survive on form.pdf's single page")

            // Values in page content, extractable.
            val text = PDFTextStripper().getText(re)
            assertTrue("Ada Lovelace" in text, "text field value must bake into page content (was: <$text>)")
            assertTrue("France" in text, "dropdown value must bake into page content")
            assertTrue("Baked free text" in text, "free text must bake into page content")

            // Appearance flattening evidence: the widgets' /AS states baked as Form
            // XObjects on the page (text + combo + checkbox + 2 radio kids = 5).
            val xobjects = re.getPage(0).resources.xObjectNames.count()
            assertTrue(xobjects >= 5, "expected >= 5 baked widget XObjects, found $xobjects")
        }
    }

    /**
     * multipage.pdf (NO AcroForm) flattened: ink on page 1, free text on page 3,
     * signature ink on page 5 — baked into exactly those pages' content (append mode:
     * the touched pages' /Contents becomes a stream array, untouched pages keep a
     * single stream), the free text extractable from ITS page only.
     */
    @Test
    fun `multipage flattened bakes ink free text and signature on their pages`() {
        val state = DocState(
            pageCount = 6,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = listOf(WitnessSupport.inkStroke(page = 1)),
            freeTexts = listOf(
                FreeTextItem(
                    page = 3,
                    text = "Baked free text on page four",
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
        ).exportDetailed(WitnessSupport.uri, state, ExportMode.FLATTENED_FINAL)

        WitnessSupport.reload(result.output).use { re ->
            // Free text baked onto 0-based page 3 (1-based 4) and nowhere else.
            assertEquals(
                true,
                "Baked free text on page four" in WitnessSupport.textOfPage(result.output, 4),
                "free text must be extractable from its own page",
            )
            for (other in listOf(1, 2, 3, 5, 6)) {
                assertTrue(
                    "Baked free text on page four" !in WitnessSupport.textOfPage(result.output, other),
                    "free text must NOT bake onto 1-based page $other",
                )
            }

            // Append-mode evidence: touched pages carry a /Contents stream array with
            // the right operators for their content; untouched pages keep one stream.
            for (touched in listOf(1, 5)) {
                val contents = re.getPage(touched).cosObject.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.CONTENTS)
                assertTrue(contents is COSArray, "0-based page $touched /Contents must be an appended stream array")
                val baked = WitnessSupport.contentStreamsOf(re, touched)
                    .any { c -> " m" in c && " l" in c && "S" in c }
                assertTrue(baked, "0-based page $touched must carry baked ink stroke operators")
            }
            assertTrue(
                WitnessSupport.contentStreamsOf(re, 3).any { "Tj" in it },
                "0-based page 3 must carry the baked free-text operator",
            )
            assertTrue(
                re.getPage(3).cosObject.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.CONTENTS) is COSArray,
                "0-based page 3 /Contents must be an appended stream array",
            )
            for (untouched in listOf(0, 2, 4)) {
                val contents = re.getPage(untouched).cosObject.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.CONTENTS)
                assertTrue(contents !is COSArray, "0-based page $untouched must keep its single content stream")
            }

            // Nothing editable was added to a document without a form.
            assertEquals(null, re.documentCatalog.acroForm)
        }
    }

    /**
     * **OW-38 decision witness (flatten):** the Tf-less-/DA field's value is NOT
     * bakeable; the exporter keeps it as `/V` data (the field stays in the AcroForm),
     * detaches its widget (no editable widget in the final PDF), bakes nothing for it,
     * and marks it `ExportWarning.ValueNotBaked` — while the properly-declared field
     * next to it flattens normally.
     */
    @Test
    fun `raw value fallback keeps V skips bake and is marked in the result`() {
        val bytes = WitnessSupport.rawFallbackPdf()
        val result = WitnessSupport.exporter(bytes).exportDetailed(
            WitnessSupport.uri,
            WitnessSupport.rawFallbackState("Plain value"),
            ExportMode.FLATTENED_FINAL,
        )

        // The OW-38 receipt seam flags the field; the warning names it with evidence.
        assertTrue(result.fills.first { it.qualifiedName == "Bare" }.rawValueFallback)
        val warning = result.warnings.filterIsInstance<ExportWarning.ValueNotBaked>().single()
        assertEquals("Bare", warning.qualifiedName)
        assertTrue("raw-/V fallback" in warning.reason, "the warning must carry the why (evidence rule)")

        WitnessSupport.reload(result.output).use { re ->
            val form = re.documentCatalog.acroForm
            assertTrue(form != null, "the raw field's /V needs the AcroForm to survive in")

            // /V kept as data; widget detached; nothing baked.
            val bare = form!!.getField("Bare") as PDTextField
            assertEquals("Plain value", bare.valueAsString, "the value must survive as /V data (keep/skip/mark)")
            assertEquals(0, bare.widgets.count { w ->
                WitnessSupport.annotsOf(re, 0).any { it === w.cosObject }
            }, "the raw field's widget must be detached — no editable widget survives")

            // The bakeable sibling flattened normally: gone from the form, baked into content.
            assertEquals(null, form.getField("Good"), "the normal field must have flattened away")
            val text = PDFTextStripper().getText(re)
            assertTrue("Good value" in text, "the declared field's value must bake")
            assertTrue("Plain value" !in text, "the raw field's value must NOT be baked (nothing bakeable)")
            assertTrue(WitnessSupport.annotsOf(re, 0).isEmpty(), "no annotations may survive on the page")
        }
    }

    /**
     * Ink + signature bake geometry (OW-1 consumption in flatten mode): the signature
     * ink lands in the page content at exactly the provider's pre-transformed
     * coordinates — the same natural-bounds × scale semantics as the editable mode,
     * only drawn rather than annotated.
     */
    @Test
    fun `multipage flattened bakes signature ink at scale one`() {
        val placement = SignaturePlacement(
            page = 5,
            position = PdfPoint(300f, 400f),
            scale = 1f,
            rotationDegrees = 0f,
        )
        val state = DocState(
            pageCount = 6,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = emptyList(),
            freeTexts = emptyList(),
            signaturePlacements = listOf(placement),
        )
        val result = WitnessSupport.exporter(
            T0aFixtures.bytes(T0aFixtures.MULTIPAGE),
            WitnessSupport.Signature.provider,
        ).exportDetailed(WitnessSupport.uri, state, ExportMode.FLATTENED_FINAL)

        WitnessSupport.reload(result.output).use { re ->
            val contents = re.getPage(5).cosObject.getDictionaryObject(com.tom_roush.pdfbox.cos.COSName.CONTENTS)
            assertTrue(contents is COSArray, "signature ink must be baked (appended content)")
            val baked = WitnessSupport.contentStreamsOf(re, 5)
                .firstOrNull { it.contains("S") && it.contains(" m") && it.contains(" l") }
            assertTrue(baked != null, "page 5 must contain baked stroke operators")
            // OW-1 at scale 1.0: the first mapped point of the first stroke sits at its
            // pre-transformed coordinate (number-format tolerant: the port writes
            // trimmed decimals, e.g. "275 390 m").
            val first = WitnessSupport.Signature.placedStrokes(placement).first().points.first()
            val moveTo = Regex("([-+\\d.]+)\\s+([-+\\d.]+)\\s+m")
                .findAll(baked!!)
                .map { it.groupValues[1].toFloat() to it.groupValues[2].toFloat() }
                .toList()
            assertTrue(
                moveTo.any { kotlin.math.abs(it.first - first.x) < 0.01f && kotlin.math.abs(it.second - first.y) < 0.01f },
                "the baked ink must sit at the provider's pre-transformed coordinates",
            )
        }
    }
}
