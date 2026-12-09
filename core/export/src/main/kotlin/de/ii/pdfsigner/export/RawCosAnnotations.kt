package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSFloat
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import de.ii.pdfsigner.core.ExportException
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException

/**
 * EDITABLE-mode content embedding (duty D-F5-export-form): ink strokes and free-text
 * items attach as **page annotations** so the exported PDF stays fully editable.
 *
 * Port surface evidence (reports/T9R.md probes, re-verified against the port's bytecode:
 * the annotation package has NO `PDAnnotationInk` and NO `PDAnnotationFreeText`, and
 * there is no annotation appearance generator): both annotation types are built from
 * **raw COS** dictionaries with **hand-built `/AP`** appearance streams, exactly the
 * pattern the T9R spike proved round-trip-safe on the port.
 *
 * Page targeting (T9 scope #4): every annotation lands on the /Annots array of the
 * `PDPage` the contract's `page` index names — no implicit "current page".
 */
internal object RawCosAnnotations {

    // ------------------------------------------------------------------ ink

    /**
     * One `/Ink` annotation per stroke, on the stroke's page. The `/InkList` carries
     * the points in PAGE user space (round-trips exactly for re-edit, T9R evidence);
     * the velocity-modulated widths live only in the hand-built `/AP` (a PDF stroke
     * has one width — per-segment stroke ops render the width curve; /InkList cannot
     * carry widths, T9R feed-forward #4: widths stay in session state for re-edit).
     */
    fun attachInk(document: PDDocument, strokes: List<InkStroke>) {
        for (stroke in strokes) {
            val page = document.getPage(stroke.page)
            page.cosObject.setItem(COSName.getPDFName("Annots"), pageAnnots(page).apply {
                add(inkAnnotation(document, stroke))
            })
        }
    }

    /** The raw-COS `/Ink` annotation with hand-built `/AP` (see class KDoc). */
    private fun inkAnnotation(document: PDDocument, stroke: InkStroke): COSDictionary {
        val pts = stroke.points
        // Round-cap ink extent (same semantics as the OW-1 natural bounds): the axis-
        // aligned point bbox expanded by half the widest point width.
        val halfW = pts.maxOf { it.width } / 2f
        val minX = pts.minOf { it.x } - halfW
        val maxX = pts.maxOf { it.x } + halfW
        val minY = pts.minOf { it.y } - halfW
        val maxY = pts.maxOf { it.y } + halfW
        val r = (stroke.colorArgb ushr 16 and 0xFF) / 255f
        val g = (stroke.colorArgb ushr 8 and 0xFF) / 255f
        val b = (stroke.colorArgb and 0xFF) / 255f

        val dict = COSDictionary()
        dict.setItem(COSName.TYPE, COSName.getPDFName("Annot"))
        dict.setItem(COSName.SUBTYPE, COSName.getPDFName("Ink"))
        dict.setItem(COSName.RECT, PDRectangle(minX, minY, maxX - minX, maxY - minY).cosArray)
        dict.setItem(
            COSName.getPDFName("InkList"),
            COSArray().apply { add(COSArray().apply { pts.forEach { add(COSFloat(it.x)); add(COSFloat(it.y)) } }) },
        )
        dict.setItem(COSName.C, COSArray().apply { add(COSFloat(r)); add(COSFloat(g)); add(COSFloat(b)) })
        dict.setItem(COSName.CONTENTS, COSString("pen ink"))
        dict.setInt(COSName.F, 4) // print flag

        // /AP: per-segment variable-width strokes, round cap/join (the pen's look),
        // coordinates relative to the /Rect lower-left (BBox matches the /Rect).
        val content = buildString {
            append("$r $g $b RG\n1 J 1 j\n")
            for (i in 0 until pts.size - 1) {
                append("${pts[i].width} w ")
                append("${pts[i].x - minX} ${pts[i].y - minY} m ")
                append("${pts[i + 1].x - minX} ${pts[i + 1].y - minY} l S\n")
            }
        }
        dict.setItem(COSName.AP, appearanceDictionary(document, content, minX, minY, maxX, maxY, resources = null))
        return dict
    }

    // ------------------------------------------------------------------ free text

