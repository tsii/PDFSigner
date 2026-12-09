package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.font.TextRun

/**
 * Engine-backed [TextRun] source for stage 2 of the font resolution (duty D-F2-font,
 * T6 stages 2–3): extracts the per-page text runs of one document via the pdfbox-android
 * port's text-extraction API (`PDFTextStripper`, PDFBox 2.0.27 lineage).
 *
 * One run = the glyphs of one text-showing operation (one `writeString` callback = one
 * `Tj`/`TJ` fragment), with:
 * - an axis-aligned bounding box in **PDF user-space coordinates** (y pointing up, the
 *   binding coordinate contract): the stripper's rotation-adjusted coordinates are
 *   top-down (y grows from the visible page top), so the visual box is mapped back to
 *   raw user space through the SAME [de.ii.pdfsigner.core.PageGeometry] the surface uses
 *   (crop offset + `/Rotate` aware). The box spans the glyph boxes above the baseline
 *   (descent ignored — irrelevant for the nearest-run metric);
 * - the effective font size in pt (`TextPosition.getFontSize`), `> 0` for usable runs;
 * - the typeface family (`PDFont.getName`, e.g. "Helvetica" for the standard-14 faces).
 *
 * Rotated/cropped pages therefore use the same visual mapping as the surface (the
 * stripper's adjusted coordinates normalize rotation into the visible page frame).
 *
 * Usage: `val runs = PdfBoxTextRuns(doc)` then `runs.runsOn(page)` as the
 * [de.ii.pdfsigner.font.SurroundingTextRuns] provider. Extraction is lazy and cached
 * per page.
 *
 * JVM tier note (T2R parity pattern): on the JVM battery the port's font-resource
 * loading needs `PDFBoxResourceLoader.init` (`PortTestInit.init()`); on ART the app's
 * production init supplies it.
 */
class PdfBoxTextRuns(private val document: PDDocument) {

    private val cache = HashMap<Int, List<TextRun>>()

    /** All usable runs of the 0-based [page] (empty for pages without text). */
    fun runsOn(page: Int): List<TextRun> = cache.getOrPut(page) { extractPage(page) }

    private fun extractPage(page: Int): List<TextRun> {
        val geometry = document.getPage(page).toPageGeometry()
        val collector = RunCollector(geometry)
        collector.startPage = page + 1 // stripper pages are 1-based
        collector.endPage = page + 1
        collector.getText(document)
        return collector.collected
    }

    /** Collects one [TextRun] per text-showing operation on the configured page. */
    private class RunCollector(private val geometry: de.ii.pdfsigner.core.PageGeometry) : PDFTextStripper() {

        val collected = mutableListOf<TextRun>()

        override fun writeString(text: String, positions: List<TextPosition>) {
            if (text.isBlank() || positions.isEmpty()) return
            var left = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            var minBaselineTopDown = Float.MAX_VALUE // highest glyph top (smallest top-down y)
            var maxBaselineTopDown = -Float.MAX_VALUE // lowest baseline (largest top-down y)
            var sizePt = 0f
            var family: String? = null
            for (p in positions) {
                left = minOf(left, p.xDirAdj)
                right = maxOf(right, p.xDirAdj + p.widthDirAdj)
                minBaselineTopDown = minOf(minBaselineTopDown, p.yDirAdj - p.heightDir)
                maxBaselineTopDown = maxOf(maxBaselineTopDown, p.yDirAdj)
                sizePt = maxOf(sizePt, p.fontSize)
                if (family == null) family = p.font.name
            }
            // Stripper adjusted coordinates are visual top-left/y-down in raw units. Map the
            // visual glyph box back to raw user space through the shared page geometry;
            // the axis-aligned bbox of the two mapped corners stays correct for 90/270
            // swaps and 180 flips.
            val visualLeft = left
            val visualRight = right
            val visualTop = minBaselineTopDown
            val visualBottom = maxBaselineTopDown
            val a = geometry.visualToUser(PdfPoint(visualLeft, visualTop))
            val b = geometry.visualToUser(PdfPoint(visualRight, visualBottom))
            collected += TextRun(
                text = text,
                rect = PdfRect(
                    left = minOf(a.x, b.x),
                    bottom = minOf(a.y, b.y),
                    right = maxOf(a.x, b.x),
                    top = maxOf(a.y, b.y),
                ),
                sizePt = sizePt,
                family = family,
            )
        }
    }
}
