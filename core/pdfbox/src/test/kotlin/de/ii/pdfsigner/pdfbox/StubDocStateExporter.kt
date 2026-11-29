package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDCheckBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDComboBox
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDRadioButton
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportException
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * T9R — **SPIKE-GRADE stub exporter** (test sources only; the real exporter is T9).
 *
 * The minimal implementation of the frozen contract's [de.ii.pdfsigner.core.Exporter]
 * input: a [DocState] (stub-constructed by the tests) is applied to an open [PDDocument]
 * in either [ExportMode]. It exists to prove both §F5 paths on the adopted port and to
 * collect the exact API calls + pitfalls T9 must build on (see reports/T9R.md):
 *
 * - FLATTENED_FINAL — fill values (appearance-generating setters), bake ink + free text
 *   into page content (PDPageContentStream APPEND), then `PDAcroForm.flatten()`.
 * - PREFILLED_EDITABLE_FORM — fill values, attach ink as /Ink annotations and free text
 *   as /FreeText annotations (hand-built /AP; the 2.x port has NO annotation appearance
 *   generator for these), clear NeedAppearances.
 *
 * OW-2 feed-forward: [state] carries no signature-store handle, so signature placements
 * are rejected here — T9 must extend the Exporter contract or document the hand-over.
 */
object StubDocStateExporter {

    fun export(doc: PDDocument, state: DocState, mode: ExportMode): ByteArray {
        require(state.pageCount == doc.numberOfPages) {
            "DocState.pageCount ${state.pageCount} != document pages ${doc.numberOfPages}"
        }
        require(state.signaturePlacements.isEmpty()) {
            "OW-2: stub has no signature-store handle; T9 must extend the Exporter contract"
        }
        try {
            val form = doc.documentCatalog.acroForm
            // T9R finding: ordinary documents (e.g. multipage.pdf) have NO AcroForm at
            // all — the exporter must work for them (ink + free text only).
            // T9R finding (headline): with NeedAppearances=true the port SKIPS appearance
            // generation in the fill setters -> a flattened export would bake NOTHING.
            // Clear the flag BEFORE filling.
            form?.setNeedAppearances(false)
            if (state.fieldValues.isNotEmpty()) {
                if (form == null) throw ExportException("document has no AcroForm but DocState carries field values")
                applyFieldValues(form, state.fieldValues)
            }
            when (mode) {
                ExportMode.PREFILLED_EDITABLE_FORM -> {
                    attachInkAnnotations(doc, state.inkStrokes)
                    attachFreeTextAnnotations(doc, state.freeTexts)
                }
                ExportMode.FLATTENED_FINAL -> {
                    bakeInkAndFreeText(doc, state)
                    form?.flatten()
                }
            }
            return ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        } catch (e: IOException) {
            throw ExportException("stub export failed (${mode.name})", e)
        }
    }

    // ------------------------------------------------------------ field values (T5 feed-forward)

    /**
     * DocState keys fields by FULLY qualified name; `PDAcroForm.getField` matches that.
     * Fill API per type (exact calls T5 reuses):
     * - Text -> PDTextField.setValue (generates /AP from /DA + /DR)
     * - Checkbox -> PDCheckBox.check() / unCheck()
     * - Radio -> PDRadioButton.setValue(onValue) (onValue must be a kid on-state/export value)
     * - Dropdown -> PDComboBox.setValue(option) (option must be in /Opt; stored as a LIST)
     */
    private fun applyFieldValues(form: PDAcroForm, values: Map<String, FieldValue>) {
        for ((name, value) in values) {
            val field = form.getField(name)
                ?: throw ExportException("no AcroForm field with qualified name '$name'")
            try {
                when (value) {
                    is FieldValue.Text ->
                        (field as? PDTextField ?: mismatch(name, "Tx", value)).setValue(value.text)
                    is FieldValue.Checkbox -> {
                        val box = field as? PDCheckBox ?: mismatch(name, "Btn", value)
                        if (value.checked) box.check() else box.unCheck()
                    }
                    is FieldValue.Radio ->
                        (field as? PDRadioButton ?: mismatch(name, "Btn", value)).setValue(value.onValue)
                    is FieldValue.Dropdown ->
                        (field as? PDComboBox ?: mismatch(name, "Ch", value)).setValue(value.option)
                }
            } catch (e: IOException) {
                throw ExportException("fill failed for field '$name'", e)
            }
        }
    }

