package de.ii.pdfsigner.core

/**
 * Contract of a layer hosted by the single custom document-surface View (project
 * description §7): tiled rendering, velocity-sensitive ink and all overlay widgets
 * live inside one view subtree behind one document-to-screen transform matrix.
 *
 * Its binding cross-lane member is [activatePen] — the forms lane calls it when a
 * signature field is tapped, so the freehand pen opens directly on the document
 * surface (D-F2-sigfield).
 */
interface SurfaceLayer {
    /**
     * Opens the freehand pen tool on the document surface immediately (D-F2-sigfield:
     * tapping a signature field opens the pen directly; D-F3-pen/D-F3-styles govern
     * the stroke itself). Must feel instantaneous (N1) and must not steal already
     * captured stroke input.
     */
    fun activatePen()
}
