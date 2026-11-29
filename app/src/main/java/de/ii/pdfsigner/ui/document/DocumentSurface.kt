package de.ii.pdfsigner.ui.document

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import de.ii.pdfsigner.R
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import de.ii.pdfsigner.ui.document.surface.TileCache
import de.ii.pdfsigner.ui.document.surface.TileGrid
import kotlin.math.roundToInt

/** A cached tile in drawable form: the delivery converted to a Bitmap (pixel bytes counted once). */
private class CachedTile(val request: TileRequest, val bitmap: Bitmap)

/**
 * The document surface (T3R): ONE custom View subtree (OW-4) hosting tiled multi-page
 * rendering with pan/zoom/fling (D-F1-multipage).
 *
 * **Coordinate ownership (OW-9):** all user-space ↔ screen conversion lives in
 * [SurfaceTransform]; this view keeps exactly ONE canvas [Matrix] that is derived
 * from the transform's (scale, scrollX, scrollY) — there is no second conversion
 * path anywhere.
 *
 * Rendering: the visible viewport is covered by tiles requested asynchronously from
 * the attached [TileSource] (fake provider until T2R's engine lands); delivered
 * tiles land in a bounded LRU cache ([TileCache], 64 MiB — bound recorded in
 * reports/T3R.md). The view draws placeholders for tiles still in flight.
 *
 * Page-jump API (T3R item 3, extends plan-T3): [scrollToPage] plus the
 * [onPageChanged] consumer hook that the page indicator subscribes to.
 *
 * The class stays free of Compose dependencies — a plain Android View embedded
 * through `AndroidView` (T1 host unchanged).
 */
class DocumentSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr) {

    /** Bounded LRU tile cache (N2) over drawable tiles — bound + rationale: reports/T3R.md. */
    private val tileCache = TileCache<CachedTile>(
        TileCache.DEFAULT_MAX_BYTES,
        keyOf = { it.request },
        costOf = { it.bitmap.byteCount.toLong() },
    )

    private val mainHandler = Handler(Looper.getMainLooper())

    private var tileSource: TileSource? = null
    private var pageLayout: PageLayout? = null
    private var transform: SurfaceTransform? = null
    private var initialized = false

    /** Requests in flight (no duplicate requests for the same tile). */
    private val pending = HashSet<TileRequest>()
    private var lastReportedPage = -1

    // Neutral placeholder styling only; the design seat (screen masters) owns looks.
    private val backgroundPaint = Paint().apply {
        style = Paint.Style.FILL
        color = resolveBackgroundColor()
    }
    private val pagePaint = Paint().apply { style = Paint.Style.FILL; color = Color.WHITE }
    private val pageBorderPaint = Paint().apply {
        style = Paint.Style.STROKE; strokeWidth = 1f; color = 0xFFD0D0D0.toInt()
    }
    private val placeholderPaint = Paint().apply { style = Paint.Style.FILL; color = 0xFFE8E8E8.toInt() }
    private val tilePaint = Paint().apply { isFilterBitmap = true }

    /** THE single document→screen matrix (OW-9) — rebuilt from SurfaceTransform each draw. */
    private val docToScreen = Matrix()

    private val scroller = OverScroller(context)
    private val gestureDetector = GestureDetector(context, SurfaceGestureListener())
    private val scaleDetector = ScaleGestureDetector(context, SurfaceScaleListener())

    /** Page-indicator consumer hook (page, pageCount). Fired on attach and on every change. */
    var onPageChanged: ((page: Int, pageCount: Int) -> Unit)? = null

    // ------------------------------------------------------------------ public API

    /**
     * Attaches a document: tiles come from [source], geometry from [mediaBoxes]
     * (one MediaBox per page, PDF user space). Until T2R's engine lands the Compose
     * host attaches the [de.ii.pdfsigner.ui.document.fake.FakeTileSource].
     */
    fun attach(source: TileSource, mediaBoxes: List<PdfRect>) {
        require(mediaBoxes.size == source.pageCount) {
            "geometry (${mediaBoxes.size}) and source (${source.pageCount}) disagree on page count"
        }
        tileSource = source
        pageLayout = PageLayout(mediaBoxes)
        transform = SurfaceTransform(pageLayout!!)
        initialized = false
        tileCache.clear()
        pending.clear()
        lastReportedPage = -1
        if (width > 0 && height > 0) initialize() else invalidate()
    }

    /** Current page under the viewport center (0-based). */
    val currentPage: Int get() = transform?.currentPage() ?: 0

    /** Document-space scroll position (pt) — observation hook for tests/indicator consumers. */
    val docScrollY: Float get() = transform?.scrollY ?: 0f

