package de.ii.pdfsigner.core

/**
 * An immutable, pre-rendered page tile of the document surface: ARGB pixel data in
 * row-major order, top row first. Core is JVM-only, so tiles cross the boundary as
 * plain software bitmaps — matching the tiled **software-canvas** rendering decision
 * (project description §7) and keeping memory controllable via a bounded LRU tile
 * cache (D-F1-multipage, N1, N2).
 */
class RenderedTile(
    val request: TileRequest,
    val widthPx: Int,
    val heightPx: Int,
    /** Length is widthPx * heightPx; packed ARGB per pixel. */
    val argb: IntArray,
)

/** Identifies one tile: page, tile grid cell and zoom level. */
data class TileRequest(
    /** 0-based page index. */
    val page: Int,
    /** 0-based tile column/row within the page's tile grid at [zoom]. */
    val tileX: Int,
    val tileY: Int,
    /** Zoom factor (1.0 = page fits the base tile size). */
    val zoom: Float,
)

/**
 * Asynchronous tile provider behind the document surface (D-F1-multipage, N1):
 * pan/zoom/fling must feel immediate, so tiles are produced off the UI thread and
 * delivered when ready; the surface keeps drawing with whatever tiles it already
 * has. Implementations maintain a bounded LRU tile cache for large pages (N2).
 */
interface TileSource {
    /** Total page count of the open document. */
    val pageCount: Int

    /**
     * Requests a tile; invokes [onReady] exactly once, on any thread, with the
     * rendered tile — or with null if the request was cancelled/superseded first.
     * Implementations must be safe to call from the UI thread without blocking (N1).
     */
    fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit)

    /** Cancels a pending request; its [onReady] may then fire with null or not at all. */
    fun cancel(request: TileRequest)
}
