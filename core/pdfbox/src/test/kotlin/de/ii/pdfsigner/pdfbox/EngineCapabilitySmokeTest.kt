package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.core.Uri
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType0Font
import org.apache.pdfbox.pdmodel.interactive.form.PDCheckBox
import org.apache.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlin.io.path.createTempFile
import kotlin.io.path.outputStream
import kotlin.io.path.writeBytes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T2 **engine evidence** (OPEN_QUESTIONS: plain Apache PDFBox vs. Android port).
 *
 * Not a functional test of T2 features — a repeatable proof of the capabilities the later
 * lanes need from the engine, all on plain PDFBox 3.0.8, no Android port:
 *  - **load** (parse a hand-written, spec-shaped PDF),
 *  - **AcroForm read + fill** (text field appearance generation, checkbox on-state) — T5,
 *  - **export** (save filled doc to bytes and re-read it) — T9,
 *  - **Type0/TrueType subsetting** (embedded subset far smaller than the source font) — T6/T9.
 *
 * The AWT-independence of exactly this path is proven separately by [NoAwtSmokeTest]
 * (Android has no `java.awt`); DEX feasibility against android-37.2 by
 * tools/pdfbox_android_dex_check.sh. Evidence summary: reports/T2.md.
 */
class EngineCapabilitySmokeTest {

    private val uri = Uri("content://test.provider/documents/form.pdf")

    private fun sourceWith(fixture: ByteArray): PdfBoxDocumentSource {
        val store = mutableMapOf(uri.value to fixture)
        return PdfBoxDocumentSource { u ->
            val bytes = store[u.value] ?: throw java.io.FileNotFoundException(u.value)
            java.io.ByteArrayInputStream(bytes)
        }
    }

    @Test
    fun `acroForm read fill and export round-trip on plain pdfbox`() {
        val source = sourceWith(TestPdfs.acroForm())
        val document = source.openDocument(uri)

        val acroForm = document.pdf.documentCatalog.acroForm
        // READ: both spec-shaped fields parse with correct type.
        assertEquals(setOf("Tx", "Btn"), acroForm.fields.map { it.fieldType }.toSet())
        val nameField = acroForm.getField("FullName")
        assertTrue(nameField is PDTextField, "FullName must parse as PDTextField")
        val agreedField = acroForm.getField("Agreed")
        assertTrue(agreedField is PDCheckBox, "Agreed must parse as PDCheckBox")

        // FILL: text field value + generated appearance stream; checkbox to its on state.
        nameField.setValue("Ada Lovelace")
        agreedField.check()
        val onValue = agreedField.onValue
        assertEquals(true, agreedField.isChecked, "checkbox value must be on (${onValue})")

        // EXPORT: save the filled document to bytes (export-lane precursor).
        val filled = ByteArrayOutputStream().also { document.pdf.save(it) }.toByteArray()
        source.close()

        // Round-trip: re-load the exported bytes as a fresh reader would.
        Loader.loadPDF(filled).use { reloaded ->
            assertEquals(1, reloaded.numberOfPages)
            val rereadForm = reloaded.documentCatalog.acroForm
            assertEquals("Ada Lovelace", rereadForm.getField("FullName").valueAsString)
            assertEquals(onValue, (rereadForm.getField("Agreed") as PDCheckBox).onValue)
            assertEquals(true, rereadForm.getField("Agreed").valueAsString == onValue)
            // Filled text field carries a generated appearance stream (visible when opened).
            val widget = rereadForm.getField("FullName").widgets.first()
            assertTrue(widget.normalAppearanceStream != null, "text widget must have a generated /AP")
        }
    }

    @Test
    fun `type0 truetype embedding with subsetting works`() {
        val ttf = findTtf()
        val originalTtfSize = ttf.length()

        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle(612f, 792f)))
            // Type0 (CID) embedding of a TrueType font, subset=true — the T6/T9 path.
            val font = PDType0Font.load(doc, ttf.inputStream(), true)
            PDPageContentStream(doc, doc.getPage(0)).use { cs ->
                cs.beginText()
                cs.setFont(font, 12f)
                cs.newLineAtOffset(72f, 700f)
                cs.showText("Héllo Wörld — subset me")
                cs.endText()
            }
            val out = ByteArrayOutputStream().also { doc.save(it) }.toByteArray()

            // Re-read the saved document: the embedded font must be present and a true subset.
            Loader.loadPDF(out).use { reloaded ->
                val rereadFont = reloaded.getPage(0).resources.fontNames
                    .map { reloaded.getPage(0).resources.getFont(it) }
                    .filterIsInstance<PDType0Font>()
                    .single()
                val embedded = rereadFont.fontDescriptor.fontFile2.toByteArray().size
                assertTrue(embedded in 1 until originalTtfSize.toInt(),
                    "embedded subset must be non-empty and smaller than the $originalTtfSize-byte source (was $embedded)")
                println("T2 evidence: Type0 subset embedded = $embedded bytes (source TTF = $originalTtfSize bytes)")
            }
        }
    }

    /** Locates a system TrueType font for the subsetting evidence; container ships DejaVu. */
    private fun findTtf(): File {
        val dejavu = File("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf")
        if (dejavu.exists()) return dejavu
        return File("/usr/share/fonts").walkTopDown().filter { it.extension.equals("ttf", true) }.first()
    }
}