    /** Tiles currently held by the bounded LRU (observation hook for tests). */
    val cachedTileCount: Int get() = tileCache.size

    /** True while a fling or animated page scroll is running (test/observation hook). */
    val isAnimating: Boolean get() = !scroller.isFinished

    /**
     * Quick page jump (D-F1-multipage): scrolls page [page]'s top edge to the viewport
     * top — immediately, or animated via the fling scroller when [smooth].
     */
    fun scrollToPage(page: Int, smooth: Boolean = true) {
        val t = transform ?: return
        require(page in 0 until t.layout.pageCount) { "page $page out of range" }
        scroller.forceFinished(true)
        val targetY = t.scrollTargetForPage(page)
        if (smooth) {
            val startX = t.scrollX.roundToInt()
            val startY = t.scrollY.roundToInt()
            scroller.startScroll(startX, startY, 0, targetY.roundToInt() - startY, PAGE_JUMP_MS)
            postInvalidateOnAnimation()
        } else {
            t.scrollTo(t.scrollX, targetY)
            afterScrollChanged()
        }
    }

    /** Test hook for the animation loop (Robolectric); the framework calls [computeScroll] otherwise. */
    fun stepAnimation(): Boolean {
        val t = transform ?: return false
        if (!scroller.computeScrollOffset()) return false
        t.scrollTo(scroller.currX.toFloat(), scroller.currY.toFloat())
        afterScrollChanged()
        return true
    }

