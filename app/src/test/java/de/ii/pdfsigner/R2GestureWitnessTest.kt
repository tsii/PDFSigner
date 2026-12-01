package de.ii.pdfsigner

import android.content.Context
import android.view.InputDevice
import android.view.MotionEvent
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppGraphHolder
import de.ii.pdfsigner.ui.app.AppMode
import de.ii.pdfsigner.ui.chrome.DocumentTool
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.signature.LoadResult
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementController
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementInput
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import ink.InkParameters
import ink.WidthProfile
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * R2-GESTURE witnesses (D-R1, deputy ruling A, orchestrator-implemented):
 *
 *  - DR-3: pinch arbitration — no active placement → the router hands multi-pointer
 *    events to the surface (doc zoom); active placement → the stream is claimed from
 *    the first POINTER_DOWN (surface zoom never starts on it); cancel stays clean.
 *    Probe-pinned (API-37 real detectors): the framework ScaleGestureDetector returns
 *    true for POINTER_DOWN even when onScaleBegin rejects — the old
 *    `scaleConsumed || gestureConsumed` claimed-and-dropped pinches in BOTH states.
 *  - DR-4: the S04c recapture flow — Sign with a stored signature shows the REVIEW
 *    variant; "Capture new" re-enters capture; "Place on page" places the STORED
 *    signature; the store keeps the one-signature invariant (save replaces).
 *  - DR-6: the velocity curve's half-speed is density-normalised into the physical
 *    signing band (the app's surface wiring), so real finger speeds produce a
 *    VISIBLE width spread; FR-6 (exec-89d4eda1) sharpens the same curve (min 0.22 /
 *    max 1.90 / exponent 1.5 / EMA 0.50) — the S03 preview wedge renders the SAME
 *    curve at preview scale (AppGraph.penPreviewInkParameters; the master is NOT
 *    amended, the wedge stays illustrative).
 */
@RunWith(RobolectricTestRunner::class)
class R2GestureWitnessTest {

    private val appContext: Context get() = RuntimeEnvironment.getApplication()

    private fun signature(color: Int = 0xFF1D4ED8.toInt()): SavedSignature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(StrokePoint(10f, 10f, 3f), StrokePoint(60f, 40f, 3f)),
                colorArgb = color,
                baseWidth = 3.5f,
            ),
        ),
    )

    /** The T10 seam: a PFD never read (the fake tile source replaces the renderer). */
    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(java.io.FileDescriptor::class.java)
            .newInstance(java.io.FileInputStream(java.io.File("/dev/null")).fd)

    // ------------------------------------------------------------------ DR-3: pinch arbitration

    private fun twoPointerEvent(action: Int, downTime: Long, t: Long): MotionEvent {
        val props = Array(2) { i ->
            MotionEvent.PointerProperties().apply { id = i + 1; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val coords = Array(2) { i ->
            MotionEvent.PointerCoords().apply { x = 100f + 40f * i; y = 200f + 30f * i; pressure = 1f }
        }
        return MotionEvent.obtain(downTime, t, action, 2, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0)
    }

    @Test
    fun `DR-3 arbitration - no placement hands the pinch to the surface, active placement claims it`() {
        val layout = PageLayout(listOf(PdfRect(0f, 0f, 612f, 792f)))
        val transform = SurfaceTransform(layout)
        val controller = SignaturePlacementController()
        val input = SignaturePlacementInput(appContext, transform, controller)

        val pointerDown =
            twoPointerEvent(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 0L, 50L)
        val twoPointerMove = twoPointerEvent(MotionEvent.ACTION_MOVE, 0L, 80L)

        // No placement active: the multi-pointer stream is NOT claimed — the surface's
        // own pinch zoom stays the owner (R2 brief: "none → doc zoom").
        assertFalse(
            "no active placement: the router must NOT claim the pinch (surface zooms)",
            input.onTouchEvent(pointerDown),
        )
        assertFalse(
            "no active placement: two-pointer moves are handed to the surface too",
            input.onTouchEvent(twoPointerMove),
        )

        // A placement becomes active: the multi-pointer stream is claimed from the
        // FIRST pointer-down — the surface's own zoom never starts on it (DR-3).
        controller.use(signature())
        controller.insertAt(PageHit(0, PdfPoint(50f, 50f)))
        assertNotNull("placement active", controller.activePlacement)
        assertTrue(
            "DR-3: with an active placement the multi-pointer stream is CLAIMED from the first POINTER_DOWN",
            input.onTouchEvent(pointerDown),
        )
        assertTrue(
            "DR-3: two-pointer moves during an active placement are claimed",
            input.onTouchEvent(twoPointerMove),
        )
        // Cancel stays clean: fed to the detector (scale ends -> endRescale), not claimed.
        val cancel = twoPointerEvent(MotionEvent.ACTION_CANCEL, 0L, 120L)
        assertFalse(
            "DR-3: ACTION_CANCEL is not claimed (clean for both consumers)",
            input.onTouchEvent(cancel),
        )
    }

    @Test
    fun `DR-3 RV-R2 P1 - a no-placement pinch never inserts a signature`() {
        val layout = PageLayout(listOf(PdfRect(0f, 0f, 612f, 792f)))
        val transform = SurfaceTransform(layout).apply { setViewport(1080f, 1920f) }
        val controller = SignaturePlacementController()
        val input = SignaturePlacementInput(appContext, transform, controller)
        val t = 0L

        // A pinch-zoom stream (the R2 brief's "none -> doc zoom" leg) begins with a
        // single DOWN... the router feeds the gesture detector (tap tracking starts)
        input.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 100f, 200f, 0))
        // ...then a second finger lands and the multi-pointer stream is handed to the
        // surface. The RV-R2 P1 risk: the gesture detector still saw the DOWN, so its
        // UP would fire onSingleTapUp -> insertAt (accidental signature).
        input.onTouchEvent(
            twoPointerEvent(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), t, t + 50),
        )
        input.onTouchEvent(twoPointerEvent(MotionEvent.ACTION_MOVE, t, t + 70))
        input.onTouchEvent(twoPointerEvent(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), t, t + 90))
        // The pinch's final single-pointer UP: must NOT produce a placement.
        input.onTouchEvent(MotionEvent.obtain(t, t + 120, MotionEvent.ACTION_UP, 140f, 200f, 0))
        assertFalse(
            "RV-R2 P1: a pinch-zoom stream must never insert a signature",
            controller.activePlacement != null,
        )
        // And a fresh tap afterwards still inserts (the suppression resets on DOWN).
        controller.use(signature())
        input.onTouchEvent(MotionEvent.obtain(t, t + 200, MotionEvent.ACTION_DOWN, 100f, 200f, 0))
        input.onTouchEvent(MotionEvent.obtain(t, t + 260, MotionEvent.ACTION_UP, 100f, 200f, 0))
        assertNotNull(
            "fresh tap after a pinch still inserts by tap",
            controller.activePlacement,
        )
    }

    @Test
    fun `DR-3 RV-R2 P2 - the post-pinch remainder does not jump-move the placement`() {
        val layout = PageLayout(listOf(PdfRect(0f, 0f, 612f, 792f)))
        val transform = SurfaceTransform(layout)
        val controller = SignaturePlacementController()
        val input = SignaturePlacementInput(appContext, transform, controller)
        val t = 0L

        // Active placement, then a pinch, then leftover single-finger moves: the
        // gesture detector's anchor is the PRE-pinch DOWN — feeding it the remainder
        // would fire onScroll with a huge stale delta (one-shot jump).
        controller.use(signature())
        controller.insertAt(PageHit(0, PdfPoint(300f, 400f)))
        val before = controller.activePlacement!!.position
        input.onTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, 300f, 400f, 0))
        input.onTouchEvent(
            twoPointerEvent(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), t, t + 50),
        )
        input.onTouchEvent(twoPointerEvent(MotionEvent.ACTION_MOVE, t, t + 70))
        input.onTouchEvent(twoPointerEvent(MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), t, t + 90))
        // Leftover single-finger moves far away: suppressed, not fed to the detector.
        for (dt in 100..130 step 10) {
            input.onTouchEvent(MotionEvent.obtain(t, t + dt, MotionEvent.ACTION_MOVE, 260f, 360f, 0))
        }
        assertEquals(
            "RV-R2 P2: no stale-anchor jump-move after a pinch",
            before,
            controller.activePlacement!!.position,
        )
    }

    @Test
    fun `DR-3 RV-R2 P2 - the surface does not pan from an unanchored mid-stream handoff`() {
        // The surface half of the P2 guard: the DR-3 arbitration hands multi-pointer
        // streams to the surface WITHOUT their ACTION_DOWN (claimed by the router or
        // by the placement); an unanchored onScroll would jump-pan from the previous
        // stream's position. Same injection harness as AppInteractionModesTest.
        de.ii.pdfsigner.saveshare.SaveShareTestSupport.initPortAssets()
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var root: File? = null
        while (dir != null) {
            if (File(dir, "fixtures/out/form.pdf").isFile) { root = dir; break }
            dir = dir.parentFile
        }
        assertNotNull("fixtures/out not found", root)
        val pdf = root!!.resolve("fixtures/out/form.pdf")
        class NoTiles(override val pageCount: Int) : de.ii.pdfsigner.core.TileSource {
            override fun requestTile(request: de.ii.pdfsigner.core.TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) = onReady(null)
            override fun cancel(request: de.ii.pdfsigner.core.TileRequest) {}
        }
        val source = de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource(
            de.ii.pdfsigner.pdfbox.UriStreamOpener { uri ->
                java.io.ByteArrayInputStream(java.nio.file.Files.readAllBytes(java.nio.file.Path.of(uri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(de.ii.pdfsigner.core.Uri("file://${pdf.absolutePath}"))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        val session = de.ii.pdfsigner.ui.document.real.RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
        val graph = de.ii.pdfsigner.ui.app.AppGraph(
            appContext,
            DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(document.pageCount), mediaBoxes)
                surface.measure(
                    android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
                    android.view.View.MeasureSpec.makeMeasureSpec(1920, android.view.View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, 1080, 1920)
            },
        )
        graph.injectSessionForTesting(
            session,
            android.net.Uri.parse("file://${pdf.absolutePath}"),
            de.ii.pdfsigner.ui.app.OpenedDocument(
                fields = emptyList(),
                initialValues = emptyMap(),
                freeTextEngine = de.ii.pdfsigner.freetext.FreeTextEngine(
                    de.ii.pdfsigner.pdfbox.freeTextDefaults(document.pdf),
                ),
            ),
        )
        org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()

        val transform = graph.surface.surfaceTransform ?: error("no transform")
        val before = transform.scrollX
        // An UNANCHORED two-pointer handoff (router-claimed DOWN, POINTER_DOWN onward
        // handed to the surface): MOVEs must not pan the document.
        val props = Array(2) { i ->
            MotionEvent.PointerProperties().apply { id = i + 1; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val coords = Array(2) { i ->
            MotionEvent.PointerCoords().apply { x = 200f + 100f * i; y = 400f; pressure = 1f }
        }
        graph.surface.dispatchTouchEvent(
            twoPointerEvent(MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT), 0L, 50L),
        )
        for (dt in 60..120 step 20) {
            graph.surface.dispatchTouchEvent(
                MotionEvent.obtain(0L, dt.toLong(), MotionEvent.ACTION_MOVE, 2, props, coords, 0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0),
            )
        }
        assertEquals(
            "RV-R2 P2: unanchored mid-stream MOVEs do not pan the document",
            before,
            graph.surface.surfaceTransform!!.scrollX,
        )
    }

    // ------------------------------------------------------------------ DR-4: S04c recapture

    @Test
    fun `DR-4 recapture - review variant, capture-new, place-saved, one-signature invariant`() {
        val files = appContext.filesDir
        File(files, "signature.sig").delete()
        File(files, "session.pss").delete()
        val holderField = AppGraphHolder::class.java.getDeclaredField("graph")
        holderField.isAccessible = true
        holderField.set(null, null)
        val graph = AppGraphHolder.get(appContext)

        // First-time path unchanged: no stored signature → Sign enters the CLASSIC
        // capture (not the review variant).
        graph.onToolSelect(DocumentTool.Sign)
        assertEquals(AppMode.SignCapture, graph.mode)
        assertFalse("no stored signature: classic capture (no review variant)", graph.captureRecapturing)
        graph.exitToBrowse()

        // Simulate the stored signature (the review variant keys on it).
        val first = signature()
        graph.signatureStore.save(first)
        graph.setSavedSignatureForTesting(first)

        // DR-4: Sign with a stored signature → the REVIEW variant (not placement!).
        graph.onToolSelect(DocumentTool.Sign)
        assertEquals(AppMode.SignCapture, graph.mode)
        assertFalse(
            "stored signature + no recapture: the REVIEW variant (S04c) shows",
            graph.captureRecapturing,
        )
        assertEquals("the review keeps the saved signature", first, graph.savedSignature)

        // "Capture new": re-enters the classic capture flow.
        graph.startRecapture()
        assertTrue("Capture new sets the recapturing variant", graph.captureRecapturing)
        assertFalse("recapture starts clean (no ink)", graph.captureHasInk)

        // "Place on page" (review variant): places the STORED signature.
        graph.onToolSelect(DocumentTool.Sign) // re-entry resets the flag
        assertFalse(graph.captureRecapturing)
        graph.placeSavedSignature()
        assertEquals(
            "Place on page (S04c) enters placement with the STORED signature",
            AppMode.SignPlace,
            graph.mode,
        )
        graph.exitToBrowse()

        // One-signature invariant: the store holds ONE signature; save replaces.
        val second = signature(0xFF000000.toInt())
        graph.signatureStore.save(second)
        val loaded = graph.signatureStore.load() as LoadResult.Saved
        assertEquals("save replaces: the store holds the SECOND signature", second, loaded.signature)
    }

    // ------------------------------------------------------------------ DR-6: velocity band

    @Test
    fun `DR-6 - the wired pen carries the FR-6 expressive curve at the density-normalised half-speed`() {
        val density = appContext.resources.displayMetrics.density
        val surface = DocumentSurface(appContext)
        val paramsMethod = DocumentSurface::class.java.getDeclaredMethod("penInkParameters")
        paramsMethod.isAccessible = true
        val params = paramsMethod.invoke(surface) as InkParameters
        assertEquals(
            "halfWidthSpeed = 630 dp/s x density (physical signing band, DR-6)",
            630f * density,
            params.halfWidthSpeed,
            0.01f,
        )
        // FR-6 (planner exec-89d4eda1): the expressive velocity curve — pinned from the
        // PRODUCTION factory (not the module defaults).
        assertEquals("FR-6 minWidthRatio", 0.22f, params.minWidthRatio, 0.0001f)
        assertEquals("FR-6 maxWidthRatio", 1.90f, params.maxWidthRatio, 0.0001f)
        assertEquals("FR-6 contrastExponent", 1.5f, params.contrastExponent, 0.0001f)
        assertEquals("FR-6 speedSmoothing (EMA)", 0.50f, params.speedSmoothing, 0.0001f)
    }

    @Test
    fun `DR-6 - the physical signing band yields the FR-6 visible width spread`() {
        // At density 3.0 (the client device class): the width at a slow deliberate
        // stroke (3 cm/s) vs a fast flick (25 cm/s) must differ by >= 2.8x — the FR-6
        // expressive curve (min 0.22 / max 1.90 / exponent 1.5 / EMA 0.50) sharpens
        // the old 1.8x spread to ~2.97x (planner exec-89d4eda1, DR-6 witness amended).
        val density = 3.0f
        val profile = WidthProfile(
            InkParameters(
                baseThickness = 10f,
                halfWidthSpeed = 630f * density,
                minWidthRatio = 0.22f,
                maxWidthRatio = 1.90f,
                contrastExponent = 1.5f,
                speedSmoothing = 0.50f,
            ),
        )
        fun cmPerSec(cm: Float) = cm * density * 160f / 2.54f // cm/s -> px/s at density
        val slow = profile.widthAt(cmPerSec(3f))
        val fast = profile.widthAt(cmPerSec(25f))
        assertTrue(
            "FR-6: slow stroke visibly wider than fast (slow=$slow fast=$fast, ratio=${slow / fast})",
            slow / fast >= 2.8f,
        )
    }

    @Test
    fun `DR-6 fallback - degenerate streams never crash and hold the defined defaults`() {
        // All-duplicate timestamps: the filter holds the previous speed; the profile
        // maps zero/non-finite to the zero-speed width. The defined fallback (T4a's
        // unit battery pins the filter itself; this pins the APP parameter path).
        val density = appContext.resources.displayMetrics.density
        val profile = WidthProfile(
            InkParameters(
                baseThickness = 10f,
                halfWidthSpeed = 630f * density,
                minWidthRatio = 0.22f,
                maxWidthRatio = 1.90f,
                contrastExponent = 1.5f,
                speedSmoothing = 0.50f,
            ),
        )
        val zeroSpeedWidth = profile.widthAt(0f)
        val nanWidth = profile.widthAt(Float.NaN)
        assertEquals("non-finite speed -> zero-speed width (defined fallback)", zeroSpeedWidth, nanWidth, 0.001f)
        assertTrue(zeroSpeedWidth > 0f)
    }
}
