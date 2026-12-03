package de.ii.pdfsigner.ui.document.surface

import de.ii.pdfsigner.core.PdfRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-15 T1 witness — the cache-demand invariant (comparison report §5, fix 4):
 * for every E2E viewport geometry {1236×2748, 1236×2000, 1080×2340} and every scale
 * 0.5→24 px/pt, the byte cost of the ENTIRE visible tile set at the snapped ladder
 * zoom must fit into the surface cache bound — at EVERY scroll alignment (the sweep
 * brute-forces the worst alignment, since the invariant must hold for every position,
 * not just a centred one).
 *
 * Pre-fix (256-pt cells at every density, 64 MiB bound) this FAILS across the 4.1–10
 * band: a density-8 full-screen viewport demands ~96–104 MB decimal (~91–99 MiB) (H-A: eviction is an
 * invariant, tiles are permanently missing, drawn as the 0xFFE8E8E8 placeholder).
 * Post-fix (128-pt cells at density 8, 128 MiB bound) the worst geometry
 * (1236×2748, scale in the open (4.0, 4.25) snap band) demands ≈99.0 MiB (= 103.8 MB
 * decimal) ≤ bound.
 *
 * Single-page model (TileGrid is per page; a neighbouring page contributes at most
 * one partial row more — inside the bound's headroom).
 */
class Fr15DemandSweepTest {

    /** fw4.pdf page 1 MediaBox (FR12_DIAG): 611.98×791.97 pt. */
    private val fw4 = PdfRect(0f, 0f, 791.97f, 611.98f)

    private val viewports = listOf(
        1236 to 2748,
        1236 to 2000,
        1080 to 2340,
    )

    /** Worst-alignment visible-set cost (bytes) for one viewport at one scale. */
    private fun maxDemandBytes(viewportW: Int, viewportH: Int, scale: Float): Long {
        val zoom = TileGrid.snapZoom(scale)
        val tilePt = TileGrid.tilePt(zoom)
        val visW = viewportW / scale
        val visH = viewportH / scale
        // The visible rect is clamped into the page (the surface clamps the same way);
        // sweep every alignment that can change the covered tile set — the invariant
        // must hold for every scroll position, not just a centred one.
        val xRange = (fw4.width - visW).coerceAtLeast(0f)
        val yRange = (fw4.height - visH).coerceAtLeast(0f)
        val stride = tilePt / 8f
        var worst = 0L
        var x = 0f
        while (x <= xRange) {
            var y = 0f
            while (y <= yRange) {
                val visible = PdfRect(left = x, bottom = y, top = y + visH, right = x + visW)
                var demand = 0L
                for ((request, rect) in TileGrid.visibleTiles(0, fw4, visible, zoom)) {
                    val (w, h) = TileGrid.tilePx(rect, zoom)
                    demand += TileGrid.costBytes(w, h, request)
                }
                if (demand > worst) worst = demand
                if (yRange == 0f) break
                y += stride
            }
            if (xRange == 0f) break
            x += stride
        }
        return worst
    }

    @Test
    fun `T1 visible-set demand fits the surface cache bound at every scale and alignment`() {
        val bound = TileCache.DEFAULT_MAX_BYTES
        var worstScale = 0f
        var worstDemand = 0L
        var scale = 0.5f
        while (scale <= 24f) {
            for ((w, h) in viewports) {
                val demand = maxDemandBytes(w, h, scale)
                if (demand > worstDemand) {
                    worstDemand = demand
                    worstScale = scale
                }
                assertTrue(
                    "demand $demand B at viewport ${w}x${h} scale $scale exceeds the bound $bound",
                    demand <= bound,
                )
            }
            scale += 0.25f
        }
        // P2-a (delta review): the 0.25 steps land exactly ON the ladder snap boundaries
        // — 4.0 snaps to zoom 4, 4.25 to zoom 8 — so the sweep never samples the OPEN
        // band (4.0, 4.25), the only regime whose 7th sliver row pushes the demand to
        // the true worst 99.0 MiB (103.8 MB decimal). Sample just above both snap
        // boundaries so the measured worst is the true worst, not the 96.0 MiB the
        // on-boundary samples see.
        for (s in listOf(4.01f, 8.01f)) {
            for ((w, h) in viewports) {
                val demand = maxDemandBytes(w, h, s)
                if (demand > worstDemand) {
                    worstDemand = demand
                    worstScale = s
                }
                assertTrue(
                    "demand $demand B at viewport ${w}x${h} scale $s exceeds the bound $bound",
                    demand <= bound,
                )
            }
        }
        assertTrue("the sweep must actually exercise the band (worst=$worstDemand at $worstScale)", worstDemand > 0)
        assertTrue(
            "the sweep must measure the TRUE worst ≥ 99 MiB (103.8 MB decimal), saw $worstDemand",
            worstDemand >= 99L * 1024 * 1024,
        )
    }

    @Test
    fun `T1 the client defect band is the worst regime and now fits with headroom`() {
        // The band the client photographed (density 8 at mid zoom) is still the most
        // demanding — but the invariant now holds there (pre-fix it exceeded 64 MiB).
        // P2-a: include a sample just above the 4.0 snap boundary — its 7th sliver row
        // is the true worst (99.0 MiB), which the /4 band samples alone miss (96.0).
        val worstInBand = (listOf(4.01f) + (17..40).map { it / 4f })
            .map { maxDemandBytes(1236, 2748, it) }.max()
        assertTrue("band worst $worstInBand must exceed the old 64 MiB bound (the defect)", worstInBand > 64L * 1024 * 1024)
        assertTrue("band worst $worstInBand must fit the new bound", worstInBand <= TileCache.DEFAULT_MAX_BYTES)
    }

    @Test
    fun `dense grid - density 8 cells are 128 pt and cap at 1024 px tiles`() {
        assertEquals(256f, TileGrid.tilePt(1f))
        assertEquals(256f, TileGrid.tilePt(4f))
        assertEquals(128f, TileGrid.tilePt(8f))
        // A full 128-pt cell at density 8: ≤1024² px (4 MiB) — the render-transient cap.
        val full = TileGrid.userRect(
            de.ii.pdfsigner.core.TileRequest(0, 0, 0, 8f),
            PdfRect(0f, 0f, 792f, 612f),
        )
        assertEquals(128f, full.width, 1e-3f)
        val (w, h) = TileGrid.tilePx(full, 8f)
        assertEquals(1024, w)
        assertEquals(1024, h)
        assertTrue(
            "a full density-8 cell costs ~4 MiB (overhead included)",
            TileGrid.costBytes(w, h, de.ii.pdfsigner.core.TileRequest(0, 0, 0, 8f)) in
                (4L * 1024 * 1024)..(4L * 1024 * 1024 + 256),
        )
    }
}
