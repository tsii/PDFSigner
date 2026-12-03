package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Tile grid math: every page is covered by a fixed grid of [TILE_PT]×[TILE_PT]
 * user-space-point tiles; the requested tile zoom is the pixel density (pixels per
 * point) at which the provider renders. The grid is defined in user space, so tiles
 * stitch across tile and page boundaries and pages with non-zero MediaBox origins
 * (OW-13) are handled naturally.
 *
 * Pure Kotlin — JVM-unit-testable (T3R witnesses).
 */
object TileGrid {

    /** Edge length of one tile in user-space points (densities 1–4). */
    const val TILE_PT = 256f

    /**
     * FR-15 fix 4 (comparison report §4.4): at the top ladder density (8) the grid
     * segments into [DENSE_TILE_PT]-pt cells, so one tile is ≤ 1024×1024 px = 4 MiB
     * (previously 256 pt × 8 = 2048² px = 16 MiB — a full-screen density-8 viewport
     * needed more than the cache could hold and every render transiently allocated
     * ~48 MiB, starving the native renderer into OOM/blank failures H-C/H1). TileGrid
     * is the SINGLE owner of the grid geometry — request keys, draw keys and provider
     * renders all derive from [tilePt], so they can never disagree.
     */
    const val DENSE_TILE_PT = 128f

    /** The ladder density from which the dense (128-pt) grid is used. */
    const val DENSE_TILE_ZOOM = 8f

    /** Cell edge (pt) of the tile grid at [zoom] — the one geometry source for all keys. */
    fun tilePt(zoom: Float): Float = if (zoom >= DENSE_TILE_ZOOM) DENSE_TILE_PT else TILE_PT

    /**
     * Zoom ladder for tile requests: the surface snaps the requested density to the
     * smallest ladder step ≥ [scale] (upscale ≤ 2× when drawing). Keeps the LRU cache
     * effective across continuous pinch zoom (N2).
     */
    val ZOOM_LADDER: List<Float> = listOf(1f, 2f, 4f, 8f)

    fun snapZoom(scale: Float): Float {
        require(scale > 0f)
        return ZOOM_LADDER.firstOrNull { it >= scale } ?: ZOOM_LADDER.last()
    }

    /** User-space rect of tile ([r.tileX], [r.tileY]) on page [r.page], clipped to the MediaBox. */
    fun userRect(r: TileRequest, mediaBox: PdfRect): PdfRect {
        val tilePt = tilePt(r.zoom)
        val x0 = mediaBox.left + r.tileX * tilePt
        val y1 = mediaBox.top - r.tileY * tilePt
        val x1 = minOf(x0 + tilePt, mediaBox.right)
        val y0 = maxOf(y1 - tilePt, mediaBox.bottom)
        return PdfRect(x0, y0, y1, x1)
    }

    /** Pixel dimensions for a tile of [userRect] at density [zoom] (≥ 1 px, deterministic). */
    fun tilePx(userRect: PdfRect, zoom: Float): Pair<Int, Int> {
        require(zoom > 0f)
        val w = maxOf(1, (userRect.width * zoom).roundToInt())
        val h = maxOf(1, (userRect.height * zoom).roundToInt())
        return Pair(w, h)
    }

    /**
     * All tile requests whose user-space rects intersect [visibleUserRect] on [page],
     * with their clipped user-space rects. The surface uses this to populate the
     * viewport (D-F1-multipage) — the intersection makes partial tiles at viewport
     * edges and MediaBox edges (OW-13) correct.
     */
    fun visibleTiles(
        page: Int,
        mediaBox: PdfRect,
        visibleUserRect: PdfRect,
        zoom: Float,
    ): List<Pair<TileRequest, PdfRect>> {
        val tiles = ArrayList<Pair<TileRequest, PdfRect>>()
        val tilePt = tilePt(zoom)
        // First column/row that can reach the visible rect.
        val col0 = floorIndex(visibleUserRect.left - mediaBox.left, tilePt)
        val col1 = ceilIndex(visibleUserRect.right - mediaBox.left, tilePt)
        val row0 = floorIndex(mediaBox.top - visibleUserRect.top, tilePt)
        val row1 = ceilIndex(mediaBox.top - visibleUserRect.bottom, tilePt)
        for (col in col0..col1) {
            for (row in row0..row1) {
                val r = TileRequest(page, col, row, zoom)
                val rect = userRect(r, mediaBox)
                if (rect.left < visibleUserRect.right && rect.right > visibleUserRect.left &&
                    rect.bottom < visibleUserRect.top && rect.top > visibleUserRect.bottom
                ) {
                    tiles.add(r to rect)
                }
            }
        }
        return tiles
    }

    /** LRU eviction cost of a tile: pixel bytes + fixed entry overhead. */
    fun costBytes(tile: RenderedTile): Long = costBytes(tile.widthPx, tile.heightPx, tile.request)

    /**
     * FR-15 T1: the same cost model as [costBytes] without materializing pixels —
     * the JVM demand-invariant sweep sums this over a whole visible set.
     */
    fun costBytes(widthPx: Int, heightPx: Int, request: TileRequest): Long =
        48L + widthPx.toLong() * heightPx * 4L + request.toString().length * 2L

    private fun floorIndex(offsetPt: Float, tilePt: Float): Int =
        (offsetPt / tilePt).toInt().coerceAtLeast(0)

    private fun ceilIndex(offsetPt: Float, tilePt: Float): Int =
        ceil(offsetPt / tilePt).toInt().coerceAtLeast(0)
}
