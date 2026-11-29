package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSNumber
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.StrokePoint
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * T9R — **flatten/form-export spike battery** (JVM tier on the adopted pdfbox-android port;
 * T2R established JVM/ART parity for this exact engine path, same battery shape green on
 * both tiers). Proves the two §F5 export paths and the hard cases:
 *
 * - flatten bakes the widget's CURRENT appearance state (not the field /V) — the
 *   NeedAppearances-era trap: values written without appearance regeneration are invisible
 *   in the flattened output;
 * - filled checkbox/radio keep their checked appearances after flatten (text-marker
 *   fixture [SpikeForms] + PortForms deepened asserts + text extraction);
 * - editable export: fields stay real and re-readable (PDChoice `valueAsString` bracket
 *   quirk pinned); ink + free text attach as page annotations from a stub [DocState].
 *
 * Fixtures per row (RV-S P2-1 caveat honoured): form.pdf checkbox/radio are STATE-LESS
 * (no /AP, no /AS) — they are NOT used for checkbox/radio appearance cases; those rows
 * are proven on PortForms (engine-authored, /AP present), TestPdfs.acroFormAllTypes
 * (cross-author hand-written, /AP + MK/CA present) and SpikeForms (markers).
 */
class ExportSpikeTest {

    @BeforeTest
    fun initPort() = PortTestInit.init()

    // ------------------------------------------------------------------ helpers

    private fun save(doc: PDDocument): ByteArray =
        ByteArrayOutputStream().also { doc.save(it) }.toByteArray()

    private fun textOf(bytes: ByteArray): String =
        PDDocument.load(bytes).use { PDFTextStripper().getText(it) }

    private fun fillPort(form: PDAcroForm) {
        (form.getField(PortForms.TEXT) as PDTextField).setValue("Ada Lovelace")
        (form.getField(PortForms.CHECK) as PDCheckBox).check()
        (form.getField(PortForms.RADIO) as PDRadioButton).setValue("Green")
        (form.getField(PortForms.COMBO) as PDComboBox).setValue("Mrs")
    }

    private fun formOf(bytes: ByteArray): PDAcroForm? =
        PDDocument.load(bytes).use { it.documentCatalog.acroForm }

    // ================================================================== A. FLATTENED PATH

    /**
     * Hard case 1: flatten bakes each widget's CURRENT appearance state (kid /AS), NOT the
     * field /V. Third-party-style value write (COS /V + /AS, no setValue regeneration).
     */
    @Test
    fun `flatten bakes the current widget appearance not the field value`() {
        SpikeForms.newMarkerRadioDoc().use { doc ->
            val form = doc.documentCatalog.acroForm
            val radio = form.getField(SpikeForms.RADIO) as PDRadioButton
            // value written WITHOUT appearance regeneration (third-party tool path)
            radio.cosObject.setItem(COSName.getPDFName("V"), COSName.getPDFName("Blue"))
            val kids = radio.widgets
            kids[0].cosObject.setItem(COSName.getPDFName("AS"), COSName.getPDFName("Off"))
            kids[1].cosObject.setItem(COSName.getPDFName("AS"), COSName.getPDFName("Blue"))
            form.flatten()

            val flat = save(doc)
            PDDocument.load(flat).use { re ->
                assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
                assertTrue(re.getPage(0).annotations.isEmpty(), "no widgets may survive")
                val text = PDFTextStripper().getText(re)
                assertTrue("ON-Blue" in text, "selected kid's CHECKED appearance must be baked (was: <$text>)")
                assertTrue("OFF-Red" in text, "unselected kid's off appearance must be baked")
                assertFalse("ON-Red" in text, "unchecked state must NOT be baked")
                assertFalse("OFF-Blue" in text, "checked state must NOT bake its off stream")
            }
        }
    }

