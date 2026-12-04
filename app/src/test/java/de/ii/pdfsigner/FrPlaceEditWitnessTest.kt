package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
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
import de.ii.pdfsigner.ui.app.placementsToDraw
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
 * FR-1 + FR-2 witnesses (client 2026-12-01; chain exec-9cd04a49 + FR-6 amendment
 * exec-89d4eda1, lane FR-PLACE-EDIT) — END-TO-END over the PRODUCTION wiring (real
 * tap dispatch on an attached, laid-out surface, the default saveShareFactory):
 *
 * - W-HIT: the browse tap hit-order — free texts FIRST (OW-88, untouched), then the
 *   TOPMOST signature placement, before tools/fields; a tap elsewhere changes nothing.
 * - W-EDIT: tap on a FINALIZED placement re-enters S04b with THAT placement active;
 *   drag + pinch edit the draft; Done REPLACES the committed index (count/order
 *   preserved) and the ink snapshot identity is preserved (never re-stamped, FR-3).
 * - W-DELETE: Delete removes exactly the TAPPED index — with duplicate-valued
 *   placements the OTHER equal entry survives (index-based, never value-based).
 * - W-CANCEL: Cancel/Back ROLL BACK an existing edit (the original placement object
 *   survives) and DISCARD a new draft; the machine stays reusable afterwards.
 * - W-SUPPRESS: while a draft edit is active the ORIGINAL's browse ink is suppressed
 *   (the pure overlay seam [placementsToDraw] pins it) and the contract state is
 *   untouched until Done/Delete.
 * - W-RESTORE: the edited placement (its index in the committed list) survives a
 *   cold restore roundtrip through the persisted WIP session.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class FrPlaceEditWitnessTest {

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

    private val appContext get() = RuntimeEnvironment.getApplication()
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

    // ---- fixtures (the Fr3GraphSnapshotWitnessTest harness) ----------------------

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

    private fun openDoc(): AppGraph {
        val session = freshSession()
        val graph = AppGraph(
            appContext,
            DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(session.pageCount), session.mediaBoxes)
                surface.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, 1080, 1920)
            },
        )
        graph.injectSessionForTesting(session, uri(), freshPrepared())
        idleMain()
        return graph
    }

    private val sigA: SavedSignature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(0f, 0f, 3f),
                    StrokePoint(40f, 6f, 4f),
                    StrokePoint(80f, -2f, 3f),
                ),
                colorArgb = 0xFF1D4ED8.toInt(),
                baseWidth = 3f,
            ),
        ),
    )

    /**
     * The tap-to-insert S04b flow: stored signature → tap → Done.
     * FR-17: the production "Place on page" AUTO-places (no page tap —
     * Fr17AutoPlaceWitnessTest); this witness keeps the TAP-to-insert entry through
     * its test seam, so the tapped positions its gestures start from stay exact.
     */
    private fun placeStoredSignature(graph: AppGraph, at: PdfPoint) {
        graph.setSavedSignatureForTesting(sigA)
        graph.beginPlacementForTesting(sigA)
        tapAt(graph, at)
        assertNotNull("the tap must insert a placement", graph.activePlacement)
        graph.finalizePlacement()
        idleMain()
    }

    // ---- event synthesis (real dispatch on the production surface) ---------------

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

    /** A single-finger drag by ([dxPx], [dyPx]) SCREEN pixels from [user]. */
    private fun dragFrom(graph: AppGraph, user: PdfPoint, dxPx: Float, dyPx: Float) {
        val (sx, sy) = screenOf(graph, user)
        val t0 = SystemClock.uptimeMillis()
        var t = t0
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, sx, sy, 0))
        val steps = 8
        for (i in 1..steps) {
            SystemClock.sleep(16)
            t = SystemClock.uptimeMillis()
            graph.surface.dispatchTouchEvent(
                MotionEvent.obtain(
                    t0, t, MotionEvent.ACTION_MOVE,
                    sx + dxPx * i / steps, sy + dyPx * i / steps,
                    0,
                ),
            )
        }
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, sx + dxPx, sy + dyPx, 0))
        idleMain()
    }

    /**
     * Pinch spans derived from the framework's own scaling constants (the
     * SignaturePlacementInputTest discipline): Robolectric runs the REAL
     * ScaleGestureDetector, which only begins past `scaledMinimumScalingSpan`.
     */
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

    /** Precondition helper: is [user] inside [placement]'s rendered screen bounds? */
    private fun insidePlacementScreenBounds(graph: AppGraph, placement: SignaturePlacement, user: PdfPoint): Boolean {
        val transform = graph.surface.surfaceTransform!!
        val ink = placement.ink ?: return false
        val bounds = SignatureGeometry.placedBounds(ink, placement)
        var minX = Float.MAX_VALUE; var maxX = -Float.MAX_VALUE
        var minY = Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        for (c in listOf(
            PdfPoint(bounds.left, bounds.bottom), PdfPoint(bounds.right, bounds.bottom),
            PdfPoint(bounds.right, bounds.top), PdfPoint(bounds.left, bounds.top),
        )) {
            val (x, y) = transform.userToScreen(placement.page, c)
            if (x < minX) minX = x
            if (x > maxX) maxX = x
            if (y < minY) minY = y
            if (y > maxY) maxY = y
        }
        val (sx, sy) = transform.userToScreen(0, user)
        return sx in minX..maxX && sy in minY..maxY
    }

    // ---------------------------------------------------------------- W-EDIT (FR-1 headline)

    @Test
    fun `tap on a finalized placement re-enters S04b with that placement active and Done replaces the index`() {
        val graph = openDoc()
        placeStoredSignature(graph, PdfPoint(150f, 650f))
        placeStoredSignature(graph, PdfPoint(400f, 500f))
        assertEquals(AppMode.Browse, graph.mode)
        val first = graph.signaturePlacements[0]
        val second = graph.signaturePlacements[1]
        val secondInk = second.ink

        // FR-1: the tap on the FINALIZED second placement re-enters S04b with THAT
        // placement active — the draft IS the committed object (own ink, never the
        // live store), and the edit bookkeeping tracks its committed index.
        tapAt(graph, PdfPoint(400f, 500f))
        assertEquals("the tap re-enters the placement mode (S04b)", AppMode.SignPlace, graph.mode)
        assertEquals("the draft is the TAPPED placement", 1, graph.editingPlacementIndex)
        assertEquals(second, graph.activePlacement)
        assertTrue("the draft carries the placement's OWN ink snapshot", graph.activePlacement!!.ink === secondInk)

        // FR-2 §3 (suppression seam) while the draft is live:
        assertEquals(
            "the original's browse ink is suppressed while its draft is active",
            listOf(first, graph.activePlacement),
            placementsToDraw(graph.signaturePlacements, graph.activePlacement, true, graph.editingPlacementIndex),
        )
        assertEquals(
            "the contract state still holds BOTH committed placements until Done",
            2,
            graph.docState!!.signaturePlacements.size,
        )

        // Drag + pinch the draft (real dispatch through the production router).
        dragFrom(graph, PdfPoint(400f, 500f), dxPx = 100f, dyPx = 40f)
        val dragged = graph.activePlacement!!
        assertTrue("the draft moved with the finger (x: ${dragged.position.x})", dragged.position.x > 400f)
        pinchAt(graph, dragged.position, span0 = minScalingSpan, span1 = 2f * minScalingSpan)
        val pinched = graph.activePlacement!!
        assertTrue("the pinch rescaled the draft (scale: ${pinched.scale})", pinched.scale > 1.2f)

        // FR-2: Done REPLACES the tracked index — the list count, the first
        // placement and the ink identity are preserved (never re-stamped, FR-3).
        graph.finalizePlacement()
        assertEquals(AppMode.Browse, graph.mode)
        assertEquals("the list count is preserved (replace, not append)", 2, graph.signaturePlacements.size)
        assertTrue("the untouched placement keeps its list slot", graph.signaturePlacements[0] === first)
        val edited = graph.signaturePlacements[1]
        assertTrue("the edited placement stayed at ITS index", edited.position.x > 400f && edited.scale > 1.2f)
        assertTrue("the ink snapshot identity is preserved through the edit", edited.ink === secondInk)
        assertNull("the edit bookkeeping is cleared after Done", graph.editingPlacementIndex)
        assertEquals("the contract state carries the edit", edited, graph.docState!!.signaturePlacements[1])
    }

    // ---------------------------------------------------------------- W-HIT (hit order)

    @Test
    fun `hit order - free text wins over an overlapping placement, topmost placement wins, elsewhere unchanged`() {
        val graph = openDoc()
        placeStoredSignature(graph, PdfPoint(150f, 650f))
        placeStoredSignature(graph, PdfPoint(160f, 650f)) // overlaps the first
        val first = graph.signaturePlacements[0]
        val second = graph.signaturePlacements[1]

        // (a) TOPMOST placement wins: both placements' bounds contain (160, 650) —
        // the LAST list entry (the draw order's top) is the one re-edited.
        val overlapPoint = PdfPoint(160f, 650f)
        assertTrue(insidePlacementScreenBounds(graph, first, overlapPoint))
        assertTrue(insidePlacementScreenBounds(graph, second, overlapPoint))
        tapAt(graph, overlapPoint)
        assertEquals(AppMode.SignPlace, graph.mode)
        assertEquals("the TOPMOST (last-drawn) placement wins", 1, graph.editingPlacementIndex)
        assertEquals(second, graph.editingPlacementOriginal)
        graph.cancelPlacementEdit()
        assertEquals(AppMode.Browse, graph.mode)
        assertTrue("the rollback kept the original object", graph.signaturePlacements[1] === second)

        // (b) Free text FIRST (OW-88, untouched): an item overlapping the placement
        // is selected — never the placement.
        graph.placeFreeText(0, PdfPoint(150f, 650f))
        graph.commitFreeText()
        val item = graph.freeTexts.first()
        val frame = graph.freeTextFrameRectFor(item)!!
        // A tap point inside BOTH the free-text frame and the placement's bounds.
        val transform = graph.surface.surfaceTransform!!
        val (tapX, tapY) = transform.userToScreen(0, PdfPoint(155f, 650.5f))
        val insideFrame = tapX >= frame.left && tapX <= frame.right && tapY >= frame.top && tapY <= frame.bottom
        assertTrue(
            "precondition: the tap point is inside the free-text frame ($tapX,$tapY vs $frame)",
            insideFrame,
        )
        assertTrue(
            "precondition: the tap point is inside the placement's bounds",
            insidePlacementScreenBounds(graph, second, PdfPoint(155f, 650.5f)),
        )
        tapAt(graph, PdfPoint(155f, 650.5f))
        assertEquals("the free text wins over the overlapping placement (OW-88)", AppMode.FreeText, graph.mode)
        assertNull("no placement edit started", graph.editingPlacementIndex)
        graph.commitFreeText()

        // (c) A tap ELSEWHERE (no item, no placement) changes nothing: no edit starts,
        // the list is untouched, the mode stays browse-routing (pre-existing behaviour).
        tapAt(graph, PdfPoint(500f, 100f))
        assertFalse("no placement edit starts elsewhere", graph.mode == AppMode.SignPlace)
        assertNull(graph.editingPlacementIndex)
        assertEquals("the committed list is untouched", listOf(first, second), graph.signaturePlacements.toList())
        if (graph.mode != AppMode.Browse) graph.exitToBrowse() // a field tap keeps its own routing
    }

    // ---------------------------------------------------------------- W-DELETE (FR-2)

    @Test
    fun `delete removes exactly the tapped index even with duplicate-valued placements`() {
        val graph = openDoc()
        // Two structurally IDENTICAL placements (same position, scale, ink) — a
        // value-based delete would kill an arbitrary one; the index must decide.
        placeStoredSignature(graph, PdfPoint(300f, 300f))
        placeStoredSignature(graph, PdfPoint(300f, 300f))
        assertEquals(graph.signaturePlacements[0], graph.signaturePlacements[1])
        val first = graph.signaturePlacements[0]
        val second = graph.signaturePlacements[1]

        // The tap hits both; the topmost (index 1) is the one edited and deleted.
        tapAt(graph, PdfPoint(300f, 300f))
        assertEquals(AppMode.SignPlace, graph.mode)
        assertEquals(1, graph.editingPlacementIndex)
        graph.deleteActivePlacement()

        assertEquals(AppMode.Browse, graph.mode)
        assertEquals("exactly ONE entry removed (the tapped index)", 1, graph.signaturePlacements.size)
        assertTrue("the OTHER equal-valued entry survives (delete-by-index)", graph.signaturePlacements[0] === first)
        assertEquals("the contract state follows", 1, graph.docState!!.signaturePlacements.size)
        assertNull(graph.editingPlacementIndex)

        // The machine stays reusable: the surviving placement can be re-edited.
        tapAt(graph, PdfPoint(300f, 300f))
        assertEquals(AppMode.SignPlace, graph.mode)
        assertEquals(0, graph.editingPlacementIndex)
        assertTrue(graph.signaturePlacements[0] === first)
        graph.cancelPlacementEdit()
    }

    // ---------------------------------------------------------------- W-CANCEL (FR-2/FR-4)

    @Test
    fun `cancel and back roll an existing edit back and discard a new draft`() {
        val graph = openDoc()
        placeStoredSignature(graph, PdfPoint(150f, 650f))
        val original = graph.signaturePlacements[0]

        // (a) The internal cancel path ROLLS BACK an existing edit: the draft moved,
        // the committed list never did — the original placement object survives.
        tapAt(graph, PdfPoint(150f, 650f))
        assertEquals(AppMode.SignPlace, graph.mode)
        dragFrom(graph, PdfPoint(150f, 650f), dxPx = 120f, dyPx = 0f)
        assertTrue("the draft moved under the finger", graph.activePlacement!!.position.x > 150f)
        assertEquals(original, graph.signaturePlacements[0]) // the list was never mutated
        graph.cancelPlacementEdit()
        assertEquals(AppMode.Browse, graph.mode)
        assertTrue("rollback: the original placement object is restored at its index", graph.signaturePlacements[0] === original)
        assertNull(graph.editingPlacementIndex)
        assertNull(graph.activePlacement)

        // (b) The existing Back exit (backAction → exitToBrowse) rolls back too.
        tapAt(graph, PdfPoint(150f, 650f))
        dragFrom(graph, PdfPoint(150f, 650f), dxPx = -120f, dyPx = 0f)
        assertTrue(graph.activePlacement!!.position.x < 150f)
        graph.backAction()!!.invoke()
        idleMain()
        assertEquals(AppMode.Browse, graph.mode)
        assertTrue("Back = rollback: the original object survives", graph.signaturePlacements[0] === original)
        assertEquals(original.position, graph.signaturePlacements[0].position)

        // (c) A NEW draft is DISCARDED (the committed list is untouched) and the
        // machine stays reusable afterwards (no stale draft blocks the next insert).
        graph.beginPlacementForTesting(sigA)
        tapAt(graph, PdfPoint(400f, 500f))
        assertNotNull("a new draft was inserted", graph.activePlacement)
        assertNull("a new draft is not an edit", graph.editingPlacementIndex)
        dragFrom(graph, PdfPoint(400f, 500f), dxPx = 60f, dyPx = 0f)
        graph.cancelPlacementEdit()
        assertEquals(AppMode.Browse, graph.mode)
        assertEquals("the new draft was discarded — nothing appended", 1, graph.signaturePlacements.size)
        // Reusable: the next placement session inserts cleanly (no stale phase).
        graph.beginPlacementForTesting(sigA)
        tapAt(graph, PdfPoint(400f, 500f))
        assertNotNull("the machine inserts after a cancelled draft", graph.activePlacement)
        graph.finalizePlacement()
        assertEquals(2, graph.signaturePlacements.size)
    }

    // ---------------------------------------------------------------- W-SUPPRESS (FR-2 §3)

    @Test
    fun `the original placement is suppressed while its draft is active and restored after`() {
        val graph = openDoc()
        placeStoredSignature(graph, PdfPoint(150f, 650f))
        placeStoredSignature(graph, PdfPoint(400f, 500f))
        val first = graph.signaturePlacements[0]
        val second = graph.signaturePlacements[1]

        tapAt(graph, PdfPoint(400f, 500f))
        assertEquals(1, graph.editingPlacementIndex)
        // The pure overlay seam: only the draft of the edited placement renders —
        // the ORIGINAL at index 1 is suppressed (no double rendering).
        assertEquals(
            listOf(first, graph.activePlacement),
            placementsToDraw(graph.signaturePlacements, graph.activePlacement, true, 1),
        )
        // The other placements keep rendering (only the edited one is suppressed).
        assertEquals(
            listOf(second, graph.activePlacement),
            placementsToDraw(graph.signaturePlacements, graph.activePlacement, true, 0),
        )
        // A new draft suppresses nothing.
        assertEquals(
            listOf(first, second),
            placementsToDraw(graph.signaturePlacements, null, false, null),
        )

        graph.cancelPlacementEdit()
        assertEquals(
            "after cancel both committed placements render again",
            listOf(first, second),
            placementsToDraw(graph.signaturePlacements, graph.activePlacement, graph.mode == AppMode.SignPlace, graph.editingPlacementIndex),
        )
    }

    // ---------------------------------------------------------------- W-RESTORE (persistence)

    @Test
    fun `the edited index survives a cold restore roundtrip`() {
        val graph1 = openDoc()
        placeStoredSignature(graph1, PdfPoint(150f, 650f))
        placeStoredSignature(graph1, PdfPoint(400f, 500f))
        val first = graph1.signaturePlacements[0]
        val secondInk = graph1.signaturePlacements[1].ink

        // Re-edit the SECOND placement: drag + Done (replace at index 1).
        tapAt(graph1, PdfPoint(400f, 500f))
        dragFrom(graph1, PdfPoint(400f, 500f), dxPx = 100f, dyPx = 60f)
        graph1.finalizePlacement()
        val edited = graph1.signaturePlacements[1]
        assertTrue(edited.position.x > 400f)
        assertTrue("session.pss persisted the edit", sessionFile.isFile)
        assertEquals(2, graph1.signaturePlacements.size)

        // Cold restart: a FRESH graph (init re-arms the persisted WIP) rehydrates
        // the document — the edited placement must survive at ITS index.
        val graph2 = AppGraph(appContext, DocumentSurface(appContext))
        graph2.injectSessionForTesting(freshSession(), uri(), freshPrepared())
        idleMain()

        assertEquals("both placements restored", 2, graph2.signaturePlacements.size)
        assertEquals("the untouched placement kept its index 0", first, graph2.signaturePlacements[0])
        assertEquals(
            "the edited placement survived the roundtrip at ITS index (position + scale)",
            edited,
            graph2.signaturePlacements[1],
        )
        assertTrue(
            "the placement's OWN ink snapshot survived the roundtrip",
            edited.ink === secondInk && graph2.signaturePlacements[1].ink == secondInk,
        )
    }
}
