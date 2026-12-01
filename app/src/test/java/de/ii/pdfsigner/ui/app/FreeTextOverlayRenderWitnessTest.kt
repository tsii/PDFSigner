package de.ii.pdfsigner.ui.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import de.ii.pdfsigner.ui.document.fake.FakeTileSource
import de.ii.pdfsigner.ui.document.signature.FileSignatureStore
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.asPlacementInk
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode

/**
 * DR-5 witness (D-R1, client device report): free text — typing + size selection
 * work in the editor, but the text does not appear over the PDF on the real device.
 *
 * Root cause (pinned in reports/R3_RENDER.md): the browse overlay's free-text `Text`
 * divided its on-screen pixel size by density TWICE — once manually and once inside
 * `Density.Float.toSp()` — shrinking the rendered em by density²: a speck at the
 * emulator's density 3.0, sub-visible (≈1 sp floor) at the client's ~3.5 class.
 * The S06 editor frame converts once and renders — hence "the editor works".
 *
 * Harness limits of the JVM tier, disclosed (why the free-text glyph ink itself cannot
 * be rasterized here): (a) the unit-test sandbox has no merged manifest (app resources
 * are OFF per the :app build note), so the Compose activity test rule has no activity;
 * (b) this Robolectric runtime has NO platform fonts — even a plain `Canvas.drawText`
 * paints zero pixels. The overlay is therefore hosted in a bare ComponentActivity via
 * [ComposeView] (real composition, real Compose layout at the overridden density), and
 * what IS measurable — the overlay's canvas-drawn ink (no fonts involved) — is measured
 * pixel-wise with Robolectric native graphics.
 *
 * Witness:
 * 1. Pure conversion matrix: [freeTextOverlayFontSizeSp] × density {2.6, 3.0, 3.3,
 *    3.5} — the sp value renders EXACTLY the single-transform em px (`fontSizePt *
 *    scale`), never em/density (the delivered bug: em/density²).
 * 2. Editor↔browse size parity: the S06 frame's own text-size source
 *    ([AppGraph.freeTextItemTextPx]) and the browse overlay's size render the SAME
 *    on-screen em across the matrix — the client sees text in the editor, so parity
 *    pins that Done/browse now renders the same visible em.
 * 3. The composed [DocumentStateOverlay] — the SAME composition the free-text Text
 *    lives in — renders placed-signature ink at its single-transform position across
 *    the density matrix (measured ink bbox == the mapped user-space stroke through
 *    OW-9), and the item SURVIVES a recomposition cycle: after a REAL scroll
 *    (`DocumentSurface.scrollToPage` → `onScrollChanged` → `surfaceFrame++`) the
 *    re-rendered ink sits at the NEW transform position — no stale-layout skip
 *    (the ACC3-R2 in-place-mutation class: every child parameter is a re-derived
 *    VALUE; the free-text Text derives its position by the identical reads).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FreeTextOverlayRenderWitnessTest {

    /** The client-aspect S02 page window in px (340×480 dp @3x — the delivered class). */
    private val viewportW = 1020
    private val viewportH = 1440

    /** Client + emulator density classes (D-R1 dossier: ~480 dpi device, 420 dpi emulator). */
    private val densities = floatArrayOf(2.6f, 3.0f, 3.3f, 3.5f)

    // ---------------------------------------------------------------- helpers

    /**
     * A short L-shaped stroke in user space: two segments, 3 pt wide, saved-signature
     * blue, on PAGE 0 — placed mid-viewport at the fit (doc y ≈ 582..642 pt → screen
     * y ≈ 705..778 px), so it stays inside the viewport through the witness's drag.
     */
    private val witnessStroke = InkStroke(
        page = 0,
        points = listOf(
            StrokePoint(200f, 240f, 3f),
            StrokePoint(230f, 240f, 3f),
            StrokePoint(230f, 210f, 3f),
        ),
        colorArgb = AppGraph.SAVED_SIGNATURE_INK,
        baseWidth = 3f,
    )

    private fun seedSavedSignature() {
        val store = FileSignatureStore(File(RuntimeEnvironment.getApplication().filesDir, "signature.sig"))
        store.save(SavedSignature.capture(listOf(witnessStroke)))
    }

    private fun buildGraph(): AppGraph {
        seedSavedSignature() // AppGraph.init loads the store at construction
        val context = RuntimeEnvironment.getApplication()
        val surface = DocumentSurface(context)
        surface.attach(FakeTileSource(), FakeDocumentPages.MEDIA_BOXES)
        surface.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(viewportW, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(viewportH, android.view.View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        return AppGraph(context, surface)
    }

    /** Composes the PRODUCTION overlay over the surface viewport at [density]; returns the view. */
    private fun composeOverlay(graph: AppGraph, density: Float): ComposeView {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view, ViewGroup.LayoutParams(viewportW, viewportH))
        view.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(density, 1f)) {
                    // The overlay host box == the surface viewport, expressed in px
                    // through THIS density (1020 px is 1020 px at every density).
                    Box(
                        Modifier.size(
                            (viewportW / density).dp,
                            (viewportH / density).dp,
                        ),
                    ) {
                        DocumentStateOverlay(graph)
                    }
                }
            }
        }
        shadowOf(android.os.Looper.getMainLooper()).idle()
        view.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(viewportW, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(viewportH, android.view.View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, viewportW, viewportH)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        return view
    }

    /** The bbox of ink the view draws in the saved-signature colour, or null when none. */
    private fun renderedInkBox(view: ComposeView): Rect? {
        val bitmap = Bitmap.createBitmap(viewportW, viewportH, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFFFFFFFF.toInt()) // page-paper white behind the overlay
        view.draw(Canvas(bitmap))
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        var count = 0
        val ink = AppGraph.SAVED_SIGNATURE_INK
        for (y in 0 until viewportH) {
            for (x in 0 until viewportW) {
                val p = bitmap.getPixel(x, y)
                // Blue-dominant ink (r<g<b, strong channels): the signature colour is #1D4ED8.
                val r = p shr 16 and 0xFF
                val g = p shr 8 and 0xFF
                val b = p and 0xFF
                if (b > 150 && b > r + 40 && g in 40..(r + b) / 2) {
                    count++
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        return if (count == 0) null else Rect(minX, minY, maxX, maxY)
    }

    /** A real finger drag on the surface (the production pan path): moves the content up. */
    private fun dragSurface(graph: AppGraph, dxPx: Float, dyPx: Float) {
        val t0 = android.os.SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            android.view.MotionEvent.obtain(t0, t0, android.view.MotionEvent.ACTION_DOWN, 500f, 700f, 0),
        )
        android.os.SystemClock.sleep(20)
        graph.surface.dispatchTouchEvent(
            android.view.MotionEvent.obtain(t0, t0 + 50, android.view.MotionEvent.ACTION_MOVE, 500f + dxPx, 700f + dyPx, 0),
        )
        android.os.SystemClock.sleep(10)
        graph.surface.dispatchTouchEvent(
            android.view.MotionEvent.obtain(t0, t0 + 60, android.view.MotionEvent.ACTION_UP, 500f + dxPx, 700f + dyPx, 0),
        )
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    /** Expected screen bbox of the witness stroke through the single transform (OW-9). */
    private fun expectedInkBox(graph: AppGraph, placement: SignaturePlacement): Rect {
        val transform = graph.surface.surfaceTransform!!
        // FR-3: the placement's OWN ink snapshot is the geometry source (never the
        // live store) — migrated with the production overlay.
        val strokes = de.ii.pdfsigner.ui.document.signature.SignatureGeometry
            .placedStrokes(placement.ink!!, placement)
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (stroke in strokes) {
            val halfPx = stroke.baseWidth / 2f * transform.scale // round-cap extent
            for (p in stroke.points) {
                val (sx, sy) = transform.userToScreen(stroke.page, PdfPoint(p.x, p.y))
                minX = minOf(minX, sx - halfPx)
                maxX = maxOf(maxX, sx + halfPx)
                minY = minOf(minY, sy - halfPx)
                maxY = maxOf(maxY, sy + halfPx)
            }
        }
        return Rect(minX.toInt(), minY.toInt(), maxX.toInt(), maxY.toInt())
    }

    // ---------------------------------------------------------------- 1: pure conversion matrix

    @Test
    fun `overlay font size converts px to sp exactly once across the density matrix`() {
        for (density in densities) {
            for (fontSizePt in floatArrayOf(11f, 18f, 36f)) {
                for (scale in floatArrayOf(1.2f, 1.71349f, 2.35f)) {
                    val sp = freeTextOverlayFontSizeSp(fontSizePt, scale, density)
                    // The on-screen em through the single transform (OW-9) in px:
                    val emPx = fontSizePt * scale
                    // sp → px at the SAME density must reproduce that em EXACTLY —
                    // the delivered bug divided by density a second time (em/density).
                    assertEquals(
                        "density=$density pt=$fontSizePt scale=$scale",
                        emPx,
                        sp.value * density,
                        0.01f,
                    )
                    // And the 1 sp floor keeps the item a visible minimum at any zoom.
                    assertTrue(sp.value >= 1f)
                }
            }
        }
    }

    // ---------------------------------------------------------------- 2: editor vs browse size parity

    @Test
    fun `browse overlay and S06 editor render the SAME on-screen em across densities`() {
        for (density in densities) {
            val graph = buildGraph()
            val placement = de.ii.pdfsigner.freetext.FreeTextPlacement(
                item = de.ii.pdfsigner.core.FreeTextItem(
                    page = 1,
                    text = "Witness note",
                    fontSizePt = 18f,
                    position = PdfPoint(120f, 400f),
                    family = "Helvetica",
                ),
                family = "Helvetica",
                defaultSizePt = 18f,
                defaultStage = de.ii.pdfsigner.core.ResolutionStage.HEURISTIC_FALLBACK,
                defaultEvidence = "witness",
                userSizePt = 18f,
            )
            graph.freeTexts.add(placement)
            val transform = graph.surface.surfaceTransform!!
            // The S06 frame overlay's own size source (px through the single transform):
            val editorTextPx = graph.freeTextItemTextPx(placement)!!
            // The browse overlay's rendered em (sp → px at this density):
            val browseEmPx = freeTextOverlayFontSizeSp(
                placement.item.fontSizePt,
                transform.scale,
                density,
            ).value * density
            // The client SEES the item in the editor; parity pins that Done/browse
            // renders the same visible em (the delivered bug rendered em/density).
            assertEquals("density=$density", editorTextPx, browseEmPx, 0.01f)
        }
    }

    // ---------------------------------------------------------------- 3: composed overlay, OW-9 + recomposition

    @Test
    fun `the composed overlay renders at the single-transform position across densities and survives recomposition`() {
        for (density in densities) {
            val graph = buildGraph()
            val placement = SignaturePlacement(
                page = 0,
                position = PdfPoint(215f, 225f), // == the stroke's natural centre: scale 1.0 renders it verbatim
                scale = 1f,
                rotationDegrees = 0f,
                // FR-3: the placement carries its OWN ink snapshot (the store's
                // signature as stamped at insertion).
                ink = graph.savedSignature!!.asPlacementInk(),
            )
            graph.signaturePlacements.add(placement)
            val view = composeOverlay(graph, density)

            val ink = renderedInkBox(view)
            assertTrue("density=$density: the overlay must render the placed ink", ink != null)
            val expected = expectedInkBox(graph, placement)
            // OW-9: the measured ink frame == the user-space stroke mapped through the
            // ONE transform (±1 px: stroke cap + AA fringes).
            assertEquals("density=$density: ink left", expected.left.toFloat(), ink!!.left.toFloat(), 1.5f)
            assertEquals("density=$density: ink right", expected.right.toFloat(), ink.right.toFloat(), 1.5f)
            assertEquals("density=$density: ink top", expected.top.toFloat(), ink.top.toFloat(), 1.5f)
            assertEquals("density=$density: ink bottom", expected.bottom.toFloat(), ink.bottom.toFloat(), 1.5f)

            // A REAL finger drag on the surface (the production pan path):
            // DOWN..MOVE..UP → panBy → afterScrollChanged → AppGraph's
            // onScrollChanged hook bumps surfaceFrame → the overlay RECOMPOSES (the
            // same path every pan/zoom takes in production). The re-rendered ink must
            // sit at the NEW transform position — a skipped child would still draw
            // the pre-drag offsets.
            dragSurface(graph, dxPx = 0f, dyPx = -60f)
            shadowOf(android.os.Looper.getMainLooper()).idleFor(100, java.util.concurrent.TimeUnit.MILLISECONDS)

            val after = renderedInkBox(view)
            assertTrue("density=$density: the item must still render after the scroll", after != null)
            val expectedAfter = expectedInkBox(graph, placement)
            assertEquals("density=$density: recomposed ink top", expectedAfter.top.toFloat(), after!!.top.toFloat(), 1.5f)
            assertEquals("density=$density: recomposed ink bottom", expectedAfter.bottom.toFloat(), after.bottom.toFloat(), 1.5f)
            assertTrue(
                "density=$density: the item must MOVE with the scroll (stale-layout skip class)",
                kotlin.math.abs(after.top - ink.top) > 1f,
            )
        }
    }
}
