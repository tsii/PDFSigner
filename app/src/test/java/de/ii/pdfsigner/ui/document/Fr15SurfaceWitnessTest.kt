package de.ii.pdfsigner.ui.document

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import de.ii.pdfsigner.BuildConfig
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.ui.document.fake.CountingFakeTileSource
import de.ii.pdfsigner.ui.document.surface.TileGrid
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLog

/**
 * FR-15 surface witnesses (reports/FR15_DIAG_COMPARISON.md §5) on [DocumentSurface] +
 * deterministic tile sources: the `FR15TileAudit` line contract (T8), eviction
 * recovery at the client defect band (T2, fix 4), the one-step density fallback
 * (T5, fix 3), pinch-storm backpressure (T6, fix 5) and the null-exhausted heal gap
 * (T7, fix 6). Every one of these is expected RED on the pre-fix base (verified in
 * the pre-fix worktree run, reports/FR15_FIX.md) except where noted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Fr15SurfaceWitnessTest {

    /** Synchronous deterministic source: content per request, null on demand, silence on demand. */
    private class RecordingSource(
        override val pageCount: Int = 1,
        /** Request keys that are answered with null instead of content. */
        val failKeys: MutableSet<TileRequest> = java.util.concurrent.ConcurrentHashMap.newKeySet(),
        /** T7: serve content only from this per-key request ordinal on (before: null). */
        var serveFromCount: Int = 1,
        /** P2-b: optional per-request content generator (crop-geometry witness); the
         *  default uniform 0xFF404040 tile cannot distinguish a mis-cropped fallback. */
        val content: ((TileRequest) -> RenderedTile?)? = null,
    ) : TileSource {
        val counts = java.util.concurrent.ConcurrentHashMap<TileRequest, Int>()
        val cancelCalls = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()
        /** Keys that are never answered (model a discarded/stuck batch). */
        val silentKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()
        /** Outstanding (requested, not yet answered) requests. */
        val inFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()

        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
            counts.merge(request, 1, Int::plus)
            if (request in silentKeys) {
                inFlight.add(request)
                return
            }
            inFlight.add(request)
            try {
                val ordinal = counts[request] ?: 1
                onReady(
                    if (request in failKeys || ordinal < serveFromCount) null
                    else content?.invoke(request)
                        ?: RenderedTile(request, 4, 4, IntArray(16) { 0xFF404040.toInt() }),
                )
            } finally {
                inFlight.remove(request)
            }
        }

        override fun cancel(request: TileRequest) {
            cancelCalls.add(request)
            inFlight.remove(request)
        }
    }

    @Before
    fun resetLog() {
        ShadowLog.reset()
    }

    private fun auditLines(): List<String> =
        ShadowLog.getLogs().filter { it.tag == "FR15TileAudit" }.map { it.msg }

    /**
     * SF-06 invariant: AppLog is a release no-op, so release builds must emit zero
     * FR15TileAudit lines; the release branch of every log assertion proves silence.
     */
    private fun assertNoAuditLines() {
        assertTrue("release must not log FR15TileAudit lines", auditLines().isEmpty())
    }

    /** Integer field of an FR15TileAudit line, e.g. `auditValue(line, "pending=") == 0`. */
    private fun auditValue(line: String, field: String): Int =
        line.substringAfter(field, "").substringBefore(' ').substringBefore(",").trim().toIntOrNull() ?: -1

    private fun looper() = shadowOf(Looper.getMainLooper())

    private fun surface(source: TileSource, mediaBoxes: List<PdfRect>): DocumentSurface {
        val surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(source, mediaBoxes)
        return surface
    }

    /** Lays the surface out at [w]×[h] px (the E2E plan's viewport geometries). */
    private fun layout(surface: DocumentSurface, w: Int, h: Int): DocumentSurface {
        val size = View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY)
        val sizeH = View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)
        surface.measure(size, sizeH)
        surface.layout(0, 0, w, h)
        looper().idle()
        return surface
    }

    // ------------------------------------------------------------------ T8: audit line contract

    @Test
    fun `T8 settled viewport emits the FR15TileAudit line with the agreed fields`() {
        if (!BuildConfig.DEBUG) {
            assertNoAuditLines()
            return
        }
        // One page 500×400pt, viewport 200×200px → fit-width scale clamps to minScale 0.5
        // → 4 visible 256-pt tiles at zoom 1; tile (0,0) is never answered → the
        // viewport never fully settles and the watchdog ticks must emit audit
        // snapshots (E2E Phase R/V read exactly these lines).
        val source = RecordingSource()
        source.silentKeys.add(TileRequest(0, 0, 0, 1f))
        val box = PdfRect(0f, 0f, 400f, 500f)
        layout(surface(source, listOf(box)), 200, 200)
        looper().idleFor(3, TimeUnit.SECONDS)
        val lines = auditLines()
        assertTrue("audit lines must be emitted for a viewport with a missing tile", lines.isNotEmpty())
        // The last snapshot is the settled one (pending = 1 stuck request).
        val line = lines.last()
        assertTrue("line <$line> must carry the agreed fields", listOf(
            "gen=", "zoom=1.0", "scale=", "visible=4", "cachedVisible=3",
            "pending=1", "healRounds=", "cacheBytes=",
        ).all { line.contains(it) })
    }

    @Test
    fun `T8 a fully served settle emits an audit line with pending=0`() {
        if (!BuildConfig.DEBUG) {
            assertNoAuditLines()
            return
        }
        val source = RecordingSource()
        val box = PdfRect(0f, 0f, 400f, 500f)
        layout(surface(source, listOf(box)), 200, 200)
        looper().idleFor(1, TimeUnit.SECONDS)
        val lines = auditLines()
        assertTrue("healthy settle must be audited too", lines.isNotEmpty())
        assertTrue(
            "the settled line must show all visible tiles cached and nothing pending",
            lines.any { it.contains("visible=4") && it.contains("cachedVisible=4") && it.contains("pending=0") },
        )
    }

    // ------------------------------------------------------------------ T5: one-step density fallback

    @Test
    fun `T5 a failing density-8 tile is re-requested once at density 4 and drawn upscaled`() {
        // 100pt page in an 800px viewport → fit-width scale 8 → snapped zoom 8 with NO
        // pinch needed. The source fails the single zoom-8 request and serves zoom 4.
        // NOTE (delta review P3-c): this page is single-cell in BOTH grids, so this test
        // can detect a MISSING fallback but NOT a wrong fallback RECT — the fix2
        // multi-cell test above (and the P2b crop witnesses) own that.
        val source = RecordingSource()
        source.failKeys.add(TileRequest(0, 0, 0, 8f))
        val box = PdfRect(0f, 0f, 100f, 100f)
        val surface = layout(surface(source, listOf(box)), 800, 800)
        looper().idleFor(3, TimeUnit.SECONDS)

        val zoom8 = source.counts[TileRequest(0, 0, 0, 8f)] ?: 0
        val zoom4 = source.counts[TileRequest(0, 0, 0, 4f)] ?: 0
        assertEquals("the failed zoom-8 tile must be requested exactly once (no same-zoom loop)", 1, zoom8)
        assertEquals("the one-step fallback must request density 4 exactly once", 1, zoom4)
        assertEquals("the fallback delivery must be cached under the requested key", 1, surface.cachedTileCount)

        // The cached fallback tile is DRAWN (upscaled) — the page centre must show the
        // served content, not the 0xFFE8E8E8 placeholder.
        val bitmap = android.graphics.Bitmap.createBitmap(800, 800, android.graphics.Bitmap.Config.ARGB_8888)
        surface.draw(android.graphics.Canvas(bitmap))
        assertEquals(0xFF404040.toInt(), bitmap.getPixel(400, 400))
    }

    @Test
    fun `T5 a fallback that fails too keeps the bounded zoom-8 retry budget and stops`() {
        val source = RecordingSource()
        source.failKeys.add(TileRequest(0, 0, 0, 8f))
        source.failKeys.add(TileRequest(0, 0, 0, 4f))
        val box = PdfRect(0f, 0f, 100f, 100f)
        layout(surface(source, listOf(box)), 800, 800)
        looper().idleFor(15, TimeUnit.SECONDS)
        val zoom8 = source.counts[TileRequest(0, 0, 0, 8f)] ?: 0
        val zoom4 = source.counts[TileRequest(0, 0, 0, 4f)] ?: 0
        assertTrue("zoom-8 requests must stay bounded (initial + retries + heals), saw $zoom8", zoom8 in 1..18)
        assertEquals("the fallback is tried exactly once per generation", 1, zoom4)
        // Bounded means BOUNDED: another long silence adds nothing.
        val settled = zoom8 + zoom4
        looper().idleFor(10, TimeUnit.SECONDS)
        assertEquals(
            "no request storm after the budget is exhausted",
            settled,
            source.counts.values.sum(),
        )
    }

    /**
     * T6 storm source: ASYNC (holds every delivery until released) and records the
     * backpressure contract — outstanding (in-flight, not cancelled) requests and
     * cancel calls. A request for a key that is still outstanding WITHOUT a cancel is
     * a duplicate in-flight (the pre-fix surface produced these on every generation
     * bump: pending.clear() without cancel, then re-request).
     */
    private class StormSource : TileSource {
        override val pageCount = 1
        val counts = java.util.concurrent.ConcurrentHashMap<TileRequest, Int>()
        val cancelCalls = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()
        val outstanding = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()
        val held = ArrayList<Pair<TileRequest, (RenderedTile?) -> Unit>>()
        var violations = 0
        val violationKeys = java.util.concurrent.ConcurrentHashMap.newKeySet<TileRequest>()

        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
            counts.merge(request, 1, Int::plus)
            if (!outstanding.add(request)) {
                violations++
                violationKeys.add(request)
            }
            synchronized(held) { held.add(request to onReady) }
        }

        override fun cancel(request: TileRequest) {
            cancelCalls.add(request)
            outstanding.remove(request)
        }

        fun releaseAll() {
            val snapshot = synchronized(held) { held.toList() }
            synchronized(held) { held.clear() }
            outstanding.clear()
            snapshot.forEach { (req, cb) -> cb(RenderedTile(req, 4, 4, IntArray(16) { 0xFF404040.toInt() })) }
        }
    }

    /** The minimum span the REAL ScaleGestureDetector needs (Fr78910HarnessTest pattern). */
    private val minScalingSpan: Float
        get() = 4f * ViewConfiguration.get(RuntimeEnvironment.getApplication()).scaledMinimumScalingSpan

    /** A continuous two-finger pinch of [steps] onScale events at the surface centre. */
    private fun pinchStorm(surface: DocumentSurface, steps: Int, spanFactor: Float) {
        val fx = surface.width / 2f
        val fy = surface.height / 2f
        val span0 = minScalingSpan
        val span1 = span0 * spanFactor
        val t0 = SystemClock.uptimeMillis()
        var t = t0
        fun coords(span: Float): Array<MotionEvent.PointerCoords> = arrayOf(
            MotionEvent.PointerCoords().apply { x = fx - span / 2f; y = fy; pressure = 1f; size = 1f },
            MotionEvent.PointerCoords().apply { x = fx + span / 2f; y = fy; pressure = 1f; size = 1f },
        )
        val props = arrayOf(
            MotionEvent.PointerProperties().apply { id = 0; toolType = MotionEvent.TOOL_TYPE_FINGER },
            MotionEvent.PointerProperties().apply { id = 1; toolType = MotionEvent.TOOL_TYPE_FINGER },
        )
        fun move(ev: MotionEvent): Boolean = surface.dispatchTouchEvent(ev)
        move(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fx - span0 / 2f, fy, 0))
        move(
            MotionEvent.obtain(
                t0, t, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2, props, coords(span0), 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
            ),
        )
        for (i in 1..steps) {
            SystemClock.sleep(16)
            t = SystemClock.uptimeMillis()
            val span = span0 + (span1 - span0) * i / steps
            move(
                MotionEvent.obtain(
                    t0, t, MotionEvent.ACTION_MOVE,
                    2, props, coords(span), 0, 0, 1f, 1f, 0, 0,
                    android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
                ),
            )
        }
        move(
            MotionEvent.obtain(
                t0, t, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2, props, coords(span1), 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
            ),
        )
        move(MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, fx + span1 / 2f, fy, 0))
        looper().idle()
    }

    @Test
    fun `fix2 fallback renders the ORIGINAL rect - covering density-4 cell, not index reuse`() {
        // Post-merge fix 2 (ruling exec-b2c3c456, P1): the fix-3 fallback used to reuse
        // the 128-pt tileX/tileY indices in the 256-pt density-4 grid — a different
        // (or degenerate) cell. Page 500×120 pt in a 2400×800 px viewport → fit scale
        // 4.8 → density 8: the visible cells are cols 0..3 of the 128-pt grid. The
        // failed cell (0,3,0,8f) covers user x ∈ [384,500] — its density-4 fallback
        // must be the COVERING cell (0,1,0,4f) ([256,500]), never index-reused
        // (0,3,0,4f) (whose rect [768,1024]∩page is empty).
        val source = RecordingSource()
        source.failKeys.add(TileRequest(0, 3, 0, 8f))
        val box = PdfRect(0f, 0f, 120f, 500f)
        val surface = layout(surface(source, listOf(box)), 2400, 800)
        looper().idleFor(2, TimeUnit.SECONDS)

        assertEquals("the covering density-4 cell must be requested exactly once", 1, source.counts[TileRequest(0, 1, 0, 4f)] ?: 0)
        assertTrue(
            "index reuse (0,3,0,4f) must never be requested (saw ${source.counts.keys})",
            source.counts[TileRequest(0, 3, 0, 4f)] == null,
        )
        // The cropped fallback is cached under the requested key and DRAWN: the
        // failed cell's screen band (user x ∈ [384,500] → screen [1843,2400)) shows
        // the served content, not the placeholder.
        val bitmap = android.graphics.Bitmap.createBitmap(2400, 800, android.graphics.Bitmap.Config.ARGB_8888)
        surface.draw(android.graphics.Canvas(bitmap))
        assertEquals(0xFF404040.toInt(), bitmap.getPixel(2200, 400))
    }

    // ----------------------- P2-b (delta review): crop-geometry witness for the fallback

    /**
     * P2-b pattern: a 64-pt user-space grid whose cell indices are position-encoded
     * into RGB — any ≥64-pt flip/shift/mis-crop of a tile changes the sampled colour,
     * so the fallback crop's source-rect mapping is directly assertable (the uniform
     * 0xFF404040 fake cannot distinguish a wrong crop).
     */
    private fun patternColour(ux: Float, uy: Float): Int =
        0xFF000000.toInt() or
            ((20 + ((ux / 64f).toInt() % 8) * 28) shl 16) or
            ((20 + ((uy / 64f).toInt() % 8) * 28) shl 8) or
            90

    /**
     * Paints [request]'s tile with [patternColour] using the production orientation
     * convention (bitmap row 0 = the tile's user-space TOP, exactly as FakeTileSource
     * renders) — NOT the code under test, which is the crop in DocumentSurface.
     */
    private fun patternTile(mb: PdfRect, request: TileRequest): RenderedTile {
        val rect = TileGrid.userRect(request, mb)
        val (w, h) = TileGrid.tilePx(rect, request.zoom)
        val argb = IntArray(w * h)
        for (y in 0 until h) {
            val uy = rect.top - (y + 0.5f) * (rect.height / h)
            for (x in 0 until w) {
                val ux = rect.left + (x + 0.5f) * (rect.width / w)
                argb[y * w + x] = patternColour(ux, uy)
            }
        }
        return RenderedTile(request, w, h, argb)
    }

    @Test
    fun `P2b cropToOriginalRect crops the covering bitmap to the ORIGINAL rect - src rect and orientation`() {
        // Delta-review P2-b: ~25 lines of new y-flip/fraction math in the recovery path
        // had no witness (the uniform fake satisfies any pixel assertion). Page 600×500
        // pt; the failed 128-pt cell (0,3,1,8f) covers user x∈[384,512], y∈[244,372] — an
        // ODD column AND ODD row, so the covering 256-pt cell (0,1,0,4f) (x∈[256,512],
        // y∈[244,500]) must be cropped by half in BOTH axes: the crop is the covering
        // bitmap's bottom-right 512×512 of 1024². A y-flip grabs the top half, an
        // x-shift the left half — the position-encoded pattern makes each wrong.
        val mb = PdfRect(0f, 0f, 500f, 600f)
        val fallback = TileRequest(0, 1, 0, 4f)
        val originalRect = TileGrid.userRect(TileRequest(0, 3, 1, 8f), mb)
        assertEquals("failed cell must be the full 128-pt cell x∈[384,512] y∈[244,372]", PdfRect(384f, 244f, 372f, 512f), originalRect)
        val tile = patternTile(mb, fallback)
        assertEquals("covering cell is a full 256-pt cell at density 4 → 1024² px", 1024, tile.widthPx)
        assertEquals(1024, tile.heightPx)
        val bitmap = android.graphics.Bitmap.createBitmap(tile.widthPx, tile.heightPx, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.setPixels(tile.argb, 0, tile.widthPx, 0, 0, tile.widthPx, tile.heightPx)
        val surface = surface(RecordingSource(), listOf(mb))
        val cropped = surface.cropToOriginalRect(bitmap, fallback, originalRect)
        assertEquals("the crop must be the ORIGINAL 128-pt rect at density 4 (512² px)", 512, cropped.width)
        assertEquals(512, cropped.height)
        // Orientation: cropped row 0 = the original rect's user-space TOP (uy→372),
        // column 0 = its LEFT (ux→384). Sample the centres of the original rect's four
        // 64-pt sub-cells — a flipped or shifted source rect maps them elsewhere.
        for ((px, py) in listOf(128 to 128, 384 to 128, 128 to 384, 384 to 384)) {
            val ux = originalRect.left + (px + 0.5f) * originalRect.width / cropped.width
            val uy = originalRect.top - (py + 0.5f) * originalRect.height / cropped.height
            assertEquals(
                "cropped pixel ($px,$py) must map to user point ($ux,$uy) of the ORIGINAL rect",
                patternColour(ux, uy),
                cropped.getPixel(px, py),
            )
        }
    }

    @Test
    fun `P2b fallback delivery draws the ORIGINAL rect's content - covering cell requested, orientation on screen`() {
        // End-to-end P2-b: the same geometry through the REAL fallback path — a failed
        // density-8 tile triggers the one-step fallback, and the drawn pixels inside
        // the failed cell's screen band must carry the ORIGINAL rect's pattern colours
        // (a flipped/shifted crop would paint the covering cell's wrong region there).
        val mb = PdfRect(0f, 0f, 500f, 600f)
        val source = RecordingSource(content = { patternTile(mb, it) })
        source.failKeys.add(TileRequest(0, 3, 1, 8f))
        val surface = layout(surface(source, listOf(mb)), 2600, 1000)
        looper().idleFor(2, TimeUnit.SECONDS)

        assertEquals("the covering 256-pt cell must be requested exactly once", 1, source.counts[TileRequest(0, 1, 0, 4f)] ?: 0)
        assertTrue(
            "index reuse (0,3,1,4f) must never be requested (saw ${source.counts.keys})",
            source.counts[TileRequest(0, 3, 1, 4f)] == null,
        )

        val bitmap = android.graphics.Bitmap.createBitmap(2600, 1000, android.graphics.Bitmap.Config.ARGB_8888)
        surface.draw(android.graphics.Canvas(bitmap))
        val t = surface.surfaceTransform!!
        // Centres of the failed cell's four 64-pt sub-cells (user x 384-512, y 244-372),
        // mapped to screen through the page layout — the same independent oracle the
        // ruling witnesses use.
        for ((ux, uy) in listOf(416f to 276f, 480f to 276f, 416f to 340f, 480f to 340f)) {
            val (docX, docY) = t.layout.userToDoc(0, PdfPoint(ux, uy))
            val sx = ((docX - t.scrollX) * t.scale).toInt()
            val sy = ((docY - t.scrollY) * t.scale).toInt()
            assertEquals(
                "screen pixel ($sx,$sy) of the failed cell must show the ORIGINAL rect's " +
                    "pattern colour for user point ($ux,$uy) — a flipped/shifted crop paints " +
                    "a different region of the covering cell",
                patternColour(ux, uy),
                bitmap.getPixel(sx, sy),
            )
        }
    }

    // ------------------------------------------------------------------ T2: eviction recovery (fix 4)

    @Test
    fun `T2 pinch into the defect band - every visible tile cached at quiescence`() {
        // The client's defect scenario, deterministic in-emulator (comparison §5):
        // viewport 1236×2748 over the fw4 A4 page (611.98×791.97 pt), fit scale 2.02,
        // ONE calm pinch to ~4.25 px/pt → density 8. Pre-fix (256-pt cells, 64 MiB) the
        // visible set there demands ~100 MiB (2 full columns × 3 full rows of 16 MiB
        // tiles + partials — a tile costs its full page-clipped size even when only a
        // sliver is visible) — eviction is an invariant, a visible tile is ALWAYS
        // missing at quiescence (0xFFE8E8E8 placeholder). Post-fix (128-pt cells,
        // 128 MiB) the same viewport demands ~64-78 MiB — the whole set fits.
        val source = CountingFakeTileSource(de.ii.pdfsigner.ui.document.fake.FakeTileSource(pageCount = 1))
        val box = PdfRect(0f, 0f, 791.97f, 611.98f)
        val surface = layout(surface(source, listOf(box)), 1236, 2748)
        looper().idle()
        pinchStorm(surface, steps = 40, spanFactor = 2.6f) // fit 2.02 → ~4.6-5 → density 8

        // The fake renders on a REAL thread (idleFor advances only the shadow
        // clock) whose fix-5 cancellation is a flag: superseded, cancelled-but-
        // queued jobs keep being drained for seconds after the storm (~480
        // requests / ~462 cancels; >5 s at host load 15-18). The old "cached
        // count unchanged for 5 s" heuristic fired DURING that drain. Duty ledger
        // FR1516-T2-FOLLOWUP: wait for TRUE quiescence instead, bounded 15 s —
        // every poll requires ALL of
        //   1. ≥1 delivery of EVERY currently visible tile (no stability
        //      countdown before the visible set was served once),
        //   2. the render queue fully drained (no queued/cancelled/in-flight
        //      job left; delivery is the last action of each executor task),
        //   3. the surface's last audit snapshot showing pending=0 AND
        //      cachedVisible == visible,
        // held for a 1.5 s window; the placeholder scan below then runs exactly
        // as before. RED-on-pre-fix power is unchanged: in the pre-fix geometry
        // the visible set exceeds the cache cap (an eviction invariant), so a
        // placeholder pixel exists at ANY instant — real quiescence cannot
        // satisfy the scan, the wait merely runs to its bound (witnesses A/B
        // already pin the geometry independently).
        val transform = surface.surfaceTransform!!
        val zoom = TileGrid.snapZoom(transform.scale)
        val visibleKeys = TileGrid.visibleTiles(
            0, transform.layout.mediaBoxes[0], surface.visibleUserRect(transform, 0), zoom,
        ).map { it.first }.toSet()
        assertTrue("the final geometry must enumerate visible tiles", visibleKeys.isNotEmpty())

        // Only snapshots emitted after the storm count: mid-storm generations
        // also settle for an instant, but the final generation's settled line
        // (distinct gen) can only be emitted after the last queued delivery,
        // which is strictly post-storm.
        val auditBaseline = auditLines().size
        var quiescentMs = 0
        var waited = 0
        while (waited < 15_000 && quiescentMs < 1_500) {
            Thread.sleep(100)
            looper().idle()
            val drained = source.inFlightOrQueued == 0 && source.deliveredCount.get() > 0
            val visibleServedOnce = visibleKeys.all(source::deliveredOnce)
            val lines = auditLines()
            val last = lines.lastOrNull() ?: ""
            val auditSettled = lines.size > auditBaseline &&
                auditValue(last, "pending=") == 0 &&
                auditValue(last, "cachedVisible=") == auditValue(last, "visible=")
            quiescentMs = if (drained && visibleServedOnce && auditSettled) quiescentMs + 100 else 0
            waited += 100
        }
        looper().idleFor(2, TimeUnit.SECONDS)

        // Draw the settled surface: NO placeholder pixel may remain anywhere.
        val bitmap = android.graphics.Bitmap.createBitmap(1236, 2748, android.graphics.Bitmap.Config.ARGB_8888)
        surface.draw(android.graphics.Canvas(bitmap))
        var placeholders = 0
        for (y in 0 until 2748 step 2) {
            for (x in 0 until 1236 step 2) {
                if (bitmap.getPixel(x, y) == 0xFFE8E8E8.toInt()) placeholders++
            }
        }
        assertEquals(
            "the visible set must be fully served at quiescence (eviction invariant closed) " +
                "cached=${surface.cachedTileCount} waited=$waited " +
                "queueNotDrained=${source.inFlightOrQueued} " +
                "visibleServed=${visibleKeys.count(source::deliveredOnce)}/${visibleKeys.size} " +
                "lastAudit=${auditLines().lastOrNull()}",
            0,
            placeholders,
        )
        // And the served content is real (fake-provider pixels, not blank paper).
        assertTrue(bitmap.getPixel(618, 1374) != 0xFFFFFFFF.toInt())
    }

    // ------------------------------------------------------------------ T6: pinch-storm backpressure

    @Test
    fun `T6 a pinch storm never duplicates in-flight requests and cancels superseded work`() {
        // Viewport 1236×2748 over a 247.2×549.6 pt page → fit scale 5 → density 8.
        val source = StormSource()
        val box = PdfRect(0f, 0f, 549.6f, 247.2f)
        val surface = layout(surface(source, listOf(box)), 1236, 2748)
        looper().idle()

        // ~120 onScale events: every one changes the scale → a generation bump → the
        // superseded batch must be cancelled and the new one requested without EVER
        // holding two uncancelled in-flight requests for the same key.
        pinchStorm(surface, steps = 120, spanFactor = 2f)

        assertEquals(
            "no uncancelled duplicate in-flight request per key (pre-fix: pending.clear() " +
                "without cancel, then re-request) keys=${source.violationKeys}",
            0,
            source.violations,
        )
        assertTrue(
            "supersede must call TileSource.cancel (pre-fix: cancel had NO caller)",
            source.cancelCalls.isNotEmpty(),
        )

        // Settled batch: release the held deliveries — the CURRENT generation's tiles
        // are cached, the audit line shows the visible set fully served, and the storm
        // did not leave a request storm behind.
        source.releaseAll()
        looper().idleFor(2, TimeUnit.SECONDS)
        if (BuildConfig.DEBUG) {
            assertTrue(
                "settled audit line must show the visible set fully served",
                auditLines().any { it.contains("pending=0") },
            )
        } else {
            assertNoAuditLines()
        }
        val settledRequests = source.counts.values.sum()
        looper().idleFor(3, TimeUnit.SECONDS)
        assertEquals(
            "no request growth at quiescence (cache-backed)",
            settledRequests,
            source.counts.values.sum(),
        )
    }

    // ------------------------------------------------------------------ T7: null-exhausted heal gap

    @Test
    fun `T7 a null-exhausted visible tile is healed by the watchdog - bounded, then quiet`() {
        // DSPRO H1 (comparison §2.5): a tile that nulls out its retry budget has an
        // EMPTY `pending` (null deliveries remove it), is skipped by the normal request
        // path (retryCounts >= MAX), and the settled recheck is a one-shot latch — the
        // pre-fix watchdog required `pending` non-empty, so it could NEVER fire again
        // and the tile stayed a placeholder until an external gesture.
        //
        // Model: 100pt page in a 200px viewport → fit scale 2 → zoom 2 (no fallback
        // interference), one visible tile; the source serves content only from request
        // #10 — beyond the pre-fix pipeline's permanent silence (~8 requests: initial +
        // bounded retries + one stuck heal + the one-shot settled recheck), inside the
        // post-fix heal rounds' reach.
        val source = RecordingSource(serveFromCount = 10)
        val box = PdfRect(0f, 0f, 100f, 100f)
        val surface = layout(surface(source, listOf(box)), 200, 200)
        looper().idleFor(30, TimeUnit.SECONDS)

        val key = TileRequest(0, 0, 0, 2f)
        val served = source.counts[key] ?: 0
        assertTrue("the exhausted tile must be served by a heal round (served at #10, saw $served)", served in 10..13)
        assertEquals("and cached", 1, surface.cachedTileCount)
        // The heal is visible in the audit lines (bounded rounds, at least the
        // post-exhaustion one — the pre-fix pipeline tops out at healRounds=1 from the
        // single mid-chain stuck heal and can never reach 2).
        if (BuildConfig.DEBUG) {
            val maxHealRounds = auditLines().map { it.substringAfter("healRounds=").substringBefore(" ").toInt() }.max()
            assertTrue("expected healRounds >= 2 in the audit lines, max=$maxHealRounds", maxHealRounds >= 2)
        } else {
            assertNoAuditLines()
        }
        // Served ⇒ quiet: no further requests after recovery.
        looper().idleFor(10, TimeUnit.SECONDS)
        assertEquals("heal stops once the tile is served", served, source.counts[key])
    }

    // -------------------------------------------- ruling exec-b2c3c456: coverage/pixel witnesses

    /**
     * The ruling's witness setup: two 600×400 pt pages in a 300×400 px viewport —
     * fit scale 0.5 (full page width), then a REAL 2× pinch (zoom 1) and a pan to a
     * NON-CENTRED, NON-ZERO scroll where pages 0 and 1 are both only partially visible
     * (the regime the pre-existing viewport bug corrupted).
     */
    private fun scrolledTwoPageSurface(): DocumentSurface {
        val source = RecordingSource(pageCount = 2)
        val box = PdfRect(0f, 0f, 400f, 600f)
        val surface = layout(surface(source, listOf(box, box)), 300, 400)
        looper().idle()
        pinchStorm(surface, steps = 10, spanFactor = 2f)
        surface.panSurfaceBy(-60f, -100f)
        looper().idle()
        return surface
    }

    @Test
    fun `witnessA visibleUserRect equals docToUser of the actual viewport bounds - scrolled pages 0 and 1`() {
        val surface = scrolledTwoPageSurface()
        val t = surface.surfaceTransform!!
        // P3-a (delta review): the defect axis is VERTICAL — require scrollY ≠ 0 so a
        // future pan drift to scrollY == 0 cannot silently blind this witness (scrollX
        // is non-zero here too, but only scrollY guards the axis under test).
        assertTrue("scroll must be non-zero on the defect's vertical axis (scrollX=${t.scrollX} scrollY=${t.scrollY})", t.scrollY != 0f)
        var checked = 0
        for (page in 0..1) {
            val dr = t.layout.docRect(page)
            val visLeft = t.scrollX
            val visTop = t.scrollY
            val visRight = visLeft + t.visibleDocW
            val visBottom = visTop + t.visibleDocH
            // The ACTUAL viewport∩page bounds, doc space.
            val x0 = maxOf(visLeft, dr.left)
            val x1 = minOf(visRight, dr.right)
            val y0 = maxOf(visTop, dr.top)
            val y1 = minOf(visBottom, dr.bottom)
            if (x1 <= x0 || y1 <= y0) continue
            checked++
            val userVis = surface.visibleUserRect(t, page)
            // Independent mapping of the actual bounds through PageLayout.docToUser.
            val tl = t.layout.docToUser(page, x0, y0)
            val br = t.layout.docToUser(page, x1, y1)
            assertEquals("page $page left", tl.x, userVis.left, 0.01f)
            assertEquals("page $page right", br.x, userVis.right, 0.01f)
            assertEquals("page $page top", tl.y, userVis.top, 0.01f)
            assertEquals("page $page bottom", br.y, userVis.bottom, 0.01f)
        }
        assertEquals("pages 0 and 1 must both be (partially) visible", 2, checked)
    }

    @Test
    fun `witnessB every sampled point of the true visible intersection is covered by a tile whose dst contains it`() {
        val surface = scrolledTwoPageSurface()
        val t = surface.surfaceTransform!!
        for (page in 0..1) {
            val dr = t.layout.docRect(page)
            val visLeft = t.scrollX
            val visTop = t.scrollY
            val visRight = visLeft + t.visibleDocW
            val visBottom = visTop + t.visibleDocH
            val x0 = maxOf(visLeft, dr.left)
            val x1 = minOf(visRight, dr.right)
            val y0 = maxOf(visTop, dr.top)
            val y1 = minOf(visBottom, dr.bottom)
            if (x1 <= x0 || y1 <= y0) continue
            val mb = t.layout.mediaBoxes[page]
            val zoom = de.ii.pdfsigner.ui.document.surface.TileGrid.snapZoom(t.scale)
            // The tiles the SURFACE enumerates (the shared visibleUserRect).
            val tiles = de.ii.pdfsigner.ui.document.surface.TileGrid.visibleTiles(
                page, mb, surface.visibleUserRect(t, page), zoom,
            )
            assertTrue("page $page must enumerate tiles", tiles.isNotEmpty())
            // Sample the TRUE visible page intersection — including the exact
            // bottom/right edges — in doc space.
            val eps = 0.05f
            for (fx in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                for (fy in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                    val dx = x0 + (x1 - x0) * fx
                    val dy = y0 + (y1 - y0) * fy
                    val u = t.layout.docToUser(page, dx, dy)
                    val owner = tiles.firstOrNull { (_, r) ->
                        u.x >= r.left - eps && u.x <= r.right + eps &&
                            u.y >= r.bottom - eps && u.y <= r.top + eps
                    }
                    assertNotNull("doc point ($dx,$dy) of page $page must belong to an enumerated tile", owner)
                    val dst = surface.docRectOf(page, t.layout, owner!!.second)
                    assertTrue(
                        "the tile's destination must contain the sampled point " +
                            "(doc $dx,$dy vs dst ${dst})",
                        dx >= dst.left - eps && dx <= dst.right + eps &&
                            dy >= dst.top - eps && dy <= dst.bottom + eps,
                    )
                }
            }
        }
    }

    @Test
    fun `witnessB pixel - a scrolled partially visible page is fully painted by served tiles`() {
        // The E2E pre-merge RED mode, pixel-level: with the pre-existing viewport bug
        // the requested/drawn band was the WRONG region — the on-screen region no tile
        // enumerated showed the white page sheet while the audit reported
        // cachedVisible == visible. Here every pixel of the visible page intersection
        // must carry the served content colour (0xFF404040), never the white sheet
        // (0xFFFFFFFF) and never the placeholder (0xFFE8E8E8).
        val surface = scrolledTwoPageSurface()
        val t = surface.surfaceTransform!!
        // Wallclock wait for the async deliveries (RecordingSource serves synchronously,
        // but the main-handler hop + settle still need the loop).
        looper().idleFor(2, TimeUnit.SECONDS)
        val bitmap = android.graphics.Bitmap.createBitmap(300, 400, android.graphics.Bitmap.Config.ARGB_8888)
        surface.draw(android.graphics.Canvas(bitmap))
        var sampled = 0
        for (page in 0..1) {
            val dr = t.layout.docRect(page)
            val visLeft = t.scrollX
            val visTop = t.scrollY
            val visRight = visLeft + t.visibleDocW
            val visBottom = visTop + t.visibleDocH
            val x0 = maxOf(visLeft, dr.left)
            val x1 = minOf(visRight, dr.right)
            val y0 = maxOf(visTop, dr.top)
            val y1 = minOf(visBottom, dr.bottom)
            if (x1 <= x0 || y1 <= y0) continue
            // Doc-space sample grid → screen pixels (step 4 px on screen).
            val sx0 = ((x0 - visLeft) * t.scale).toInt().coerceIn(0, 299)
            val sx1 = ((x1 - visLeft) * t.scale).toInt().coerceIn(0, 299)
            val sy0 = ((y0 - visTop) * t.scale).toInt().coerceIn(0, 399)
            val sy1 = ((y1 - visTop) * t.scale).toInt().coerceIn(0, 399)
            var x = sx0
            while (x <= sx1) {
                var y = sy0
                while (y <= sy1) {
                    val px = bitmap.getPixel(x, y)
                    assertTrue(
                        "screen pixel ($x,$y) of page $page must be painted by a served tile " +
                            "(saw 0x${Integer.toHexString(px)} — white sheet or placeholder)",
                        px != -0x1 && px != 0xFFE8E8E8.toInt(),
                    )
                    sampled++
                    y += 4
                }
                x += 4
            }
        }
        assertTrue("the witness must actually sample the visible pages ($sampled px)", sampled > 100)
    }
}
