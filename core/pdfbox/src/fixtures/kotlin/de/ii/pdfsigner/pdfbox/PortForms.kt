package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.PDResources
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDSignatureField
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * T2R — port-authored all-field-types AcroForm generator (T0a fixtures not landed yet;
 * hand-written cross-author READ fixtures live in [TestPdfs.acroFormAllTypes]).
 *
 * Builds a one-page form with every F2 field type: text, checkbox, radio group (3 kids,
 * manually built kid widgets with on/off appearance states, the structure Acrobat-era
 * generators write), dropdown combo and signature field.
 */
object PortForms {

    const val TEXT = "FullName"
    const val CHECK = "Agreed"
    const val RADIO = "Color"
    const val COMBO = "Salutation"
    const val SIGNATURE = "SigField"

    fun newAllTypesDoc(): PDDocument {
        val doc = PDDocument()
        val page = PDPage(PDRectangle(612f, 792f))
        doc.addPage(page)

        val acroForm = PDAcroForm(doc)
        doc.documentCatalog.acroForm = acroForm
        val dr = PDResources()
        dr.put(COSName.getPDFName("Helv"), PDType1Font.HELVETICA)
        acroForm.defaultResources = dr
        acroForm.defaultAppearance = "/Helv 10 Tf 0 g"

        // Text field — merged field+widget (the 2.x pattern: no /Kids -> the field dict
        // itself is the widget).
        val text = PDTextField(acroForm).apply {
            setPartialName(TEXT)
            defaultAppearance = "/Helv 10 Tf 0 g"
        }
        text.widgets.first().apply {
            rectangle = PDRectangle(72f, 700f, 328f, 20f)
            page.annotations.add(this)
        }

        // Checkbox — one kid, ZapfDingbats check glyph like Acrobat writes it.
        val check = PDCheckBox(acroForm).apply {
            setPartialName(CHECK)
        }
        val checkWidget = check.widgets.first()
        checkWidget.apply {
            rectangle = PDRectangle(72f, 650f, 14f, 14f)
            val mk = COSDictionary()
            val bc = COSArray().apply { add(0f.cos()); add(0f.cos()); add(0f.cos()) }
            val bg = COSArray().apply { add(1f.cos()); add(1f.cos()); add(1f.cos()) }
            mk.setItem(COSName.getPDFName("BC"), bc)
            mk.setItem(COSName.getPDFName("BG"), bg)
            mk.setItem(COSName.getPDFName("CA"), "4".cosString())
            cosObject.setItem(COSName.getPDFName("MK"), mk)
            page.annotations.add(this)
        }

        // Radio group — 3 kid widgets with hand-built on/off appearance states
        // (PDType1Font-style circle dots); the appearance generator regenerates these.
        val radio = PDRadioButton(acroForm).apply {
            setPartialName(RADIO)
            setExportValues(listOf("Red", "Green", "Blue"))
            setFieldFlags(1 shl 15) // radio flag
        }
        val kids = COSArray()
        listOf(580f, 550f, 520f).forEachIndexed { i, y ->
            val kidDict = COSDictionary()
            kidDict.setItem(COSName.PARENT, radio.cosObject)
            kidDict.setItem(COSName.SUBTYPE, COSName.getPDFName("Widget"))
            kidDict.setItem(COSName.RECT, PDRectangle(72f, y, 12f, 12f).cosArray)
            kidDict.setItem(COSName.AP, radioAp(doc, radio.exportValues[i]))
            kids.add(kidDict)
            val widget = PDAnnotationWidget(kidDict)
            page.annotations.add(widget)
        }
        radio.cosObject.setItem(COSName.KIDS, kids)

        // Dropdown combo — three options.
        val combo = PDComboBox(acroForm).apply {
            setPartialName(COMBO)
            defaultAppearance = "/Helv 10 Tf 0 g"
            setOptions(listOf("Mr", "Mrs", "Other"))
        }
        combo.widgets.first().apply {
            rectangle = PDRectangle(72f, 500f, 128f, 20f)
            page.annotations.add(this)
        }

        // Signature field — bare widget (empty appearance is legal for Sig).
        val signature = PDSignatureField(acroForm).apply { setPartialName(SIGNATURE) }
        signature.widgets.first().apply {
            rectangle = PDRectangle(72f, 400f, 228f, 70f)
            page.annotations.add(this)
        }

        acroForm.setFields(listOf(text, check, radio, combo, signature))
        return doc
    }

    /** Radio kid appearance dictionary: `/D << /<on> on-stream /Off off-stream >>`. */
    private fun radioAp(doc: PDDocument, onValue: String): PDAppearanceDictionary {
        val states = COSDictionary()
        states.setItem(COSName.getPDFName(onValue), dotStream(doc, filled = true))
        states.setItem(COSName.getPDFName("Off"), dotStream(doc, filled = false))
        return PDAppearanceDictionary().apply {
            setNormalAppearance(PDAppearanceEntry(states))
        }
    }

    private fun dotStream(doc: PDDocument, filled: Boolean): PDAppearanceStream {
        val content = if (filled) {
            "0 0 0 rg 0.6 0 4.8 4.8 re f"
        } else {
            "0 0 0 rg 0.1 w 0.3 0.3 4.4 4.4 re S"
        }
        val pdStream = PDStream(doc, ByteArrayInputStream(content.toByteArray(Charsets.ISO_8859_1)))
        return PDAppearanceStream(pdStream.cosObject).apply {
            setBBox(PDRectangle(6f, 6f))
        }
    }
}

private fun Float.cos(): com.tom_roush.pdfbox.cos.COSFloat = com.tom_roush.pdfbox.cos.COSFloat(this)
private fun String.cosString(): com.tom_roush.pdfbox.cos.COSString = com.tom_roush.pdfbox.cos.COSString(this)