    /**
     * Hard case 2 — THE NeedAppearances trap: /V says Blue, but kid /AS is stale Off.
     * Flatten bakes the OFF appearances: the value is silently LOST in the flat output.
     */
    @Test
    fun `flatten trap - value without matching appearance state bakes the off appearance`() {
        SpikeForms.newMarkerRadioDoc().use { doc ->
            val form = doc.documentCatalog.acroForm
            val radio = form.getField(SpikeForms.RADIO) as PDRadioButton
            radio.cosObject.setItem(COSName.getPDFName("V"), COSName.getPDFName("Blue"))
            radio.widgets.forEach {
                it.cosObject.setItem(COSName.getPDFName("AS"), COSName.getPDFName("Off"))
            }
            form.flatten()

            val text = textOf(save(doc))
            assertTrue("OFF-Red" in text && "OFF-Blue" in text, "stale off states are baked")
            assertFalse("ON-Blue" in text, "the /V value must NOT appear — it had no appearance state")
        }
    }

    /**
     * PortForms (engine-authored, /AP after fill): fill ALL fillable types, flatten —
     * deepened T2R proof: exact baked-XObject count, values extractable from page content,
     * and the editable-mode differential (annotation /APs are NOT page content).
     */
    @Test
    fun `flattened export bakes all filled field types into page content`() {
        PortForms.newAllTypesDoc().use { doc ->
            val form = doc.documentCatalog.acroForm
            fillPort(form)
            // differential: BEFORE flatten the values live in annotation /APs —
            // text extraction of the page content must NOT see them.
            val checkWidget = form.getField(PortForms.CHECK).widgets.first()
            println(
                "T9R-evidence checkbox after check(): isChecked=${(form.getField(PortForms.CHECK) as PDCheckBox).isChecked} " +
                    "/AP=${checkWidget.normalAppearanceStream != null} " +
                    "/AS=${checkWidget.cosObject.getDictionaryObject(COSName.getPDFName("AS"))}",
            )
            val editable = save(doc)
            val before = textOf(editable)
            assertFalse("Ada Lovelace" in before, "annotation appearances must not be page content")

            form.flatten()
            val flat = save(doc)
            PDDocument.load(flat).use { re ->
                assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
                assertTrue(re.getPage(0).annotations.isEmpty(), "no widgets may survive")
                val xobjects = re.getPage(0).resources.xObjectNames.toList()
                // T9R EVIDENCE (run 1): flatten bakes ONLY widgets whose current
                // appearance state resolves (/AS + /N state). setValue("Green") sets /AS
                // on the SELECTED kid only -> 5 XObjects: text+check+combo+1 radio kid;
                // the two UNSELECTED kids (no /AS) bake NOTHING (their Off dots vanish).
                assertEquals(5, xobjects.size, "baked Form XObject count (was ${xobjects.map { it.name }})")
                for (n in xobjects) {
                    val xo = re.getPage(0).resources.getXObject(n) as? PDFormXObject
                    val bbox = xo?.cosObject?.getDictionaryObject(COSName.getPDFName("BBox"))
                    println("T9R-evidence baked XObject ${n.name} bbox=$bbox")
                }
                val text = PDFTextStripper().getText(re)
                assertTrue("Ada Lovelace" in text, "text value baked + extractable")
                assertTrue("Mrs" in text, "combo value baked")
                // T9R EVIDENCE: check() on a checkbox WITHOUT a pre-existing /AP //N
                // state dict sets /V but generates NO appearance -> flatten bakes
                // NOTHING for it. The checked state is SILENTLY LOST in the flat output
                // (no 14x14 XObject among the baked ones). Remedy probe: separate test.
                assertTrue(
                    "4" !in text,
                    "checkbox glyph must NOT be baked (no /AP was generated; trap)",
                )
            }
        }
    }

