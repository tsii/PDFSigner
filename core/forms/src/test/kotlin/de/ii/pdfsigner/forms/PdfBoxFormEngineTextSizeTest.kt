package de.ii.pdfsigner.forms

import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.PdfBoxDocument
import de.ii.pdfsigner.core.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * FR-13 — text-size engine witness battery (wallclock exec-f6876d33 planner item:
 * resolved default size + A-/A+ ladder). Focused, JVM-only, no fixtures needed —
 * every doc is port-authored in-test. Anchors: reported in reports/FR13_ENGINE.md.
 *
 * Witnesses:
 *  | resolved-default chain: declared /DA → form /DA → surrounding inference → design clamp |
 *  | 0.7-height clamp at BOTH band edges (8 / 24) |
 *  | ladder monotonicity + hard bounds 6..72 |
 *  | fill-size wiring: explicit + default-sized fills re-render /AP, /DA untouched |
 */
class PdfBoxFormEngineTextSizeTest {

    private val engine = PdfBoxFormEngine()

    @BeforeTest
    fun initPort() = FormsTestInit.init()

    // ------------------------------------------------------------------ crafting

    /** One crafted text field: /DA string (null = absent) + widget rect on page 1. */
    private data class TextFieldSpec(
        val qualifiedName: String,
        val da: String?,
        val x: Float,
        val y: Float,
        val width: Float,
        val height: Float,
    )

    /** Port-authored one-page form with [fieldSpecs] (+ optional AcroForm default /DA). */
    private fun formWith(vararg fieldSpecs: TextFieldSpec, formDa: String? = null): ByteArray {
        val pdf = PDDocument()
        val page = PDPage(PDRectangle(612f, 792f))
        pdf.addPage(page)
        val acroForm = PDAcroForm(pdf)
        pdf.documentCatalog.acroForm = acroForm
        val dr = PDResources()
        dr.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
        acroForm.defaultResources = dr
        if (formDa != null) acroForm.defaultAppearance = formDa
        val fields = mutableListOf<com.tom_roush.pdfbox.pdmodel.interactive.form.PDField>()
        for (spec in fieldSpecs) {
            val field = PDTextField(acroForm).apply {
                setPartialName(spec.qualifiedName)
                if (spec.da != null) defaultAppearance = spec.da
            }
            fields += field
            field.widgets.first().apply {
                rectangle = PDRectangle(spec.x, spec.y, spec.width, spec.height)
                page.annotations.add(this)
            }
        }
        acroForm.setFields(fields)
        val bytes = ByteArrayOutputStream().also { pdf.save(it) }.toByteArray()
        pdf.close()
        return bytes
    }

    private fun <R> onForm(bytes: ByteArray, block: (PdfBoxDocument) -> R): R {
        val doc = PdfBoxDocumentSource { _ -> ByteArrayInputStream(bytes) }
            .openDocument(Uri("fixture://text-size"))
        try {
            return block(doc)
        } finally {
            doc.pdf.close()
        }
    }

    /** The /AP /N stream content of [qualifiedName]'s first widget, ISO-decoded. */
    private fun appearanceContent(doc: PdfBoxDocument, qualifiedName: String): String {
        val widget = doc.pdf.documentCatalog.acroForm.getField(qualifiedName).widgets.first()
        val normal = widget.cosObject.getDictionaryObject(COSName.AP) as? com.tom_roush.pdfbox.cos.COSDictionary
            ?: error("field '$qualifiedName' has no /AP")
        val stream = normal.getDictionaryObject(COSName.N) as COSStream
        val bytes = ByteArrayOutputStream().also { buffer ->
            stream.createInputStream().use { it.copyTo(buffer) }
        }.toByteArray()
        return String(bytes, Charsets.ISO_8859_1)
    }

    // ----------------------------------------------------------------- resolved defaults