    // ------------------------------------------------------------------ View lifecycle

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val t = transform ?: return
        t.setViewport(w.toFloat(), h.toFloat())
        if (!initialized && tileSource != null && w > 0 && h > 0) {
            initialize()
        } else if (initialized) {
            t.clampScroll()
            requestVisibleTiles()
            afterScrollChanged()
            invalidate()
        }
    }

    private fun resolveBackgroundColor(): Int = try {
        context.getColor(R.color.document_surface_background)
    } catch (_: android.content.res.Resources.NotFoundException) {
        // Sandbox without the app resource table (JVM unit tests) — same light grey as
        // the resource's value.
        0xFFEEEEEE.toInt()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        backgroundPaint.color = resolveBackgroundColor()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = transform ?: run {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)
            return
        }
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)

        // OW-9: the single matrix, derived from SurfaceTransform — no other path converts.
        docToScreen.setScale(t.scale, t.scale)
        docToScreen.postTranslate(-t.scrollX * t.scale, -t.scrollY * t.scale)
        val saved = canvas.saveCount
        canvas.save()
        canvas.concat(docToScreen)
        drawPages(canvas, t)
        canvas.restoreToCount(saved)
    }

    private fun drawPages(canvas: Canvas, t: SurfaceTransform) {
        val layout = t.layout
        val zoom = TileGrid.snapZoom(t.scale)
        val visLeft = t.scrollX
        val visTop = t.scrollY
        val visRight = visLeft + t.visibleDocW
        val visBottom = visTop + t.visibleDocH
        for (page in 0 until layout.pageCount) {
            val dr = layout.docRect(page)
            if (dr.bottom < visTop || dr.top > visBottom) continue
            canvas.drawRect(dr.left, dr.top, dr.right, dr.bottom, pagePaint)
            val mb = layout.mediaBoxes[page]
            // Visible part of the page, in user space, for the tile grid.
            val vLeft = (visLeft - dr.left).coerceIn(0f, dr.w)
            val vRight = (visRight - dr.left).coerceIn(0f, dr.w)
            val vTop = (dr.bottom - visBottom).coerceIn(0f, dr.h)
            val vBottom = (dr.bottom - visTop).coerceIn(0f, dr.h)
            val userVis = PdfRect(
                left = mb.left + vLeft,
                bottom = mb.top - vBottom,
                top = mb.top - vTop,
                right = mb.left + vRight,
            )
            for ((request, userRect) in TileGrid.visibleTiles(page, mb, userVis, zoom)) {
                val cached = tileCache.get(request)
                val dst = docRectOf(page, layout, userRect)
                if (cached == null) {
                    canvas.drawRect(
                        dst.left, dst.top,
                        dst.right, dst.bottom,
                        placeholderPaint,
                    )
                } else {
                    canvas.drawBitmap(cached.bitmap, null, dst, tilePaint)
                }
            }
            canvas.drawRect(dr.left, dr.top, dr.right, dr.bottom, pageBorderPaint)
        }
    }

    /** User-space rect → doc-space destination rect for the scaled tile draw. */
    private fun docRectOf(page: Int, layout: PageLayout, r: PdfRect): RectF {
        val dr = layout.docRect(page)
        val left = r.left - layout.mediaBoxes[page].left + dr.x
        val top = layout.mediaBoxes[page].top - r.top + dr.y
        val right = r.right - layout.mediaBoxes[page].left + dr.x
        val bottom = layout.mediaBoxes[page].top - r.bottom + dr.y
        return RectF(left, top, right, bottom)
    }

    // ------------------------------------------------------------------ touch

    @Suppress("ReturnCount")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (transform == null || !initialized) return false
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            // Pan/zoom finished: re-request at the settled state (cheap, cache-backed).
            requestVisibleTiles()
        }
        return true
    }

    private inner class SurfaceGestureListener : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            // GestureDetector reports the CONTENT distance (negated finger delta):
            // a finger moving up 25px yields dy = +25 and must move the viewport DOWN
            // the document (scrollY += 25/scale).
            transform?.panBy(-dx, -dy)
            afterScrollChanged()
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vX: Float, vY: Float): Boolean {
            val t = transform ?: return false
            // Fling in document-space points (the scroller's units). GestureDetector
            // reports the FINGER velocity; the scroll position moves opposite to the
            // finger, so both axes negate (upward finger fling ⇒ scrollY grows).
            val vxDoc = (-vX / t.scale).roundToInt()
            val vyDoc = (-vY / t.scale).roundToInt()
            scroller.forceFinished(true)
            scroller.fling(
                t.scrollX.roundToInt(), t.scrollY.roundToInt(),
                vxDoc, vyDoc,
                t.minScrollX().roundToInt(), t.maxScrollX().roundToInt(),
                t.minScrollY().roundToInt(), t.maxScrollY().roundToInt(),
            )
            postInvalidateOnAnimation()
            return true
        }
    }

    private inner class SurfaceScaleListener : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val t = transform ?: return false
            t.zoomAt(detector.focusX, detector.focusY, t.scale * detector.scaleFactor)
            afterScrollChanged()
            return true
        }
    }

    override fun computeScroll() {
        if (stepAnimation()) postInvalidateOnAnimation()
    }

    // ------------------------------------------------------------------ tiles + pages

    private fun initialize() {
        val t = transform ?: return
        t.setViewport(width.toFloat(), height.toFloat())
        t.reset()
        initialized = true
        requestVisibleTiles()
        afterScrollChanged()
        invalidate()
    }

    /** Requests every missing tile of the visible viewport at the snapped ladder zoom. */
    private fun requestVisibleTiles() {
        val t = transform ?: return
        val source = tileSource ?: return
        val layout = t.layout
        val zoom = TileGrid.snapZoom(t.scale)
        val visLeft = t.scrollX
        val visTop = t.scrollY
        val visRight = visLeft + t.visibleDocW
        val visBottom = visTop + t.visibleDocH
        for (page in 0 until layout.pageCount) {
            val dr = layout.docRect(page)
            if (dr.bottom < visTop || dr.top > visBottom) continue
            val mb = layout.mediaBoxes[page]
            val vLeft = (visLeft - dr.left).coerceIn(0f, dr.w)
            val vRight = (visRight - dr.left).coerceIn(0f, dr.w)
            val vTop = (dr.bottom - visBottom).coerceIn(0f, dr.h)
            val vBottom = (dr.bottom - visTop).coerceIn(0f, dr.h)
            val userVis = PdfRect(
                left = mb.left + vLeft,
                bottom = mb.top - vBottom,
                top = mb.top - vTop,
                right = mb.left + vRight,
            )
            for ((request, _) in TileGrid.visibleTiles(page, mb, userVis, zoom)) {
                if (tileCache.get(request) != null || !pending.add(request)) continue
                source.requestTile(request) { tile ->
                    mainHandler.post { deliver(request, tile) }
                }
            }
        }
    }

    /** UI-thread tile delivery: contract tile → drawable Bitmap, into the bounded LRU. */
    private fun deliver(request: TileRequest, tile: de.ii.pdfsigner.core.RenderedTile?) {
        pending.remove(request)
        val stale = request.zoom != transform?.let { TileGrid.snapZoom(it.scale) }
        if (tile != null && !stale) {
            val bitmap = Bitmap.createBitmap(tile.widthPx, tile.heightPx, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(tile.argb, 0, tile.widthPx, 0, 0, tile.widthPx, tile.heightPx)
            tileCache.put(CachedTile(request, bitmap))
        }
        invalidate()
    }

    /** Called after any scroll/zoom change: refresh tiles + page observation. */
    private fun afterScrollChanged() {
        requestVisibleTiles()
        val t = transform ?: return
        val page = t.currentPage()
        if (page != lastReportedPage) {
            lastReportedPage = page
            onPageChanged?.invoke(page, t.layout.pageCount)
        }
        invalidate()
    }

    companion object {
        private const val PAGE_JUMP_MS = 250
    }
}