    /**
     * THE NeedAppearances trap (headline finding): with the flag left true — as
     * third-party forms often carry it — the port's fill setters SKIP appearance
     * generation, so a flattened export bakes NOTHING and ALL values are lost.
     * Remedy (in the stub): clear the flag BEFORE filling.
     */
    @Test
    fun `needAppearances true blocks appearance generation - clearing it first is required`() {
        // --- trap: flag=true at fill time
        PortForms.newAllTypesDoc().use { doc ->
            val form = doc.documentCatalog.acroForm
            form.setNeedAppearances(true)
            fillPort(form)
            val textWidget = form.getField(PortForms.TEXT).widgets.first()
            println(
                "T9R-evidence flag=true after fill: needAppearances=${form.needAppearances} " +
                    "text /AP=${textWidget.normalAppearanceStream != null}",
            )
            assertFalse(
                textWidget.normalAppearanceStream != null,
                "flag=true must skip appearance generation (trap evidence)",
            )
            form.flatten()
            val flat = save(doc)
            PDDocument.load(flat).use { re ->
                assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
                val text = PDFTextStripper().getText(re)
                assertFalse("Ada Lovelace" in text, "flag=true flatten must bake NOTHING (value lost)")
                val outForm = re.documentCatalog.acroForm
                println(
                    "T9R-evidence trap flatten output /AcroForm present=${outForm != null} " +
                        "needAppearances=${outForm?.needAppearances} fields=${outForm?.fields?.size ?: 0}",
                )
            }
        }
        // --- remedy: the stub clears the flag BEFORE filling -> flatten bakes
        val flat = PortForms.newAllTypesDoc().use { doc ->
            StubDocStateExporter.export(
                doc,
                DocState(1, 0, mapOf(PortForms.TEXT to FieldValue.Text("Ada Lovelace")), emptyList(), emptyList(), emptyList()),
                ExportMode.FLATTENED_FINAL,
            )
        }
        assertTrue("Ada Lovelace" in textOf(flat), "remedy: clearing the flag pre-fill restores baking")
    }

    /**
     * Widgets WITHOUT /AP: removed by flatten but bake NOTHING (silent value loss for
     * never-filled fields — expected; but also the state-less-widget pitfall for T5/T9).
     */
    @Test
    fun `flatten removes widgets without appearances but bakes nothing for them`() {
        PortForms.newAllTypesDoc().use { doc ->
            val form = doc.documentCatalog.acroForm
            form.flatten()
            PDDocument.load(save(doc)).use { re ->
                assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
                assertTrue(re.getPage(0).annotations.isEmpty())
                // T9R EVIDENCE: fresh radio kids have /N states but NO /AS -> flatten
                // resolves no current appearance and bakes NOTHING (page /Resources null).
                assertEquals(0, re.getPage(0).resources?.xObjectNames?.count() ?: 0)
            }
        }
    }

    /**
     * Cross-author hand-written fixture (TestPdfs.acroFormAllTypes, /AP + MK/CA present):
     * fill all four fillable types, flatten, re-read.
     */
    @Test
    fun `cross-author hand-written fixture fill and flatten`() {
        PDDocument.load(TestPdfs.acroFormAllTypes()).use { doc ->
            val form = doc.documentCatalog.acroForm
            (form.getField(PortForms.TEXT) as PDTextField).setValue("Ada Lovelace")
            (form.getField(PortForms.CHECK) as PDCheckBox).check()
            (form.getField(PortForms.RADIO) as PDRadioButton).setValue("Red")
            (form.getField(PortForms.COMBO) as PDComboBox).setValue("Mrs")
            form.flatten()
            val flat = save(doc)
            PDDocument.load(flat).use { re ->
                assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
                assertTrue(re.getPage(0).annotations.isEmpty())
                val xobjects = re.getPage(0).resources.xObjectNames.toList()
                // T9R EVIDENCE: checkbox skipped (no /AP generated by check()); baked =
                // text + radio(AS=Red) + combo = 3. Bboxes printed for identification.
                assertEquals(3, xobjects.size, "text+radio+combo baked (was ${xobjects.map { it.name }})")
                for (n in xobjects) {
                    val bbox = (re.getPage(0).resources.getXObject(n) as? PDFormXObject)
                        ?.cosObject?.getDictionaryObject(COSName.getPDFName("BBox"))
                    println("T9R-evidence cross-author baked XObject ${n.name} bbox=$bbox")
                }
                val text = PDFTextStripper().getText(re)
                assertTrue("Ada Lovelace" in text)
                assertTrue("Mrs" in text)
                println("T9R-evidence cross-author flatten extracted text: <${text.replace("\n", "|")}>")
            }
        }
    }