    private fun mismatch(name: String, ft: String, value: FieldValue): Nothing =
        throw ExportException("field '$name' is not $ft; cannot apply ${value::class.simpleName}")

    // ------------------------------------------------------------ ink: annotation vs content

    private fun attachInkAnnotations(doc: PDDocument, strokes: List<InkStroke>) {
        for (stroke in strokes) {
            val page = doc.getPage(stroke.page)
            val dict = inkAnnotation(doc, stroke)
            // Raw COS append — COMPILE-PROBE FINDING: the 2.0.27 port has NO
            // PDAnnotationInk class (unresolved reference); /Ink must be built from raw COS.
            val annots = page.cosObject.getDictionaryObject(COSName.getPDFName("Annots")) as? COSArray
                ?: COSArray().also { page.cosObject.setItem(COSName.getPDFName("Annots"), it) }
            annots.add(dict)
        }
    }

    /** /Ink annotation via raw COS + hand-built /AP (2.x port: no typed class, no appearance generator). */
    private fun inkAnnotation(doc: PDDocument, stroke: InkStroke): COSDictionary {
        val pts = stroke.points
        val pad = stroke.baseWidth.coerceAtLeast(1f)
        val minX = pts.minOf { it.x } - pad
        val maxX = pts.maxOf { it.x } + pad
        val minY = pts.minOf { it.y } - pad
        val maxY = pts.maxOf { it.y } + pad
        val r = (stroke.colorArgb ushr 16 and 0xFF) / 255f
        val g = (stroke.colorArgb ushr 8 and 0xFF) / 255f
        val b = (stroke.colorArgb and 0xFF) / 255f

        val ink = COSDictionary()
        ink.setItem(COSName.getPDFName("Type"), COSName.getPDFName("Annot"))
        ink.setItem(COSName.getPDFName("Subtype"), COSName.getPDFName("Ink"))
        ink.setItem(COSName.getPDFName("Rect"), PDRectangle(minX, minY, maxX - minX, maxY - minY).cosArray)
        // /InkList: points in PAGE user space (round-trips for re-edit).
        ink.setItem(COSName.getPDFName("InkList"), COSArray().apply {
            add(COSArray().apply { pts.forEach { add(COSFloat(it.x)); add(COSFloat(it.y)) } })
        })
        ink.setItem(COSName.C, COSArray().apply {
            add(COSFloat(r)); add(COSFloat(g)); add(COSFloat(b))
        })
        ink.setItem(COSName.CONTENTS, COSString("pen ink"))
        // /AP: variable-width polyline, coords relative to the Rect origin.
        val apContent = buildString {
            append("$r $g $b RG\n")
            for (i in 0 until pts.size - 1) {
                append("${pts[i].width} w ${pts[i].x - minX} ${pts[i].y - minY} m ")
                append("${pts[i + 1].x - minX} ${pts[i + 1].y - minY} l S\n")
            }
        }
        val ap = appearanceStream(
            doc, apContent,
            PDRectangle(maxX - minX, maxY - minY),
            COSDictionary(), // no resources needed for stroke ops
        )
        ink.setItem(COSName.getPDFName("AP"), COSDictionary().apply {
            setItem(COSName.getPDFName("N"), ap.cosObject)
        })
        return ink
    }

    // ------------------------------------------------------------ free text: annotation vs content

    private fun attachFreeTextAnnotations(doc: PDDocument, items: List<FreeTextItem>) {
        for (item in items) {
            val page = doc.getPage(item.page)
            val dict = freeTextDict(doc, item)
            // Raw COS append: the 2.0.27 port has no dedicated FreeText annotation class.
            val annots = page.cosObject.getDictionaryObject(COSName.getPDFName("Annots")) as? COSArray
                ?: COSArray().also { page.cosObject.setItem(COSName.getPDFName("Annots"), it) }
            annots.add(dict)
        }
    }

