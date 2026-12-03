package de.ii.pdfsigner.ui.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * DR-10 witness (D-R1, client device report): in portrait, from page 2 onward the
 * page stack covered the top chrome (top bar + share unreachable).
 *
 * Root cause (pinned on the T14 evidence `reports/t14/raw/A02_fling_p2.png`: the
 * status/top-bar/band rows are page-paper white after the fling to page 2):
 * [DocumentSurface.onDraw] draws every page band that intersects the viewport —
 * including the part ABOVE the viewport top (negative canvas y) — and the Compose
 * `AndroidView` holder does NOT clip its child view, so a page straddling the
 * viewport top painted out of the 340×480 dp page window over the band, top bar and
 * status bar. At exact page alignments of A4 pages the previous page is entirely
 * above the viewport and skipped by the band check — why the aligned-page ACC/T14
 * frames never showed it.
 *
 * Witness: the REAL `fixtures/out/multipage.pdf` (6 A4 pages) attached to a REAL
 * DocumentSurface sized like the S02 page window (FR-16: 1236×1884 px = 412×628 dp @3x).
 * For EVERY page index (scroll-to-page-N matrix) and for straddling mid-page scroll
 * positions (the fling/pan case), the view is drawn into a canvas translated so the
 * region ABOVE the viewport maps into the bitmap:
 * 1. NOTHING is painted above the viewport top — the top chrome's screen band
 *    (0..88 dp, chrome bottom 80 dp — the FR-16 full-width frame) stays clear for every page index.
 * 2. The page stack still paints INSIDE the viewport (no over-clip — scrolling
 *    page N into view really renders).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class SurfaceClipWitnessTest {

    /**
     * The FR-16 S02 page window (frozen master S02_fullwidth): 412×628 dp at the emulator/client
     * density 3.0 (pre-FR-16: 340×480 dp = 1020×1440 px) — re-pinned so the DR-10 clip is
     * witnessed in the taller full-bleed window, where more of the previous page straddles.
     */
    private val viewportW = 1236
    private val viewportH = 1884

    /** Room above the viewport mapped into the bitmap (a full A4 page at fit-width ≈ 1748 px). */
    private val abovePx = 1800

    /** Sentinel the bitmap is pre-filled with; any page paint above the viewport shows as != sentinel. */
    private val sentinel = 0xFF123456.toInt()

    private lateinit var surface: DocumentSurface
    private lateinit var mediaBoxes: List<de.ii.pdfsigner.core.PdfRect>

    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) {
            onReady(null) // placeholder-grey tiles: the page paint (paper + placeholders) still draws
        }
        override fun cancel(request: TileRequest) {}
    }

    @Before
    fun setUp() {
        SaveShareTestSupport.initPortAssets()
        val root = walkToWorktreeRoot()
        val pdf = Path.of(root, "fixtures", "out", "multipage.pdf")
        assertTrue("fixture missing: $pdf", Files.isRegularFile(pdf))
        val source = PdfBoxDocumentSource(
            UriStreamOpener { uri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(uri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(de.ii.pdfsigner.core.Uri(pdf.toUri().toString()))
        assertEquals(6, document.pageCount)
        mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }

        surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(NoTiles(document.pageCount), mediaBoxes)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    private fun walkToWorktreeRoot(): String {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (Path.of(dir.path, "fixtures", "out").toFile().isDirectory) return dir.path
            dir = dir.parentFile
        }
        error("worktree root (fixtures/out) not found")
    }

    /**
     * Draws the surface into a bitmap where the area ABOVE the viewport top
     * ([abovePx] rows) is captured first. Returns the bitmap.
     */
    private fun drawWithAboveRegion(): Bitmap {
        val bitmap = Bitmap.createBitmap(viewportW, viewportH + abovePx, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(sentinel)
        val canvas = Canvas(bitmap)
        canvas.translate(0f, abovePx.toFloat())
        surface.draw(canvas)
        return bitmap
    }

    private fun firstPaintedRow(bitmap: Bitmap): Int {
        for (y in 0 until bitmap.height) {
            for (x in 0 until viewportW step 3) {
                if (bitmap.getPixel(x, y) != sentinel) return y
            }
        }
        return bitmap.height
    }

    private fun assertNothingAboveViewport(bitmap: Bitmap, label: String) {
        for (y in 0 until abovePx) {
            for (x in 0 until viewportW step 3) {
                assertTrue(
                    "$label: page paint escaped above the viewport top at (x=$x, y=$y) " +
                        "— the page stack would cover the top chrome (DR-10)",
                    bitmap.getPixel(x, y) == sentinel,
                )
            }
        }
    }

    // ---------------------------------------------------------------- page-N matrix (aligned)

    @Test
    fun `for every page index the page stack stays below the viewport top - chrome clear`() {
        for (page in 0 until 6) {
            surface.scrollToPage(page, smooth = false)
            shadowOf(android.os.Looper.getMainLooper()).idle()
            val bitmap = drawWithAboveRegion()
            assertNothingAboveViewport(bitmap, "scrollToPage($page)")
            // The page really renders in-viewport (no over-clip): paint starts at the
            // viewport top (the view's own background) and page paper is visible.
            assertEquals(
                "scrollToPage($page): the in-viewport region must still paint",
                abovePx,
                firstPaintedRow(bitmap),
            )
        }
    }

    // ---------------------------------------------------------------- straddling positions (the DR-10 case)

    @Test
    fun `a page straddling the viewport top never paints over the chrome`() {
        val transform = surface.surfaceTransform!!
        // The client's case: every scroll position BETWEEN page alignments has a page
        // straddling the viewport top (pan/fling stop). Sweep the whole document.
        val docHeight = transform.layout.docHeight
        var scroll = 0f
        while (scroll < docHeight) {
            transform.scrollTo(0f, scroll)
            val bitmap = drawWithAboveRegion()
            assertNothingAboveViewport(bitmap, "scrollY=${scroll.toInt()}pt")
            scroll += 120f
        }
    }

    @Test
    fun `mid-page fling stop positions keep the chrome clear and the page visible`() {
        val transform = surface.surfaceTransform!!
        for (page in 0 until 6) {
            val target = transform.scrollTargetForPage(page)
            // A fling stop mid-page: the page's own body straddles the viewport top.
            transform.scrollTo(0f, target + 300f)
            val bitmap = drawWithAboveRegion()
            assertNothingAboveViewport(bitmap, "mid-page after page $page")
            assertTrue(
                "mid-page after page $page: page paint must reach into the viewport",
                firstPaintedRow(bitmap) <= abovePx + 4,
            )
        }
    }

    // ---------------------------------------------------------------- screen-space chrome clearance

    @Test
    fun `the viewport top sits below the chrome - page stack top bound clears the top bar`() {
        // The FR-16 S02 screen geometry (frozen master S02_fullwidth, 412×916 dp): status 24 +
        // merged top bar 56 + 8 breathing gap = page window top 88 dp; the bar's bottom edge is
        // 80 dp. (Pre-FR-16: 24 + 64 + 36 + 16 = 140 dp over an 88 dp chrome bottom.) With the
        // DR-10 clip the page stack's screen-space top bound IS the viewport top for
        // every page index — the dossier's chrome-clearance inequality:
        val density = 3f
        val viewportTopDp = 24 + FullWidthDimensions.TopBarHeight.value + FullWidthDimensions.PageTopGap.value // 88 dp
        val chromeBottomDp = 24 + FullWidthDimensions.TopBarHeight.value // 80 dp
        assertEquals(88f, viewportTopDp, 0.01f)
        assertEquals(80f, chromeBottomDp, 0.01f)
        assertTrue(viewportTopDp >= chromeBottomDp)
        // And in the drawn frame the paint really starts at the viewport top, not above.
        for (page in 0 until 6) {
            surface.scrollToPage(page, smooth = false)
            val bitmap = drawWithAboveRegion()
            assertEquals(abovePx, firstPaintedRow(bitmap))
            // Screen-space: first painted row (px) == viewport top (88 dp) ≥ chrome bottom (80 dp).
            assertTrue(
                "page $page: viewport top ${(viewportTopDp * density).toInt()} px must clear the chrome " +
                    "bottom ${(chromeBottomDp * density).toInt()} px",
                (viewportTopDp * density).toInt() >= (chromeBottomDp * density).toInt(),
            )
        }
    }
}
