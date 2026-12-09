package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import de.ii.pdfsigner.core.ExportException
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.InkStroke
import java.io.IOException

/**
 * FLATTENED-mode content embedding (duty D-F5-export-flat): ink strokes, signature ink
 * and free-text items are baked into the **page content** so the final PDF opens
 * anywhere with nothing left editable.
 *
 * Baking goes through `PDPageContentStream(document, page, AppendMode.APPEND, true,
 * true)` — the original content is preserved (the page /Contents becomes a stream
 * array), the appended stream is compressed, and the graphics context is RESET. The
 * reset matters: the 4-argument overload's boolean is `compress`, NOT resetContext
 * (port source, 2.0.27.0); only the 5-argument overload's 5th parameter resets the
 * context, prepending a `q` stream and starting our appended stream with `Q` so a
 * malformed original stream (unbalanced `q`, residual `cm`) cannot transform/clip the
 * appended signature ink. The drawn operators append on top, per page (T9R-proven
 * pattern; the port's `PDFTextStripper` reads the result, including the AcroForm
 * flatten XObjects).
 *
 * Rendering details:
 *  - **ink:** one stroke per segment (a PDF stroke has ONE width — the velocity
 *    modulated [de.ii.pdfsigner.core.StrokePoint.width] curve renders as per-segment
 *    widths, T9R feed-forward #4), round cap/join (the round-cap ink extent semantics
 *    of the OW-1 natural bounds), the stroke's own [de.ii.pdfsigner.core.InkStroke.colorArgb];
 *  - **free text:** the resolved family's real face (standard-14, see [FreeTextFaces])
 *    at the item's effective size [de.ii.pdfsigner.core.FreeTextItem.fontSizePt]; the
 *    anchor is the contract's "left edge of the first line's baseline", later lines
 *    flow down by 1.2·size (same layout as the editable-mode /AP — the two modes must
 *    not disagree about where the text sits).
 *
 * Field values are NOT baked here — flatten() bakes the widget appearance states
 * (see `PdfBoxExporter.flattenKeepingRawValues`).
 */
internal object PageContentBaker {

    /** All ink + free-text content of [state] → warnings raised while baking. */
    fun bake(
        document: PDDocument,
        ink: List<InkStroke>,
        freeTexts: List<FreeTextItem>,
    ): List<ExportWarning> {
        val warnings = mutableListOf<ExportWarning>()
        // Face resolution first (warning-per-item, before any drawing).
        val faces: Map<FreeTextItem, FreeTextFaces.Face> = freeTexts.associateWith { FreeTextFaces.resolve(it.family) }
        for ((item, face) in faces) {
            if (face.unmapped) {
                warnings += ExportWarning.FontFamilyFallback(
                    page = item.page,
                    family = item.family!!,
                    renderedWith = face.name,
                )
            }
        }

        val pages = (ink.map { it.page } + freeTexts.map { it.page }).toSet().sorted()
        for (pageIndex in pages) {
            val page = document.getPage(pageIndex)
            val pageInk = ink.filter { it.page == pageIndex }
            val pageTexts = freeTexts.filter { it.page == pageIndex }
            try {
                PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true, // compress
                    true, // resetContext — isolate appended ink from prior CTM/q-stack
                ).use { cs ->
                    for (stroke in pageInk) {
                        bakeInkStroke(cs, stroke)
                    }
                    for (item in pageTexts) {
                        bakeFreeText(cs, item, faces.getValue(item))
                    }
                }
            } catch (e: IOException) {
                throw ExportException("baking content on page ${pageIndex + 1} failed", e)
            } catch (e: IllegalArgumentException) {
                // The port's font encoder refuses unmappable glyphs as IAE — never a
                // silent blank bake; surface it.
                throw ExportException("text could not be encoded for baking on page ${pageIndex + 1}: ${e.message}", e)
            }
        }
        return warnings
    }

    /** Per-segment variable-width strokes with round cap/join (see class KDoc). */
    private fun bakeInkStroke(cs: PDPageContentStream, stroke: InkStroke) {
        val pts = stroke.points
        cs.setLineCapStyle(1) // round cap
        cs.setLineJoinStyle(1) // round join
        cs.setStrokingColor(
            (stroke.colorArgb ushr 16 and 0xFF),
            (stroke.colorArgb ushr 8 and 0xFF),
            (stroke.colorArgb and 0xFF),
        )
        for (i in 0 until pts.size - 1) {
            cs.setLineWidth(pts[i].width.coerceAtLeast(0.05f))
            cs.moveTo(pts[i].x, pts[i].y)
            cs.lineTo(pts[i + 1].x, pts[i + 1].y)
            cs.stroke()
        }
    }

    /** The item's text at the contract anchor, resolved face at the effective size. */
    private fun bakeFreeText(cs: PDPageContentStream, item: FreeTextItem, face: FreeTextFaces.Face) {
        val lines = item.text.split('\n')
        lines.forEachIndexed { i, line ->
            cs.beginText()
            cs.setFont(face.font, item.fontSizePt)
            cs.newLineAtOffset(item.position.x, item.position.y - i * item.fontSizePt * 1.2f)
            cs.showText(line)
            cs.endText()
        }
    }
}
