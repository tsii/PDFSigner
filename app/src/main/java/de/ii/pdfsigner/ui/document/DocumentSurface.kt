package de.ii.pdfsigner.ui.document

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import de.ii.pdfsigner.R
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.StrokePoint as ContractStrokePoint
import de.ii.pdfsigner.core.SurfaceLayer
import ink.InkParameters
import ink.StrokeBuilder
import ink.StrokeGeometry
import ink.TouchSample

/**
 * The single custom document-surface View (project description §7, UI-stack decision):
 * tiled page rendering (T3), velocity-sensitive ink and all overlay widgets live inside
 * this one view subtree — no second surface view is introduced (owed item OW-4).
 *
 * T4b scope: the low-latency freehand-ink path on top of the T4a stroke pipeline
 * (`ink/`). Touch handling reads **all historical samples** of every event
 * (coalesced batches), converts event times ms -> ns exactly once at this input
 * boundary (owed item OW-8), feeds the batch synchronously into `StrokeBuilder`
 * (no worker thread, no intermediate bitmap — the hardware-accelerated View
 * canvas is the only render target, so there is no double buffering on the hot
 * path), and invalidates **only the dirty region** (previous ∪ current stroke
 * extents). Committed strokes are converted once through [inkTransform] into the
 * contract-shaped [InkStroke] (PDF user space, carried baseWidth + page — owed
 * item OW-9).
 *
 * Duties: D-F3-pen (velocity-sensitive freehand pen), D-F3-styles (colour / base
 * thickness API for the T13 pen sheet), D-N1-latency (on-device ink path).
 */
class DocumentSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
) : View(context, attrs, defStyleAttr), SurfaceLayer {

    // ---------------------------------------------------------------------
    // Pen state (D-F3-styles; the pen-sheet UI arrives with T13)
    // ---------------------------------------------------------------------

    /** Pen colour, packed ARGB (contract expects opaque alpha, A=255). */
    private var penColorArgb: Int = 0xFF1A1A1A.toInt()

    /** Base thickness in view pixels; the user-space base width is derived at commit. */
    private var penBaseWidthPx: Float = 10f

    /** Whether touch input draws ink. */
    var penActive: Boolean = false
        private set

    private var inkParams: InkParameters = penInkParameters()

    /** Base thickness + colour (D-F3-styles) for strokes started after this call. */
    fun setPen(baseWidthPx: Float, colorArgb: Int) {
        require(baseWidthPx > 0f) { "baseWidthPx must be > 0" }
        penBaseWidthPx = baseWidthPx
        penColorArgb = colorArgb
        inkParams = penInkParameters()
        invalidate()
    }

    /** SurfaceLayer (D-F2-sigfield, wired by the forms lane in T5): open the pen. */
    override fun activatePen() {
        penActive = true
    }

    /** Closes the pen tool; in-flight strokes finish normally. */
    fun deactivatePen() {
        penActive = false
    }

    // ---------------------------------------------------------------------
    // Document mapping (OW-9): the single view -> user-space conversion
    // ---------------------------------------------------------------------

    /**
     * The one view-space -> PDF-user-space mapping, owned by this surface.
     * T3 sets the real page-fit transform; drawing always stays in view space.
     */
    var inkTransform: InkSurfaceTransform = InkSurfaceTransform.IDENTITY

    /** Page that committed strokes record (contract field [InkStroke.page]). */
    var currentPage: Int = 0

    // ---------------------------------------------------------------------
    // Committed strokes
    // ---------------------------------------------------------------------

    /** Contract-shaped strokes (PDF user space), one per completed pen gesture. */
    private val committedStrokes = ArrayList<InkStroke>()

    val strokes: List<InkStroke> get() = committedStrokes

    /** View-space geometries of committed strokes — the data this view redraws. */
    private val committedGeometries = ArrayList<StrokeGeometry>()

    /** Fired on the UI thread when a stroke is committed in contract shape (user space). */
    var onStrokeCommitted: ((InkStroke) -> Unit)? = null

    // ---------------------------------------------------------------------
    // Active stroke hot path (D-N1-latency)
    // ---------------------------------------------------------------------

    private val activeSamples = ArrayList<TouchSample>(256)
    private var activeGeometry: StrokeGeometry? = null
    private var activePointerId = -1

    // Input diagnostics of the in-flight / last stroke (D-N1-latency evidence).
    private var statsSampleCount = 0
    private var statsMinPressure = Float.MAX_VALUE
    private var statsMaxPressure = -1f
    private var statsMoveEvents = 0
    private var statsRebuildNanosSum = 0L
    private var statsRebuildNanosMax = 0L

    /** Input + timing diagnostics of the last completed stroke (D-N1-latency witness). */
    var lastStrokeInput: StrokeInputStats? = null
        private set

    private val dirty = RectF()

    private val placeholderPaint = Paint().apply {
        style = Paint.Style.FILL
        color = resolvePlaceholderColor()
    }

    private val inkPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    /** Reused path buffer; only ever touched inside [onDraw] (single-threaded UI). */
    private val path = Path()

    private fun resolvePlaceholderColor(): Int =
        context.getColor(R.color.document_surface_background)

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Follow day/night mode without recreating the view.
        placeholderPaint.color = resolvePlaceholderColor()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!penActive) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                activePointerId = event.getPointerId(0)
                beginStroke()
                harvest(event)
                rebuildAndInvalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                if (activePointerId >= 0) {
                    statsMoveEvents++
                    harvest(event)
                    rebuildAndInvalidate()
                }
            }
            MotionEvent.ACTION_UP -> {
                if (activePointerId >= 0) {
                    harvest(event)
                    rebuildAndInvalidate()
                    commitStroke()
                }
                activePointerId = -1
                performClick()
            }
            MotionEvent.ACTION_CANCEL -> {
                activePointerId = -1
                resetActiveStroke()
            }
            else -> return false
        }
        return true
    }

    /** Drop any in-flight stroke state (no commit). */
    private fun resetActiveStroke() {
        activeSamples.clear()
        activeGeometry = null
        activePointerId = -1
    }

    private fun beginStroke() {
        activeSamples.clear()
        activeGeometry = null
        statsSampleCount = 0
        statsMinPressure = Float.MAX_VALUE
        statsMaxPressure = -1f
        statsMoveEvents = 0
        statsRebuildNanosSum = 0
        statsRebuildNanosMax = 0
    }

    /**
     * Feed one MotionEvent into the active stroke, including **all historical samples**
     * (coalesced batch): position, pressure and event time of every historical entry,
     * in dispatch order (history before the current sample).
     *
     * OW-8 (RV-C, T4a PASS_WITH_CHANGES): MotionEvent event times are uptime
     * **milliseconds**, the ink pipeline's [TouchSample.t] is **nanoseconds** —
     * converted explicitly here, exactly once per sample at this input boundary,
     * so the velocity filter sees correct dt.
     */
    private fun harvest(event: MotionEvent) {
        val pointerIndex = event.findPointerIndex(activePointerId)
        if (pointerIndex < 0) return
        for (i in 0 until event.historySize) {
            addSample(
                x = event.getHistoricalX(pointerIndex, i),
                y = event.getHistoricalY(pointerIndex, i),
                pressure = event.getHistoricalPressure(pointerIndex, i),
                eventTimeMillis = event.getHistoricalEventTime(i),
            )
        }
        addSample(
            x = event.getX(pointerIndex),
            y = event.getY(pointerIndex),
            pressure = event.getPressure(pointerIndex),
            eventTimeMillis = event.eventTime,
        )
    }

    private fun addSample(x: Float, y: Float, pressure: Float, eventTimeMillis: Long) {
        // Pressure is captured per sample (incl. historical) as required input for
        // future modulation work; the F3 contract is velocity-sensitive only, so the
        // pipeline consumes x/y/t and pressure is recorded in the diagnostics range.
        if (pressure < statsMinPressure) statsMinPressure = pressure
        if (pressure > statsMaxPressure) statsMaxPressure = pressure
        statsSampleCount++
        activeSamples.add(TouchSample(x, y, eventTimeMillis * MILLIS_TO_NANOS))
    }

    /**
     * Synchronous pipeline feed + dirty-region invalidation. The geometry is final the
     * moment the touch dispatch returns — nothing is deferred to a worker or a second
     * buffer; the next vsync frame only has to fill the invalidated region.
     */
    private fun rebuildAndInvalidate() {
        val previous = activeGeometry
        val rebuilt = rebuildActiveGeometry()
        activeGeometry = rebuilt
        invalidateStrokeRegion(previous, rebuilt)
    }

    private fun rebuildActiveGeometry(): StrokeGeometry {
        val t0 = System.nanoTime()
        val geometry = StrokeBuilder.build(activeSamples, inkParams)
        val cost = System.nanoTime() - t0
        if (statsMoveEvents > 0) {
            statsRebuildNanosSum += cost
            if (cost > statsRebuildNanosMax) statsRebuildNanosMax = cost
        }
        return geometry
    }

    /** Invalidate exactly the union of the previous and current stroke extents. */
    private fun invalidateStrokeRegion(previous: StrokeGeometry?, current: StrokeGeometry?) {
        dirty.setEmpty()
        if (previous != null && !previous.isEmpty) {
            dirty.union(previous.minX, previous.minY, previous.maxX, previous.maxY)
        }
        if (current != null && !current.isEmpty) {
            dirty.union(current.minX, current.minY, current.maxX, current.maxY)
        }
        if (dirty.isEmpty) {
            invalidate()
            return
        }
        // Margin for antialiasing and cap sampling.
        dirty.inset(-2f, -2f)
        val rect = Rect()
        dirty.roundOut(rect)
        invalidate(rect)
    }

    /** Finish the gesture: commit contract-shaped data and keep the geometry for redraw. */
    private fun commitStroke() {
        val t0 = System.nanoTime()
        val centre = StrokeBuilder.centreline(activeSamples, inkParams)
        if (centre.isEmpty()) {
            resetActiveStroke()
            lastStrokeInput = makeInputStats(t0)
            return
        }
        // OW-9: the one view -> user-space conversion happens here, through the
        // single surface transform; baseWidth and page are carried with the stroke.
        val transform = inkTransform
        val points = ArrayList<ContractStrokePoint>(centre.size)
        for (p in centre) {
            points.add(
                ContractStrokePoint(
                    x = transform.viewToUserX(p.x),
                    y = transform.viewToUserY(p.y),
                    width = transform.lengthToUser(p.width),
                ),
            )
        }
        val stroke = InkStroke(
            page = currentPage,
            points = points,
            colorArgb = penColorArgb,
            baseWidth = transform.lengthToUser(penBaseWidthPx),
        )
        activeGeometry?.let { committedGeometries.add(it) }
        committedStrokes.add(stroke)
        lastStrokeInput = makeInputStats(t0)
        onStrokeCommitted?.invoke(stroke)
        resetActiveStroke()
    }

    private fun makeInputStats(commitStartNanos: Long): StrokeInputStats {
        val pressureMin = if (statsMinPressure <= statsMaxPressure) statsMinPressure else 1f
        val pressureMax = if (statsMinPressure <= statsMaxPressure) statsMaxPressure else 1f
        val meanRebuild =
            if (statsMoveEvents > 0) statsRebuildNanosSum / statsMoveEvents else 0L
        return StrokeInputStats(
            sampleCount = statsSampleCount,
            moveEventCount = statsMoveEvents,
            meanRebuildNanos = meanRebuild,
            maxRebuildNanos = statsRebuildNanosMax,
            minPressure = pressureMin,
            maxPressure = pressureMax,
            totalNanos = System.nanoTime() - commitStartNanos,
        )
    }

    private fun penInkParameters(): InkParameters = InkParameters(
        baseThickness = penBaseWidthPx,
        color = penColorArgb,
    )

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), placeholderPaint)
        for (geometry in committedGeometries) {
            drawGeometry(canvas, geometry)
        }
        activeGeometry?.let { drawGeometry(canvas, it) }
    }

    private fun drawGeometry(canvas: Canvas, geometry: StrokeGeometry) {
        if (geometry.isEmpty) return
        val pts = geometry.polygon
        path.reset()
        path.moveTo(pts[0], pts[1])
        for (i in 2 until pts.size step 2) {
            path.lineTo(pts[i], pts[i + 1])
        }
        path.close()
        inkPaint.color = geometry.color
        canvas.drawPath(path, inkPaint)
    }

    private companion object {
        const val MILLIS_TO_NANOS = 1_000_000L
    }
}

/** Input + timing diagnostics of one completed stroke (D-N1-latency evidence). */
class StrokeInputStats(
    /** Samples consumed, including every historical (coalesced) sample. */
    val sampleCount: Int,
    /** ACTION_MOVE events consumed (each may have carried a historical batch). */
    val moveEventCount: Int,
    /** Mean over MOVE events of the synchronous pipeline rebuild time. */
    val meanRebuildNanos: Long,
    /** Worst MOVE-event pipeline rebuild time. */
    val maxRebuildNanos: Long,
    /** Smallest observed pressure value (incl. historical), 0..1. */
    val minPressure: Float,
    /** Largest observed pressure value (incl. historical), 0..1. */
    val maxPressure: Float,
    /** Wall time of the UP-event commit pass (centreline + transform + hand-off). */
    val totalNanos: Long,
)
