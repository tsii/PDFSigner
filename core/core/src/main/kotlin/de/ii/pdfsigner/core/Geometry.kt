package de.ii.pdfsigner.core

/**
 * A point in **PDF user-space coordinates**.
 *
 * Coordinate contract (binding for all lanes): all fill-content geometry in
 * [DocState] and every interface parameter is expressed in the PDF page user space —
 * units of 1/72 inch, origin at the bottom-left of the page, y-axis pointing up.
 * Conversion to/from screen (tiled-surface) space belongs to the rendering lane;
 * the document surface keeps exactly one document-to-screen transform matrix.
 */
data class PdfPoint(
    val x: Float,
    val y: Float,
)

/**
 * An axis-aligned rectangle in **PDF user-space coordinates** (see [PdfPoint]).
 * [top] is the greater y value (y points up).
 */
data class PdfRect(
    val left: Float,
    val bottom: Float,
    val top: Float,
    val right: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = top - bottom
}
