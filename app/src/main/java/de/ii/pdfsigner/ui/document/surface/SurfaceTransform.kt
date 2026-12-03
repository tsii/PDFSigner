package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfPoint
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * THE single owner of the user-space ↔ screen coordinate conversion (OW-9, P2 debt
 * from REVIEW_T4a_ink): every conversion between PDF user space (1/72", bottom-left,
 * y-up — [PdfPoint]) and surface-view screen pixels goes through this class and its
 * [PageLayout]. There is no second conversion path anywhere in the app; the View's
 * canvas transform matrix is *derived* from [scale]/[scrollX]/[scrollY] (see
 * DocumentSurface.onDraw), never computed independently.
 *
 * Model (see [PageLayout] for document space D):
 * - [scale] `s` — pixels per user-space point (72 s ≙ 100% zoom);
 * - [scrollX], [scrollY] — the D point at the viewport's top-left corner (in points);
 * - screen = s · (D − scroll)      (direct)
 * - D = scroll + screen / s        (inverse)
 *
 * Pure Kotlin (no android.graphics) so transform correctness is JVM-unit-testable
 * (T3R witnesses, including non-zero MediaBox origins — OW-13).
 */
class SurfaceTransform(val layout: PageLayout) {

    /** Pixels per user-space point. */
    var scale: Float = 1f
        private set

    /** Document-space point (pt) at the viewport's top-left corner. */
    var scrollX: Float = 0f
        private set
    var scrollY: Float = 0f
        private set

    /** Viewport size in screen pixels. */
    var viewportW: Float = 0f
        private set
    var viewportH: Float = 0f
        private set

    // Zoom band, in pixels per user-space point, anchored to a ~420dpi phone screen
    // (100% ≈ 5.83 px/pt): 0.5 px/pt ≈ two-page overview, 24 px/pt ≈ 400%.
    // Bound is a product decision recorded in reports/T3R.md; clamp first, then keep
    // the pinch focus anchored.
    var minScale: Float = MIN_SCALE
        private set
    var maxScale: Float = MAX_SCALE
        private set

    /** Viewport width in document-space points (how much of the page is visible). */
    val visibleDocW: Float get() = if (scale <= 0f) 0f else viewportW / scale
    val visibleDocH: Float get() = if (scale <= 0f) 0f else viewportH / scale

    fun setViewport(w: Float, h: Float) {
        require(w >= 0f && h >= 0f)
        viewportW = w
        viewportH = h
    }

    /** Initial fit: page 0 at reading width, page top at viewport top. */
    fun reset() {
        scale = (viewportW / layout.docWidth).coerceIn(minScale, maxScale)
        scrollX = 0f
        scrollY = 0f
        clampScroll()
    }

    fun setScale(newScale: Float) {
        scale = newScale.coerceIn(minScale, maxScale)
        clampScroll()
    }

    /**
     * Zoom keeping the document point under screen focus ([focusX], [focusY]) fixed —
     * the standard pinch-zoom anchor.
     */
    fun zoomAt(focusX: Float, focusY: Float, newScale: Float) {
        val old = scale
        scale = newScale.coerceIn(minScale, maxScale)
        if (old == scale) return
        // D under focus must stay: scroll + focus/s = const ⇒ scroll' = const − focus/s'
        val dxFocus = scrollX + focusX / old
        val dyFocus = scrollY + focusY / old
        scrollX = dxFocus - focusX / scale
        scrollY = dyFocus - focusY / scale
        clampScroll()
    }

    /** Pan by a screen-space pixel delta. */
    fun panBy(dxPx: Float, dyPx: Float) {
        require(scale > 0f)
        scrollX -= dxPx / scale
        scrollY -= dyPx / scale
        clampScroll()
    }

    /** Absolute scroll target (document points); the math behind scrollToPage (T3R item 3). */
    fun scrollTo(docX: Float, docY: Float) {
        scrollX = docX
        scrollY = docY
        clampScroll()
    }

    // ---------------------------------------------------------------- conversion (OW-9)

    /** Screen pixel for a PDF user-space point on [page] (user space → screen). */
    fun userToScreen(page: Int, p: PdfPoint): Pair<Float, Float> {
        val (dx, dy) = layout.userToDoc(page, p)
        return Pair((dx - scrollX) * scale, (dy - scrollY) * scale)
    }

    /**
     * PDF user-space point under screen pixel ([sx], [sy]) plus the page hit —
     * the surface's hit-test in page coordinates (screen → user space). Returns null
     * when the pixel falls into a gap (no page).
     */
    fun screenToUser(sx: Float, sy: Float): PageHit? {
        val docX = scrollX + sx / scale
        val docY = scrollY + sy / scale
        val page = layout.pageAt(docX, docY) ?: return null
        return PageHit(page, layout.docToUser(page, docX, docY))
    }

    /** Like [screenToUser] but resolves the page under the vertical center of the viewport. */
    fun screenToUserOnCenteredPage(sx: Float): PageHit? {
        val docY = scrollY + visibleDocH / 2f
        val page = layout.pageAtDocY(docY)
        val docX = scrollX + sx / scale
        if (!layout.docRect(page).let { docX in it.x..it.right }) return null
        return PageHit(page, layout.docToUser(page, docX, docY))
    }

