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

    /**
     * The surface's current page — the page the readout announces and the peep blends against
     * (quick jump D-F1; `DocumentSurface.onPageChanged`).
     *
     * The manual-path rule is the page under the viewport centre. A short page needs an
     * aligned-stop hold: when `h + gap < visibleDocH / 2` (e.g. a landscape page at fit-width)
     * its aligned stop cannot put it under the centre line, so without the hold a jump onto it
     * would announce its successor. The hold has two parts:
     *
     * 1. at the aligned stop itself (page top at the viewport top, within the doc-point
     *    [TOP_EDGE_SLACK_PX] landing tolerance) the short page stays the readout page;
     * 2. the centre rule must not skip that page BEFORE its aligned stop. Once the centre has
     *    advanced past a short page whose top is still below the viewport top, that short page
     *    is reported until its aligned stop. Without this second part the readout would advance
     *    to the successor and then flip back at the aligned stop (the C2 board's back-flip).
     *
     * After the aligned stop the centre rule resumes at once. On tall pages (portrait A4 and
     * US-Letter landscape at fit-width, and every page at 200 %) `h + gap >= visibleDocH / 2`,
     * so neither part can fire and the centre rule is exact at every scroll position.
     */
    fun currentPage(): Int {
        val centrePage = layout.pageAtDocY(scrollY + visibleDocH / 2f)
        // The half-POINT slack absorbs the smooth jump's doc-point-rounded landing
        // (OWED-F16-P2-1: scrollToPage/OverScroller round DOCUMENT points, not pixels).
        val topPage = layout.pageAtDocY(scrollY + TOP_EDGE_SLACK_PX)
        val halfWindow = visibleDocH / 2f

        fun isShort(page: Int): Boolean = layout.pageHeights[page] + layout.gapPt < halfWindow

        // (1) The aligned stop itself. When the page top is a fraction of a point BELOW the
        // viewport top, the slack has already made it topPage; the hold below covers that case.
        if (topPage < centrePage && isShort(topPage) &&
            scrollY >= layout.pageTop[topPage] &&
            scrollY - layout.pageTop[topPage] <= TOP_EDGE_SLACK_PX
        ) {
            return topPage
        }
        // (2) Do not skip a short page before its aligned stop. Its top is then below the
        // viewport top and therefore already visible; the centre can be beyond it only because
        // the page is too short to reach the centre line from its own aligned stop.
        for (page in topPage until centrePage) {
            if (layout.pageTop[page] > scrollY && isShort(page)) return page
        }
        return centrePage
    }

    /**
     * Scroll target (document y) for the quick page jump: the FR-16 ALIGNED STOP — page [page]'s
     * top edge at the viewport top, the same position the manual scroll path shows a page at a
     * stop (frozen masters `S02_fullwidth_*` §4.2: page `y 88–670` with nothing above it; the
     * next page's strip inside the bottom 38 dp band `y 678–716`, painted by
     * `DocumentSurface.drawPeepDim`). ONE geometry for every page: pages shorter than the
     * viewport are no longer centred (ACC FR-16 F1: that rule left the previous page's strip
     * above the page and a 12 dp peep instead of the 38 dp band); [currentPage]'s aligned-stop
     * hold keeps the readout on such a page. [scrollTo] clamps the result to the bounds: page 0
     * rests at the document top, the last page cannot overscroll (it rests with its bottom at
     * the viewport bottom).
     */
    fun scrollTargetForPage(page: Int): Float {
        require(page in 0 until layout.pageCount) { "page $page out of range" }
        return layout.pageTop[page]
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

        /**
         * FR-16 aligned stop: the DOCUMENT-POINT landing tolerance used by [currentPage]'s
         * short-page aligned-stop hold. The smooth jump is doc-point-quantised (scrollToPage
         * feeds the OverScroller rounded document coordinates and lands on an integer doc
         * point), so it lands up to half a POINT short of the exact page top; the rest is
         * float-noise room for the comparison. Name carried over from the old pixel
         * interpretation for source compatibility.
         */
        const val TOP_EDGE_SLACK_PX: Float = 0.501f
    }
}

/** Result of a screen hit-test: the page index and the point in that page's user space. */
data class PageHit(val page: Int, val user: PdfPoint)
