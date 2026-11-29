package de.ii.pdfsigner.ui.document

/**
 * The **single** view-space -> PDF-user-space mapping for ink (owed item OW-9): this
 * class converts, the document surface owns it, and nothing else converts coordinates
 * twice. PDF user-space units are 1/72" (see the `core` Geometry/InkStroke contract).
 *
 * Uniform scale + translation only (no rotation/shear) — sufficient for document
 * pan/zoom, and it keeps stroke widths scalable with the same factor because the
 * transform preserves aspect. T3 pins the real page-fit values; until then the
 * surface uses [IDENTITY] (1 view px = 1 user unit).
 */
data class InkSurfaceTransform(
    /** User-space units per view pixel (> 0). */
    val scale: Float,
    /** User-space coordinate of the view-space origin (0,0). */
    val offsetX: Float,
    /** User-space coordinate of the view-space origin (0,0). */
    val offsetY: Float,
) {
    init {
        require(scale > 0f) { "scale must be > 0" }
    }

    fun viewToUserX(x: Float): Float = offsetX + x * scale

    fun viewToUserY(y: Float): Float = offsetY + y * scale

    /** Convert a view-px length (e.g. a stroke width) to user-space units. */
    fun lengthToUser(v: Float): Float = v * scale

    companion object {
        /** Neutral mapping (1 view px = 1 user unit) until T3 provides the page fit. */
        val IDENTITY = InkSurfaceTransform(scale = 1f, offsetX = 0f, offsetY = 0f)
    }
}
