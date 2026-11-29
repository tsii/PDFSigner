package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect

/**
 * Static multi-page layout of the document surface (D-F1-multipage): pages stacked
 * vertically, contiguous, with a fixed inter-page gap.
 *
 * The layout defines the surface's **document space (D)** — the single intermediate
 * space all conversion flows through:
 * - units: PDF user-space points (1/72"), same x scale as the page;
 * - y axis points **down** (screen-like), page 0's top edge is at `D.y == 0`;
 * - `D.x == 0` is the left edge of the widest page; every page is left-aligned at its
 *   own MediaBox left edge normalized to `D.x = (userX - mediaBox.left)`.
 *
 * Per page, conversion between PDF user space (bottom-left origin, y-up — see
 * [PdfPoint]) and document space is a pure translation/flip using the page's
 * MediaBox, so pages with a **non-zero MediaBox origin** (OW-13 inheritance concern)
 * map correctly: `D.x = userX - mb.left`, `D.y = pageTop + (mb.top - userY)`.
 *
 * This class is pure Kotlin (no android.graphics) so the layout math is
 * JVM-unit-testable (T3R witnesses).
 */
class PageLayout(
    mediaBoxes: List<PdfRect>,
    /** Vertical gap between pages, in user-space points. */
    val gapPt: Float = 16f,
) {
    init {
        require(mediaBoxes.isNotEmpty()) { "document must have at least one page" }
        require(mediaBoxes.all { it.width > 0f && it.height > 0f }) {
            "degenerate MediaBox in $mediaBoxes"
        }
        require(gapPt >= 0f)
    }

    val mediaBoxes: List<PdfRect> = mediaBoxes.toList()
    val pageCount: Int get() = mediaBoxes.size

    /** Document-space y of each page's top edge; `pageTop[n] .. pageTop[n]+h` spans page n. */
    val pageTop: FloatArray

    /** Height of each page in points (MediaBox height). */
    val pageHeights: FloatArray

    /** Width of the widest page in points — the horizontal extent of D. */
    val docWidth: Float

    /** Total height of D including gaps. */
    val docHeight: Float

    init {
        pageTop = FloatArray(pageCount)
        pageHeights = FloatArray(pageCount)
        var y = 0f
        for (i in mediaBoxes.indices) {
            pageTop[i] = y
            pageHeights[i] = mediaBoxes[i].height
            y += mediaBoxes[i].height + gapPt
        }
        docHeight = y - gapPt
        docWidth = mediaBoxes.maxOf { it.width }
    }

    /** Document-space rect of page [page]: left-aligned at D.x = 0, y-down. */
    fun docRect(page: Int): DocRect {
        val mb = mediaBoxes[page]
        return DocRect(0f, pageTop[page], mb.width, mediaBoxes[page].height)
    }

    /** Page index whose band contains document-space y (first page wins at gaps). */
    fun pageAtDocY(y: Float): Int {
        // Linear is fine (page counts are document-scale, hit-test called per frame at most).
        for (i in 0 until pageCount) {
            if (y < pageTop[i] + pageHeights[i] + gapPt) return i
        }
        return pageCount - 1
    }

    /** Page whose document-space rect contains (x, y), or null if in a gap / outside all pages. */
    fun pageAt(docX: Float, docY: Float): Int? {
        val page = pageAtDocY(docY)
        val r = docRect(page)
        return if (docX in r.x..(r.x + r.w) && docY in r.y..(r.y + r.h)) page else null
    }

    /** PDF user-space point for a document-space point over [page] (inverse of [userToDoc]). */
    fun docToUser(page: Int, docX: Float, docY: Float): PdfPoint {
        val mb = mediaBoxes[page]
        return PdfPoint(mb.left + docX, mb.top - (docY - pageTop[page]))
    }

    /** Document-space point for a PDF user-space point on [page]. */
    fun userToDoc(page: Int, p: PdfPoint): Pair<Float, Float> {
        val mb = mediaBoxes[page]
        return Pair(p.x - mb.left, pageTop[page] + (mb.top - p.y))
    }
}

/** Axis-aligned rect in document space (y-down), represented by top-left corner + size. */
data class DocRect(val x: Float, val y: Float, val w: Float, val h: Float) {
    val left: Float get() = x
    val top: Float get() = y
    val right: Float get() = x + w
    val bottom: Float get() = y + h
}