    /**
     * PDF user-space point for a screen pixel resolved on a FIXED [page] — the ink
     * commit path (T4b-MERGE): one stroke commits onto ONE page (the page under its
     * first point), so a gesture that crossed an inter-page gap still yields a single
     * coherent contract stroke instead of tearing. Same single conversion model as
     * [screenToUser] (OW-9) — y-up PDF semantics via [PageLayout.docToUser].
     */
    fun screenToUserOnPage(page: Int, sx: Float, sy: Float): PdfPoint {
        require(page in 0 until layout.pageCount) { "page $page out of range" }
        return layout.docToUser(page, scrollX + sx / scale, scrollY + sy / scale)
    }

    /** View-pixel length (e.g. a stroke width) in user-space units — the OW-9 length conversion. */
    fun viewLengthToUser(px: Float): Float = px / scale

    // ---------------------------------------------------------------- page observation

    /** Page occupying the viewport center — the surface's current page (quick jump D-F1). */
    fun currentPage(): Int = layout.pageAtDocY(scrollY + visibleDocH / 2f)

    /**
     * Scroll target (document y) for the quick page jump: page [page]'s top edge at the
     * viewport top — or the page vertically centred when it is shorter than the
     * viewport (a top-aligned short page would leave the viewport centre — and thus
     * [currentPage] — on the *next* page). [scrollTo] clamps the result to the bounds.
     */
    fun scrollTargetForPage(page: Int): Float {
        require(page in 0 until layout.pageCount) { "page $page out of range" }
        val top = layout.pageTop[page]
        val h = layout.pageHeights[page]
        return if (h >= visibleDocH) top else top - (visibleDocH - h) / 2f
    }

    // ---------------------------------------------------------------- clamping

    /** Scroll bounds. Horizontally the document centers when narrower than the viewport;
     * vertically it clamps to [0, docHeight − visible] (page 0 top pinned at top,
     * last page bottom pinned at bottom). Public: the fling scroller needs the same bounds. */
    fun minScrollX(): Float =
        if (layout.docWidth >= visibleDocW) 0f else -(visibleDocW - layout.docWidth) / 2f

    /** When the document is narrower than the viewport, min == max: the centred position is the only valid one. */
    fun maxScrollX(): Float =
        if (layout.docWidth >= visibleDocW) layout.docWidth - visibleDocW else minScrollX()
    fun minScrollY(): Float = 0f
    fun maxScrollY(): Float = max(0f, layout.docHeight - visibleDocH)

    fun clampScroll() {
        if (viewportW <= 0f || viewportH <= 0f) return
        scrollY = scrollY.coerceIn(minScrollY(), maxScrollY())
        scrollX = scrollX.coerceIn(minScrollX(), maxScrollX())
    }

    // ---------------------------------------------------------------- FR-16: fit-relative zoom band + readout

    /**
     * FR-16 (DESIGN_FR16 Q2 / UX_FR16 Z2): fit-width scale (px per pt) — the widest page spans
     * the viewport width exactly ([reset]'s scale), kept inside the absolute
     * [MIN_SCALE]..[MAX_SCALE] envelope. The user-facing zoom is DEFINED relative to it:
     * 100 % = fit-width.
     */
    val fitScale: Float
        get() = if (viewportW <= 0f || layout.docWidth <= 0f) {
            MIN_SCALE
        } else {
            (viewportW / layout.docWidth).coerceIn(MIN_SCALE, MAX_SCALE)
        }

    /**
     * FR-16: the band CEILING in px per pt — [ZOOM_CEILING_PERCENT] % of fit-width, at most the
     * absolute [MAX_SCALE] (a viewport wide enough to push 4 × fit past it keeps the envelope).
     */
    val zoomCeiling: Float
        get() = (fitScale * ZOOM_CEILING_PERCENT / 100f).coerceAtMost(MAX_SCALE)

    /**
     * FR-16 (UX_FR16 Z2): the band every USER zoom goes through — floor fit-width (the page
     * never renders narrower than its window: a pinch-out below it is refused at once, the
     * no-animation form of the rubber band, and zooming in resumes from fit with no dead
     * travel) and ceiling [ZOOM_CEILING_PERCENT] % of fit-width. For the user this REPLACES the
     * old absolute ×24 ceiling; the absolute envelope [MIN_SCALE]..[MAX_SCALE] itself is
     * unchanged, and so is the tile pipeline: it keeps mapping `t.scale` to tile densities
     * through `TileGrid.snapZoom`. [setScale]/[zoomAt] keep their absolute clamps (the S04b
     * placement rescale bounds read them); the surface applies this band on EVERY user path —
     * pinch, dock slider, double-tap — so no user path can leave it.
     */
    fun clampToZoomBand(requestedScale: Float): Float = requestedScale.coerceIn(fitScale, zoomCeiling)

    /** FR-16: the current scale as a percentage of fit-width (100 = fit-width), rounded. */
    val zoomPercent: Int
        get() = if (fitScale <= 0f) 100 else (scale / fitScale * 100f).roundToInt()

    companion object {
        const val MIN_SCALE: Float = 0.5f  // px per pt ≈ two-page overview on a 420dpi screen
        const val MAX_SCALE: Float = 24f   // px per pt ≈ 400% on a 420dpi screen

        /** FR-16: user zoom ceiling above fit-width (UX_FR16 Z2: 400 %) — see [clampToZoomBand]. */
        const val ZOOM_CEILING_PERCENT: Float = 400f

        /** FR-16: the double-tap toggle's zoomed-in level (UX_FR16 Z3: fit-width ↔ 200 %). */
        const val DOUBLE_TAP_PERCENT: Float = 200f
    }
}

/** Result of a screen hit-test: the page index and the point in that page's user space. */
data class PageHit(val page: Int, val user: PdfPoint)