    /**
     * One `/FreeText` annotation per item, on the item's page: `/Contents` + `/DA` (so
     * appearance-regenerating viewers render from the declaration) plus a hand-built
     * `/AP` (so appearance-less viewers — the Android reality, T9R — render too).
     * The resolved family becomes the real face under an AP resource name; the
     * effective size is the item's [de.ii.pdfsigner.core.FreeTextItem.fontSizePt].
     *
     * @return one `ExportWarning.FontFamilyFallback` per unmappable family, in order.
     */
    fun attachFreeText(document: PDDocument, items: List<FreeTextItem>): List<ExportWarning> {
        val warnings = mutableListOf<ExportWarning>()
        for (item in items) {
            val face = FreeTextFaces.resolve(item.family)
            if (face.unmapped) {
                warnings += ExportWarning.FontFamilyFallback(
                    page = item.page,
                    family = item.family!!,
                    renderedWith = face.name,
                )
            }
            val page = document.getPage(item.page)
            page.cosObject.setItem(COSName.getPDFName("Annots"), pageAnnots(page).apply {
                add(freeTextAnnotation(document, item, face))
            })
        }
        return warnings
    }

    /** The raw-COS `/FreeText` annotation with hand-built `/AP` (see class KDoc). */
    private fun freeTextAnnotation(
        document: PDDocument,
        item: FreeTextItem,
        face: FreeTextFaces.Face,
    ): COSDictionary {
        val lines = item.text.split('\n')
        val size = item.fontSizePt
        // Anchor contract: position = left edge of the FIRST line's baseline; later
        // lines flow DOWN by 1.2·size. The /Rect gives the ink extent of that layout.
        val maxLineWidth = lines.maxOf { face.font.getStringWidth(it) / 1000f * size }
        val rectBottom = item.position.y - (lines.size - 1) * size * 1.2f - 0.3f * size
        val rectTop = item.position.y + 0.8f * size
        val rectLeft = item.position.x
        val rectRight = item.position.x + maxLineWidth
        val resName = "F0"

        val dict = COSDictionary()
        dict.setItem(COSName.TYPE, COSName.getPDFName("Annot"))
        dict.setItem(COSName.SUBTYPE, COSName.getPDFName("FreeText"))
        dict.setItem(COSName.RECT, PDRectangle(rectLeft, rectBottom, rectRight - rectLeft, rectTop - rectBottom).cosArray)
        dict.setItem(COSName.CONTENTS, COSString(item.text))
        // /DA names the face by resource name; the face itself sits in the AP resources
        // (the free-text annotation carries no /DR of its own).
        dict.setItem(COSName.DA, COSString("/$resName $size Tf 0 g"))
        dict.setInt(COSName.F, 4) // print flag

        val content = buildString {
            append("BT /$resName $size Tf 0 g\n")
            lines.forEachIndexed { i, line ->
                val y = item.position.y - i * size * 1.2f - rectBottom
                append("0 $y Td (${escape(line)}) Tj\n")
            }
            append("ET\n")
        }
        val resources = COSDictionary().apply {
            setItem(
                COSName.getPDFName("Font"),
                COSDictionary().apply { setItem(COSName.getPDFName(resName), face.font.cosObject) },
            )
        }
        dict.setItem(COSName.AP, appearanceDictionary(document, content, rectLeft, rectBottom, rectRight, rectTop, resources))
        return dict
    }

    // ------------------------------------------------------------------ shared

    /** The page's /Annots array, created if absent (raw COS; no annotation API needed). */
    private fun pageAnnots(page: PDPage): COSArray {
        val existing = page.cosObject.getDictionaryObject(COSName.getPDFName("Annots")) as? COSArray
        if (existing != null) return existing
        val fresh = COSArray()
        page.cosObject.setItem(COSName.getPDFName("Annots"), fresh)
        return fresh
    }

    /**
     * Hand-built `/AP << /N <stream> >>` with BBox = the given extent. Both dicts are
     * marked direct (the T0a-fix poppler evidence: indirect /AP or /N dicts make
     * plain viewers miss the appearance).
     */
    private fun appearanceDictionary(
        document: PDDocument,
        content: String,
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float,
        resources: COSDictionary?,
    ): COSDictionary {
        val stream = PDStream(document, ByteArrayInputStream(content.toByteArray(Charsets.ISO_8859_1)))
        val appearance = PDAppearanceStream(stream.cosObject).apply {
            // The appearance operators are RELATIVE to the annotation /Rect lower-left
            // (see inkAnnotation/freeTextAnnotation), so the form BBox must start at
            // (0,0) with the /Rect size. The viewer's appearance matrix maps this BBox
            // onto the raw /Rect. A BBox carrying the raw minX/minY origin double-applies
            // that translation and clips the ink/text away from the annotation rectangle.
            setBBox(PDRectangle(0f, 0f, maxX - minX, maxY - minY))
            cosObject.setItem(COSName.getPDFName("Resources"), resources ?: COSDictionary())
        }
        return COSDictionary().apply {
            setDirect(true)
            setItem(COSName.N, appearance)
        }
    }

    /** Escapes a literal for a PDF string operator operand. */
    private fun escape(text: String): String =
        text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
}
