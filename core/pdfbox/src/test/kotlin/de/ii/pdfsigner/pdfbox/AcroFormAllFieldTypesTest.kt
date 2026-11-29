package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.ByteArrayOutputStream
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * T2R — **AcroForm capability battery, decisive for T5/T6/T9** (JVM tier; the same
 * battery runs on ART in src/androidTest). Scope per plan §F2: ALL field types — text,
 * checkbox, radio group, dropdown — plus signature field read; and per §F5 BOTH export
 * modes — flattened final PDF and editable prefilled PDF.
 *
 * Two fixture directions:
 *  - READ cross-author: [TestPdfs.acroFormAllTypes] — hand-written, engine-independent.
 *  - FILL/EXPORT: [PortForms.newAllTypesDoc] — port-authored in-test (T0a fixtures not
 *    landed at the time of T2R; swap to shared fixtures at merge).
 *
 * What is deliberately NOT asserted here (recorded in reports/T2R.md instead): actual
 * cryptographic signing of the signature field (T8/T9 scope — only detection/type here).
 */
class AcroFormAllFieldTypesTest {

    @BeforeTest
    fun initPort() = PortTestInit.init()

    // ---------------------------------------------------------------- READ (cross-author)

    @Test
    fun `all five field types parse with correct names types and values`() {
        val doc = PDDocument.load(TestPdfs.acroFormAllTypes())
        doc.use {
            val acroForm = it.documentCatalog.acroForm
            val fields = acroForm.fields
            assertEquals(5, fields.size, "expected 5 top-level fields")

            // Names.
            assertEquals(
                setOf(PortForms.TEXT, PortForms.CHECK, PortForms.RADIO, PortForms.COMBO, PortForms.SIGNATURE),
                fields.map { f -> f.partialName }.toSet(),
            )
            // Types (FT): text, checkbox+radio (both Btn), choice, signature.
            assertEquals(setOf("Tx", "Btn", "Ch", "Sig"), fields.map { f -> f.fieldType }.toSet())

            val text = acroForm.getField(PortForms.TEXT)
            assertTrue(text is PDTextField, "FullName must parse as PDTextField")
            assertEquals("", text.valueAsString)

            val check = acroForm.getField(PortForms.CHECK)
            assertTrue(check is PDCheckBox, "Agreed must parse as PDCheckBox")
            assertEquals(false, check.isChecked)

            val radio = acroForm.getField(PortForms.RADIO)
            assertTrue(radio is PDRadioButton, "Color must parse as PDRadioButton")
            assertEquals("Red", radio.valueAsString, "preselected radio value must read")
            assertEquals(listOf("Red"), radio.selectedExportValues)

            val combo = acroForm.getField(PortForms.COMBO)
            assertTrue(combo is PDComboBox, "Salutation must parse as PDComboBox")
            // API note (2.0.27 semantics, recorded in reports/T2R.md): a choice field's
            // value is a LIST; getValueAsString() renders it as Arrays.toString -> "[Mrs]".
            assertEquals(listOf("Mrs"), combo.getValue())
            assertEquals("[Mrs]", combo.valueAsString)
            assertEquals(listOf("Mr", "Mrs", "Other"), combo.options)

            val signature = acroForm.getField(PortForms.SIGNATURE)
            assertTrue(signature is PDSignatureField, "SigField must parse as PDSignatureField")
        }
    }

    // ------------------------------------------- FILL + EXPORT, both modes (port-authored)

    @Test
    fun `fill all field types and export as editable pdf with fields`() {
        PortForms.newAllTypesDoc().use { doc ->
            val acroForm = doc.documentCatalog.acroForm

            // FILL: every fillable F2 type.
            (acroForm.getField(PortForms.TEXT) as PDTextField).setValue("Ada Lovelace")
            (acroForm.getField(PortForms.CHECK) as PDCheckBox).check()
            (acroForm.getField(PortForms.RADIO) as PDRadioButton).setValue("Green")
            (acroForm.getField(PortForms.COMBO) as PDComboBox).setValue("Mrs")

            val editable = ByteArrayOutputStream().also { doc.save(it) }.toByteArray()

            PDDocument.load(editable).use { reloaded ->
                val form = reloaded.documentCatalog.acroForm
                // Mode 2 (§F5): prefilled editable PDF — fields remain REAL form fields.
                assertEquals(5, form.fields.size, "editable export must keep all 5 fields")
                assertEquals("Ada Lovelace", form.getField(PortForms.TEXT).valueAsString)
                assertEquals(true, (form.getField(PortForms.CHECK) as PDCheckBox).isChecked)
                assertEquals("Green", (form.getField(PortForms.RADIO) as PDRadioButton).valueAsString)
                assertEquals(listOf("Mrs"), (form.getField(PortForms.COMBO) as PDComboBox).getValue())
                assertTrue(form.getField(PortForms.SIGNATURE) is PDSignatureField)
                // Filled text field carries a generated appearance stream.
                assertTrue(
                    form.getField(PortForms.TEXT).widgets.first().normalAppearanceStream != null,
                    "text widget must have a generated /AP after fill",
                )
                // Radio kid is on the selected state.
                val radio = form.getField(PortForms.RADIO) as PDRadioButton
                assertEquals(listOf("Green"), radio.selectedExportValues)
            }
        }
    }

    @Test
    fun `flattened export bakes values and removes editable fields`() {
        PortForms.newAllTypesDoc().use { doc ->
            val acroForm = doc.documentCatalog.acroForm
            (acroForm.getField(PortForms.TEXT) as PDTextField).setValue("Ada Lovelace")
            (acroForm.getField(PortForms.CHECK) as PDCheckBox).check()
            (acroForm.getField(PortForms.RADIO) as PDRadioButton).setValue("Green")
            (acroForm.getField(PortForms.COMBO) as PDComboBox).setValue("Mrs")

            // Mode 1 (§F5): flattened final PDF — values baked, no editable fields.
            acroForm.flatten()

            val flattened = ByteArrayOutputStream().also { doc.save(it) }.toByteArray()

            PDDocument.load(flattened).use { reloaded ->
                val form = reloaded.documentCatalog.acroForm
                val fields = form?.fields ?: emptyList()
                assertTrue(fields.isEmpty(), "flattened export must have no editable fields (was: ${fields.map { it.partialName }})")
                val page = reloaded.getPage(0)
                assertTrue(
                    page.annotations.isEmpty(),
                    "flattened export must have no widget annotations (was ${page.annotations.size})",
                )
                // The baked appearances live in the page now (Form XObjects via /Do).
                assertTrue(
                    page.resources.xObjectNames.iterator().hasNext(),
                    "flattened export must bake appearances into page resources",
                )
            }
        }
    }

    /**
     * Capability record for T8/T9: a signature field is READ as a field of type Sig with
     * an empty value (unsigned); filling it cryptographically is out of T2R scope.
     */
    @Test
    fun `signature field is detected as unsigned PDSignatureField`() {
        PortForms.newAllTypesDoc().use { doc ->
            val signature = doc.documentCatalog.acroForm.getField(PortForms.SIGNATURE) as PDSignatureField
            assertEquals("Sig", signature.fieldType)
            assertEquals(null, signature.signature, "freshly created signature field must be unsigned")
        }
    }
}
