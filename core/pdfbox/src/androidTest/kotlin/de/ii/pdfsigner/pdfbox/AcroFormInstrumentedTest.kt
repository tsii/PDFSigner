package de.ii.pdfsigner.pdfbox

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T2R — **decisive AcroForm capability battery on ART** (emulator; the same battery runs
 * as a JVM unit test in src/test). This is the tier T2's blocker lived in: plain PDFBox
 * 3.0.8 could not even load a PDF on Android (`NoClassDefFoundError: java/awt/Point` in
 * `PDDocument.<clinit>`). With the adopted pdfbox-android port this whole class runs on
 * the Android runtime — the engine that T5/T6/T9 build on.
 *
 * Runs the PRODUCTION init path: `PDFBoxResourceLoader.init(appContext)` with the port's
 * own AAR assets (AFM metrics, glyph lists) through the framework AssetManager. Evidence
 * tables: reports/T2R.md.
 */
@RunWith(AndroidJUnit4::class)
class AcroFormInstrumentedTest {

    @Before
    fun initPortOnAndroid() {
        // Production init path: real framework Context, real AssetManager, the port's
        // own bundled assets — no shims involved anywhere in this class.
        PDFBoxResourceLoader.init(
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext,
        )
    }

    @Test
    fun allFiveFieldTypesParseWithCorrectNamesAndTypes() {
        // READ (cross-author fixture: hand-written PDF, engine not the author).
        PDDocument.load(TestPdfs.acroFormAllTypes()).use { doc ->
            val acroForm = doc.documentCatalog.acroForm
            assertEquals(5 as Any?, acroForm.fields.size as Any?)
            assertEquals(
                setOf("Tx", "Btn", "Ch", "Sig") as Any?,
                acroForm.fields.map { it.fieldType }.toSet() as Any?,
            )
            assertEquals("Red", (acroForm.getField(PortForms.RADIO) as PDRadioButton).valueAsString)
            assertEquals(listOf("Mrs"), (acroForm.getField(PortForms.COMBO) as PDComboBox).getValue())
        }
    }

    @Test
    fun fillAllFieldTypesAndExportEditable() {
        PortForms.newAllTypesDoc().use { doc ->
            val acroForm = doc.documentCatalog.acroForm
            (acroForm.getField(PortForms.TEXT) as PDTextField).setValue("Ada Lovelace")
            (acroForm.getField(PortForms.CHECK) as PDCheckBox).check()
            (acroForm.getField(PortForms.RADIO) as PDRadioButton).setValue("Green")
            (acroForm.getField(PortForms.COMBO) as PDComboBox).setValue("Mrs")

            val editable = ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
            PDDocument.load(editable).use { reloaded ->
                val form = reloaded.documentCatalog.acroForm
                assertEquals("editable export must keep all 5 fields", 5 as Any?, form.fields.size as Any?)
                assertEquals("Ada Lovelace" as Any?, form.getField(PortForms.TEXT).valueAsString as Any?)
                assertEquals(true as Any?, (form.getField(PortForms.CHECK) as PDCheckBox).isChecked as Any?)
                assertEquals("Green", (form.getField(PortForms.RADIO) as PDRadioButton).valueAsString)
                assertEquals(listOf("Mrs"), (form.getField(PortForms.COMBO) as PDComboBox).getValue())
                assertTrue(
                    "text widget must have a generated /AP after fill",
                    form.getField(PortForms.TEXT).widgets.first().normalAppearanceStream != null,
                )
            }
        }
    }

    @Test
    fun flattenedExportBakesValuesAndRemovesFields() {
        PortForms.newAllTypesDoc().use { doc ->
            val acroForm = doc.documentCatalog.acroForm
            (acroForm.getField(PortForms.TEXT) as PDTextField).setValue("Ada Lovelace")
            (acroForm.getField(PortForms.CHECK) as PDCheckBox).check()
            (acroForm.getField(PortForms.RADIO) as PDRadioButton).setValue("Green")
            (acroForm.getField(PortForms.COMBO) as PDComboBox).setValue("Mrs")
            acroForm.flatten()

            val flattened = ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
            PDDocument.load(flattened).use { reloaded ->
                val fields = reloaded.documentCatalog.acroForm?.fields ?: emptyList()
                assertTrue("flattened export must have no editable fields", fields.isEmpty())
                val page = reloaded.getPage(0)
                assertTrue("flattened export must have no widgets", page.annotations.isEmpty())
                assertTrue(
                    "flattened export must bake appearances into page resources",
                    page.resources.xObjectNames.iterator().hasNext(),
                )
            }
        }
    }

    @Test
    fun type0SubsettingWithPortBundledFont() {
        // T6/T9 path on ART: Type0/TrueType subsetting. The font is the port's OWN bundled
        // Liberation Sans (asset the production FontMapper falls back to) — Android has no
        // /usr/share/fonts.
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val ttfBytes = context.assets.open("com/tom_roush/pdfbox/resources/ttf/LiberationSans-Regular.ttf")
            .use { it.readBytes() }

        PDDocument().use { doc ->
            doc.addPage(PDPage(PDRectangle(612f, 792f)))
            val font = PDType0Font.load(doc, ByteArrayInputStream(ttfBytes), true)
            PDPageContentStream(doc, doc.getPage(0)).use { cs ->
                cs.beginText(); cs.setFont(font, 12f); cs.newLineAtOffset(72f, 700f)
                cs.showText("Héllo Wörld — subset me on ART"); cs.endText()
            }
            val out = ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
            PDDocument.load(out).use { reloaded ->
                val page = reloaded.getPage(0)
                val fontName = page.resources.fontNames.first()
                val rereadFont = page.resources.getFont(fontName) as PDType0Font
                val embedded = rereadFont.fontDescriptor.fontFile2.toByteArray().size
                assertTrue(
                    "subset ($embedded B) must be non-empty and smaller than source (${ttfBytes.size} B)",
                    embedded in 1 until ttfBytes.size,
                )
            }
        }
    }
}
