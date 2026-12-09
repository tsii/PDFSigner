package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect

/**
 * Static multi-page layout of the document surface (D-F1-multipage): pages stacked
 * vertically, contiguous, with a fixed inter-page gap.
 *
 * The layout defines the surface's **document space (D)** — the single intermediate
 * space all conversion flows through:
 * - units: raw PDF user-space points (1/72"), same scale as the page;
 * - y axis points **down** (screen-like), page 0's top edge is at `D.y == 0`;
 * - `D.x == 0` is the left edge of the widest page; every page is left-aligned at its
 *   own visual crop left edge.
 *
 * Per page, conversion between raw PDF user space (bottom-left origin, y-up — see
 * [PdfPoint]) and document space goes through the shared [PageGeometry]: document
 * coordinates are the visual top-left/y-down coordinates of the rotated visible crop.
 * `docToUser` passes `(docX, docY - pageTop)` straight to [PageGeometry.visualToUser];
 * `userToDoc` takes [PageGeometry.userToVisual] straight as `(docX, pageTop + Y)`.
 * Raw persisted/exported coordinates never pass through document space.
 *
 * Compatibility: [mediaBoxes] deliberately stays the RAW MediaBox list (existing
 * callers/tests rely on it). Layout, TileGrid and the renderer consume [visualBoxes]
 * (normalized y-up visual crop boxes) via [pageGeometries].
 *
 * This class is pure Kotlin (no android.graphics) so the layout math is
 * JVM-unit-testable (T3R witnesses).
 */
class PageLayout(
    mediaBoxes: List<PdfRect>,
    /** Vertical gap between pages, in user-space points. */
    val gapPt: Float = 16f,
    /**
     * Full per-page geometry (production). When null, identity geometries are built from
     * [mediaBoxes] — the compatibility path for existing fake/unit callers.
     */
    pageGeometries: List<PageGeometry>? = null,
) {
    init {
        require(mediaBoxes.isNotEmpty()) { "document must have at least one page" }
        require(mediaBoxes.all { it.width > 0f && it.height > 0f }) {
            "degenerate MediaBox in $mediaBoxes"
        }
        require(pageGeometries == null || pageGeometries.size == mediaBoxes.size) {
            "geometry (${pageGeometries?.size}) and MediaBox (${mediaBoxes.size}) page counts disagree"
        }
        require(gapPt >= 0f)
    }

    /** Geometry-first convenience constructor (production shape). */
    constructor(
        pageGeometries: List<PageGeometry>,
        gapPt: Float = 16f,
    ) : this(
        mediaBoxes = pageGeometries.map { it.mediaBox },
        gapPt = gapPt,
        pageGeometries = pageGeometries,
    )

    /** RAW MediaBox per page (compatibility semantics — never crop/rotation-normalized). */
    val mediaBoxes: List<PdfRect> = mediaBoxes.toList()

    /** Full per-page geometry; identity for compatibility-constructed layouts. */
    val pageGeometries: List<PageGeometry> =
        pageGeometries?.toList() ?: mediaBoxes.map { PageGeometry.identity(it) }

    /** Normalized y-up visual crop boxes — the TileGrid/renderer geometry. */
    val visualBoxes: List<PdfRect> = this.pageGeometries.map { it.visualBox }

    val pageCount: Int get() = mediaBoxes.size

    /** Document-space y of each page's top edge; `pageTop[n] .. pageTop[n]+h` spans page n. */
    val pageTop: FloatArray

    /** Height of each page in points (visual crop height; raw MediaBox height for identity). */
    val pageHeights: FloatArray

    /** Width of the widest page in points — the horizontal extent of D. */
    val docWidth: Float

    /** Total height of D including gaps. */
    val docHeight: Float

    init {
        pageTop = FloatArray(pageCount)
        pageHeights = FloatArray(pageCount)
        var y = 0f
        for (i in visualBoxes.indices) {
            pageTop[i] = y
            pageHeights[i] = visualBoxes[i].height
            y += visualBoxes[i].height + gapPt
        }
        docHeight = y - gapPt
        docWidth = visualBoxes.maxOf { it.width }
    }

    /** Document-space rect of page [page]: left-aligned at D.x = 0, y-down, visual crop size. */
    fun docRect(page: Int): DocRect {
        val vb = visualBoxes[page]
        return DocRect(0f, pageTop[page], vb.width, vb.height)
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

    /**
     * Raw PDF user-space point for a document-space point over [page] (inverse of
     * [userToDoc]). The doc-space offset from the page top-left IS the visual top-left
     * y-down coordinate, so it goes straight into [PageGeometry.visualToUser].
     */
    fun docToUser(page: Int, docX: Float, docY: Float): PdfPoint =
        pageGeometries[page].visualToUser(PdfPoint(docX, docY - pageTop[page]))

    /**
     * Document-space point for a raw PDF user-space point on [page]. [PageGeometry]
     * returns visual top-left/y-down coordinates, which are exactly doc-space offsets.
     */
    fun userToDoc(page: Int, p: PdfPoint): Pair<Float, Float> {
        val visual = pageGeometries[page].userToVisual(p)
        return Pair(visual.x, pageTop[page] + visual.y)
    }
}

/** Axis-aligned rect in document space (y-down), represented by top-left corner + size. */
data class DocRect(val x: Float, val y: Float, val w: Float, val h: Float) {
    val left: Float get() = x
    val top: Float get() = y
    val right: Float get() = x + w
    val bottom: Float get() = y + h
}
