package de.ii.pdfsigner.ui.document

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.saveshare.PortAssetsShadow
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import kotlin.math.roundToInt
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
 * FR-16 next-page peep witness (review P1, reports/reviews/FR16_L2_REVIEW.md finding 1): the
 * REAL surface, drawn into a bitmap at the FR-16 page window (1236 × 1884 px = 412 × 628 dp
 * @3x) over the REAL `fixtures/out/multipage.pdf` (6 A4 pages):
 *
 * - the peep band is the bottom **38 dp** of the window (master `<rect x='0' y='678'
 *   width='412' height='38'>`) — its top edge is found pixel-exactly by scrolling the next
 *   page's strip across it;
 * - inside the band the NEXT page's content is blended to **40 %** opacity over the `surface`
 *   background (master `<g opacity='0.4'>`) — measured against a black surface so every 5 % of
 *   alpha is ~13 levels apart;
 * - the background inside the band is not tinted, the page being read is never dimmed, the last
 *   page has no peep, and landscape keeps its accepted rendering (G8).
 *
 * Tiles are absent on purpose (NoTiles): every visible part of a page — the current page's body
 * AND the top strip of a page that only peeks in — renders placeholder grey (#E8E8E8). The strip
 * is covered since FR-15 post-merge fix 1 (`DocumentSurface.visibleUserRect`, 0559ce7): before
 * it, the peeking strip's tiles covered a wrong band and the strip stayed bare paper (white) — an
 * artefact the first version of this witness (pre-rebase `0e6245e` → `e278df7`) mistook for a
 * property. No content colour is hard-coded any more: the undimmed content of the next page's
 * strip is read from the frame (the same placeholder pass as the current page's body — pinned by
 * the band-height test, where the strip lies above the band), and every band expectation is
 * `round(0.4 × content)` towards the black surface. The master semantics stay literal and
 * unchanged: 38 dp band, next page at 40 %, landscape unblended (G8).
 * Numbers below are the measured frame of this fixture at fit-width 2.0763 px/pt: page 0 spans
 * rows 0–1748, the 16 pt gap 1750–1781, page 1 from row 1781.5, the band from row 1770.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [PortAssetsShadow::class], qualifiers = "w412dp-h916dp-xxhdpi")
class Fr16PeepWitnessTest {

    /** The FR-16 S02 page window: 412×628 dp at the client density 3.0 (xxhdpi qualifiers). */
    private val viewportW = 1236
    private val viewportH = 1884
    private val density = 3f
    private val bandPx = 38 * 3
    private val bandTop = viewportH - bandPx // 1770

    private val sampleX = 618 // page centre — clear of the page outlines at x 0 / 1236

