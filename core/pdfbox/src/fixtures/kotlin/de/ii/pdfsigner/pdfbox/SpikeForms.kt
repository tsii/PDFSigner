package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationWidget
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import java.io.ByteArrayInputStream

/**
 * T9R — spike fixture: radio group whose kid appearance states carry **text markers**
 * (`(ON-Red)`, `(OFF-Red)`, ...) instead of vector dots, so the spike can prove — via
 * text extraction on the flattened output — exactly WHICH appearance state the engine's
 * `PDAcroForm.flatten()` bakes per kid widget.
 *
 * Deliberately mirrors the third-party "value written without appearance regeneration"
 * situation (values via COS `/V` + kid `/AS`, no engine `setValue()`): the NeedAppearances-era
 * trap the spike must characterize.
 */
object SpikeForms {

    const val RADIO = "Pick"

    fun newMarkerRadioDoc(): PDDocument {
        val doc = PDDocument()
        val page = PDPage(PDRectangle(612f, 792f))
        doc.addPage(page)

        val acroForm = PDAcroForm(doc)
        doc.documentCatalog.acroForm = acroForm
        // A /DR with Helv so the marker appearance streams' text ops resolve at extraction.
        val dr = COSDictionary()
        val fonts = COSDictionary()
        fonts.setItem(COSName.getPDFName("Helv"), PDType1Font.HELVETICA.cosObject)
        dr.setItem(COSName.getPDFName("Font"), fonts)
        acroForm.cosObject.setItem(COSName.getPDFName("DR"), dr)

        val radio = PDRadioButton(acroForm).apply {
            setPartialName(RADIO)
            setFieldFlags(1 shl 15) // radio flag
        }
        val kids = COSArray()
        listOf("Red", "Blue").forEach { on ->
            val states = COSDictionary()
            states.setItem(COSName.getPDFName(on), markerStream(doc, "ON-$on").cosObject)
            states.setItem(COSName.getPDFName("Off"), markerStream(doc, "OFF-$on").cosObject)
            val kidDict = COSDictionary()
            kidDict.setItem(COSName.getPDFName("Parent"), radio.cosObject)
            kidDict.setItem(COSName.getPDFName("Subtype"), COSName.getPDFName("Widget"))
            kidDict.setItem(COSName.getPDFName("Rect"), PDRectangle(72f, if (on == "Red") 600f else 550f, 12f, 12f).cosArray)
            kidDict.setItem(COSName.getPDFName("AP"), COSDictionary().apply {
                // /AP << /N << /<on> on-stream /Off off-stream >> >> (state dict directly under /N)
                setItem(COSName.getPDFName("N"), states)
            })
            kidDict.setItem(COSName.getPDFName("AS"), COSName.getPDFName("Off"))
            kids.add(kidDict)
            page.annotations.add(PDAnnotationWidget(kidDict))
        }
        radio.cosObject.setItem(COSName.getPDFName("Kids"), kids)
        acroForm.setFields(listOf(radio))
        return doc
    }

    private fun markerStream(doc: PDDocument, marker: String): PDAppearanceStream {
        val content = "BT /Helv 10 Tf 0 g 0 2 Td ($marker) Tj ET"
        val pdStream = PDStream(doc, ByteArrayInputStream(content.toByteArray(Charsets.ISO_8859_1)))
        val res = COSDictionary()
        val fonts = COSDictionary()
        fonts.setItem(COSName.getPDFName("Helv"), PDType1Font.HELVETICA.cosObject)
        res.setItem(COSName.getPDFName("Font"), fonts)
        return PDAppearanceStream(pdStream.cosObject).apply {
            setBBox(PDRectangle(60f, 14f))
            cosObject.setItem(COSName.getPDFName("Resources"), res)
        }
    }
}