    @Test
    fun `declared DA size wins`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv 10 Tf 0 g", 72f, 700f, 200f, 20f),
        )
        onForm(bytes) { doc ->
            assertEquals(10f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `auto size marker falls through to the design clamp`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv 0 Tf 0 g", 72f, 700f, 200f, 20f),
        )
        onForm(bytes) { doc ->
            // No declared, no siblings → design clamp: round(20 · 0.7) = 14.
            assertEquals(14f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `negative size operand is skipped like the auto marker`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv -3 Tf 0 g", 72f, 700f, 200f, 20f),
        )
        onForm(bytes) { doc ->
            assertEquals(14f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `form-level DA is the declared fallback`() {
        val bytes = formWith(
            TextFieldSpec("a", null, 72f, 700f, 200f, 20f),
            formDa = "/Helv 9 Tf 0 g",
        )
        onForm(bytes) { doc ->
            assertEquals(9f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `surrounding inference picks the nearest same page declared size`() {
        val bytes = formWith(
            TextFieldSpec("a", null, 100f, 700f, 100f, 20f),
            TextFieldSpec("far", "/Helv 18 Tf 0 g", 500f, 100f, 100f, 20f),
            TextFieldSpec("near", "/Helv 12 Tf 0 g", 210f, 700f, 100f, 20f),
        )
        onForm(bytes) { doc ->
            assertEquals(12f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `surrounding inference ignores other pages`() {
        val pdf = PDDocument()
        val page1 = PDPage(PDRectangle(612f, 792f)).also { pdf.addPage(it) }
        val page2 = PDPage(PDRectangle(612f, 792f)).also { pdf.addPage(it) }
        val acroForm = PDAcroForm(pdf)
        pdf.documentCatalog.acroForm = acroForm
        val dr = PDResources()
        dr.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
        acroForm.defaultResources = dr
        val fieldA = PDTextField(acroForm).apply {
            setPartialName("a")
            widgets.first().apply {
                rectangle = PDRectangle(72f, 700f, 100f, 20f)
                page1.annotations.add(this)
            }
        }
        val fieldOtherPage = PDTextField(acroForm).apply {
            setPartialName("otherPage")
            defaultAppearance = "/Helv 16 Tf 0 g"
            widgets.first().apply {
                rectangle = PDRectangle(74f, 700f, 100f, 20f)
                page2.annotations.add(this)
            }
        }
        acroForm.setFields(listOf(fieldA, fieldOtherPage))
        val bytes = ByteArrayOutputStream().also { pdf.save(it) }.toByteArray()
        pdf.close()
        onForm(bytes) { doc ->
            assertEquals(14f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `design clamp minimum 8`() {
        val bytes = formWith(
            TextFieldSpec("a", null, 72f, 700f, 120f, 10f),
        )
        onForm(bytes) { doc ->
            assertEquals(8f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `design clamp rounds before clamping`() {
        val bytes = formWith(
            TextFieldSpec("a", null, 72f, 700f, 120f, 14.4f),
        )
        onForm(bytes) { doc ->
            // 14.4 · 0.7 = 10.08 → 10
            assertEquals(10f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `design clamp maximum 24`() {
        val bytes = formWith(
            TextFieldSpec("a", null, 72f, 700f, 200f, 50f),
        )
        onForm(bytes) { doc ->
            // 50 · 0.7 = 35 → clamped to 24
            assertEquals(24f, engine.resolvedTextSize(doc, "a"))
        }
    }

    @Test
    fun `unknown or non-text fields are rejected not guessed`() {
        val pdf = PDDocument()
        val page = PDPage(PDRectangle(612f, 792f))
        pdf.addPage(page)
        val acroForm = PDAcroForm(pdf)
        pdf.documentCatalog.acroForm = acroForm
        val check = PDCheckBox(acroForm).apply { setPartialName("chk") }
        check.widgets.first().apply {
            rectangle = PDRectangle(72f, 650f, 14f, 14f)
            page.annotations.add(this)
        }
        acroForm.setFields(listOf(check))
        val bytes = ByteArrayOutputStream().also { pdf.save(it) }.toByteArray()
        pdf.close()
        onForm(bytes) { doc ->
            assertFailsWith<IllegalArgumentException> { engine.resolvedTextSize(doc, "chk") }
            assertFailsWith<IllegalArgumentException> { engine.resolvedTextSize(doc, "nope") }
        }
    }

    // ----------------------------------------------------------------- A-/A+ ladder

    @Test
    fun `ladder steps ±1 monotonically inside the band`() {
        var size = 10f
        assertEquals(10f, size)
        val up = (11..20).map {
            size = TextSizeLadder.increase(size)
            size
        }
        assertEquals((11..20).map { it.toFloat() }, up)
        val down = (19 downTo 10).map {
            size = TextSizeLadder.decrease(size)
            size
        }
        assertEquals((19 downTo 10).map { it.toFloat() }, down)
    }

    @Test
    fun `ladder clamps at the hard bounds`() {
        var size = 6f
        size = TextSizeLadder.decrease(size)
        assertEquals(TextSizeLadder.MIN_PT, size)
        assertTrue(TextSizeLadder.isAtMin(size))
        size = 72f
        size = TextSizeLadder.increase(size)
        assertEquals(TextSizeLadder.MAX_PT, size)
        assertTrue(TextSizeLadder.isAtMax(size))
        assertFalse(TextSizeLadder.isAtMin(7f))
        assertFalse(TextSizeLadder.isAtMax(71f))
    }

    @Test
    fun `ladder clamp coerces strays into the band`() {
        assertEquals(TextSizeLadder.MIN_PT, TextSizeLadder.clamp(1f))
        assertEquals(TextSizeLadder.MAX_PT, TextSizeLadder.clamp(500f))
        assertEquals(13f, TextSizeLadder.clamp(13f))
    }

    // ----------------------------------------------------------------- fill-size wiring

    @Test
    fun `explicit fill size re-renders AP at that size and leaves DA untouched`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv 10 Tf 0 g", 72f, 700f, 328f, 20f),
        )
        onForm(bytes) { doc ->
            engine.fill(doc, "a", FieldValue.Text("hello"), textSizePt = 20f)
            val content = appearanceContent(doc, "a")
            assertContains(content, "Helv 20 Tf")
            val field = doc.pdf.documentCatalog.acroForm.getField("a")
            assertEquals("/Helv 10 Tf 0 g", (field as PDTextField).defaultAppearance)
        }
    }

    @Test
    fun `default-less fill bakes the resolved default`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv 0 Tf 0 g", 72f, 700f, 328f, 20f),
        )
        onForm(bytes) { doc ->
            engine.fill(doc, "a", FieldValue.Text("hello"))
            val content = appearanceContent(doc, "a")
            assertContains(content, "Helv 14 Tf")
            // The document stays reset-clean: the auto marker survives.
            assertEquals("/Helv 0 Tf 0 g", (doc.pdf.documentCatalog.acroForm.getField("a") as PDTextField).defaultAppearance)
        }
    }

    @Test
    fun `non-positive explicit sizes are rejected`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv 10 Tf 0 g", 72f, 700f, 200f, 20f),
        )
        onForm(bytes) { doc ->
            assertFailsWith<IllegalArgumentException> {
                engine.fill(doc, "a", FieldValue.Text("x"), textSizePt = 0f)
            }
            assertFailsWith<IllegalArgumentException> {
                engine.fill(doc, "a", FieldValue.Text("x"), textSizePt = -2f)
            }
        }
    }

    @Test
    fun `applyFieldValues textSizes map applies per field`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv 10 Tf 0 g", 72f, 700f, 200f, 20f),
            TextFieldSpec("b", "/Helv 10 Tf 0 g", 72f, 650f, 200f, 20f),
        )
        onForm(bytes) { doc ->
            engine.applyFieldValues(
                doc,
                mapOf("a" to FieldValue.Text("A"), "b" to FieldValue.Text("B")),
                textSizes = mapOf("b" to 16f),
            )
            assertContains(appearanceContent(doc, "a"), "Helv 10 Tf")
            assertContains(appearanceContent(doc, "b"), "Helv 16 Tf")
        }
    }

    // ----------------------------------------------------------------- in-memory state

    @Test
    fun `FormTextSizes retains sizes in memory only and resets`() {
        val bytes = formWith(
            TextFieldSpec("a", "/Helv 0 Tf 0 g", 72f, 700f, 328f, 20f),
        )
        val sizes = FormTextSizes()
        onForm(bytes) { doc ->
            // no step yet → engine default
            assertEquals(14f, sizes.currentSizePt(doc, "a", engine))
            sizes.retain("a", 13f)
            assertEquals(13f, sizes.retainedSizePt("a"))
            assertEquals(13f, sizes.currentSizePt(doc, "a", engine))
            // Document filled at the retained size…
            engine.fill(doc, "a", FieldValue.Text("hi"), textSizePt = sizes.currentSizePt(doc, "a", engine))
            assertContains(appearanceContent(doc, "a"), "Helv 13 Tf")
            sizes.clearAll()
            // …and the reopen resets: retained map empty, default recomputed.
            assertNull(sizes.retainedSizePt("a"))
            assertEquals(14f, sizes.currentSizePt(doc, "a", engine))
        }
    }
}