    /**
     * Remedy probe for the checkbox trap: a checkbox carrying a PRE-BUILT /AP //N on/off
     * state dict (the Acrobat-authored structure) gets its /AS set by check() and DOES
     * bake in flatten — the exact structure T5/T9 must ensure for state-less checkboxes.
     */
    @Test
    fun `checkbox remedy probe - pre-built on-off appearance states let flatten bake the check`() {
        PortForms.newAllTypesDoc().use { doc ->
            val form = doc.documentCatalog.acroForm
            val check = form.getField(PortForms.CHECK) as PDCheckBox
            val widget = check.widgets.first()
            // pre-build /AP << /N << /Yes <on> /Off <off> >> >>
            val states = COSDictionary()
            states.setItem(COSName.getPDFName("Yes"), captionStream(doc, on = true).cosObject)
            states.setItem(COSName.getPDFName("Off"), captionStream(doc, on = false).cosObject)
            widget.cosObject.setItem(COSName.getPDFName("AP"), COSDictionary().apply {
                setItem(COSName.getPDFName("N"), states)
            })
            check.check()
            println(
                "T9R-evidence remedy checkbox after check(): isChecked=${check.isChecked} " +
                    "/AS=${widget.cosObject.getDictionaryObject(COSName.getPDFName("AS"))}",
            )
            form.flatten()
            PDDocument.load(save(doc)).use { re ->
                assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
                val text = PDFTextStripper().getText(re)
                println("T9R-evidence remedy flatten extracted: <${text.replace("\n", "|")}>")
                assertTrue(
                    "4" in text || "CHECKED" in text,
                    "remedy: pre-built on/off states must let the checked appearance bake",
                )
            }
        }
    }

    private fun captionStream(doc: PDDocument, on: Boolean): PDAppearanceStream {
        val content = if (on) "BT /Helv 10 Tf 0 g 1 2 Td (CHECKED) Tj ET" else ""
        val pdStream = PDStream(doc, ByteArrayInputStream(content.toByteArray(Charsets.ISO_8859_1)))
        val res = COSDictionary().apply {
            setItem(COSName.getPDFName("Font"), COSDictionary().apply {
                setItem(COSName.getPDFName("Helv"), PDType1Font.HELVETICA.cosObject)
            })
        }
        return PDAppearanceStream(pdStream.cosObject).apply {
            setBBox(PDRectangle(14f, 14f))
            cosObject.setItem(COSName.getPDFName("Resources"), res)
        }
    }

    // ================================================================== B. EDITABLE PATH

    /**
     * Authoritative T0a fixture fixtures/out/form.pdf (sha256-pinned): text + dropdown via
     * stub DocState, both modes. Checkbox/radio rows are handled separately (RV-S P2-1:
     * state-less widgets in this fixture — no /AP, no /AS — engine fills no-op silently).
     */
    @Test
    fun `authoritative form fixture text and dropdown via stub DocState both modes`() {
        assertEquals(T0aFixtures.FORM_SHA256, T0aFixtures.sha256(T0aFixtures.FORM), "custody sha256")
        val values = mapOf(
            "full_name" to FieldValue.Text("Ada Lovelace"),
            "country" to FieldValue.Dropdown("France"),
        )
        val pages = PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { it.numberOfPages }

        // --- editable
        val editable = PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { doc ->
            StubDocStateExporter.export(
                doc,
                DocState(pages, 0, values, emptyList(), emptyList(), emptyList()),
                ExportMode.PREFILLED_EDITABLE_FORM,
            )
        }
        PDDocument.load(editable).use { re ->
            val form = re.documentCatalog.acroForm
            assertEquals(5, form.fields.size, "editable export must keep all fields")
            assertEquals("Ada Lovelace", form.getField("full_name").valueAsString)
            // PDChoice quirk (T2R): value is a LIST; valueAsString renders "[France]".
            val combo = form.getField("country") as PDComboBox
            assertEquals(listOf("France"), combo.getValue())
            assertEquals("[France]", combo.valueAsString)
            assertTrue(form.getField("signature") is PDSignatureField)
            println("T9R-evidence editable output needAppearances=${form.needAppearances}")
        }

        // --- flattened
        val flat = PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { doc ->
            StubDocStateExporter.export(
                doc,
                DocState(pages, 0, values, emptyList(), emptyList(), emptyList()),
                ExportMode.FLATTENED_FINAL,
            )
        }
        PDDocument.load(flat).use { re ->
            assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
            val text = PDFTextStripper().getText(re)
            assertTrue("Ada Lovelace" in text, "text value baked")
            assertTrue("France" in text, "dropdown value baked")
            val leftovers = re.getPage(0).annotations
            println("T9R-evidence form.pdf flatten: leftover annotations=${leftovers.map { it.subtype }}")
        }
    }

