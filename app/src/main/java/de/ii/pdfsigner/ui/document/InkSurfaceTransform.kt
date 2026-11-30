package de.ii.pdfsigner.ui.document

/**
 * View-space -> PDF-user-space mapping for ink on a **detached** document surface
 * (T4b; OW-9): while NO document is attached, this class is the only mapping object —
 * the connected-test battery pins it to verify the commit conversion. Uniform scale +
 * translation only, view-like **y-down** convention (a screen-space affine).
 *
 * **T4b-MERGE scope note:** once a document IS attached, the surface's single
 * transform (`SurfaceTransform`) owns the conversion — ink commit goes through
 * `SurfaceTransform.screenToUserOnPage` (y-up PDF semantics, page-resolved), and
 * this class is NOT consulted. It therefore cannot become a second conversion path
 * that disagrees with the tiles underneath; it remains the pre-attach/test seam.
 */
data class InkSurfaceTransform(
    /** User-space units per view pixel (> 0). */
    val scale: Float,
    /** User-space coordinate of the view-space origin (0,0). */
    val offsetX: Float,
    /** User-space coordinate of the view-space origin (0,0). */
    val offsetY: Float,
    /**
     * T13 wiring addition (D-F3-store capture box): flip the Y axis so a detached
     * capture surface commits strokes in **y-up** PDF user space (view y is measured
     * from the top; [viewToUserY] then reports the height-relative, y-up coordinate:
     * `offsetY - y·scale` — the caller sets `offsetY = heightPx·scale`). Without the
     * flip a captured signature would place vertically mirrored (see
     * SignatureGeometry.mapPoint). Default false keeps the T4b-pinned y-down test seam.
     */
    val flipY: Boolean = false,
) {
    init {
        require(scale > 0f) { "scale must be > 0" }
    }

    fun viewToUserX(x: Float): Float = offsetX + x * scale

    fun viewToUserY(y: Float): Float =
        if (flipY) offsetY - y * scale else offsetY + y * scale

    /** Convert a view-px length (e.g. a stroke width) to user-space units. */
    fun lengthToUser(v: Float): Float = v * scale

    companion object {
        /** Neutral mapping (1 view px = 1 user unit) until T3 provides the page fit. */
        val IDENTITY = InkSurfaceTransform(scale = 1f, offsetX = 0f, offsetY = 0f)
    }
}