    private lateinit var surface: DocumentSurface

    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) = onReady(null)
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
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }

        surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(NoTiles(document.pageCount), mediaBoxes)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        // A black `surface` makes the 40 % blend measurable (see the class note).
        surface.backgroundColourOverride = 0xFF000000.toInt()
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

    private fun draw(): Bitmap {
        surface.invalidate()
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(viewportW, viewportH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(0xFF123456.toInt()) // marker: a pixel the surface never paints stays this
        surface.draw(canvas)
        return bitmap
    }

    private fun rgb(bitmap: Bitmap, y: Int, x: Int = sampleX): IntArray {
        val c = bitmap.getPixel(x, y)
        return intArrayOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    }

    private fun assertNear(label: String, expected: IntArray, actual: IntArray, tolerance: Int) {
        for (i in 0 until 3) {
            assertTrue(
                "$label: channel ${"RGB"[i]} expected $expected ± $tolerance but was ${actual.joinToString(prefix = "[", postfix = "]")}",
                abs(expected[i] - actual[i]) <= tolerance,
            )
        }
    }

    private fun isGrey(c: IntArray, v: Int, tolerance: Int = 3) = c.all { abs(it - v) <= tolerance }

    // ---------------------------------------------------------------- tokens

    @Test
    fun `the peep tokens are the master's - 38 dp band, 40 percent opacity`() {
        assertEquals(38f, FullWidthDimensions.PeekHeight.value, 0.01f)
        assertEquals(0.4f, FullWidthDimensions.PeekAlpha, 0.001f)
    }

    // ---------------------------------------------------------------- aligned stop: the master state

    @Test
    fun `at a page-aligned stop the next page's top strip in the band is at 40 percent - the background and the current page are not`() {
        assertEquals(3f, RuntimeEnvironment.getApplication().resources.displayMetrics.density, 0.001f)
        val bmp = draw()
        val page0 = rgb(bmp, 900) // the current page's body: placeholder grey
        assertTrue("precondition: opaque grey page body, got ${page0.joinToString()}", isGrey(page0, page0[1]))
        val black = intArrayOf(0, 0, 0)
        // The same outline paint, undimmed, on the current page's bottom edge (row 1747).
        val outline = rgb(bmp, 1747)
        assertNear("precondition: outlineVariant on the current page's bottom edge", intArrayOf(0xCA, 0xC4, 0xD0), outline, 1)

        // The current page's bottom area (above its outline, above the band): undimmed.
        assertNear("page 1 body undimmed", page0, rgb(bmp, 1730), 1)
        // Inside the band, in the inter-page gap: pure background — the blend never tints it.
        assertNear("band background untouched (row 1760)", black, rgb(bmp, 1760), 0)
        // The next page's strip: outline (rows 1780–1781) and page content (1783–1883) at 40 %.
        // Its undimmed colour is the current page's body read above: with tiles absent, the strip
        // is painted by the same placeholder pass (pinned by the band-height test, where the strip
        // lies ABOVE the band and is measured undimmed).
        val expectedPaper = IntArray(3) { (page0[it] * FullWidthDimensions.PeekAlpha).roundToInt() }
        val expectedOutline = IntArray(3) { (outline[it] * FullWidthDimensions.PeekAlpha).roundToInt() }
        val paper = rgb(bmp, 1795)
        assertNear("next page content at 40 %", expectedPaper, paper, 1)
        assertNear("… down to the last row", expectedPaper, rgb(bmp, viewportH - 1), 1)
        // The next page's top outline (rows 1780–1781, stroke centred on the edge at 1781.3): 40 % too.
        assertNear("next page outline at 40 % (row 1780)", expectedOutline, rgb(bmp, 1780), 3)
        assertNear("next page outline at 40 % (row 1781)", expectedOutline, rgb(bmp, 1781), 3)
        // Discriminates the alpha: 30 % and 50 % are 23+ levels away from 40 % of the content.
        assertTrue("not 50 % (${paper.joinToString()})", abs(paper[1] - (page0[1] * 0.5f).roundToInt()) > 10)
        assertTrue("not 30 %", abs(paper[1] - (page0[1] * 0.3f).roundToInt()) > 10)
        assertTrue("not undimmed (less than half the content)", paper[1] * 2 < page0[1])
        // The strip begins at the next page's top edge (582.7 dp page + 11.1 dp gap = page-relative
        // 593.8 dp = row 1781.5): INSIDE the 590 dp band — nothing of it is undimmed above the band.
        var firstStripRow = -1
        for (y in bandTop until viewportH) if (!isGrey(rgb(bmp, y), 0, 2)) { firstStripRow = y; break }
        assertTrue("next page's first painted row $firstStripRow", firstStripRow in 1779..1781)
        assertNear("the row just above the band is untouched background (gap)", black, rgb(bmp, bandTop - 1), 0)
    }

    // ---------------------------------------------------------------- the band height, measured

    @Test
    fun `the peep band is exactly 38 dp tall - its top edge is found where the same page content changes from opaque to 40 percent`() {
        val t = surface.surfaceTransform!!
        // Scroll page 2's top edge to row 1740 — above the band (1770) but below the viewport
        // centre (942), so page 1 is still the current page and page 2's content strip straddles
        // the band edge: opaque above it, 40 % inside. (panBy takes a finger delta: negative = up.)
        val nextTopPx = (t.layout.docRect(1).top - t.scrollY) * t.scale
        t.panBy(0f, -(nextTopPx - 1740f))
        assertEquals(0, t.currentPage())
        val bmp = draw()
        // The strip's undimmed content, read from the frame at its first full row below the 1 dp
        // outline (edge at 1740, half a stroke below it) — with tiles absent the same placeholder
        // pass as the current page's body, which pins the reference the aligned-stop test uses.
        val content = rgb(bmp, 1742)
        assertTrue("precondition: opaque neutral strip, got ${content.joinToString()}", isGrey(content, content[1]))
        val body = rgb(bmp, 900) // the current page's body in this frame
        assertTrue("precondition: opaque grey body, got ${body.joinToString()}", isGrey(body, body[1]))
        assertNear("the strip above the band is the current page's content, undimmed", body, content, 1)
        val dimmed = IntArray(3) { (content[it] * FullWidthDimensions.PeekAlpha).roundToInt() }

        // Above the band: the strip undimmed; inside: 40 %. Find the boundary row.
        var boundary = -1
        for (y in 1743 until viewportH) {
            if (!isGrey(rgb(bmp, y), content[1], 2)) { boundary = y; break }
        }
        assertEquals("band top row (1884 − 38 dp × 3)", bandTop, boundary)
        assertEquals("band height in px", 114, viewportH - boundary)
        assertEquals("band height in dp", 38f, (viewportH - boundary) / density, 0.01f)
        assertNear("opaque just above the band", content, rgb(bmp, boundary - 2), 0)
        assertNear("40 % just inside the band", dimmed, rgb(bmp, boundary + 2), 1)
        assertNear("still 40 % at the very bottom", dimmed, rgb(bmp, viewportH - 1), 1)
    }

    // ---------------------------------------------------------------- what is never dimmed

    @Test
    fun `the page being read is never dimmed - once the viewport centre is in the next page nothing is blended`() {
        val t = surface.surfaceTransform!!
        val nextTopPx = (t.layout.docRect(1).top - t.scrollY) * t.scale
        t.panBy(0f, -(nextTopPx - 341f)) // page 2 from row 341: the centre (942) is in page 2
        assertEquals("the readout's page", 1, t.currentPage())
        val bmp = draw()
        val body = rgb(bmp, 1600) // page 2's body in the band: placeholder grey
        assertTrue("precondition: opaque grey, got ${body.joinToString()}", isGrey(body, body[1]))
        assertNear("page 2 body in the band stays opaque", body, rgb(bmp, 1800), 1)
        assertTrue("and is not the 40 % blend", body[1] - (body[1] * FullWidthDimensions.PeekAlpha).roundToInt() > 50)
    }

    @Test
    fun `the last page has no peep - its bottom is fully readable at the document end`() {
        val t = surface.surfaceTransform!!
        t.scrollTo(0f, Float.MAX_VALUE)
        assertEquals(5, t.currentPage())
        val bmp = draw()
        val content = rgb(bmp, 600)
        assertTrue("precondition: opaque grey, got ${content.joinToString()}", isGrey(content, content[1]))
        assertNear("last page bottom in the band stays opaque", content, rgb(bmp, 1800), 1)
        assertNear("… down to 4 dp above its bottom outline", content, rgb(bmp, viewportH - 12), 1)
    }

    @Test
    @Config(qualifiers = "w916dp-h412dp-xxhdpi") // width > height ⇒ landscape
    fun `G8 - landscape keeps its accepted rendering - no peep blend`() {
        assertEquals(android.content.res.Configuration.ORIENTATION_LANDSCAPE, RuntimeEnvironment.getApplication().resources.configuration.orientation)
        val bmp = draw()
        val body = rgb(bmp, 900) // the current page's body, opaque
        assertTrue("precondition: opaque grey body, got ${body.joinToString()}", isGrey(body, body[1]))
        // The next page's strip where the portrait band would dim it: identical to the opaque page
        // content (no blend at all), and far from the 40 % blend.
        val strip = rgb(bmp, 1795)
        assertNear("next page content undimmed in landscape (same as the current page)", body, strip, 0)
        assertTrue(
            "and not the 40 % blend (${strip.joinToString()})",
            abs(strip[1] - (body[1] * FullWidthDimensions.PeekAlpha).roundToInt()) > 50,
        )
    }
}