    /** /FreeText annotation via raw COS (no dedicated class in the 2.0.27 port) + hand-built /AP. */
    private fun freeTextDict(doc: PDDocument, item: FreeTextItem): COSDictionary {
        val lines = item.text.split('\n')
        val height = (lines.size * item.fontSizePt * 1.2f).coerceAtLeast(item.fontSizePt * 1.2f)
        val rect = PDRectangle(item.position.x, item.position.y - item.fontSizePt * 0.25f, 240f, height)

        val dict = COSDictionary()
        dict.setItem(COSName.getPDFName("Type"), COSName.getPDFName("Annot"))
        dict.setItem(COSName.getPDFName("Subtype"), COSName.getPDFName("FreeText"))
        dict.setItem(COSName.getPDFName("Rect"), rect.cosArray)
        dict.setItem(COSName.CONTENTS, COSString(item.text))
        // /DA: default appearance; viewers that regenerate render from Contents + DA.
        dict.setItem(COSName.getPDFName("DA"), COSString("/Helv ${item.fontSizePt} Tf 0 g"))
        dict.setInt(COSName.F, 4) // print flag

        // Hand-built /AP so appearance-less viewers still render the text.
        val apContent = buildString {
            append("BT /Helv ${item.fontSizePt} Tf 0 g\n")
            lines.forEachIndexed { i, line ->
                append("0 ${item.fontSizePt * (1.2f * (lines.size - 1 - i))} Td (${escape(line)}) Tj\n")
            }
            append("ET\n")
        }
        val ap = appearanceStream(doc, apContent, PDRectangle(rect.width, rect.height), helvResources())
        dict.setItem(COSName.getPDFName("AP"), COSDictionary().apply {
            setItem(COSName.getPDFName("N"), ap.cosObject)
        })
        return dict
    }

    // ------------------------------------------------------------ FLATTENED: bake ink + text into content

    private fun bakeInkAndFreeText(doc: PDDocument, state: DocState) {
        val pages = (state.inkStrokes.map { it.page } + state.freeTexts.map { it.page }).toSet()
        for (pageIndex in pages.sorted()) {
            val page = doc.getPage(pageIndex)
            val strokes = state.inkStrokes.filter { it.page == pageIndex }
            val texts = state.freeTexts.filter { it.page == pageIndex }
            // APPEND: keeps original content, adds a new stream to the /Contents array.
            PDPageContentStream(doc, page, PDPageContentStream.AppendMode.APPEND, true).use { cs ->
                for (s in strokes) {
                    val r = (s.colorArgb ushr 16 and 0xFF)
                    val g = (s.colorArgb ushr 8 and 0xFF)
                    val b = (s.colorArgb and 0xFF)
                    cs.setStrokingColor(r, g, b)
                    for (i in 0 until s.points.size - 1) {
                        // Per-segment width: a PDF stroke has ONE width — the velocity
                        // curve needs segmentation (or a filled polygon) in real T9.
                        cs.setLineWidth(s.points[i].width)
                        cs.moveTo(s.points[i].x, s.points[i].y)
                        cs.lineTo(s.points[i + 1].x, s.points[i + 1].y)
                        cs.stroke()
                    }
                }
                for (t in texts) {
                    t.text.split('\n').forEachIndexed { i, line ->
                        cs.beginText()
                        cs.setFont(PDType1Font.HELVETICA, t.fontSizePt)
                        // Anchor = left edge of the FIRST line's baseline (contract).
                        cs.newLineAtOffset(t.position.x, t.position.y - i * t.fontSizePt * 1.2f)
                        cs.showText(line)
                        cs.endText()
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ shared helpers

    private fun appearanceStream(
        doc: PDDocument,
        content: String,
        bbox: PDRectangle,
        resources: COSDictionary,
    ): PDAppearanceStream {
        val pdStream = PDStream(doc, ByteArrayInputStream(content.toByteArray(Charsets.ISO_8859_1)))
        return PDAppearanceStream(pdStream.cosObject).apply {
            setBBox(bbox)
            cosObject.setItem(COSName.getPDFName("Resources"), resources)
        }
    }

    /** /Resources << /Font << /Helv <Type1 Helvetica> >> >> — face under the resource name "Helv". */
    private fun helvResources(): COSDictionary = COSDictionary().apply {
        setItem(
            COSName.getPDFName("Font"),
            COSDictionary().apply {
                setItem(COSName.getPDFName("Helv"), PDType1Font.HELVETICA.cosObject)
            },
        )
    }

    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
}
