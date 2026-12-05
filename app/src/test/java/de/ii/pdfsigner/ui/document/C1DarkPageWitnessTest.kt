package de.ii.pdfsigner.ui.document

import android.app.Activity
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.ui.document.surface.TileGrid
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * C1 OWED-DARK-PAGE paint witness (Robolectric native graphics): the REAL [DocumentSurface],
 * drawn into a bitmap at the emulator-5560 page window (1236 × 1812 px = 412 × 604 dp @3x —
 * the 916 dp frame minus 80 bar + 8 gap + 176 dock + 48 three-button nav bar) over six A4
 * pages, with the night token table injected through the constructor's resolver (the sandbox
 * has no resource table; [SurfaceColorsTokenTableTest] pins that table against the XML).
 *
 * Pins the board verdict's colour/geometry criteria on the pre-first-tile frame (AC-3's
 * "draw taken before tile delivery"), the started-page frame (AC-4) and the theme
 * re-resolution mechanism (AC-8). Robolectric cannot rasterize a scaled `drawBitmap`
 * (recorded in reports/T3R.md), so a delivered tile shows through the page SHEET it switches
 * on, not through its pixels — the real bitmaps are evidenced on the emulator.
 *
 * Frame of this witness (fit-width 2.0763 px/pt): page 0 rows 0–1748.1, the 16 pt gap
 * 1748.1–1781.3, page 1 from row 1781.3; the peep band is the bottom 38 dp (rows 1770–1883
 * on the 628 dp master window; here 1698–1811).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w412dp-h916dp-xxhdpi")
class C1DarkPageWitnessTest {

    private val viewportW = 1236
    private val viewportH = 1812
    private val sampleX = 618

    private val a4 = PdfRect(0f, 0f, 841.890f, 595.276f)
    private val mediaBoxes = List(6) { a4 }

    private val window = 0xFF141218.toInt()
    private val placeholder = 0xFF2B2930.toInt()
    private val paper = 0xFFFFFFFF.toInt()
    private val outline = 0xFF49454F.toInt()
    private val shadow = 0xFF0B0A0D.toInt() // black 45 % over #141218
    private val peepPaper = 0xFF727174.toInt() // white at 40 % over #141218 (AC-6)
    private val peepPlaceholder = 0xFF1D1B21.toInt() // #2B2930 at 40 % over #141218 (AC-2)
    private val lightPlaceholder = 0xFFE8E8E8.toInt()
    private val lightOutline = 0xFFCAC4D0.toInt()
    private val forbiddenInDark = setOf(0xFFFFFFFF, 0xFFE8E8E8, 0xFFFEF7FF, 0xFFCAC4D0, 0xFFD0CAD1).map { it.toInt() }
    private val marker = 0xFF123456.toInt()

    /** Never answers by itself; the test fulfils chosen requests (tiles "in flight"). */
    private class ScriptedTiles(override val pageCount: Int) : TileSource {
        val callbacks = HashMap<TileRequest, (RenderedTile?) -> Unit>()
        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) {
            callbacks[request] = onReady
        }

