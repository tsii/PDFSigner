package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppMode
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.app.autoPanExcessPx
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * FR-16 witnesses (lane L2, reports/FR16_IMPL.md): the zoom band, the double-tap toggle, the
 * transient-chrome signal and the G3 auto-pan arithmetic — over the PRODUCTION surface
 * transform + gesture layer (real touch dispatch on a laid-out 1080×1920 surface, the
 * Fr11JumpHarnessTest discipline) and the PRODUCTION graph seams.
 *
 * UX_FR16 contracts pinned: Z2 (floor = fit-width, ceiling 400 %), Z3 (double-tap toggles
 * fit ↔ 200 %, never over widgets/fields), Z5 (slider inside the band, readout = % of fit),
 * Z6 (a fresh document opens at fit-width), C2/C4 (chrome hides only for a > 100 ms two-pointer
 * gesture, only in Browse), G3 (the auto-pan rule on live bounds, re-verified at the taller window).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Fr16ZoomBandWitnessTest {

    companion object {
        private lateinit var formPdfPath: Path

        @BeforeClass
        @JvmStatic
        fun locateFixtures() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var found: File? = null
            while (dir != null) {
                val candidate = File(dir, "fixtures/out")
                if (File(candidate, "form.pdf").isFile) {
                    found = candidate
                    break
                }
                dir = dir.parentFile
            }
            assertNotNull("fixtures/out not found", found)
            formPdfPath = File(found, "form.pdf").toPath()
        }
    }

    private val appContext get() = RuntimeEnvironment.getApplication()
    private val viewportW = 1080
    private val viewportH = 1920

    @Before
    fun cleanSlate() {
        SaveShareTestSupport.initPortAssets()
        File(appContext.filesDir, "session.pss").delete()
        File(appContext.filesDir, "signature.sig").delete()
    }

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    // ---------------------------------------------------------------- pure transform band

    @Test
    fun `Z2 - the floor is fit-width - below it is refused - inside the absolute envelope`() {
        val layout = PageLayout(FakeDocumentPages.MEDIA_BOXES) // widest page 841.89 pt
        val t = SurfaceTransform(layout).apply { setViewport(1080f, 1920f) }
        t.reset()
        val fit = 1080f / layout.docWidth
        assertEquals(fit, t.scale, 1e-4f)
        assertEquals("fit-width IS 100 %", 100, t.zoomPercent)
        assertEquals(fit, t.fitScale, 1e-6f)
        // Below the floor: refused (the page never renders narrower than the window).
        assertEquals(fit, t.clampToZoomBand(0.5f), 1e-6f)
        assertEquals(fit, t.clampToZoomBand(fit * 0.75f), 1e-6f)
        // In band: untouched.
        assertEquals(fit * 2f, t.clampToZoomBand(fit * 2f), 1e-6f)
        // The absolute envelope still bounds the floor (a tiny viewport must not fall below MIN_SCALE).
        val tiny = SurfaceTransform(layout).apply { setViewport(100f, 100f) }
        tiny.reset()
        assertEquals(SurfaceTransform.MIN_SCALE, tiny.fitScale, 1e-6f)
        assertEquals(SurfaceTransform.MIN_SCALE, tiny.clampToZoomBand(0.01f), 1e-6f)
        // Percent readout tracks the scale relative to fit.
        t.zoomAt(540f, 960f, t.clampToZoomBand(fit * 2f))
        assertEquals(200, t.zoomPercent)
        t.zoomAt(540f, 960f, t.clampToZoomBand(fit * 4f))
        assertEquals(400, t.zoomPercent)
    }

    @Test
    fun `Z2 - the ceiling is 400 percent of fit-width - beyond it clamps - inside the absolute envelope`() {
        val layout = PageLayout(FakeDocumentPages.MEDIA_BOXES)
        val t = SurfaceTransform(layout).apply { setViewport(1080f, 1920f) }
        t.reset()
        val fit = 1080f / layout.docWidth
        assertEquals(4f * fit, t.zoomCeiling, 1e-4f)
        assertEquals("400 % of fit, not the old x24", 4f * fit, t.clampToZoomBand(1000f), 1e-4f)
        assertEquals(4f * fit, t.clampToZoomBand(fit * 4.5f), 1e-4f)
        assertEquals(4f * fit, t.clampToZoomBand(SurfaceTransform.MAX_SCALE), 1e-4f)
        // In band: untouched; below the floor: refused.
        assertEquals(fit * 2f, t.clampToZoomBand(fit * 2f), 1e-6f)
        assertEquals(fit, t.clampToZoomBand(0.5f), 1e-6f)
        // The absolute envelope still bounds the ceiling (a huge viewport must not exceed MAX_SCALE).
        val huge = SurfaceTransform(layout).apply { setViewport(50000f, 50000f) }
        huge.reset()
        assertEquals(SurfaceTransform.MAX_SCALE, huge.fitScale, 1e-4f)
        assertEquals(SurfaceTransform.MAX_SCALE, huge.zoomCeiling, 1e-4f)
        assertEquals(SurfaceTransform.MAX_SCALE, huge.clampToZoomBand(1000f), 1e-4f)
        // The absolute API itself is unchanged (S04b placement bounds read it): x24 still accepted there.
        t.setScale(24f)
        assertEquals("setScale keeps its absolute contract", 24f, t.scale, 1e-4f)
    }

    // ---------------------------------------------------------------- harness (the FR-11/FR-7 pattern)

    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: de.ii.pdfsigner.core.TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) = onReady(null)
        override fun cancel(request: de.ii.pdfsigner.core.TileRequest) {}
    }

    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(FileDescriptor::class.java)
            .newInstance(FileInputStream(File("/dev/null")).fd)

    private fun uri(): Uri = Uri.parse(formPdfPath.toUri().toString())

    private fun opener() = UriStreamOpener { coreUri ->
        ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
    }

    private fun freshSession(): RealDocumentSession {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri().toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    private fun freshPrepared(): OpenedDocument {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri().toString()))
        val formsEngine = PdfBoxFormEngine()
        return OpenedDocument(
            fields = formsEngine.enumerateFields(document),
            initialValues = formsEngine.readFieldValues(document),
            freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
        )
    }

    private fun openDoc(): AppGraph {
        val session = freshSession()
        val graph = AppGraph(
            appContext,
            DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(session.pageCount), session.mediaBoxes)
                surface.measure(
                    View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, viewportW, viewportH)
            },
        )
        graph.injectSessionForTesting(session, uri(), freshPrepared())
        idleMain()
        return graph
    }

    private fun screenOf(graph: AppGraph, user: PdfPoint, page: Int = 0): Pair<Float, Float> =
        graph.surface.surfaceTransform!!.userToScreen(page, user)

    private val minScalingSpan: Float
        get() = 4f * ViewConfiguration.get(appContext).scaledMinimumScalingSpan

    /**
     * A point on page 0 that lies in NO widget AND is a FEASIBLE zoom anchor for the ×2 toggle:
     * [SurfaceTransform.zoomAt] keeps the tapped doc point fixed only while the target scroll stays
     * inside the document — for the ONE-page form fixture at 200 % (2.566 px/pt) the document
     * offers just 841.89 − 1920/2.566 = 93.6 pt of travel, so the anchor must sit in the top
     * `187 pt` band and the left `348 pt` column; scanned from the page's top-left margin.
     */
    private fun emptyPoint(graph: AppGraph): PdfPoint {
        val box = graph.surface.mediaBoxes[0]
        var y = box.top - 6f
        while (y > box.top - 150f) {
            var x = box.left + 6f
            while (x < box.left + 300f) {
                val p = PdfPoint(x, y)
                if (graph.fields.none { f -> f.widgets.any { w -> w.pageIndex == 0 && p.x >= w.rect.left && p.x <= w.rect.right && p.y >= w.rect.bottom && p.y <= w.rect.top } }) return p
                x += 9f
            }
            y -= 7f
        }
        error("no empty anchor point in the top band of page 0")
    }

    private fun tapOnce(graph: AppGraph, sx: Float, sy: Float, downTime: Long): Long {
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, sx, sy, 0))
        SystemClock.sleep(40)
        val up = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(downTime, up, MotionEvent.ACTION_UP, sx, sy, 0))
        return up
    }

    /** A REAL double-tap (second DOWN within the framework's double-tap timeout of the first UP). */
    private fun doubleTap(graph: AppGraph, sx: Float, sy: Float) {
        val firstDown = SystemClock.uptimeMillis()
        tapOnce(graph, sx, sy, firstDown)
        SystemClock.sleep(40)
        val secondDown = SystemClock.uptimeMillis()
        assertTrue("harness: inside the double-tap window", secondDown - firstDown < ViewConfiguration.getDoubleTapTimeout().toLong())
        tapOnce(graph, sx, sy, secondDown)
        idleMain()
    }

    private fun idleFor(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(ms))

    /**
     * A REAL two-pointer pinch through the framework's ScaleGestureDetector (SDK 34 source,
     * `onTouchEvent` ACTION_MOVE): the gesture BEGINS on the first move whose span deviates more
     * than the span slop (8 dp) from the pointer-down span, and that event's span becomes the
     * reference (`mCurrSpan = mPrevSpan = span` before `onScaleBegin`). The harness therefore
     * puts the two pointers down at HALF [span0] and opens with a move to [span0]: the reference
     * is exactly [span0], so the stepping maps 1:1 (×2 span = ×2 zoom). Each step idles the
     * paused main looper for [stepSleepMs] (Robolectric runs delayed messages only when the clock
     * is driven; 0 = no clock advance at all) and then reports through [onStep].
     */
    private fun pinchAt(graph: AppGraph, user: PdfPoint, span0: Float, span1: Float, steps: Int, stepSleepMs: Long, onStep: () -> Unit = {}) {
        val (fx, fy) = screenOf(graph, user)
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
        val source = android.view.InputDevice.SOURCE_TOUCHSCREEN
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fx - span0 / 4f, fy, 0))
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t0, t, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, props, coords(span0 / 2f), 0, 0, 1f, 1f, 0, 0, source, 0),
        )
        // The opening move: crosses the span slop → onScaleBegin with reference span == span0.
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t0, t, MotionEvent.ACTION_MOVE, 2, props, coords(span0), 0, 0, 1f, 1f, 0, 0, source, 0),
        )
        for (i in 1..steps) {
            if (stepSleepMs > 0) idleFor(stepSleepMs)
            t = SystemClock.uptimeMillis()
            val span = span0 + (span1 - span0) * i / steps
            graph.surface.dispatchTouchEvent(
                MotionEvent.obtain(t0, t, MotionEvent.ACTION_MOVE, 2, props, coords(span), 0, 0, 1f, 1f, 0, 0, source, 0),
            )
            onStep()
        }
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t0, t, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 2, props, coords(span1), 0, 0, 1f, 1f, 0, 0, source, 0),
        )
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, fx + span1 / 2f, fy, 0))
        idleMain()
    }

    // ---------------------------------------------------------------- Z2 / Z5 / Z6 over the surface

    @Test
    fun `Z6 - a freshly opened document sits at fit-width and the graph readout says 100 percent`() {
        val graph = openDoc()
        val t = graph.surface.surfaceTransform!!
        assertEquals("initial mode = fit-width", t.fitScale, t.scale, 1e-4f)
        assertEquals(100, graph.zoomPercent)
        assertEquals(100, graph.surface.zoomPercent)
    }

    @Test
    fun `Z2 - a real pinch-out below fit-width is refused at the floor - the page never renders narrower than the window`() {
        val graph = openDoc()
        val fit = graph.surface.surfaceTransform!!.scale
        pinchAt(graph, PdfPoint(300f, 700f), span0 = 4f * minScalingSpan, span1 = minScalingSpan, steps = 10, stepSleepMs = 16)
        assertEquals("scale stays at fit-width", fit, graph.surface.surfaceTransform!!.scale, 1e-4f)
        assertEquals(100, graph.zoomPercent)
        // Zooming IN again resumes from fit at once (no dead travel through the refused range).
        pinchAt(graph, PdfPoint(300f, 700f), span0 = minScalingSpan, span1 = 2f * minScalingSpan, steps = 10, stepSleepMs = 16)
        assertEquals("resumes to 200 %", 200, graph.surface.surfaceTransform!!.zoomPercent)
        assertEquals("the graph readout follows the single transform", 200, graph.zoomPercent)
    }

    @Test
    fun `Z2 - a real pinch beyond 400 percent of fit-width clamps at the ceiling - 3 x 2 gives 400, a 4th pinch changes nothing`() {
        val graph = openDoc()
        repeat(3) { pinchAt(graph, PdfPoint(300f, 700f), span0 = minScalingSpan, span1 = 2f * minScalingSpan, steps = 10, stepSleepMs = 16) }
        val t = graph.surface.surfaceTransform!!
        assertEquals("ceiling 400 % of fit-width (UX_FR16 Z2)", 400, t.zoomPercent)
        assertEquals(4f * t.fitScale, t.scale, 1e-3f)
        assertEquals("the readout follows the single transform", 400, graph.zoomPercent)
        val scrollBefore = t.scrollY
        pinchAt(graph, PdfPoint(300f, 700f), span0 = minScalingSpan, span1 = 2f * minScalingSpan, steps = 10, stepSleepMs = 16)
        assertEquals("still 400 %", 400, t.zoomPercent)
        assertEquals("no drift at the ceiling", 4f * t.fitScale, t.scale, 1e-3f)
        // The double-tap returns to fit-width from the ceiling (tapped on an empty ON-SCREEN point).
        val (sx, sy) = onScreenEmptyPoint(graph)
        doubleTap(graph, sx, sy)
        assertEquals(100, graph.zoomPercent)
        assertEquals(t.fitScale, t.scale, 1e-4f)
        assertTrue("fit-width shows the page top again", t.scrollY <= scrollBefore + 0.01f)
    }

    @Test
    fun `Z3 - the double-tap's 200 percent sits inside the 400 percent ceiling - from 300 percent a double-tap goes back to fit`() {
        val graph = openDoc()
        graph.zoomToPercent(300)
        assertEquals(300, graph.zoomPercent)
        val (sx, sy) = onScreenEmptyPoint(graph)
        doubleTap(graph, sx, sy)
        assertEquals("not at fit -> fit", 100, graph.zoomPercent)
        doubleTap(graph, sx, sy)
        assertEquals("fit -> 200 % (below the ceiling)", 200, graph.zoomPercent)
        assertEquals(2f * graph.surface.surfaceTransform!!.fitScale, graph.surface.surfaceTransform!!.scale, 1e-3f)
    }

    /** A screen point (centre of a 60 px cell) that lies on page 0, inside the viewport, in no widget. */
    private fun onScreenEmptyPoint(graph: AppGraph): Pair<Float, Float> {
        val t = graph.surface.surfaceTransform!!
        for (sy in 30 until viewportH step 60) {
            for (sx in 30 until viewportW step 60) {
                val hit = t.screenToUser(sx.toFloat(), sy.toFloat()) ?: continue
                if (hit.page != 0) continue
                val overWidget = graph.fields.any { f ->
                    f.widgets.any { w -> w.pageIndex == 0 && hit.user.x >= w.rect.left && hit.user.x <= w.rect.right && hit.user.y >= w.rect.bottom && hit.user.y <= w.rect.top }
                }
                if (!overWidget) return sx.toFloat() to sy.toFloat()
            }
        }
        error("no empty on-screen point")
    }

    @Test
    fun `Z5 - the slider seam sets the zoom in percent of fit-width and clamps to the band`() {
        val graph = openDoc()
        val t = graph.surface.surfaceTransform!!
        graph.zoomToPercent(150)
        assertEquals(150, graph.zoomPercent)
        assertEquals(1.5f * t.fitScale, t.scale, 1e-3f)
        graph.zoomToPercent(400)
        assertEquals(400, graph.zoomPercent)
        graph.zoomToPercent(1000)
        assertEquals("ceiling 400 %", 400, graph.zoomPercent)
        assertEquals(4f * t.fitScale, t.scale, 1e-3f)
        graph.zoomToPercent(250)
        assertEquals(250, graph.zoomPercent)
        graph.zoomToPercent(0)
        assertEquals("floor = fit-width", 100, graph.zoomPercent)
        assertEquals(t.fitScale, t.scale, 1e-4f)
    }

    // ---------------------------------------------------------------- Z3 double-tap

    @Test
    fun `Z3 - a real double-tap on empty page toggles fit-width and 200 percent centred on the tap point`() {
        val graph = openDoc()
        val t = graph.surface.surfaceTransform!!
        val probe = emptyPoint(graph)
        val (sx, sy) = screenOf(graph, probe)
        // The probed point sits in the viewport (the toggle anchors on it).
        assertTrue(sx in 0f..viewportW.toFloat() && sy in 0f..viewportH.toFloat())
        doubleTap(graph, sx, sy)
        assertEquals("double-tap at fit → 200 %", 200, graph.zoomPercent)
        val (ax, ay) = screenOf(graph, probe)
        assertTrue("the tapped point stays under the finger (x)", abs(ax - sx) < 1.5f)
        assertTrue("the tapped point stays under the finger (y)", abs(ay - sy) < 1.5f)
        assertEquals(AppMode.Browse, graph.mode)
        doubleTap(graph, sx, sy)
        assertEquals("double-tap at 200 % → fit-width", 100, graph.zoomPercent)
        assertEquals(t.fitScale, t.scale, 1e-4f)
        // At 150 % (slider) the double-tap goes back to fit — "not at fit → fit".
        graph.zoomToPercent(150)
        doubleTap(graph, sx, sy)
        assertEquals(100, graph.zoomPercent)
    }

    @Test
    fun `Z3 - a double-tap over a checkbox toggles it once and never zooms - widgets consume the gesture`() {
        val graph = openDoc()
        val checkbox = graph.fields.first { it.type == FormFieldType.CHECKBOX }
        val widget = checkbox.widgets.first { it.pageIndex >= 0 }
        val centre = PdfPoint((widget.rect.left + widget.rect.right) / 2f, (widget.rect.bottom + widget.rect.top) / 2f)
        val before = (graph.fieldValues[checkbox.qualifiedName] as? FieldValue.Checkbox)?.checked ?: false
        val (sx, sy) = screenOf(graph, centre, widget.pageIndex)
        assertTrue("harness: the widget is on screen at fit-width", sy in 0f..viewportH.toFloat())
        doubleTap(graph, sx, sy)
        assertEquals("never zooms over a widget", 100, graph.zoomPercent)
        assertEquals("still Browse", AppMode.Browse, graph.mode)
        val after = (graph.fieldValues[checkbox.qualifiedName] as? FieldValue.Checkbox)?.checked ?: false
        assertTrue("the first tap toggled the checkbox", after != before)
        // A second double-tap toggles back exactly once (the second tap of a double-tap is
        // never a second single tap) and still never zooms.
        doubleTap(graph, sx, sy)
        assertEquals(100, graph.zoomPercent)
        assertEquals(before, (graph.fieldValues[checkbox.qualifiedName] as? FieldValue.Checkbox)?.checked ?: false)
    }

    @Test
    fun `Z3 - a double-tap over a text field opens its editor once and never zooms`() {
        val graph = openDoc()
        val textField = graph.fields.first { it.type == FormFieldType.TEXT }
        val widget = textField.widgets.first { it.pageIndex >= 0 }
        val centre = PdfPoint((widget.rect.left + widget.rect.right) / 2f, (widget.rect.bottom + widget.rect.top) / 2f)
        val (sx, sy) = screenOf(graph, centre, widget.pageIndex)
        assertTrue("harness: the widget is on screen at fit-width", sy in 0f..viewportH.toFloat())
        doubleTap(graph, sx, sy)
        assertEquals(AppMode.FieldEditor, graph.mode)
        assertEquals(textField.qualifiedName, graph.editingField!!.qualifiedName)
        assertEquals("never zooms over a field", 100, graph.zoomPercent)
    }

    // ---------------------------------------------------------------- C2 / C4 transient chrome

    @Test
    fun `C2 C3 - a two-pointer gesture longer than 100 ms hides the chrome only while it runs and returns at settle - Browse`() {
        val graph = openDoc()
        assertFalse(graph.chromeHidden)
        // 12 steps × 16 ms = 192 ms of gesture, sampled after every step: the signal must stay
        // false through the first 100 ms (steps 1–6 ≈ 96 ms) and be true from step 7 (≈ 112 ms)
        // until the last pointer lifts.
        val samples = mutableListOf<Boolean>()
        pinchAt(graph, PdfPoint(300f, 700f), span0 = minScalingSpan, span1 = 2f * minScalingSpan, steps = 12, stepSleepMs = 16) {
            samples.add(graph.chromeHidden)
        }
        assertEquals(12, samples.size)
        assertFalse("false while the gesture is younger than 100 ms: $samples", samples.take(6).any { it })
        assertTrue("true once the gesture has run > 100 ms: $samples", samples.drop(6).all { it })
        assertFalse("returned at settle (the fade itself is the chrome's job)", graph.chromeHidden)
    }

    @Test
    fun `C2 - a two-pointer gesture shorter than 100 ms never hides the chrome`() {
        val graph = openDoc()
        val samples = mutableListOf<Boolean>()
        pinchAt(graph, PdfPoint(300f, 700f), span0 = minScalingSpan, span1 = 2f * minScalingSpan, steps = 2, stepSleepMs = 0) {
            samples.add(graph.chromeHidden)
        }
        assertEquals("no clock advance → the 100 ms timer never fires: $samples", listOf(false, false), samples)
        assertFalse(graph.chromeHidden)
        // The zoom still happened (the signal is independent of the zoom).
        assertEquals(200, graph.zoomPercent)
    }

    @Test
    fun `C2 - a single-finger scroll never hides the chrome`() {
        val graph = openDoc()
        val (sx, sy) = screenOf(graph, PdfPoint(300f, 700f))
        val t0 = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, sx, sy, 0))
        for (i in 1..10) {
            idleFor(16)
            val t = SystemClock.uptimeMillis()
            graph.surface.dispatchTouchEvent(MotionEvent.obtain(t0, t, MotionEvent.ACTION_MOVE, sx, sy - 20f * i, 0))
            assertFalse("no hide during a 160 ms single-finger scroll", graph.chromeHidden)
        }
        val t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, sx, sy - 200f, 0))
        idleMain()
        assertFalse(graph.chromeHidden)
    }

    @Test
    fun `C4 - a long two-pointer gesture under an open sheet never hides the chrome`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(200f, 600f))
        graph.editSelectedFreeText("Sheet open")
        assertEquals(AppMode.FreeText, graph.mode)
        val samples = mutableListOf<Boolean>()
        pinchAt(graph, PdfPoint(300f, 100f), span0 = minScalingSpan, span1 = 2f * minScalingSpan, steps = 12, stepSleepMs = 16) {
            samples.add(graph.chromeHidden)
        }
        assertEquals("never hidden under the sheet, at any age of the gesture: $samples", listOf(false, false, false, false, false, false, false, false, false, false, false, false), samples)
        assertFalse(graph.chromeHidden)
        assertEquals("the pinch itself still zooms under the sheet (S06 fall-through regime)", 200, graph.zoomPercent)
    }

    // ---------------------------------------------------------------- G3 auto-pan (live bounds)

    @Test
    fun `G3 - the S08 auto-pan rule pans exactly the widget's overshoot below the sheet top at the FR-16 window`() {
        val density = 3f
        // The FR-16 master frame (412×916 dp): surface window top y 88, viewport 628 dp tall.
        val surfaceTop = (24f + 56f + FullWidthDimensions.PageTopGap.value) * density
        val viewportBottom = surfaceTop + (FullWidthDimensions.PageWindowHeight - FullWidthDimensions.PageTopGap).value * density
        assertEquals("716 dp on the master frame", 716f * density, viewportBottom, 0.01f)
        val margin = 8f * density
        // A widget whose bottom sits 40 dp above the viewport bottom (deep on the page).
        val widgetBottomInSurface = viewportBottom - surfaceTop - 40f * density
        // S05 sheet top at its master's y 430 (content-sized, no IME): the widget overshoots by …
        val sheetTop = 430f * density
        val excess = autoPanExcessPx(surfaceTop, widgetBottomInSurface, margin, sheetTop)
        assertEquals(716f * density - 40f * density + margin - sheetTop, excess, 0.01f)
        assertTrue("the rule demands a pan", excess > 0f)
        // After panning by -excess the widget's bottom + margin lands exactly on the sheet top.
        assertEquals(sheetTop, surfaceTop + (widgetBottomInSurface - excess) + margin, 0.01f)
        // IME-lifted sheet (higher top): a larger pan; a sheet below the widget: no pan.
        assertTrue(autoPanExcessPx(surfaceTop, widgetBottomInSurface, margin, 350f * density) > excess)
        assertTrue(autoPanExcessPx(surfaceTop, 100f * density, margin, sheetTop) < 0f)
        // The rule carries no chrome constant: the same widget on the pre-FR-16 window (top 140,
        // 480 tall) would pan differently — only the live bounds differ.
        val legacyTop = 140f * density
        val legacyBottom = legacyTop + 480f * density - 40f * density
        assertEquals(legacyBottom + margin - sheetTop, autoPanExcessPx(legacyTop, legacyBottom - legacyTop, margin, sheetTop), 0.01f)
    }

    // ---------------------------------------------------------------- source pins (production wiring)

    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "app").isDirectory) return dir
            dir = dir.parentFile
        }
        error("repo root not found")
    }

    private fun source(rel: String): String = File(repoRoot(), rel).readText()

    @Test
    fun `wiring - the S02 host feeds the zoom readout, the slider seam and the transient hide into the accepted chrome`() {
        val host = source("app/src/main/java/de/ii/pdfsigner/ui/app/PdfSignerApp.kt")
        val block = host.substring(host.indexOf("private fun SurfaceHostScreen"), host.indexOf("The real document surface embedded"))
        assertTrue(block.contains("zoomPercent = graph.zoomPercent"))
        assertTrue(block.contains("onZoomPercentChange = graph::zoomToPercent"))
        assertTrue(block.contains("chromeHidden = graph.chromeHidden"))
        // The auto-pan call site uses the ONE extracted rule (G3).
        assertTrue(host.contains("autoPanExcessPx(location[1].toFloat(), rect.bottom, with(density) { 8.dp.toPx() }, top)"))
    }

    @Test
    fun `wiring - the field editor auto-pan keeps the live-bounds rule and never a chrome constant`() {
        val host = source("app/src/main/java/de/ii/pdfsigner/ui/app/PdfSignerApp.kt")
        val block = host.substring(host.indexOf("private fun FieldEditorHost"), host.indexOf("S06 (free text)"))
        assertTrue(block.contains("sheetTop = it.boundsInWindow().top"))
        assertTrue(block.contains("graph.surface.getLocationInWindow(it)"))
        assertFalse("no page-window constant may enter the auto-pan", block.contains("PageWindowHeight") || block.contains("PageHeight"))
    }

    @Test
    fun `wiring - the chrome hide signal is gated to Browse in the graph and the double-tap hook is Browse-only`() {
        val graph = source("app/src/main/java/de/ii/pdfsigner/ui/app/AppGraph.kt")
        assertTrue(graph.contains("chromeHidden = active && mode == AppMode.Browse"))
        val regime = graph.substring(graph.indexOf("private fun applyInputRegime"), graph.indexOf("private fun exitAllModes"))
        assertEquals("the double-tap hook is armed in exactly one regime", 1, Regex("surface\\.onDoubleTap = ::handleBrowseDoubleTap").findAll(regime).count())
        assertTrue(regime.contains("if (mode != AppMode.Browse) chromeHidden = false"))
        val surface = source("app/src/main/java/de/ii/pdfsigner/ui/document/DocumentSurface.kt")
        assertTrue(surface.contains("t.clampToZoomBand(t.scale * detector.scaleFactor)"))
        // Z2: every user zoom path goes through the band (pinch, slider, double-tap).
        assertEquals(3, Regex("t\\.clampToZoomBand\\(").findAll(surface).count())
        assertTrue("the tile pipeline is untouched by the band: t.scale still feeds TileGrid.snapZoom", surface.contains("TileGrid.snapZoom(t.scale)"))
        assertTrue(surface.contains("CHROME_HIDE_GESTURE_MS = 100L"))
    }
}
