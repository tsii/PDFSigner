package de.ii.pdfsigner.ui.document

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.Handler
import android.os.SystemClock
import android.os.Looper
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import android.widget.OverScroller
import de.ii.pdfsigner.R
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.core.StrokePoint as ContractStrokePoint
import de.ii.pdfsigner.core.SurfaceLayer
import de.ii.pdfsigner.applog.AppLog
import de.ii.pdfsigner.ui.document.surface.DocRect
import de.ii.pdfsigner.ui.document.surface.Fr15TileLog
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import de.ii.pdfsigner.ui.document.surface.TileCache
import de.ii.pdfsigner.ui.document.surface.TileGrid
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import ink.InkParameters
import ink.StrokeBuilder
import ink.StrokeGeometry
import ink.TouchSample
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A cached tile in drawable form: the delivery converted to a Bitmap (pixel bytes counted once). */
private class CachedTile(val request: TileRequest, val bitmap: Bitmap)

/**
 * The document surface: ONE custom View subtree (OW-4) hosting tiled multi-page
 * rendering with pan/zoom/fling (T3R, D-F1-multipage) **and** the low-latency
 * freehand-ink path (T4b, D-F3-pen / D-F3-styles / D-N1-latency).
 *
 * **Input regimes — the pen/pan seam (T4b-MERGE):** exactly one flag, [penActive],
 * selects how touch input is interpreted. Pen active → the ink input path (T4b):
 * every event's historical samples are read, event times converted ms → ns exactly
 * once at this boundary (OW-8), fed synchronously into `StrokeBuilder`, and only the
 * dirty region is invalidated. Pen inactive → T3R's pan/zoom/fling (OverScroller).
 * The flag is the seam where T13 later wires the pen-sheet toggle; the two regimes
 * share no gesture state.
 *
 * **Coordinate ownership (OW-9):** with a document attached, [SurfaceTransform] is
 * the ONE view→user-space conversion — ink commit goes through it
 * ([SurfaceTransform.screenToUserOnPage]); all user-space ↔ screen conversion for
 * tiles likewise lives in [SurfaceTransform], and this view keeps exactly ONE
 * canvas [Matrix] derived from it. While NO document is attached (tests,
 * pre-attach), [inkTransform] is the only mapping object — see its KDoc. There is
 * never a second conversion path competing with the surface transform.
 *
 * Rendering: the visible viewport is covered by tiles requested asynchronously from
 * the attached [TileSource]; delivered tiles land in a bounded LRU cache
 * ([TileCache], 128 MiB — FR-15 fix 4, see [TileCache.DEFAULT_MAX_BYTES]). Ink geometries are
 * captured and drawn in **view space** (never re-transformed); commit is the only
 * place that converts them, once, into contract shape.
 *
 * Page-jump API (T3R): [scrollToPage] plus the [onPageChanged] consumer hook.
 *
 * The class stays free of Compose dependencies — a plain Android View embedded
 * through `AndroidView` (T1 host unchanged).
 */