    /** RV-S P2-1 recorded behaviour: state-less checkbox/radio on form.pdf — engine no-op. */
    @Test
    fun `state-less checkbox and radio on authoritative fixture are engine no-ops`() {
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { doc ->
            val form = doc.documentCatalog.acroForm
            val box = form.getField("subscribe") as PDCheckBox
            val radio = form.getField("colour") as PDRadioButton
            val boxBefore = box.isChecked
            val radioBefore = radio.valueAsString
            val boxThrew = try { box.check(); false } catch (e: IOException) { true }
            val radioResult = try { radio.setValue("blue"); "ok, value=<${radio.valueAsString}>" }
                catch (e: Exception) { "${e.javaClass.simpleName}: ${e.message}" }
            println(
                "T9R-evidence state-less fills: checkbox threw=$boxThrew isChecked ${boxBefore}->${box.isChecked}; " +
                    "radio before=<${radioBefore}> after=<${radio.valueAsString}>",
            )
            // T9R EVIDENCE (refines RV-S P2-1): check() DOES record /V=true even on the
            // state-less widget — but without /AP a viewer renders BLANK, and flatten
            // would bake NOTHING. The trap is visual + flatten-level, not data-level.
            assertTrue(box.isChecked, "check() must record the value even without /AP")
            println(
                "T9R-evidence state-less widget /AP after check: " +
                    "${box.widgets.first().normalAppearanceStream != null}; " +
                    "radio result: $radioResult",
            )
        }
    }

