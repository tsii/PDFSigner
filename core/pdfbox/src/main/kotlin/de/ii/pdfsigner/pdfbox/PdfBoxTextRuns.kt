package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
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
 *   top-down (y grows from the page top), so y is flipped via the page's MediaBox
 *   (`userY = lowerLeftY + height - topDownY`). The box spans the glyph boxes above the
 *   baseline (descent ignored — irrelevant for the nearest-run metric);
 * - the effective font size in pt (`TextPosition.getFontSize`), `> 0` for usable runs;
 * - the typeface family (`PDFont.getName`, e.g. "Helvetica" for the standard-14 faces).
 *
 * *Limitation (documented):* valid for unrotated pages (the common case; the stripper's
 * adjusted coordinates normalize page rotation away). Rotated pages need the T3 surface
 * transform policy — out of T6 scope.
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
        val box = document.getPage(page).mediaBox
        // Top-down y (stripper) -> user-space y (contract): flip at the MediaBox top edge.
        val pageTopY = box.lowerLeftY + box.height
        val collector = RunCollector(pageTopY)
        collector.startPage = page + 1 // stripper pages are 1-based
        collector.endPage = page + 1
        collector.getText(document)
        return collector.collected
    }

    /** Collects one [TextRun] per text-showing operation on the configured page. */
    private class RunCollector(private val pageTopY: Float) : PDFTextStripper() {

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
            val bottomUser = pageTopY - maxBaselineTopDown
            val topUser = pageTopY - minBaselineTopDown
            collected += TextRun(
                text = text,
                rect = PdfRect(
                    left = left,
                    bottom = bottomUser,
                    right = right,
                    top = maxOf(topUser, bottomUser), // degenerate glyph box stays ordered
                ),
                sizePt = sizePt,
                family = family,
            )
        }
    }
}