class DocumentSurface @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0,
    /**
     * C1 AC-8: the theme-token resolver — consulted at construction, on every (re)attach and on
     * every configuration change, so a process-scoped surface that outlives its activity (the
     * graph singleton: `AppGraphHolder`) never keeps a stale theme's paints. Production uses
     * the resource table ([SurfaceColors.resolve]); witnesses inject a controllable table.
     */
    private val colorResolver: (Context) -> SurfaceColors = SurfaceColors::resolve,
) : View(context, attrs, defStyleAttr), SurfaceLayer {

    /**
     * ACC3 F5: optional background colour override — the S04 capture surface paints
     * the masters' `page` colour (theme-aware resource) instead of the document-surface
     * grey; `null` (default) keeps the standard document surface background.
     *
     * C1 AC-8: a fixed value is only for witnesses. Production installs a
     * [backgroundColourOverrideProvider] so the override is RE-RESOLVED with the theme.
     */
    var backgroundColourOverride: Int? = null
        set(value) {
            field = value
            backgroundPaint.color = resolveBackgroundColor()
            invalidate()
        }

    /**
     * C1 AC-8: theme-aware source of the background override — consulted on every theme
     * resolution ([resolveColors]) and whenever [backgroundColourOverride] is assigned. The S04
     * capture surface reads `capture_surface_background` through it, so a live day↔night toggle
     * re-resolves the capture box with every other paint. `null` (default): no provider.
     */
    var backgroundColourOverrideProvider: (() -> Int)? = null
        set(value) {
            field = value
            backgroundPaint.color = resolveBackgroundColor()
            invalidate()
        }

    /**
     * C1 OWED-DARK-PAGE: the live theme tokens of every paint below. Re-resolved by
     * [resolveColors] — never assigned per draw.
     */
    private var colors: SurfaceColors = colorResolver(context)

    /** Bounded LRU tile cache (N2) over drawable tiles — bound + rationale: [TileCache.DEFAULT_MAX_BYTES]. */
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
    private val visibleTiles = HashSet<TileRequest>()
    private val retryCounts = HashMap<TileRequest, Int>()

    /** FR-15 fix 3: top-ladder tiles whose 8→4 fallback was already tried this generation. */
    private val fallbackAttempted = HashSet<TileRequest>()
    private var documentGeneration = 0
    private var viewportSnapshot: List<Float>? = null
    private var settledRecheckDone = false

    /** FR-12 round 3: bounded self-heal rounds per viewport generation + last delivery stamp. */
    private var healRounds = 0
    private var lastDeliveryAt = 0L

    /**
     * FR-12 round 3 (orchestrator, deputy exec-bd043934): the recovery path for a
     * settled viewport whose tiles never arrived was reachable ONLY from [deliver] —
     * i.e. it needed a tile delivery to happen before it could ask for the missing
     * tiles. When the final post-pinch ladder zoom never got a request batch (all
     * requests were discarded as stale), NO delivery ever arrived, so nothing asked
     * again and the page stayed a uniform white rectangle until an external gesture
     * (measured on emulator-5560: zero page ink at deep zoom, restored by one swipe;
     * reports/t14fr121314/orch/FR12_ORCH_FINDING.md).
     *
     * This guarded, self-cancelling watchdog is delivery-independent: while the view
     * is attached and settled, if any VISIBLE tile is missing from the cache it clears
     * the [settledRecheckDone] latch and re-requests once. It never runs while a fling
     * is active, while tiles are still in flight, or while detached, and it only fires
     * when the cache genuinely lacks a visible tile — so the happy path is untouched
     * and no request storm is possible.
     */
    private val settledWatchdog = object : Runnable {
        override fun run() {
            watchdogScheduled = false
            if (transform == null || tileSource == null) return   // detach() nulls both: lifecycle guard
            if (streamAnchored || !scroller.isFinished) {
                scheduleSettledWatchdog()
                return
            }
            val missing = visibleTiles.any { tileCache.get(it) == null }
            if (missing) {
                // FR-15 diagnostics: every watchdog tick that sees a missing visible tile
                // emits the audit snapshot (E2E Phase R/V read `cachedVisible < visible`
                // and `healRounds` from exactly these lines).
                emitTileAudit()
                // A request whose delivery never arrives keeps `pending` occupied forever and
                // blocks every retry path. Treat "nothing delivered for a while" as such a
                // stuck batch, drop it, and re-request — bounded per viewport generation so a
                // genuinely dead source cannot cause a request storm.
                //
                // FR-15 fix 6 (DSPRO H5/H1, comparison §4.6): a tile that nulled out its
                // entire retry budget is skipped by the normal request path
                // (retryCounts >= MAX_TILE_RETRIES), the settled recheck is a one-shot
                // latch, and a null delivery REMOVES it from `pending` — so with
                // `pending` empty the stuck condition below could never fire and the
                // tile stayed missing (placeholder) until an external gesture. The
                // watchdog now also heals an exhausted-and-missing visible tile; the
                // same MAX_HEAL_ROUNDS bound applies (one condition, no budget reset).
                val exhaustedMissing = pending.isEmpty() &&
                    visibleTiles.any {
                        tileCache.get(it) == null && (retryCounts[it] ?: 0) >= MAX_TILE_RETRIES
                    }
                val stuck = (pending.isNotEmpty() || exhaustedMissing) &&
                    SystemClock.uptimeMillis() - lastDeliveryAt > STUCK_PENDING_MS
                if (stuck && healRounds < MAX_HEAL_ROUNDS) {
                    // FR-15 fix 5: dropping a stuck batch must ALSO supersede it at the
                    // source — a bare pending.clear() left the old requests outstanding
                    // (the re-requested keys then looked like duplicate in-flight work).
                    tileSource?.let { cancelPendingRequests(it) }
                    pending.clear()
                    healRounds++
                    settledRecheckDone = false
                    requestVisibleTiles(recheck = true)
                    invalidate()
                }
            }
            if (missing) scheduleSettledWatchdog()
        }
    }
    private var watchdogScheduled = false

    private fun scheduleSettledWatchdog() {
        if (watchdogScheduled) return
        watchdogScheduled = true
        mainHandler.postDelayed(settledWatchdog, SETTLED_WATCHDOG_MS)
    }

    /** FR-15 diagnostics: previous audit line (dedupe — identical consecutive snapshots are not re-emitted). */
    private var lastAuditLine: String? = null

    /**
     * FR-15 diagnostics (reports/FR15_E2E_PLAN.md — field spec is the contract): one
     * `FR15TileAudit` line per viewport-settle snapshot and per watchdog tick that sees
     * missing visible tiles. Deduplicated against the previous line so the per-delivery
     * recheck path cannot spam identical snapshots; the generation, heal-round and
     * cache-byte fields make every state change a new line. Witness: T8.
     */
    private fun emitTileAudit() {
        val t = transform ?: return
        val zoom = TileGrid.snapZoom(t.scale)
        val cachedVisible = visibleTiles.count { tileCache.get(it) != null }
        val line = Fr15TileLog.auditLine(
            gen = documentGeneration,
            zoom = zoom,
            scale = t.scale,
            visible = visibleTiles.size,
            cachedVisible = cachedVisible,
            pending = pending.size,
            healRounds = healRounds,
            cacheBytes = tileCache.bytes,
        )
        if (line == lastAuditLine) return
        lastAuditLine = line
        Fr15TileLog.audit(
            documentGeneration, zoom, t.scale,
            visibleTiles.size, cachedVisible, pending.size, healRounds, tileCache.bytes,
        )
    }

    private fun cancelSettledWatchdog() {
        mainHandler.removeCallbacks(settledWatchdog)
        watchdogScheduled = false
    }
    private var lastReportedPage = -1

    // Page treatment (C1 OWED-DARK-PAGE): every colour below is a [SurfaceColors] token; the
    // design seat (screen masters) owns looks, the board verdict pins the values per theme.
    private val backgroundPaint = Paint().apply {
        style = Paint.Style.FILL
        color = resolveBackgroundColor()
    }

    /**
     * The sheet painted under each page rect, beneath the tiles: [SurfaceColors.pagePlaceholder]
     * until the page's first tile is painted, then [SurfaceColors.pagePaper] (AC-2 / AC-4). The
     * colour is assigned per page in [drawPages].
     */
    private val pagePaint = Paint().apply { style = Paint.Style.FILL; color = colors.pagePlaceholder }

    /**
     * FR-16 / AC-5: the page outline. Light: a 1 dp STROKE centred on the page edge, expressed in
     * doc units (width set per draw). Night ([SurfaceColors.outlineInset]): a 1 dp ring INSIDE
     * the page rect in view pixels ([drawPageOutlineRings]).
     */
    private val pageBorderPaint = Paint().apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f
        color = colors.outline
    }

    /** FR-16 / AC-5: the 2 dp drop shadow under every page (black at the theme alpha 0.18 / 0.45). */
    private val pageShadowPaint = Paint().apply {
        style = Paint.Style.FILL
        color = colors.shadow
    }

    /**
     * A still-pending tile: light keeps the historical `#E8E8E8`; night paints paper white on a
     * started page (AC-4) and nothing at all on a page that has not started (AC-2 — the
     * placeholder sheet and its bars show through). The colour is assigned per page in
     * [drawPages].
     */
    private val placeholderPaint = Paint().apply {
        style = Paint.Style.FILL
        color = colors.tilePlaceholder
    }

    /** C1 AC-2: the masters' skeleton bars on a page rect before its first tile (night only). */
    private val skeletonPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
        color = colors.skeletonBar
    }
    private val skeletonRect = RectF()
    private val outlineRing = RectF()

    /**
     * C1 AC-2 / AC-4: per page of the attached document — `true` once ANY tile of that page has
     * been delivered and cached in this document session (`deliver` / `deliverFallback`). A
     * started page shows white paper for the rest of the session, even where its tiles are still
     * pending or were evicted from the LRU: no dark patch, no dark→white pop. Reset by
     * [attach] and [detach] (a new document starts dark; the tile cache is cleared with it).
     */
    private var pageStarted = BooleanArray(0)

    /**
     * FR-16 next-page peep (DESIGN_FR16 §4.2, review P1): the masters show the following page's
     * top strip in the bottom 38 dp of the page window at 40 % opacity
     * (`<g opacity='0.4'><rect x='0' y='678' width='412' height='38'>`). The page stack is
     * painted normally first; [drawPeepDim] then blends that band towards the `surface`
     * background wherever a LATER page lies inside it. For opaque page content this is exactly
     * "the next page's strip at 40 % alpha over surface" — same single matrix, no second render
     * path, no bitmap, no extra tile request (the band's tiles are part of the visible set
     * already). The colour follows the live background (theme / capture override); the alpha is
     * 1 − [FullWidthDimensions.PeekAlpha].
     */
    private val peepPaint = Paint().apply { style = Paint.Style.FILL }
    private val tilePaint = Paint().apply { isFilterBitmap = true }

    /** THE single document→screen matrix (OW-9) — rebuilt from SurfaceTransform each draw. */
    private val docToScreen = Matrix()

    private val scroller = OverScroller(context)
    private val gestureDetector = GestureDetector(context, SurfaceGestureListener())
    private val scaleDetector = ScaleGestureDetector(context, SurfaceScaleListener())

    /** Page-indicator consumer hook (page, pageCount). Fired on attach and on every change. */
    var onPageChanged: ((page: Int, pageCount: Int) -> Unit)? = null

    /**
     * T13 wiring seam (D-F2/D-F4/D-F3-store): single-tap routing in the PAN regime.
     * `null` = no routing (old behaviour). When set, a single tap that resolves on a
     * page is handed to the hook as a [de.ii.pdfsigner.ui.document.surface.PageHit]; a
     * `true` return means the tap was consumed (form field / free-text placement /
     * signature insertion), `false` falls through to nothing. Never consulted while
     * [penActive] (the ink regime owns every event — one regime at a time).
     */
    var onSingleTap: ((de.ii.pdfsigner.ui.document.surface.PageHit) -> Boolean)? = null

    /**
     * T13 wiring seam (D-F3-store, S04b): first-chance touch routing. When set (and
     * the pen is inactive), EVERY touch event is first offered to the router (the
     * [de.ii.pdfsigner.ui.document.signature.SignaturePlacementInput] driver); an event
     * the router does not consume falls through to the normal pan/zoom regime. This is
     * the single place a second input regime can mount — it is only ever set while the
     * placement mode is active (penActive discipline: never two regimes at once).
     */
    var touchRouter: ((android.view.MotionEvent) -> Boolean)? = null

    /**
     * FR-16 wiring seam (UX_FR16 Z3): double-tap routing in the PAN regime, Browse only. When
     * set, a double-tap that resolves on a page is handed to the hook as a
     * [de.ii.pdfsigner.ui.document.surface.PageHit]; the hook toggles fit-width ↔ 200 % centred on
     * the tap ([toggleZoomAt]) and returns whether it consumed the gesture — NEVER over a
     * widget/field (the graph decides: the first tap already routed the field flow, §F1).
     * `null` in every other regime (the ink path never sees double-taps; S04b owns its stream).
     */
    var onDoubleTap: ((de.ii.pdfsigner.ui.document.surface.PageHit) -> Boolean)? = null

    /**
     * FR-16 wiring seam (UX_FR16 C2/C3): the transient-chrome signal. `true` once a two-pointer
     * zoom/pan gesture has been active for more than [CHROME_HIDE_GESTURE_MS] (100 ms), `false`
     * when the whole touch stream settles (last pointer up/cancel) — never for single-finger
     * scrolls, and only from the PAN regime (sheets/IME/inking decide in the graph, C4).
     */
    var onZoomGesture: ((Boolean) -> Unit)? = null

    /** Posts the C2 `true` signal 100 ms after a two-pointer gesture began; cancelled on early end. */
    private val zoomGestureHide = Runnable {
        zoomGestureSignalled = true
        onZoomGesture?.invoke(true)
    }
    private var zoomGestureSignalled = false

    private fun endZoomGestureSignal() {
        mainHandler.removeCallbacks(zoomGestureHide)
        if (zoomGestureSignalled) {
            zoomGestureSignalled = false
            onZoomGesture?.invoke(false)
        }
    }

    /** The attached document's RAW MediaBoxes (PDF user space) — empty while detached. */
    val mediaBoxes: List<PdfRect>
        get() = pageLayout?.mediaBoxes ?: emptyList()

    /** The attached document's normalized y-up visual boxes (TileGrid/renderer space). */
    val visualBoxes: List<PdfRect>
        get() = pageLayout?.visualBoxes ?: emptyList()

    /** Full per-page geometry, or empty while detached. */
    val pageGeometries: List<PageGeometry>
        get() = pageLayout?.pageGeometries ?: emptyList()

    /** Geometry of [page], or null when detached/out of range (placement seam). */
    fun pageGeometry(page: Int): PageGeometry? = pageLayout?.pageGeometries?.getOrNull(page)

    /**
     * T13 wiring seam (S04b / field overlays): read access to the ONE transform — the
     * placement driver ([de.ii.pdfsigner.ui.document.signature.SignaturePlacementInput])
     * and the overlay positioning consume it; no second conversion is ever built.
     */
    val surfaceTransform: de.ii.pdfsigner.ui.document.surface.SurfaceTransform?
        get() = transform

    /**
     * T13 wiring seam: fired after ANY scroll/zoom change — the chrome overlays
     * (field values, placement frames, free-text frames) re-derive their positions
     * from the single transform on every change.
     */
    var onScrollChanged: (() -> Unit)? = null

    // ------------------------------------------------------------------ pen state (T4b)

    /** Pen colour, packed ARGB (contract expects opaque alpha, A=255). */
    private var penColorArgb: Int = 0xFF1A1A1A.toInt()

    /** Base thickness in view pixels; the user-space base width is derived at commit. */
    private var penBaseWidthPx: Float = 10f

    /**
     * THE pen/pan seam (T4b-MERGE): pen active → touch runs the ink input path;
     * pen inactive → touch runs T3R's pan/zoom/fling. T13 wires the pen-sheet
     * toggle to [activatePen]/[deactivatePen]; this flag is the only regime switch.
     */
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

    /**
     * View→user-space mapping for ink on a surface with NO document attached (OW-9):
     * tests pin it to verify the commit conversion (T4b connected battery); before a
     * document attaches it is the only mapping object there is. Uniform scale +
     * translation, view-like y-down convention. Once a document IS attached it is
     * IGNORED — commit then goes through the surface's single transform
     * ([SurfaceTransform.screenToUserOnPage], y-up PDF semantics), so no second
     * conversion path can ever disagree with the tiles underneath.
     */
    var inkTransform: InkSurfaceTransform = InkSurfaceTransform.IDENTITY

    // ------------------------------------------------------------------ committed strokes (T4b)

    /** Contract-shaped strokes (PDF user space), one per completed pen gesture. */
    private val committedStrokes = ArrayList<InkStroke>()

    val strokes: List<InkStroke> get() = committedStrokes

    /** View-space geometries of committed strokes — the data this view redraws. */
    private val committedGeometries = ArrayList<StrokeGeometry>()

    /**
     * Session-restored strokes (T13 Phase C): contract data re-injected after a cold
     * restart — drawn from the contract points through the single transform each frame
     * (no view-space geometry is cached for them; widths are per-point).
     */
    private val restoredStrokes = ArrayList<InkStroke>()

    /** Re-injects contract-shaped strokes after a session restore (clears previous). */
    fun restoreStrokes(strokes: List<InkStroke>) {
        restoredStrokes.clear()
        restoredStrokes.addAll(strokes)
        invalidate()
    }

    /** Fired on the UI thread when a stroke is committed in contract shape (user space). */
    var onStrokeCommitted: ((InkStroke) -> Unit)? = null

    // ------------------------------------------------------------------ active stroke hot path (T4b)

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

    private val inkPaint = Paint().apply {
        style = Paint.Style.FILL
        isAntiAlias = true
    }

    /** Reused path buffer; only ever touched inside [onDraw] (single-threaded UI). */
    private val path = Path()

    // ------------------------------------------------------------------ public API (T3R)

    /**
     * Attaches a document: tiles come from [source], raw geometry from [mediaBoxes]
     * (one MediaBox per page, PDF user space) and the visual mapping from
     * [pageGeometries]. The two-argument compatibility form builds identity geometry —
     * used by the fake/unit callers. Production (AppGraph) always passes the full
     * geometry extracted by PdfBoxDocument.
     */
    fun attach(
        source: TileSource,
        mediaBoxes: List<PdfRect>,
        pageGeometries: List<PageGeometry>? = null,
    ) {
        require(mediaBoxes.size == source.pageCount) {
            "geometry (${mediaBoxes.size}) and source (${source.pageCount}) disagree on page count"
        }
        require(pageGeometries == null || pageGeometries.size == source.pageCount) {
            "pageGeometries (${pageGeometries?.size}) and source (${source.pageCount}) disagree"
        }
        tileSource?.let { cancelPendingRequests(it) } // FR-15 fix 5: supersede leftovers
        documentGeneration++
        viewportSnapshot = null
        visibleTiles.clear()
        retryCounts.clear()
        fallbackAttempted.clear()
        tileSource = source
        pageLayout = PageLayout(mediaBoxes, pageGeometries = pageGeometries)
        transform = SurfaceTransform(pageLayout!!)
        initialized = false
        restoredStrokes.clear()
        tileCache.clear()
        pending.clear()
        pageStarted = BooleanArray(mediaBoxes.size) // C1: a new document starts on its placeholder
        lastReportedPage = -1
        if (width > 0 && height > 0) initialize() else invalidate()
    }

    /**
     * Detaches the current document (activity finishing): releases source, geometry
     * and every cached/committed artefact — the view returns to its empty state.
     * T13 wiring addition (the app graph owns the single close path).
     */
    fun detach() {
        cancelSettledWatchdog()
        tileSource?.let { cancelPendingRequests(it) } // FR-15 fix 5: supersede in-flight work
        endZoomGestureSignal()
        documentGeneration++
        viewportSnapshot = null
        visibleTiles.clear()
        retryCounts.clear()
        fallbackAttempted.clear()
        tileSource = null
        pageLayout = null
        transform = null
        initialized = false
        tileCache.clear()
        pending.clear()
        pageStarted = BooleanArray(0)
        lastReportedPage = -1
        committedStrokes.clear()
        committedGeometries.clear()
        restoredStrokes.clear()
        resetActiveStroke()
        deactivatePen()
        invalidate()
    }

    override fun onDetachedFromWindow() {
        cancelSettledWatchdog()
        tileSource?.let { cancelPendingRequests(it) } // FR-15 fix 5
        endZoomGestureSignal()
        documentGeneration++
        viewportSnapshot = null
        pending.clear()
        visibleTiles.clear()
        retryCounts.clear()
        fallbackAttempted.clear()
        super.onDetachedFromWindow()
    }

    /** Current readout page (0-based): centre rule + short-page aligned-stop hold. */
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

    /** The window: a witness override, else the theme-aware provider (S04), else the [SurfaceColors.window] token. */
    private fun resolveBackgroundColor(): Int =
        backgroundColourOverride ?: backgroundColourOverrideProvider?.invoke() ?: colors.window

    /**
     * C1 AC-8: re-resolve EVERY surface paint from the live theme. Runs at construction, on
     * every (re)attach to a window and on every configuration change. The surface is
     * process-scoped (the graph singleton) and outlives its activity: after a system
     * day↔night toggle the activity is recreated and the SAME view is attached into the new
     * window — the new window's first traversal carries no configuration DIFF, so
     * [onConfigurationChanged] alone never fires for it and the paints kept the old theme
     * (the board's F4: dark chrome over light page tokens). The resource table itself was
     * never stale: re-reading it at attach is the fix. Debug builds log the resolution
     * (fixed codes + colour ints only).
     */
    private fun resolveColors() {
        colors = colorResolver(context)
        backgroundPaint.color = resolveBackgroundColor()
        pageBorderPaint.color = colors.outline
        pageShadowPaint.color = colors.shadow
        skeletonPaint.color = colors.skeletonBar
        AppLog.d(TAG) {
            "surface_theme_resolved night=${(context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES} " +
                "inset=${colors.outlineInset} window=#${Integer.toHexString(colors.window)} " +
                "placeholder=#${Integer.toHexString(colors.pagePlaceholder)} paper=#${Integer.toHexString(colors.pagePaper)} " +
                "tilePending=#${Integer.toHexString(colors.tilePlaceholder)} placeholderTile=#${Integer.toHexString(colors.placeholderTile)} " +
                "outline=#${Integer.toHexString(colors.outline)} " +
                "shadow=#${Integer.toHexString(colors.shadow)} attached=${isAttachedToWindow}"
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        // C1 AC-8: a (re)attach into a new window is exactly the moment a recreated activity
        // hands this process-scoped view its new theme — resolve BEFORE the first draw.
        resolveColors()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        resolveColors()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), backgroundPaint)
        // DR-10 (D-R1, client device report): everything drawn below is CLIPPED to
        // this view's bounds. The Compose `AndroidView` holder does not clip its
        // child view, and the page stack legitimately contains content ABOVE the
        // viewport top (negative canvas y once the user scrolls past page 1), so
        // without this clip a page straddling the viewport top painted out of the
        // page window over the page band, top bar and status bar — the "page stack
        // covers the top chrome from page 2" defect (reproduced on the T14 evidence
        // frame reports/t14/raw/A02_fling_p2.png). The clip is view-local: pan/zoom,
        // tiles and ink inside the viewport are unaffected.
        val clipSave = canvas.saveCount
        canvas.save()
        canvas.clipRect(0f, 0f, width.toFloat(), height.toFloat())
        val t = transform
        if (t != null) {
            // OW-9: the single matrix, derived from SurfaceTransform — no other path converts.
            docToScreen.setScale(t.scale, t.scale)
            docToScreen.postTranslate(-t.scrollX * t.scale, -t.scrollY * t.scale)
            val saved = canvas.saveCount
            canvas.save()
            canvas.concat(docToScreen)
            // FR-16 (DESIGN_FR16 §4.2): page separation = a 2 dp drop shadow under every
            // visible page + a 1 dp outline — drawn through the SAME single matrix, so the
            // strokes are expressed in doc units (dp × density / scale).
            val density = resources.displayMetrics.density
            pageBorderPaint.strokeWidth = density / t.scale
            drawPageShadows(canvas, t, density)
            drawPages(canvas, t)
            drawPeepDim(canvas, t, density)
            canvas.restoreToCount(saved)
            if (colors.outlineInset) {
                // C1 AC-5 (night): the 1 dp outline as a full ring INSIDE each page rect, in
                // view pixels, over the page stack AND the peep dim (the peeking page keeps its
                // undimmed top outline).
                drawPageOutlineRings(canvas, t, density)
            }
        }
        // Ink layer (T4b) on top, always in view space — geometries are captured in
        // view space and never re-transformed; commit is the only conversion (OW-9).
        for (geometry in committedGeometries) {
            drawGeometry(canvas, geometry)
        }
        // Session-restored strokes (Phase C): drawn from contract data through the
        // single transform — the one conversion path for restored ink.
        val restoreTransform = transform
        if (restoredStrokes.isNotEmpty() && restoreTransform != null) {
            for (stroke in restoredStrokes) {
                for (i in 0 until stroke.points.size - 1) {
                    val a = stroke.points[i]
                    val b = stroke.points[i + 1]
                    val (ax, ay) = restoreTransform.userToScreen(
                        stroke.page,
                        de.ii.pdfsigner.core.PdfPoint(a.x, a.y),
                    )
                    val (bx, by) = restoreTransform.userToScreen(
                        stroke.page,
                        de.ii.pdfsigner.core.PdfPoint(b.x, b.y),
                    )
                    drawRestoredSegment(canvas, ax, ay, bx, by, (a.width + b.width) / 2f * restoreTransform.scale, stroke.colorArgb)
                }
            }
        }
        activeGeometry?.let { drawGeometry(canvas, it) }
        // DR-10: restore the bounds clip (everything above was drawn inside it).
        canvas.restoreToCount(clipSave)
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
            // C1 AC-2 / AC-4: before the page's first tile the rect is the placeholder (dark
            // #2B2930 + skeleton bars in night, the historical white sheet in light); once
            // started it is white paper, whole, while the remaining tiles stream.
            val started = page < pageStarted.size && pageStarted[page]
            pagePaint.color = if (started) colors.pagePaper else colors.pagePlaceholder
            canvas.drawRect(dr.left, dr.top, dr.right, dr.bottom, pagePaint)
            if (!started && colors.skeletonBars) drawPlaceholderSkeleton(canvas, dr)
            placeholderPaint.color = if (started) colors.tilePlaceholder else colors.placeholderTile
            val paintPendingTiles = placeholderPaint.color ushr 24 != 0
            val visualBox = layout.visualBoxes[page]
            // Visible part of the page, in normalized y-up visual space, for the tile
            // grid — the ONE shared helper (request and draw can never diverge again).
            val visualVis = visibleUserRect(t, page)
            for ((request, userRect) in TileGrid.visibleTiles(page, visualBox, visualVis, zoom)) {
                val cached = tileCache.get(request)
                val dst = docRectOf(page, layout, userRect)
                if (cached == null) {
                    if (paintPendingTiles) {
                        canvas.drawRect(dst.left, dst.top, dst.right, dst.bottom, placeholderPaint)
                    }
                } else {
                    snapTileAbutmentsToDevicePixels(dst, userRect, visualBox, t)
                    canvas.drawBitmap(cached.bitmap, null, dst, tilePaint)
                }
            }
            if (!colors.outlineInset) {
                // Light (AC-7): the historical 1 dp stroke centred on the page edge.
                canvas.drawRect(dr.left, dr.top, dr.right, dr.bottom, pageBorderPaint)
            }
        }
    }

    /**
     * C1 AC-5 (night, [SurfaceColors.outlineInset]): the page outline as a crisp 1 dp
     * (`page_outline`, 3 px at the client density) ring INSIDE the page rect on all four
     * edges, drawn in VIEW pixels: the page's screen rect is snapped outwards to whole
     * pixels and stroked by half the 1 dp width, so every edge is exactly 1 dp of the token
     * colour — no fractional-coverage blend at either edge (the centred doc-unit hairline
     * measured 1–2 blended px on device) and no drift with the zoom (1 dp stays 1 dp). Runs
     * after the page stack and the peep dim, so a page peeking into the bottom band keeps
     * its undimmed top outline while its paper below reads at the peep alpha (AC-6).
     */
    private fun drawPageOutlineRings(canvas: Canvas, t: SurfaceTransform, density: Float) {
        val stroke = density // 1 dp in view px
        val half = stroke / 2f
        val savedStyle = pageBorderPaint.style
        val savedWidth = pageBorderPaint.strokeWidth
        pageBorderPaint.style = Paint.Style.STROKE
        pageBorderPaint.strokeWidth = stroke
        val layout = t.layout
        for (page in 0 until layout.pageCount) {
            val dr = layout.docRect(page)
            val top = (dr.top - t.scrollY) * t.scale
            if (top > height) continue
            val bottom = (dr.bottom - t.scrollY) * t.scale
            if (bottom < 0f) continue
            val left = (dr.left - t.scrollX) * t.scale
            val right = (dr.right - t.scrollX) * t.scale
            outlineRing.set(
                floor(left) + half, floor(top) + half,
                ceil(right) - half, ceil(bottom) - half,
            )
            canvas.drawRect(outlineRing, pageBorderPaint)
        }
        pageBorderPaint.style = savedStyle
        pageBorderPaint.strokeWidth = savedWidth
    }

    /**
     * C1 AC-2: the masters' placeholder skeleton bars (`S02_fullwidth_dark.svg` l.25 ff.) on a
     * page rect before its first tile — 8 dp high, rx 4, inset 24 dp, at the master's page-
     * relative rows (page top 88 on the 412 dp master frame). Expressed in doc units relative
     * to the page rect (the page scaled to the master's 412 dp width), so the bars zoom and
     * pan with the page; rows that would leave a shorter page are dropped. The field and
     * checkbox of the master are sample FORM CONTENT, not placeholder bars, and are not drawn.
     */
    private fun drawPlaceholderSkeleton(canvas: Canvas, dr: DocRect) {
        val k = dr.w / SKELETON_PAGE_WIDTH_DP // doc units per master dp
        val inset = SKELETON_INSET_DP * k
        val barHeight = SKELETON_BAR_HEIGHT_DP * k
        val radius = SKELETON_BAR_RADIUS_DP * k
        var i = 0
        while (i < SKELETON_ROWS.size) {
            val top = dr.top + (SKELETON_ROWS[i] - SKELETON_PAGE_TOP_DP) * k
            if (top + barHeight > dr.bottom) break
            val x = dr.left + inset
            skeletonRect.set(x, top, x + SKELETON_ROWS[i + 1] * k, top + barHeight)
            canvas.drawRoundRect(skeletonRect, radius, radius, skeletonPaint)
            i += 2
        }
    }

    /**
     * FR-16: the masters' 2 dp drop shadow under every visible page (DESIGN_FR16 §4.2:
     * `<rect x='0' y='90' width='412' height='582' fill='#000000' opacity='0.18'>`, dark 0.45) —
     * the page rect offset 2 dp down, in doc units so it tracks the zoom. Drawn BEFORE the
     * pages so only the strip below each page edge shows (the next page's gap, 16 pt).
     */
    private fun drawPageShadows(canvas: Canvas, t: SurfaceTransform, density: Float) {
        val layout = t.layout
        val offset = 2f * density / t.scale
        val visTop = t.scrollY
        val visBottom = visTop + t.visibleDocH
        for (page in 0 until layout.pageCount) {
            val dr = layout.docRect(page)
            if (dr.bottom + offset < visTop || dr.top > visBottom) continue
            canvas.drawRect(dr.left, dr.top + offset, dr.right, dr.bottom + offset, pageShadowPaint)
        }
    }

    /**
     * FR-16 next-page peep, the paint pass (see [peepPaint]): the bottom [FullWidthDimensions.PeekHeight]
     * of the viewport (38 dp on the master frame, y 678–716) is dimmed towards the `surface`
     * background ONLY where a page AFTER the current one shows in it — "current" is the page
     * the readout reports ([SurfaceTransform.currentPage]: the centre page, or a short page
     * held at its aligned stop),
     * so the peep appears exactly while "Page N" is announced and page N + 1 peeks in. So: at a
     * page-aligned stop the following page's top strip reads at 40 %; the page being read is
     * never dimmed however far it is scrolled (once the centre enters page N + 1, that page is
     * current and nothing is dimmed); the background in the band is already `surface` (a no-op
     * blend); the last page has no peep. Portrait only — the landscape window keeps its
     * accepted rendering (G8). Doc units throughout: the band is converted through the one
     * transform (`docY = scrollY + y / scale`).
     */
    private fun drawPeepDim(canvas: Canvas, t: SurfaceTransform, density: Float) {
        if (resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) return
        val layout = t.layout
        val current = t.currentPage()
        val bandTopDoc = t.scrollY + (height - FullWidthDimensions.PeekHeight.value * density) / t.scale
        val bandBottomDoc = t.scrollY + t.visibleDocH
        peepPaint.color = (backgroundPaint.color and 0x00FFFFFF) or
            (((1f - FullWidthDimensions.PeekAlpha) * 255f).roundToInt() shl 24)
        // The light 1 dp outline is centred on the page edge: its outer half belongs to the strip too.
        // Night (AC-5): the outline is an inset ring INSIDE the page rect, so the strip starts
        // AT the page edge — the window rows above a peeking page stay pure `surface` (AC-1:
        // a fractional-edge dim over the window reads #141118 / #131218 in the CPU witness).
        val halfOutline = if (colors.outlineInset) 0f else pageBorderPaint.strokeWidth / 2f
        for (page in current + 1 until layout.pageCount) {
            val dr = layout.docRect(page)
            if (dr.top - halfOutline > bandBottomDoc) break
            val top = max(dr.top - halfOutline, bandTopDoc)
            val bottom = min(dr.bottom, bandBottomDoc)
            if (top >= bottom) continue
            canvas.drawRect(dr.left, top, dr.right, bottom, peepPaint)
        }
    }

    /**
     * D1 / OWED-FR15-SEAM: abutting tile destinations must share a WHOLE device-pixel
     * edge. A fractional destination edge makes Skia give each of the two opaque tile
     * draws only partial coverage of the boundary pixel, leaving a one-pixel bright
     * compositing impulse (measured on emulator-5560 at fit-width: rows 781/1298/828,
     * columns 517/1034/531; reports/close_d1/D1_CLASSIFICATION.md). The impulse is
     * independent of bitmap filtering and of the renderer: solid-colour tiles show it
     * too, and it disappears when the shared edge is snapped.
     *
     * Only edges that actually abut another tile are snapped. MediaBox-boundary edges
     * stay on the page rect, so page content keeps its exact relationship to the page
     * sheet/outline (which are drawn with the same fractional geometry). The snap is
     * done in DEVICE space — including the scroll translation — because snapping the
     * doc-space coordinate alone leaves the device edge fractional as soon as the
     * scroll offset has a fractional pixel phase.
     *
     * Both tiles of an abutment compute the same doc-space edge and therefore the
     * same snapped device coordinate: no gap, no overlap, no duplicated content.
     */
    private fun snapTileAbutmentsToDevicePixels(
        dst: RectF,
        userRect: PdfRect,
        visualBox: PdfRect,
        t: SurfaceTransform,
    ) {
        val scale = t.scale
        val scrollPxX = t.scrollX * scale
        val scrollPxY = t.scrollY * scale
        if (userRect.left > visualBox.left) {
            dst.left = snapEdgeToDevicePixel(dst.left, scale, scrollPxX)
        }
        if (userRect.right < visualBox.right) {
            dst.right = snapEdgeToDevicePixel(dst.right, scale, scrollPxX)
        }
        if (userRect.top < visualBox.top) {
            dst.top = snapEdgeToDevicePixel(dst.top, scale, scrollPxY)
        }
        if (userRect.bottom > visualBox.bottom) {
            dst.bottom = snapEdgeToDevicePixel(dst.bottom, scale, scrollPxY)
        }
    }

    /** Doc-space edge → nearest whole view-pixel edge (view space, y-down, px). */
    private fun snapEdgeToDevicePixel(docEdge: Float, scale: Float, scrollPx: Float): Float =
        ((docEdge * scale - scrollPx).roundToInt() + scrollPx) / scale

    /** Visual y-up rect → doc-space destination rect for the scaled tile draw (FR-15 witness-B seam). */
    internal fun docRectOf(page: Int, layout: PageLayout, r: PdfRect): RectF {
        val dr = layout.docRect(page)
        val vb = layout.visualBoxes[page]
        val left = r.left - vb.left + dr.x
        val top = vb.top - r.top + dr.y
        val right = r.right - vb.left + dr.x
        val bottom = vb.top - r.bottom + dr.y
        return RectF(left, top, right, bottom)
    }

    // ------------------------------------------------------------------ touch: the pen/pan seam

    /**
     * The pen/pan seam (T4b-MERGE): [penActive] selects the input regime —
     * ink (T4b) or pan/zoom/fling (T3R). The regimes share no state; the flag is
     * the seam where T13 wires the pen-sheet toggle.
     */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (penActive) return handleInkTouch(event)
        touchRouter?.let { router ->
            if (router(event)) return true
        }
        return handleSurfaceTouch(event)
    }

    // ------------------------------------------------------------------ touch: surface regime (T3R)

    @Suppress("ReturnCount")
    /**
     * RV-R2 P2 (surface half): the gesture router hands MID-STREAM events to the
     * surface (DR-3: no-placement pinches; post-pinch remainders) — streams whose
     * ACTION_DOWN was claimed elsewhere never anchor the pan. A scroll computed from
     * the pre-stream anchor would jump-pan the document, so pan/fling require a
     * DOWN-anchored stream. Normal Browse streams always begin with ACTION_DOWN
     * (no router) — unchanged behaviour; the FreeText fall-through hands the DOWN
     * through too (verified: FreeTextDragInput returns false from DOWN when not on
     * the frame).
     */
    private var streamAnchored = false

    private fun handleSurfaceTouch(event: MotionEvent): Boolean {
        if (transform == null || !initialized) return false
        if (event.actionMasked == MotionEvent.ACTION_DOWN) streamAnchored = true
        scaleDetector.onTouchEvent(event)
        gestureDetector.onTouchEvent(event)
        // Clear AFTER the detector dispatch: onFling fires from the UP processing —
        // the stream is still anchored while its own UP is being consumed.
        if (event.actionMasked == MotionEvent.ACTION_UP ||
            event.actionMasked == MotionEvent.ACTION_CANCEL
        ) {
            streamAnchored = false
            // FR-16 C3: the stream settled — the chrome may return (200 ms + fade in the chrome).
            endZoomGestureSignal()
            // Pan/zoom finished: re-request at the settled state (cheap, cache-backed).
            requestVisibleTiles()
            recheckSettledTiles()
        }
        return true
    }

    // ------------------------------------------------------------------ FR-16 zoom API (UX_FR16 §2)

    /** FR-16: the current zoom as a percentage of fit-width (100 = fit-width). */
    val zoomPercent: Int get() = transform?.zoomPercent ?: 100

    /**
     * FR-16 (Z5 — the dock slider, the accessible alternative to pinch): sets the zoom to
     * [percent] of fit-width inside the band (floor fit-width, ceiling 400 % —
     * [SurfaceTransform.clampToZoomBand]; the slider's own range is 100–400), keeping the
     * viewport centre fixed.
     */
    fun setZoomPercent(percent: Int) {
        val t = transform ?: return
        t.zoomAt(width / 2f, height / 2f, t.clampToZoomBand(t.fitScale * percent / 100f))
        afterScrollChanged()
    }

    /**
     * FR-16 (Z3): the double-tap toggle at screen ([sx], [sy]) — back to fit-width when zoomed
     * in, otherwise 200 % of fit-width — centred on the tap point (the point stays fixed).
     * Returns whether the zoom changed.
     */
    fun toggleZoomAt(sx: Float, sy: Float): Boolean {
        val t = transform ?: return false
        val target = if (t.zoomPercent > 100) {
            t.fitScale
        } else {
            // 200 % of fit-width sits inside the band (ceiling 400 %); the clamp keeps it so even
            // where the absolute envelope lowers the ceiling.
            t.clampToZoomBand(t.fitScale * SurfaceTransform.DOUBLE_TAP_PERCENT / 100f)
        }
        if (target == t.scale) return false
        t.zoomAt(sx, sy, target)
        afterScrollChanged()
        return true
    }

    /** Pan in screen pixels and refresh tiles and overlay observers. */
    fun panSurfaceBy(dx: Float, dy: Float) {
        transform?.panBy(dx, dy)
        afterScrollChanged()
    }

    private inner class SurfaceGestureListener : GestureDetector.SimpleOnGestureListener() {
        override fun onDown(e: MotionEvent): Boolean = true

        /** T13 wiring: single taps route through the hook (field/freetext/signature). */
        override fun onSingleTapUp(e: MotionEvent): Boolean {
            val hook = onSingleTap ?: return false
            val t = transform ?: return false
            val hit = t.screenToUser(e.x, e.y) ?: return false
            return hook(hit)
        }

        /** FR-16 (UX_FR16 Z3): double-tap → the zoom toggle hook (Browse only; never over widgets). */
        override fun onDoubleTap(e: MotionEvent): Boolean {
            val hook = onDoubleTap ?: return false
            val t = transform ?: return false
            val hit = t.screenToUser(e.x, e.y) ?: return false
            return hook(hit)
        }

        override fun onScroll(e1: MotionEvent?, e2: MotionEvent, dx: Float, dy: Float): Boolean {
            // RV-R2 P2: mid-stream handoffs (DR-3 arbitration) carry no DOWN anchor —
            // a scroll here would pan from a stale pre-stream position.
            if (!streamAnchored) return false
            // GestureDetector reports the CONTENT distance (negated finger delta):
            // a finger moving up 25px yields dy = +25 and must move the viewport DOWN
            // the document (scrollY += 25/scale).
            transform?.panBy(-dx, -dy)
            afterScrollChanged()
            return true
        }

        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vX: Float, vY: Float): Boolean {
            if (!streamAnchored) return false // RV-R2 P2: no DOWN anchor — no fling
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
        /** FR-16 C2: a two-pointer gesture hides the chrome only once it has run > 100 ms. */
        override fun onScaleBegin(detector: ScaleGestureDetector): Boolean {
            mainHandler.removeCallbacks(zoomGestureHide)
            mainHandler.postDelayed(zoomGestureHide, CHROME_HIDE_GESTURE_MS)
            return true
        }

        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val t = transform ?: return false
            // FR-16 Z2: the pinch lives in the fit-relative band — floor fit-width (a pinch-out
            // below it is refused: the page never renders narrower than the window), ceiling 400 %
            // of fit-width. `t.scale` stays inside the band; TileGrid.snapZoom keeps mapping it
            // to tile densities (the tile pipeline is untouched).
            t.zoomAt(detector.focusX, detector.focusY, t.clampToZoomBand(t.scale * detector.scaleFactor))
            afterScrollChanged()
            return true
        }
    }

    override fun computeScroll() {
        if (stepAnimation()) postInvalidateOnAnimation() else recheckSettledTiles()
    }

    // ------------------------------------------------------------------ touch: ink regime (T4b)

    private fun handleInkTouch(event: MotionEvent): Boolean {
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
                if (activePointerId >= 0) {
                    activePointerId = -1
                    // OW-28: drop the in-flight stroke AND its pixels — invalidate the
                    // region it occupied so no ghost ink survives the cancel.
                    val region = activeGeometry
                    resetActiveStroke()
                    invalidateStrokeRegion(region, null)
                }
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

    /**
     * Finish the gesture: commit contract-shaped data and keep the geometry for redraw.
     *
     * OW-9 (T4b-MERGE): with a document attached, the conversion goes through the
     * surface's ONE transform — [SurfaceTransform.screenToUserOnPage] (view px →
     * document space → PDF user space, y-up) — and [inkTransform] is not consulted.
     * The stroke commits onto ONE page (the page under its first point, falling back
     * to the viewport-center page), so a gesture that crossed an inter-page gap still
     * yields a single coherent contract stroke. With NO document attached, the
     * externally pinnable [inkTransform] is the only mapping object (test seam).
     */
    private fun commitStroke() {
        val t0 = System.nanoTime()
        val centre = StrokeBuilder.centreline(activeSamples, inkParams)
        if (centre.isEmpty()) {
            resetActiveStroke()
            lastStrokeInput = makeInputStats(t0)
            return
        }
        val surfaceTransform = transform
        val stroke: InkStroke = if (surfaceTransform != null) {
            // THE single conversion (OW-9): the surface transform resolves the page
            // and maps every point + width into PDF user space.
            val page = surfaceTransform.screenToUser(centre[0].x, centre[0].y)?.page
                ?: surfaceTransform.currentPage()
            val points = ArrayList<ContractStrokePoint>(centre.size)
            for (p in centre) {
                val user = surfaceTransform.screenToUserOnPage(page, p.x, p.y)
                points.add(
                    ContractStrokePoint(
                        x = user.x,
                        y = user.y,
                        width = surfaceTransform.viewLengthToUser(p.width),
                    ),
                )
            }
            InkStroke(
                page = page,
                points = points,
                colorArgb = penColorArgb,
                baseWidth = surfaceTransform.viewLengthToUser(penBaseWidthPx),
            )
        } else {
            // Detached-surface seam: inkTransform is the one mapping object here.
            val inkT = inkTransform
            val points = ArrayList<ContractStrokePoint>(centre.size)
            for (p in centre) {
                points.add(
                    ContractStrokePoint(
                        x = inkT.viewToUserX(p.x),
                        y = inkT.viewToUserY(p.y),
                        width = inkT.lengthToUser(p.width),
                    ),
                )
            }
            InkStroke(
                page = currentPage,
                points = points,
                colorArgb = penColorArgb,
                baseWidth = inkT.lengthToUser(penBaseWidthPx),
            )
        }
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
        // DR-6 (D-R1, client device report): the velocity curve's half-speed must sit
        // in the PHYSICAL finger-signing band, density-normalised. The ink module's
        // default (900 px/s) corresponds to only ~4.7 cm/s at density 3.0 — real
        // signature strokes (8–25 cm/s) all landed far above it, so every stroke
        // rendered near the thin end and the width looked speed-independent.
        // 630 dp/s ≈ 10 cm/s (mid-band: slow deliberate strokes ≈ 300 dp/s → wide,
        // fast flicks ≈ 2500 dp/s → thin). The S03 preview wedge uses the SAME curve
        // at preview scale (AppGraph.penPreviewInkParameters, FR-6).
        halfWidthSpeed = 630f * resources.displayMetrics.density,
        // FR-6 (planner exec-89d4eda1, client 2026-12-01): the EXPRESSIVE velocity
        // curve — thin fast flicks down to 0.22x, slow deliberate strokes up to
        // 1.90x, the speed->width contrast sharpened by the 1.5 exponent and the
        // EMA opened to 0.50 (faster width response). Spread ≈2.97x at 3 vs 25 cm/s
        // (was ≈1.85x). The ink module carries the new min/max/smoothing defaults;
        // the exponent default stays 1.0, so the app pins the full curve explicitly.
        // FR-6 curve from the ONE shared source (RV pass-1 P2: no duplicated
        // literals — the preview factory reads the same object).
        minWidthRatio = Fr6ExpressiveCurve.minWidthRatio,
        maxWidthRatio = Fr6ExpressiveCurve.maxWidthRatio,
        contrastExponent = Fr6ExpressiveCurve.contrastExponent,
        speedSmoothing = Fr6ExpressiveCurve.speedSmoothing,
    )

    private val restoredPaint = Paint().apply {
        style = Paint.Style.STROKE
        isAntiAlias = true
        strokeCap = Paint.Cap.ROUND
    }

    /** One restored-ink segment: a round-capped line at the per-segment width (Phase C). */
    private fun drawRestoredSegment(canvas: Canvas, ax: Float, ay: Float, bx: Float, by: Float, widthPx: Float, color: Int) {
        if (widthPx <= 0f) return
        restoredPaint.color = color
        restoredPaint.strokeWidth = widthPx
        canvas.drawLine(ax, ay, bx, by, restoredPaint)
    }

    /** View-space ink draw (T4b): polygon fill; no transform is ever applied here. */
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

    // ------------------------------------------------------------------ tiles + pages (T3R)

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
    private fun requestVisibleTiles(recheck: Boolean = false) {
        val t = transform ?: return
        val source = tileSource ?: return
        val snapshot = listOf(t.scrollX, t.scrollY, t.scale, t.visibleDocW, t.visibleDocH)
        if (snapshot != viewportSnapshot) {
            viewportSnapshot = snapshot
            documentGeneration++
            // FR-15 fix 5 (H-B): supersede the in-flight batch — TileSource.cancel had
            // NO caller before, so every pinch event re-enqueued the full visible set
            // onto the serial render thread with no cancellation (unbounded backlog).
            cancelPendingRequests(source)
            pending.clear()
            retryCounts.clear()
            fallbackAttempted.clear()
            settledRecheckDone = false
            healRounds = 0
        }
        visibleTiles.clear()
        val layout = t.layout
        val zoom = TileGrid.snapZoom(t.scale)
        val visLeft = t.scrollX
        val visTop = t.scrollY
        val visRight = visLeft + t.visibleDocW
        val visBottom = visTop + t.visibleDocH
        for (page in 0 until layout.pageCount) {
            val dr = layout.docRect(page)
            if (dr.bottom < visTop || dr.top > visBottom) continue
            val visualBox = layout.visualBoxes[page]
            val visualVis = visibleUserRect(t, page)
            for ((request, _) in TileGrid.visibleTiles(page, visualBox, visualVis, zoom)) {
                visibleTiles.add(request)
                if (tileCache.get(request) != null ||
                    (!recheck && (retryCounts[request] ?: 0) >= MAX_TILE_RETRIES) ||
                    !pending.add(request)
                ) continue
                requestTile(source, request, documentGeneration)
            }
        }
    }

    /**
     * The intersection of the viewport with page [page], in NORMALIZED Y-UP VISUAL space
     * (the TileGrid/renderer space) — ONE shared helper for the REQUEST and the DRAW path
     * so the two can never diverge again. The name is retained for compatibility with
     * existing witnesses; the returned rect is visual, not raw user space.
     *
     * FR-15 post-merge fix 1 (ruling exec-b2c3c456, root cause of the E2E pre-merge
     * RED): the pre-existing computation in BOTH call sites used
     * `vTop = dr.bottom - visBottom` — misusing a visual BOTTOM as a
     * top-relative offset. For any page only PARTIALLY visible (scrolled/pinched) the
     * requested and drawn tiles covered the WRONG visual band: the audit showed
     * `cachedVisible == visible` with valid bitmaps while the screen showed the wrong
     * region (placeholder/white). Correct: doc-space distances from the page's
     * TOP-LEFT (`visTop - dr.top` / `visBottom - dr.top`), clamped into the page, then
     * the y-flip (`visualBox.top - v`). Witness A pins this against the visual box.
     */
    internal fun visibleUserRect(t: SurfaceTransform, page: Int): PdfRect {
        val layout = t.layout
        val dr = layout.docRect(page)
        val visualBox = layout.visualBoxes[page]
        val visLeft = t.scrollX
        val visTop = t.scrollY
        val visRight = visLeft + t.visibleDocW
        val visBottom = visTop + t.visibleDocH
        val vLeft = (visLeft - dr.left).coerceIn(0f, dr.w)
        val vRight = (visRight - dr.left).coerceIn(0f, dr.w)
        val vTop = (visTop - dr.top).coerceIn(0f, dr.h)
        val vBottom = (visBottom - dr.top).coerceIn(0f, dr.h)
        return PdfRect(
            left = visualBox.left + vLeft,
            bottom = visualBox.top - vBottom,
            top = visualBox.top - vTop,
            right = visualBox.left + vRight,
        )
    }

    /** FR-15 fix 5: supersede every in-flight request of [source] (bounded backlog). */
    private fun cancelPendingRequests(source: TileSource) {
        pending.forEach { source.cancel(it) }
    }

    private fun requestTile(source: TileSource, request: TileRequest, generation: Int) {
        source.requestTile(request) { tile ->
            mainHandler.post { deliver(request, tile, generation) }
        }
    }

    /** UI-thread tile delivery: contract tile → drawable Bitmap, into the bounded LRU. */
    private fun deliver(request: TileRequest, tile: de.ii.pdfsigner.core.RenderedTile?, generation: Int) {
        // FR-15 fix 5 (H-B): ANY delivery counts as pipeline progress. The stamp
        // previously sat behind the generation guard, so superseded-generation
        // deliveries never stamped and the round-3 stuck-heal misread a healthy but
        // backlogged batch as stuck — clearing `pending` and amplifying the backlog.
        lastDeliveryAt = SystemClock.uptimeMillis()
        if (generation != documentGeneration) return
        pending.remove(request)
        val stale = request.zoom != transform?.let { TileGrid.snapZoom(it.scale) }
        if (tile != null && !stale) {
            val bitmap = Bitmap.createBitmap(tile.widthPx, tile.heightPx, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(tile.argb, 0, tile.widthPx, 0, 0, tile.widthPx, tile.heightPx)
            tileCache.put(CachedTile(request, bitmap))
            if (request.page < pageStarted.size) pageStarted[request.page] = true // C1 AC-4
            retryCounts.remove(request)
        } else if (tile == null && !stale && request in visibleTiles) {
            // FR12_DIAG: a settled viewport otherwise never requests a failed tile again.
            val count = retryCounts[request] ?: 0
            val t = transform
            val source = tileSource
            if (t != null && source != null && count < MAX_TILE_RETRIES &&
                request.zoom >= TileGrid.ZOOM_LADDER.last() && fallbackAttempted.add(request)
            ) {
                // FR-15 fix 3 (comparison report §4.3, simplified) + post-merge fix 2
                // (ruling exec-b2c3c456, P1): one-step density fallback 8→4 on a failed
                // top-ladder delivery. The fallback request is the density-4 cell that
                // COVERS the ORIGINAL 128-pt rect — the original rect's grid indices
                // are 128-pt indices and reusing them in the 256-pt density-4 grid
                // renders the WRONG cell. The delivered covering cell is cropped to
                // the original rect before caching under the REQUESTED key (the draw
                // path upscales ≤2x). One step, then stop: no 8→4→2→1 chain, no
                // same-zoom retry loop.
                val originalRect = TileGrid.userRect(request, t.layout.visualBoxes[request.page])
                val fallbackRequest = coveringFallbackRequest(request.page, originalRect)
                if (pending.add(fallbackRequest)) {
                    source.requestTile(fallbackRequest) { fallbackTile ->
                        mainHandler.post {
                            deliverFallback(
                                request, fallbackRequest, originalRect, fallbackTile, generation,
                            )
                        }
                    }
                }
            } else if (count < MAX_TILE_RETRIES && t != null && source != null &&
                pending.add(request)
            ) {
                retryCounts[request] = count + 1
                scheduleTileRetry(request, generation, t, source, count)
            }
        }
        recheckSettledTiles()
        invalidate()
    }

    /** FR-15 post-merge fix 2: the density-4 (256-pt) cell that COVERS [originalRect]. */
    internal fun coveringFallbackRequest(page: Int, originalRect: PdfRect): TileRequest {
        val vb = transform?.layout?.visualBoxes?.get(page) ?: visualBoxes[page]
        // P3-d (delta review): the grid geometry comes from TileGrid (the single
        // geometry owner), not a hard-coded 256 — identical today (tilePt(4) = 256),
        // but it cannot drift if the ladder's dense threshold ever moves.
        val tilePt = TileGrid.tilePt(FALLBACK_TILE_ZOOM)
        val tileX = ((originalRect.left - vb.left) / tilePt).toInt().coerceAtLeast(0)
        val tileY = ((vb.top - originalRect.top) / tilePt).toInt().coerceAtLeast(0)
        return TileRequest(page, tileX, tileY, FALLBACK_TILE_ZOOM)
    }

    /**
     * FR-15 fix 3 + post-merge fix 2: delivery of the one-step density-4 fallback for
     * [original] (a failed top-ladder request). The delivered tile covers the 256-pt
     * cell AROUND the original 128-pt [originalRect]; the sub-bitmap that corresponds
     * to the ORIGINAL rect is cropped out (the request-based-contract equivalent of
     * rendering the original rect explicitly, as fix 2 does inside the provider) and
     * cached under the REQUESTED (density-8) key — drawn upscaled by the draw path. A
     * null fallback drops to the standard bounded retry of the original request.
     */
    private fun deliverFallback(
        original: TileRequest,
        fallbackRequest: TileRequest,
        originalRect: PdfRect,
        tile: de.ii.pdfsigner.core.RenderedTile?,
        generation: Int,
    ) {
        lastDeliveryAt = SystemClock.uptimeMillis() // FR-15 fix 5: any delivery is progress
        if (generation != documentGeneration) return
        pending.remove(fallbackRequest)
        val stale = original.zoom != transform?.let { TileGrid.snapZoom(it.scale) }
        if (tile != null && !stale) {
            // Cache under the REQUESTED key: rendered density recorded in the FR15TileRender
            // line (provider) — the bitmap itself is the density-4 result for the original rect.
            val bitmap = Bitmap.createBitmap(tile.widthPx, tile.heightPx, Bitmap.Config.ARGB_8888)
            bitmap.setPixels(tile.argb, 0, tile.widthPx, 0, 0, tile.widthPx, tile.heightPx)
            tileCache.put(CachedTile(original, cropToOriginalRect(bitmap, fallbackRequest, originalRect)))
            if (original.page < pageStarted.size) pageStarted[original.page] = true // C1 AC-4
            retryCounts.remove(original)
        } else if (tile == null && !stale && original in visibleTiles) {
            val count = retryCounts[original] ?: 0
            val t = transform
            val source = tileSource
            if (count < MAX_TILE_RETRIES && t != null && source != null && pending.add(original)) {
                retryCounts[original] = count + 1
                scheduleTileRetry(original, generation, t, source, count)
            }
        }
        recheckSettledTiles()
        invalidate()
    }

    /**
     * FR-15 post-merge fix 2: crop [bitmap] (which covers the 256-pt cell of
     * [fallbackRequest]) down to the ORIGINAL 128-pt [originalRect] — so the pixels
     * cached under the requested key are exactly the original rect rendered at
     * density 4. Fraction math in normalized visual space (y-up) mapped onto the
     * bitmap (y-down); coordinates clamped defensively against float drift.
     */
    internal fun cropToOriginalRect(
        bitmap: Bitmap,
        fallbackRequest: TileRequest,
        originalRect: PdfRect,
    ): Bitmap {
        val vb = visualBoxes[fallbackRequest.page]
        val cell = TileGrid.userRect(fallbackRequest, vb)
        val fx0 = ((originalRect.left - cell.left) / cell.width).coerceIn(0f, 1f)
        val fx1 = ((originalRect.right - cell.left) / cell.width).coerceIn(0f, 1f)
        val fy0 = ((cell.top - originalRect.top) / cell.height).coerceIn(0f, 1f)
        val fy1 = ((cell.top - originalRect.bottom) / cell.height).coerceIn(0f, 1f)
        val srcX = (fx0 * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
        val srcY = (fy0 * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
        val srcW = ((fx1 - fx0) * bitmap.width).toInt().coerceIn(1, bitmap.width - srcX)
        val srcH = ((fy1 - fy0) * bitmap.height).toInt().coerceIn(1, bitmap.height - srcY)
        if (srcX == 0 && srcY == 0 && srcW == bitmap.width && srcH == bitmap.height) return bitmap
        return Bitmap.createBitmap(bitmap, srcX, srcY, srcW, srcH)
    }

    /**
     * FR12/FR-15 shared: the bounded backoff re-request of a failed tile, dropped
     * silently if the viewport moved on while the delay elapsed.
     */
    private fun scheduleTileRetry(
        request: TileRequest,
        generation: Int,
        t: SurfaceTransform,
        source: TileSource,
        /** The retry attempt this delay is for (pre-increment — the backoff base). */
        attempt: Int,
    ) {
        val x = t.scrollX
        val y = t.scrollY
        val scale = t.scale
        mainHandler.postDelayed({
            if (generation == documentGeneration) {
                val current = transform
                if (current === t && current.scrollX == x && current.scrollY == y &&
                    current.scale == scale && request in visibleTiles && tileSource === source
                ) {
                    requestTile(source, request, generation)
                } else {
                    pending.remove(request)
                }
            }
        }, TILE_RETRY_DELAY_MS * (1L shl attempt))
    }

    private fun recheckSettledTiles() {
        if (streamAnchored || !scroller.isFinished || pending.isNotEmpty()) return
        // FR-15 diagnostics: the viewport just settled (no gesture, no animation, no tile
        // in flight) — emit the audit snapshot BEFORE the one-shot latch so both the
        // still-missing and the all-served settle states are visible in the log (T8).
        emitTileAudit()
        if (settledRecheckDone) return
        if (visibleTiles.none { tileCache.get(it) == null }) return
        settledRecheckDone = true
        requestVisibleTiles(recheck = true)
    }

    /** Called after any scroll/zoom change: refresh tiles + page observation. */
    private fun afterScrollChanged() {
        requestVisibleTiles()
        scheduleSettledWatchdog()
        val t = transform ?: return
        val page = t.currentPage()
        if (page != lastReportedPage) {
            lastReportedPage = page
            onPageChanged?.invoke(page, t.layout.pageCount)
        }
        onScrollChanged?.invoke()
        invalidate()
    }

    companion object {
        private const val TAG = "DocumentSurface"

        /** C1 AC-2: the masters' skeleton rows — (master y dp, width dp) pairs, `S02_fullwidth_dark.svg` l.25 ff. */
        private val SKELETON_ROWS = floatArrayOf(
            117f, 354f, 136f, 315f, 156f, 334f, // l.25–27
            470f, 354f, 486f, 315f, 502f, 334f, // l.33–35
            580f, 354f, 596f, 280f, 612f, 320f, // l.36–38
        )
        private const val SKELETON_BAR_HEIGHT_DP = 8f
        private const val SKELETON_BAR_RADIUS_DP = 4f
        private const val SKELETON_INSET_DP = 24f
        private const val SKELETON_PAGE_TOP_DP = 88f
        private const val SKELETON_PAGE_WIDTH_DP = 412f

        private const val MAX_TILE_RETRIES = 6

    /** FR-12 round 3: delivery-independent self-heal cadence for a settled viewport. */
    private const val SETTLED_WATCHDOG_MS = 400L

    /** FR-12 round 3: a batch with no delivery for this long counts as stuck. */
    private const val STUCK_PENDING_MS = 1300L

    /** FR-12 round 3: bounded self-heal rounds per viewport generation (no request storm). */
    private const val MAX_HEAL_ROUNDS = 5

        /** FR-15 fix 3: the one-step density-fallback request zoom (ladder step below 8). */
        private const val FALLBACK_TILE_ZOOM = 4f
        private const val TILE_RETRY_DELAY_MS = 150L
        private const val PAGE_JUMP_MS = 250
        private const val MILLIS_TO_NANOS = 1_000_000L

        /** FR-16 (UX_FR16 C2): a two-pointer gesture hides the chrome only after this long. */
        private const val CHROME_HIDE_GESTURE_MS = 100L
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

/** FR-6: the ONE source of the expressive velocity curve's shape (RV pass-1 P2, exec-14b75132) — both the pen ([DocumentSurface.penInkParameters]) and the S03 preview ([AppGraph.penPreviewInkParameters]) read it; only the coordinate space differs (px×density vs dp). */
object Fr6ExpressiveCurve {
    const val minWidthRatio = 0.22f
    const val maxWidthRatio = 1.90f
    const val contrastExponent = 1.5f
    const val speedSmoothing = 0.50f
    const val halfWidthSpeedDpPerSec = 630f
}
