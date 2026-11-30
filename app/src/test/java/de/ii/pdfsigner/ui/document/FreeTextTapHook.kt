package de.ii.pdfsigner.ui.document

import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.freetext.FreeTextPlacement
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform

/**
 * T7 — the debug/test surface hook for free text (D-F4-freetext): consumes the
 * document surface's SINGLE transform seam ([SurfaceTransform.screenToUser] — the
 * one and only screen→user-space conversion, OW-9) and drives the free-text engine.
 *
 * This is deliberately TEST-ONLY: T13 wires the production affordances (free-text
 * tool toggle, tap routing inside the surface, the text/size editor UI); until then
 * this hook is how the tap→place→type path is witnessed without touching the
 * DocumentSurface code (the surface file and its regimes stay frozen for T7).
 *
 * A tap that falls into an inter-page gap resolves to no page — the hook returns
 * `null`; nothing is placed onto a guessed page (evidence rule).
 */
class FreeTextTapHook(
    private val transform: SurfaceTransform,
    private val engine: FreeTextEngine,
) {

    /**
     * Resolves the tap at view pixel ([sx], [sy]) through the surface transform and
     * places a free-text item at the hit (page + user-space point), verbatim.
     * Returns `null` when the pixel hits no page.
     */
    fun tap(sx: Float, sy: Float): FreeTextPlacement? =
        transform.screenToUser(sx, sy)?.let { hit -> engine.place(hit.page, hit.user) }
}