    /**
     * Editable export from stub DocState: ink as /Ink annotation, free text as /FreeText
     * annotation, both round-tripping (InkList page-user-space points, Contents + DA).
     */
    @Test
    fun `editable export attaches ink and freetext annotations from stub DocState`() {
        val ink = listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(250.25f, 300.5f, 2.5f),
                    StrokePoint(311.75f, 290.25f, 2.0f),
                    StrokePoint(355.5f, 305.75f, 3.0f),
                ),
                colorArgb = -0xF4AC6C, // 0xFF0B5394 packed ARGB
                baseWidth = 3f,
            ),
        )
        val freeText = listOf(
            FreeTextItem(page = 0, text = "Typed on the page", fontSizePt = 12f, position = PdfPoint(72f, 120f)),
        )
        val values = mapOf(
            "full_name" to FieldValue.Text("Ada Lovelace"),
            "country" to FieldValue.Dropdown("France"),
        )
        val pages = PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { it.numberOfPages }
        val editable = PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { doc ->
            StubDocStateExporter.export(
                doc,
                DocState(pages, 0, values, ink, freeText, emptyList()),
                ExportMode.PREFILLED_EDITABLE_FORM,
            )
        }
        PDDocument.load(editable).use { re ->
            val form = re.documentCatalog.acroForm
            assertEquals(5, form.fields.size, "fields must remain real")
            assertEquals("Ada Lovelace", form.getField("full_name").valueAsString)
            val subtypes = re.getPage(0).annotations.map { it.subtype }.sorted()
            assertTrue("FreeText" in subtypes, "free text must be a /FreeText annotation (was $subtypes)")
            assertTrue("Ink" in subtypes, "ink must be an /Ink annotation (was $subtypes)")

            // ink round-trip: InkList points in page user space
            val inkAnnot = re.getPage(0).annotations.first { it.subtype == "Ink" }
            val inkList = inkAnnot.cosObject.getDictionaryObject(COSName.getPDFName("InkList")) as COSArray
            val path = inkList.getObject(0) as COSArray
            val floats = (0 until path.size()).map { (path.getObject(it) as COSNumber).floatValue() }
            assertEquals(listOf(250.25f, 300.5f, 311.75f, 290.25f, 355.5f, 305.75f), floats)

            // free text round-trip: Contents + DA
            val ft = re.getPage(0).annotations.first { it.subtype == "FreeText" }
            assertEquals("Typed on the page", ft.cosObject.getString(COSName.CONTENTS))
            assertEquals("/Helv 12.0 Tf 0 g", ft.cosObject.getString(COSName.getPDFName("DA")))
        }
    }

    /** Multi-page routing: ink and free text land on their DocState target pages. */
    @Test
    fun `editable export routes ink and freetext to their target pages`() {
        assertEquals(T0aFixtures.MULTIPAGE_SHA256, T0aFixtures.sha256(T0aFixtures.MULTIPAGE), "custody sha256")
        val pages = PDDocument.load(T0aFixtures.bytes(T0aFixtures.MULTIPAGE)).use { it.numberOfPages }
        assertTrue(pages >= 5, "multipage fixture must have >= 5 pages (was $pages)")
        val ink = listOf(InkStroke(1, listOf(StrokePoint(100f, 400f, 2f), StrokePoint(160f, 420f, 2f)), -0x340000 /* 0xFFCC0000 */, 2f))
        val freeText = listOf(FreeTextItem(3, "page three note", 11f, PdfPoint(72f, 700f)))
        val editable = PDDocument.load(T0aFixtures.bytes(T0aFixtures.MULTIPAGE)).use { doc ->
            StubDocStateExporter.export(
                doc,
                DocState(pages, 0, emptyMap(), ink, freeText, emptyList()),
                ExportMode.PREFILLED_EDITABLE_FORM,
            )
        }
        PDDocument.load(editable).use { re ->
            assertEquals(emptyList(), re.getPage(0).annotations.map { it.subtype }.filter { it == "Ink" || it == "FreeText" })
            assertEquals("Ink", re.getPage(1).annotations.first { it.subtype == "Ink" }.subtype)
            assertEquals("FreeText", re.getPage(3).annotations.first { it.subtype == "FreeText" }.subtype)
        }
    }

    /**
     * Flattened export from stub DocState: ink + free text baked into PAGE CONTENT
     * (AppendMode.APPEND stream), free text extractable, 0 fields, 0 widgets.
     */
    @Test
    fun `flattened export bakes ink and freetext into page content`() {
        val ink = listOf(
            InkStroke(
                0,
                listOf(StrokePoint(250.25f, 300.5f, 2.5f), StrokePoint(311.75f, 290.25f, 2.0f)),
                -0xF4AC6C, // 0xFF0B5394 packed ARGB
                3f,
            ),
        )
        val freeText = listOf(
            FreeTextItem(0, "Baked free text", 12f, PdfPoint(72f, 100f)),
        )
        val values = mapOf("full_name" to FieldValue.Text("Ada Lovelace"))
        val pages = PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { it.numberOfPages }
        val flat = PDDocument.load(T0aFixtures.bytes(T0aFixtures.FORM)).use { doc ->
            StubDocStateExporter.export(
                doc,
                DocState(pages, 0, values, ink, freeText, emptyList()),
                ExportMode.FLATTENED_FINAL,
            )
        }
        PDDocument.load(flat).use { re ->
            assertEquals(0, (re.documentCatalog.acroForm?.fields ?: emptyList()).size)
            assertEquals(0, re.getPage(0).annotations.size, "widgets + annotations all baked/removed")
            val text = PDFTextStripper().getText(re)
            assertTrue("Baked free text" in text, "free text must be baked into page content")
            assertTrue("Ada Lovelace" in text, "field value must be baked")
            // the APPEND path turned /Contents into a stream array
            val contents = re.getPage(0).cosObject.getDictionaryObject(COSName.CONTENTS)
            println("T9R-evidence flatten /Contents after append+flatten: ${contents?.javaClass?.simpleName} $contents")
            assertTrue(contents is COSArray, "APPEND must have produced a /Contents array")
        }
    }

    /** Compile/runtime probe: dedicated annotation classes in the 2.0.27 port (report table). */
    @Test
    fun `port annotation class availability probe`() {
        fun has(fqn: String) = try { Class.forName(fqn); true } catch (e: ClassNotFoundException) { false }
        println("T9R-evidence PDAnnotationInk=${has("com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationInk")}")
        println("T9R-evidence PDAnnotationFreeText=${has("com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationFreeText")}")
        println("T9R-evidence PDFTextStripper=${has("com.tom_roush.pdfbox.text.PDFTextStripper")}")
    }
}