        override fun cancel(request: TileRequest) {
            callbacks.remove(request)
        }
    }

    private lateinit var tiles: ScriptedTiles
    private lateinit var surface: DocumentSurface
    private var table: SurfaceColors = SurfaceColors.DARK
    private var resolutions = 0

    private fun frame() { // the witness frame: the emulator-5560 page window (see the class note)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
    }

    private fun build(colors: SurfaceColors) {
        table = colors
        tiles = ScriptedTiles(mediaBoxes.size)
        surface = DocumentSurface(RuntimeEnvironment.getApplication(), colorResolver = { resolutions++; table })
        surface.attach(tiles, mediaBoxes)
        frame()
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun draw(): Bitmap {
        surface.invalidate()
        shadowOf(Looper.getMainLooper()).idle()
        // A view that was handed to a sandbox activity window (the re-attach witness) is laid
        // out by that window's traversal to the FULL 916 dp frame minus its bars (2580 px),
        // which moves the peep band out of the page window this class pins — re-apply the
        // witness frame right before the draw, so every sample below reads the declared frame.
        frame()
        val bitmap = Bitmap.createBitmap(viewportW, viewportH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(marker) // a pixel the surface never paints stays this
        surface.draw(canvas)
        return bitmap
    }

    private fun rgb(b: Bitmap, x: Int, y: Int) = b.getPixel(x, y)

    private fun assertColour(label: String, expected: Int, actual: Int, tolerance: Int = 0) {
        val ok = abs(((expected shr 16) and 0xFF) - ((actual shr 16) and 0xFF)) <= tolerance &&
            abs(((expected shr 8) and 0xFF) - ((actual shr 8) and 0xFF)) <= tolerance &&
            abs((expected and 0xFF) - (actual and 0xFF)) <= tolerance &&
            ((expected ushr 24) and 0xFF) == ((actual ushr 24) and 0xFF)
        assertTrue("$label: expected #${Integer.toHexString(expected)} ± $tolerance but was #${Integer.toHexString(actual)}", ok)
    }

    private fun allPixels(b: Bitmap): IntArray {
        val out = IntArray(b.width * b.height)
        b.getPixels(out, 0, b.width, 0, 0, b.width, b.height)
        return out
    }

    /** The page's device-space top/bottom edges (fractional) from the ONE transform. */
    private fun pageEdgePx(page: Int): Pair<Float, Float> {
        val t = surface.surfaceTransform!!
        val dr = t.layout.docRect(page)
        return ((dr.top - t.scrollY) * t.scale) to ((dr.bottom - t.scrollY) * t.scale)
    }

    /** Delivers a white tile for the top-left in-flight request of [page]; returns which. */
    private fun deliverFirstTile(page: Int): TileRequest {
        val request = tiles.callbacks.keys.filter { it.page == page }.minWithOrNull(compareBy({ it.tileY }, { it.tileX }))!!
        val userRect = TileGrid.userRect(request, mediaBoxes[page])
        val (w, h) = TileGrid.tilePx(userRect, request.zoom)
        tiles.callbacks.remove(request)!!.invoke(RenderedTile(request, w, h, IntArray(w * h) { paper }))
        shadowOf(Looper.getMainLooper()).idle()
        return request
    }

    // ---------------------------------------------------------------- AC-1 / AC-2 / AC-5 / AC-6: pre-first-tile frame

    @Test
    fun `AC-1_2_5_6 - before the first tile the night frame is placeholder pages in a #141218 window with a 1 dp inset outline`() {
        build(SurfaceColors.DARK)
        val b = draw()
        val (top0, bottom0) = pageEdgePx(0)
        val (top1, _) = pageEdgePx(1)
        assertEquals(0f, top0, 0.01f)
        assertEquals(1748f, bottom0, 0.5f) // the fixture frame: page 0 ends at row 1748.1

        // AC-2: the page rect is the masters' page colour, edge to edge (sampled clear of bars).
        for (y in listOf(3, 40, 130, 180, 300, 800, 1020, 1740)) assertColour("page 0 placeholder (618,$y)", placeholder, rgb(b, sampleX, y))
        assertColour("page 0 placeholder (200,300)", placeholder, rgb(b, 200, 300))
        assertColour("page 0 placeholder (1100,1600)", placeholder, rgb(b, 1100, 1600))

        // AC-2: skeleton bars — 8 dp high, rx 4, 24 dp inset, the master's rows (page top 88).
        val bar1 = 29 * 3 // master y 117 − page top 88 → rows 87–110
        assertColour("skeleton bar 1 (400,$bar1)", outline, rgb(b, 400, bar1 + 12))
        // Geometry, straight edges (exact): 24 px = 8 dp tall, rows 87–110, nothing above or below.
        for (y in bar1 until bar1 + 24) assertColour("bar 1 straight row $y", outline, rgb(b, 400, y))
        assertColour("above bar 1 (400,${bar1 - 1}) is page", placeholder, rgb(b, 400, bar1 - 1))
        assertColour("below bar 1 (400,${bar1 + 24}) is page", placeholder, rgb(b, 400, bar1 + 24))
        // Geometry, the rx-4 ends: the bar spans exactly x 72 (= 24 dp) … 1134 (= 378 dp): the
        // first/last column carries the token and the columns beyond carry NONE (no overshoot).
        // A pill's extreme column is a curved edge, so its coverage is the rasteriser's AA
        // (Robolectric's CPU Skia reads 0.87 / 0.90 there = a ≤ 0.15 px fringe; a bare
        // pixel-snapped drawRoundRect(72, 87, 1134, 111, 12, 12) reads the same — probe
        // reports/close_c1/impl_gates/probe2.log), hence ± 6 (0.2 px) on the fringe columns
        // and ± 0 everywhere else.
        val end = bar1 + 12
        assertColour("bar 1 left end: nothing at x=71", placeholder, rgb(b, 71, end))
        assertColour("bar 1 left end: token at x=72", outline, rgb(b, 72, end), 6)
        assertColour("bar 1 left end: full token at x=73", outline, rgb(b, 73, end))
        assertColour("bar 1 right end: token at x=1133 (24+354 dp)", outline, rgb(b, 1133, end), 6)
        assertColour("bar 1 right end: nothing at x=1134", placeholder, rgb(b, 1134, end))
        assertColour("beyond bar 1 (1150,$bar1) is page", placeholder, rgb(b, 1150, bar1 + 12))
        assertColour("between bars 1 and 2 (400,130)", placeholder, rgb(b, 400, 130))
        assertColour("skeleton bar 2 (400,155) — 315 dp wide", outline, rgb(b, 400, 155))
        assertColour("beyond bar 2 (1100,155)", placeholder, rgb(b, 1100, 155))
        assertColour("skeleton bar 3 (1000,216) — 334 dp wide", outline, rgb(b, 1000, 216))
        assertColour("beyond bar 3 (1100,216)", placeholder, rgb(b, 1100, 216))
        assertColour("last skeleton bar (500,1584) — 320 dp wide", outline, rgb(b, 500, 1584))
        assertColour("beyond last bar (1100,1584)", placeholder, rgb(b, 1100, 1584))
        // The master's signature field / checkbox are sample form content, not bars: not drawn.
        assertColour("no fake field at the master's y 352 (300,800)", placeholder, rgb(b, 300, 800))
        assertColour("no fake checkbox at the master's y 425 (150,1020)", placeholder, rgb(b, 150, 1020))

        // AC-5: a full 1 dp (= 3 px) outline INSIDE the page rect on all four edges.
        for (y in 0..2) assertColour("top outline row $y", outline, rgb(b, sampleX, y))
        assertColour("inside the top outline (row 3)", placeholder, rgb(b, sampleX, 3))
        for (x in 0..2) assertColour("left outline col $x", outline, rgb(b, x, 900))
        assertColour("inside the left outline (col 3)", placeholder, rgb(b, 3, 900))
        for (x in 1233..1235) assertColour("right outline col $x", outline, rgb(b, x, 900))
        assertColour("inside the right outline (col 1232)", placeholder, rgb(b, 1232, 900))
        val ringBottom = ceil(bottom0).toInt() // the page's last whole row + 1
        for (y in ringBottom - 3 until ringBottom) assertColour("bottom outline row $y", outline, rgb(b, sampleX, y))
        assertColour("inside the bottom outline", placeholder, rgb(b, sampleX, ringBottom - 4))

        // AC-5: the 2 dp drop shadow directly below — black 45 % over #141218 = #0B0A0D.
        for (y in ringBottom until ringBottom + 5) assertColour("shadow row $y", shadow, rgb(b, sampleX, y), 1)

        // AC-1: the window (inter-page gap) is #141218 — no page colour in it.
        for (y in (ringBottom + 7) until floor(top1).toInt() step 2) assertColour("gap row $y", window, rgb(b, sampleX, y))
        assertColour("gap at the left edge", window, rgb(b, 1, 1765))
        assertColour("gap at the right edge", window, rgb(b, 1234, 1765))

        // AC-2: in the placeholder state the peep band shows the page colour at 40 % → #1D1B21 …
        assertColour("peep placeholder (618,1790)", peepPlaceholder, rgb(b, sampleX, 1790), 1)
        assertColour("peep placeholder last row", peepPlaceholder, rgb(b, sampleX, viewportH - 1), 1)
        // … with its undimmed 1 dp top outline (AC-5: the peep's outline stays #49454F).
        val ring1 = floor(top1).toInt()
        for (y in ring1 until ring1 + 3) assertColour("peep top outline row $y", outline, rgb(b, sampleX, y))

        // AC-3: no light leak anywhere in the page window; nothing left unpainted.
        val px = allPixels(b)
        for ((i, c) in px.withIndex()) {
            assertTrue("unpainted marker at (${i % viewportW},${i / viewportW})", c != marker)
            assertTrue(
                "forbidden light pixel #${Integer.toHexString(c)} at (${i % viewportW},${i / viewportW})",
                c !in forbiddenInDark,
            )
        }
    }

    // ---------------------------------------------------------------- AC-4: the started page

    @Test
    fun `AC-4 - once the first tile is cached the whole page is white paper while the other tiles stay pending`() {
        build(SurfaceColors.DARK)
        assertEquals(0, surface.cachedTileCount)
        val request = deliverFirstTile(page = 0)
        assertEquals(1, surface.cachedTileCount)
        val b = draw()
        val (_, bottom0) = pageEdgePx(0)
        val ringBottom = ceil(bottom0).toInt()

        // The sheet under the page is paper now — where the bars were, where the tile is, elsewhere.
        for ((x, y) in listOf(618 to 3, 400 to 100, 618 to 900, 200 to 300, 1100 to 1600, 618 to (ringBottom - 4))) {
            assertColour("paper ($x,$y)", paper, rgb(b, x, y))
        }
        // No placeholder / legacy-grey patch anywhere inside the started page's rect.
        var inner = 0
        val px = allPixels(b)
        for (y in 3 until ringBottom - 3) {
            for (x in 3 until 1233) {
                val c = px[y * viewportW + x]
                assertTrue("patch #${Integer.toHexString(c)} inside the started page at ($x,$y)", c == paper)
                inner++
            }
        }
        assertTrue("scanned the page interior ($inner px)", inner > 2_000_000)
        // The outline ring, shadow and window are unchanged by the page state.
        assertColour("top outline row 0", outline, rgb(b, sampleX, 0))
        assertColour("left outline col 0", outline, rgb(b, 0, 900))
        assertColour("bottom outline", outline, rgb(b, sampleX, ringBottom - 1))
        assertColour("shadow", shadow, rgb(b, sampleX, ringBottom + 2), 1)
        assertColour("gap", window, rgb(b, sampleX, 1765))
        // Page 1 never received a tile: still the placeholder in the peep band (AC-2 + AC-6 base).
        assertColour("peep placeholder", peepPlaceholder, rgb(b, sampleX, 1790), 1)
        assertColour("peep top outline", outline, rgb(b, sampleX, 1782))
        // AC-3 still holds for the whole window: the only white is the started page's rect.
        for ((i, c) in px.withIndex()) {
            val y = i / viewportW
            val x = i % viewportW
            if (y in 3 until ringBottom - 3 && x in 3 until 1233) continue
            assertTrue(
                "forbidden light pixel #${Integer.toHexString(c)} outside the started page at ($x,$y)",
                c !in forbiddenInDark,
            )
        }
        // The delivered request is a real page-0 tile of the visible set (witness sanity).
        assertEquals(0, request.page)
    }

    @Test
    fun `AC-4 - a page that only peeks in starts on its own first tile, not with the current page`() {
        build(SurfaceColors.DARK)
        deliverFirstTile(page = 0)
        val before = draw()
        assertColour("page 1 still placeholder in the band", peepPlaceholder, rgb(before, sampleX, 1790), 1)
        deliverFirstTile(page = 1)
        val after = draw()
        // White paper at 40 % over #141218 = #727174 (AC-6) — page 1 is started now.
        assertColour("peep paper (618,1790)", peepPaper, rgb(after, sampleX, 1790), 1)
        assertColour("peep paper last row", peepPaper, rgb(after, sampleX, viewportH - 1), 1)
        assertColour("peep top outline stays undimmed", outline, rgb(after, sampleX, 1782))
    }

    // ---------------------------------------------------------------- AC-7: the light frame is the historical one

    @Test
    fun `AC-7 - the light table keeps the historical frame - white sheet, grey tile placeholders, centred hairline, no bars`() {
        build(SurfaceColors.LIGHT)
        val b = draw()
        // Every visible tile is pending: the historical #E8E8E8 covers the page (no skeleton).
        for ((x, y) in listOf(618 to 3, 400 to 100, 618 to 900, 1100 to 216)) {
            assertColour("light placeholder ($x,$y)", lightPlaceholder, rgb(b, x, y))
        }
        // The centred 1 dp stroke: col 0 fully outline, col 1 the half blend, col 2 the page.
        assertColour("light left outline col 0", lightOutline, rgb(b, 0, 900))
        assertColour("light top outline row 0", lightOutline, rgb(b, sampleX, 0))
        assertColour("light page inside the hairline (col 2)", lightPlaceholder, rgb(b, 2, 900))
        assertColour("light page inside the hairline (row 2)", lightPlaceholder, rgb(b, sampleX, 2))
        assertColour("light right outline col 1235", lightOutline, rgb(b, 1235, 900))
        // A started page keeps the legacy grey for its pending tiles (light: today's behaviour);
        // the sheet under a DELIVERED tile is white paper (the sandbox cannot rasterize the
        // scaled bitmap, so the sheet it switches on is what shows).
        val request = deliverFirstTile(page = 0)
        assertEquals(0, request.tileY)
        assertEquals(0, request.tileX)
        val started = draw()
        assertColour("light started page sheet under the delivered tile", paper, rgb(started, 300, 300))
        assertColour("light started page — pending tile stays legacy grey", lightPlaceholder, rgb(started, 900, 900))
        assertColour("light started page — pending tile below the delivered one", lightPlaceholder, rgb(started, 300, 600))
        // Sanity: the same pixels are NOT what the night table paints.
        build(SurfaceColors.DARK)
        val night = draw()
        assertTrue(rgb(night, 2, 900) != rgb(b, 2, 900))
    }

    // ---------------------------------------------------------------- AC-8: theme re-resolution

    @Test
    fun `AC-8 - a configuration change re-resolves every paint from the table`() {
        build(SurfaceColors.LIGHT)
        assertEquals("construction resolves once", 1, resolutions)
        assertColour("light before", lightOutline, rgb(draw(), 0, 900))
        table = SurfaceColors.DARK // the system toggled night; the framework dispatches the config
        surface.dispatchConfigurationChanged(Configuration()) // the framework's public dispatch -> onConfigurationChanged
        assertEquals("configuration change resolves again", 2, resolutions)
        val b = draw()
        assertColour("night outline after the change", outline, rgb(b, 0, 900))
        assertColour("night placeholder after the change", placeholder, rgb(b, sampleX, 900))
        assertColour("night gap after the change", window, rgb(b, sampleX, 1765))
        table = SurfaceColors.LIGHT
        surface.dispatchConfigurationChanged(Configuration()) // the framework's public dispatch -> onConfigurationChanged
        assertColour("back to light", lightPlaceholder, rgb(draw(), sampleX, 900))
    }

    @Test
    fun `AC-8 - re-attaching the process-scoped view into a new window re-resolves the theme without any configuration dispatch`() {
        // The activity-recreation path of a system day↔night toggle: the SAME view is moved into
        // the new activity's window; the new window's first traversal carries no config DIFF.
        build(SurfaceColors.LIGHT)
        assertColour("light before the toggle", lightOutline, rgb(draw(), 0, 900))
        val before = resolutions
        table = SurfaceColors.DARK // the new activity resolves night
        val controller = Robolectric.buildActivity(Activity::class.java).setup()
        controller.get().setContentView(surface)
        assertTrue("the attach must resolve the theme (resolutions=$before)", resolutions > before)
        val b = draw()
        assertColour("night outline after re-attach", outline, rgb(b, 0, 900))
        assertColour("night placeholder after re-attach", placeholder, rgb(b, sampleX, 900))
        assertColour("night peep", peepPlaceholder, rgb(b, sampleX, 1790), 1)
        // … and back: the next recreation finds day again.
        table = SurfaceColors.LIGHT
        (surface.parent as ViewGroup).removeView(surface)
        val second = Robolectric.buildActivity(Activity::class.java).setup()
        second.get().setContentView(surface)
        assertColour("light after the next re-attach", lightOutline, rgb(draw(), 0, 900))
    }

    @Test
    fun `AC-8 - a fixed background override still wins and a theme-aware override provider follows the table`() {
        var providerTable = SurfaceColors.DARK
        val ctx: Context = RuntimeEnvironment.getApplication()
        val s = DocumentSurface(ctx, colorResolver = { providerTable })
        s.measure(
            View.MeasureSpec.makeMeasureSpec(10, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(10, View.MeasureSpec.EXACTLY),
        )
        s.layout(0, 0, 10, 10)
        s.backgroundColourOverrideProvider = { providerTable.pagePlaceholder }
        val b = Bitmap.createBitmap(10, 10, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        s.draw(c)
        assertColour("capture box = night page colour", placeholder, rgb(b, 5, 5))
        providerTable = SurfaceColors.LIGHT
        s.dispatchConfigurationChanged(Configuration())
        s.draw(c)
        assertColour("capture box re-resolved to the light page colour", paper, rgb(b, 5, 5))
        s.backgroundColourOverride = 0xFF000000.toInt()
        s.draw(c)
        assertColour("fixed override wins", 0xFF000000.toInt(), rgb(b, 5, 5))
    }

    // ---------------------------------------------------------------- state lifecycle

    @Test
    fun `a new document starts on its placeholder again - attach resets the started pages`() {
        build(SurfaceColors.DARK)
        deliverFirstTile(page = 0)
        assertColour("started: paper", paper, rgb(draw(), sampleX, 900))
        tiles = ScriptedTiles(mediaBoxes.size)
        surface.attach(tiles, mediaBoxes) // document switch
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(0, surface.cachedTileCount)
        assertColour("after the switch: placeholder", placeholder, rgb(draw(), sampleX, 900))
    }
}
