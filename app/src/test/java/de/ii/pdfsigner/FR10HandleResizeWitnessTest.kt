package de.ii.pdfsigner

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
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
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppMode
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.app.PlacementFrameOverlay
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * FR-10 HANDLE-RESIZE witness (L2, deputy ruling option A, CD-25-64): the S04b
 * corner handles were VISUAL-ONLY — the painted discs had no pointerInput, so the
 * client's natural resize gesture (single-finger drag of a corner handle, the one
 * the old hint text even described) was a guaranteed no-op (reports/FR10_DIAG.md).
 *
 * Wiring under test (all PRODUCTION code): PlacementFrame.kt adds a transparent
 * hit area per painted handle (no visual change) → PdfSignerApp's
 * [PlacementFrameOverlay] → [de.ii.pdfsigner.ui.document.signature.PlacementHandleRescale]
 * → the SAME beginRescale/rescaleBy/endRescale machine the pinch path drives
 * (SignaturePlacementController, band + MediaBox clamps untouched).
 *
 * - W-HANDLE-FRESH: a handle drag on a JUST-INSERTED draft (real Compose pointer
 *   dispatch on the composed overlay) drives a rescale — scale grows > 1.2 and the
 *   OPPOSITE corner stays put (corner-anchored scaling from the dragged corner).
 * - W-HANDLE-REACT: the same on a RE-ACTIVATED placement (the FR-1 resume path),
 *   with the committed list untouched while the draft rescales (FR-1/FR-2).
 * - W-PINCH-INTACT: the two-finger pinch path (SignaturePlacementInput — byte-
 *   unchanged by this lane) STILL resizes the re-activated placement on top of the
 *   handle drag (the pre-existing green witness FrPlaceEditWitnessTest.kt:341-356
 *   stays green alongside this one).
 * - W-HANDLE-AUTO (FR-17): the same handle drag on an AUTO-placed draft — the
 *   PRODUCTION "Place on page" entry, no page tap (S04b opens in the handles state).
 *   The tap-to-insert entry stays exercised through the test seam
 *   (AppGraph.beginPlacementForTesting) by W-HANDLE-FRESH / W-HANDLE-REACT.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Fr10HandleResizeWitnessTest {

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
            assertNotNull("fixtures/out not found above ${File(".").absolutePath}", found)
            formPdfPath = File(found, "form.pdf").toPath()
        }
    }

    private val appContext: Context get() = RuntimeEnvironment.getApplication()
    private val sessionFile get() = File(appContext.filesDir, "session.pss")
    private val signatureFile get() = File(appContext.filesDir, "signature.sig")

    @Before
    fun cleanSlate() {
        SaveShareTestSupport.initPortAssets()
        sessionFile.delete()
        signatureFile.delete()
        File(appContext.filesDir, "save_target.txt").delete()
    }

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    // ---- fixtures (the FrPlaceEditWitnessTest harness) --------------------------

    private class NoTiles(override val pageCount: Int) : de.ii.pdfsigner.core.TileSource {
        override fun requestTile(
            request: de.ii.pdfsigner.core.TileRequest,
            onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit,
        ) = onReady(null)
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

    /** The witness viewport == FrPlaceEditWitnessTest's surface (1080×1920 px). */
    private val viewportW = 1080
    private val viewportH = 1920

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

    /**
     * A 60×40 pt L-shaped stroke — big enough that the frame's on-screen diagonal
     * (~90+ px at the fit scale) makes an unambiguous handle-drag target.
     */
    private val sigA: SavedSignature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(0f, 0f, 4f),
                    StrokePoint(60f, 0f, 4f),
                    StrokePoint(60f, 40f, 4f),
                ),
                colorArgb = 0xFF1D4ED8.toInt(),
                baseWidth = 4f,
            ),
        ),
    )

    /**
     * The tap-to-insert S04b flow: stored signature → tap → (no finalize: draft).
     * FR-17: the production "Place on page" AUTO-places (no page tap —
     * Fr17AutoPlaceWitnessTest); this witness keeps the TAP-to-insert entry through
     * its test seam, so the tapped positions its gestures start from stay exact.
     */
    private fun insertDraft(graph: AppGraph, at: PdfPoint) {
        graph.setSavedSignatureForTesting(sigA)
        graph.beginPlacementForTesting(sigA)
        tapAt(graph, at)
        assertNotNull("the tap must insert a placement", graph.activePlacement)
    }

    /** The production S04b insert + commit flow: stored signature → tap → Done. */
    private fun placeStoredSignature(graph: AppGraph, at: PdfPoint) {
        insertDraft(graph, at)
        graph.finalizePlacement()
        idleMain()
    }

    // ---- event synthesis (real dispatch, FrPlaceEditWitnessTest discipline) -----

    private fun screenOf(graph: AppGraph, user: PdfPoint): Pair<Float, Float> {
        val (sx, sy) = graph.surface.surfaceTransform!!.userToScreen(0, user)
        return Pair(sx, sy)
    }

    private fun tapAt(graph: AppGraph, user: PdfPoint) {
        val (sx, sy) = screenOf(graph, user)
        var t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, sx, sy, 0))
        SystemClock.sleep(40)
        t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, sx, sy, 0))
        idleMain()
    }

    /** The minimum two-finger span the REAL ScaleGestureDetector begins past. */
    private val minScalingSpan: Float
        get() = 4f * ViewConfiguration.get(appContext).scaledMinimumScalingSpan

    private fun pinchAt(graph: AppGraph, user: PdfPoint, span0: Float, span1: Float) {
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
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, fx - span0 / 2f, fy, 0),
        )
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(
                t0, t, MotionEvent.ACTION_POINTER_DOWN or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2, props, coords(span0), 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
            ),
        )
        val steps = 10
        for (i in 1..steps) {
            SystemClock.sleep(16)
            t = SystemClock.uptimeMillis()
            val span = span0 + (span1 - span0) * i / steps
            graph.surface.dispatchTouchEvent(
                MotionEvent.obtain(
                    t0, t, MotionEvent.ACTION_MOVE,
                    2, props, coords(span), 0, 0, 1f, 1f, 0, 0,
                    android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
                ),
            )
        }
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(
                t0, t, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2, props, coords(span1), 0, 0, 1f, 1f, 0, 0,
                android.view.InputDevice.SOURCE_TOUCHSCREEN, 0,
            ),
        )
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, fx + span1 / 2f, fy, 0),
        )
        idleMain()
    }

    // ---- real Compose composition of the PRODUCTION placement-frame overlay ----

    /**
     * The FreeTextOverlayRenderWitnessTest harness: real composition of
     * [PlacementFrameOverlay] (the PRODUCTION frame + handle wiring) in a bare
     * ComponentActivity at density 3 — the composed overlay covers the SAME
     * 1080×1920 px viewport the surface maps into, so a pointer dispatched on the
     * ComposeView at the surface's screen coordinates lands on the real hit areas.
     */
    private fun composeFrameOverlay(graph: AppGraph): View {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view, ViewGroup.LayoutParams(viewportW, viewportH))
        view.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                    Box(Modifier.size((viewportW / 3f).dp, (viewportH / 3f).dp)) {
                        PlacementFrameOverlay(graph)
                    }
                }
            }
        }
        idleMain()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, viewportW, viewportH)
        idleMain()
        return view
    }

    /** The placement's frame rect in SCREEN px (the overlay's own mapping, OW-9):
     * `[0]=left, [1]=top, [2]=right, [3]=bottom` (screen y-down). */
    private fun frameRectPx(graph: AppGraph, placement: SignaturePlacement): FloatArray {
        val transform = graph.surface.surfaceTransform!!
        val ink = placement.ink ?: error("the placement carries no ink snapshot")
        val bounds = SignatureGeometry.placedBounds(ink, placement)
        val tl = transform.userToScreen(placement.page, PdfPoint(bounds.left, bounds.top))
        val br = transform.userToScreen(placement.page, PdfPoint(bounds.right, bounds.bottom))
        return floatArrayOf(
            minOf(tl.first, br.first),
            minOf(tl.second, br.second),
            maxOf(tl.first, br.first),
            maxOf(tl.second, br.second),
        )
    }

    /**
     * A real single-finger drag of a painted corner handle: DOWN exactly on the
     * corner (the hit area centres on it), MOVEs outward along the frame diagonal,
     * UP — real Compose pointer dispatch on the composed overlay.
     */
    private fun dragCornerHandle(
        view: View,
        fromX: Float,
        fromY: Float,
        dx: Float,
        dy: Float,
    ) {
        val t0 = SystemClock.uptimeMillis()
        view.dispatchTouchEvent(MotionEvent.obtain(t0, t0, MotionEvent.ACTION_DOWN, fromX, fromY, 0))
        val steps = 8
        for (i in 1..steps) {
            SystemClock.sleep(16)
            view.dispatchTouchEvent(
                MotionEvent.obtain(
                    t0, SystemClock.uptimeMillis(), MotionEvent.ACTION_MOVE,
                    fromX + dx * i / steps, fromY + dy * i / steps, 0,
                ),
            )
        }
        SystemClock.sleep(16)
        view.dispatchTouchEvent(
            MotionEvent.obtain(t0, SystemClock.uptimeMillis(), MotionEvent.ACTION_UP, fromX + dx, fromY + dy, 0),
        )
        idleMain()
    }

    /** Grips the bottom-right handle and drags it ~60% of the diagonal outward. */
    private fun dragBottomRightHandle(graph: AppGraph, view: View) {
        val frame = frameRectPx(graph, graph.activePlacement!!)
        val diagonalX = frame[2] - frame[0]
        val diagonalY = frame[3] - frame[1]
        val diagonal = kotlin.math.sqrt(diagonalX * diagonalX + diagonalY * diagonalY)
        val drag = 0.6f * diagonal
        dragCornerHandle(
            view,
            frame[2], frame[3],
            diagonalX / diagonal * drag, diagonalY / diagonal * drag,
        )
    }

    // ---------------------------------------------------------------- W-HANDLE-FRESH

    @Test
    fun `handle drag on a FRESH placement rescales it and keeps the opposite corner fixed`() {
        val graph = openDoc()
        insertDraft(graph, PdfPoint(300f, 400f)) // mid-page: no MediaBox clamp on a 1.6× growth
        val draft = graph.activePlacement!!
        assertEquals("precondition: a fresh draft inserts at natural size", 1f, draft.scale, 0.001f)
        val boundsBefore = SignatureGeometry.placedBounds(draft.ink!!, draft)

        val view = composeFrameOverlay(graph)
        dragBottomRightHandle(graph, view)

        val after = graph.activePlacement!!
        assertTrue(
            "the handle drag drove beginRescale/rescaleBy (scale=${after.scale})",
            after.scale > 1.2f,
        )
        val boundsAfter = SignatureGeometry.placedBounds(after.ink!!, after)
        // Corner-anchored scaling from the dragged corner: the OPPOSITE (top-left)
        // corner stays put; the dragged side grows.
        assertEquals("the opposite corner's left stays fixed", boundsBefore.left, boundsAfter.left, 0.1f)
        assertEquals("the opposite corner's top stays fixed", boundsBefore.top, boundsAfter.top, 0.1f)
        assertTrue(
            "the dragged corner moved outward (right: ${boundsBefore.right} → ${boundsAfter.right})",
            boundsAfter.right > boundsBefore.right,
        )
        // User space is y-up: the frame's screen bottom-right corner is the user-space
        // (right, MINIMUM-y) corner — growing away from the anchor DROPS that value.
        assertTrue(
            "the dragged corner moved outward (user bottom dropped: ${boundsBefore.bottom} → ${boundsAfter.bottom})",
            boundsAfter.bottom < boundsBefore.bottom,
        )
    }

    // ---------------------------------------------------------------- W-HANDLE-REACT + W-PINCH-INTACT

    @Test
    fun `handle drag on a RE-ACTIVATED placement rescales and the pinch still resizes`() {
        val graph = openDoc()
        placeStoredSignature(graph, PdfPoint(300f, 400f))
        assertEquals(AppMode.Browse, graph.mode)

        // FR-1 resume path: the tap on the FINALIZED placement re-enters S04b with
        // THAT placement active — the handle wiring must work on it too.
        tapAt(graph, PdfPoint(300f, 400f))
        assertEquals(AppMode.SignPlace, graph.mode)
        assertEquals(0, graph.editingPlacementIndex)
        val draft = graph.activePlacement!!
        assertEquals(1f, draft.scale, 0.001f)
        val boundsBefore = SignatureGeometry.placedBounds(draft.ink!!, draft)

        val view = composeFrameOverlay(graph)
        dragBottomRightHandle(graph, view)

        val afterDrag = graph.activePlacement!!
        assertTrue(
            "the handle drag rescaled the RE-ACTIVATED placement (scale=${afterDrag.scale})",
            afterDrag.scale > 1.2f,
        )
        val boundsAfter = SignatureGeometry.placedBounds(afterDrag.ink!!, afterDrag)
        assertEquals("the opposite corner's left stays fixed", boundsBefore.left, boundsAfter.left, 0.1f)
        assertEquals("the opposite corner's top stays fixed", boundsBefore.top, boundsAfter.top, 0.1f)
        // FR-1/FR-2 protection: the committed list is untouched while the draft
        // rescales (Done replaces, the draft never mutates the entry in place).
        assertEquals(1f, graph.signaturePlacements[0].scale, 0.001f)

        // W-PINCH-INTACT: the two-finger pinch path (byte-unchanged by this lane)
        // STILL resizes the same placement — real two-finger dispatch on the
        // surface, the FrPlaceEditWitnessTest discipline.
        val scaleBeforePinch = afterDrag.scale
        pinchAt(graph, afterDrag.position, span0 = minScalingSpan, span1 = 2f * minScalingSpan)
        val afterPinch = graph.activePlacement!!
        assertTrue(
            "the pinch still resizes after the handle wiring (scale=${afterPinch.scale})",
            afterPinch.scale > scaleBeforePinch * 1.2f,
        )
    }

    // ---------------------------------------------------------------- W-HANDLE-AUTO (FR-17)

    @Test
    fun `handle drag on an AUTO-placed draft (FR-17 production Place on page, no page tap) rescales it`() {
        val graph = openDoc()
        // The PRODUCTION "Place on page" entry (S04c: the STORED signature): FR-17
        // places it at once — centred in the bottom third of the current page — and
        // S04b opens in the handles state without any page tap.
        graph.setSavedSignatureForTesting(sigA)
        graph.placeSavedSignature()
        val draft = graph.activePlacement ?: error("FR-17: the signature must be placed without a page tap")
        assertEquals(0, draft.page)
        assertEquals(SignatureGeometry.autoPlacementPoint(graph.surface.mediaBoxes[0]), draft.position)
        assertEquals("precondition: a fresh draft inserts at natural size", 1f, draft.scale, 0.001f)

        val view = composeFrameOverlay(graph)
        dragBottomRightHandle(graph, view)

        val after = graph.activePlacement!!
        assertTrue(
            "the corner-handle drag rescaled the AUTO-placed draft (scale=${after.scale})",
            after.scale > 1.2f,
        )
    }
}
