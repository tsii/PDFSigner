package de.ii.pdfsigner

import android.content.Context
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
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
import de.ii.pdfsigner.ui.app.AppSessionStorage
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignaturePlacementController.Phase
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import de.ii.pdfsigner.ui.document.signature.asPlacementInk
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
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
 * FR-17 AUTO-PLACE witness (client order 2026-12-04, the FINAL change): "When the
 * user taps Sign and then 'Place on page', the signature shall appear centered in the
 * bottom third of the page — WITHOUT requiring the user to first tap on the PDF."
 *
 * All PRODUCTION code under test, on the FrPlaceEditWitnessTest / FR-10 harness: the
 * real [DocumentSurface] (1080×1920 px, the single transform, real touch dispatch)
 * and the real [AppGraph] entry points ([AppGraph.placeSavedSignature] = the S04c
 * "Place on page", [AppGraph.finalizePlacement] = Done).
 *
 * - W-AUTO-PLACE: "Place on page" inserts the STORED signature at once — on the page
 *   the viewport shows at commit time, at the FR-17 anchor (page middle x, middle of
 *   the bottom-third band), natural size, no rotation, its OWN ink snapshot — with
 *   NO touch event dispatched, and the real transform maps it there on screen.
 * - W-AUTO-STATE: S04b opens in the handles state — the very state a tapped insert
 *   produces (compared against a REAL-tap twin); a later page tap inserts nothing;
 *   drag still moves and the pinch still rescales the signature (real dispatch);
 *   Done commits it.
 * - W-SESSION: Done carries the auto placement into the contract state and the WIP
 *   session exactly like a tapped placement (a REAL tap at the same page point).
 * - W-FALLBACK: without page geometry nothing is guessed — the tap-to-insert entry
 *   stays available (the machine opens idle).
 *
 * Harness note (deliberate): this class composes NO ComposeView. The shared
 * Robolectric JVM delivers Compose recomposition frames to the FIRST composing class
 * only (reproduced in this lane: a second composing class never runs effects, so the
 * corner-handle hit areas of SignaturePlacementFrame — sized in a recomposition fed
 * by onSizeChanged — stay empty). The corner-handle drag on the AUTO-placed draft is
 * therefore witnessed inside the Compose harness that owns the production frame
 * overlay: Fr10HandleResizeWitnessTest, W-HANDLE-AUTO.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Fr17AutoPlaceWitnessTest {

    companion object {
        private lateinit var fixturesDir: File

        @BeforeClass
        @JvmStatic
        fun locateFixtures() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var found: File? = null
            while (dir != null) {
                val candidate = File(dir, "fixtures/out")
                if (File(candidate, "form.pdf").isFile && File(candidate, "multipage.pdf").isFile) {
                    found = candidate
                    break
                }
                dir = dir.parentFile
            }
            assertNotNull("fixtures/out not found above ${File(".").absolutePath}", found)
            fixturesDir = requireNotNull(found)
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

    private fun pdfPath(name: String): Path = File(fixturesDir, name).toPath()

    private fun uri(name: String): Uri = Uri.parse(pdfPath(name).toUri().toString())

    private fun opener() = UriStreamOpener { coreUri ->
        ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
    }

    private fun freshSession(name: String): RealDocumentSession {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri(name).toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    private fun freshPrepared(name: String): OpenedDocument {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri(name).toString()))
        val formsEngine = PdfBoxFormEngine()
        return OpenedDocument(
            fields = formsEngine.enumerateFields(document),
            initialValues = formsEngine.readFieldValues(document),
            freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
        )
    }

    /** The witness viewport == the family's surface (1080×1920 px, fit-width A4). */
    private val viewportW = 1080
    private val viewportH = 1920

    private fun openDoc(name: String = "form.pdf"): AppGraph =
        openSession(name, freshSession(name))

    /** C2 consumer witness: the real AppGraph/session path over custom wide-page geometry. */
    private fun openDocWithMediaBoxes(name: String, mediaBoxes: List<PdfRect>): AppGraph {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri(name).toString()))
        return openSession(
            name,
            RealDocumentSession(
                document = document,
                mediaBoxes = mediaBoxes,
                pfd = dummyPfd(),
                tileSourceOverride = NoTiles(mediaBoxes.size),
            ),
        )
    }

    private fun openSession(name: String, session: RealDocumentSession): AppGraph {
        val graph = AppGraph(
            appContext,
            DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(session.mediaBoxes.size), session.mediaBoxes)
                surface.measure(
                    View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, viewportW, viewportH)
            },
        )
        graph.injectSessionForTesting(session, uri(name), freshPrepared(name))
        idleMain()
        return graph
    }

    /**
     * C2 R5: a wide-page NON-ALIGNED rest. Page 3's aligned stop is 100 pt above the viewport
     * top; the old top-edge exception would report page 3 (index 2), while the chosen rule's
     * centre page is page 4 (index 3). Returns the explicitly computed centre page.
     */
    private fun scrollWideToNonAlignedCentrePage(graph: AppGraph): Int {
        graph.surface.scrollToPage(2, smooth = false)
        idleMain()
        val t = graph.surface.surfaceTransform!!
        graph.surface.panSurfaceBy(0f, -100f * t.scale)
        idleMain()
        val centre = t.layout.pageAtDocY(t.scrollY + t.visibleDocH / 2f)
        assertEquals("precondition: non-aligned wide-page rest", 3, centre)
        assertEquals(
            "the old top-edge page is different at this rest",
            2,
            t.layout.pageAtDocY(t.scrollY + de.ii.pdfsigner.ui.document.surface.SurfaceTransform.TOP_EDGE_SLACK_PX),
        )
        assertEquals("the chosen rule is the centre rule here", centre, t.currentPage())
        return centre
    }

    /** A 60×40 pt L-shaped stroke (the FR-10 witness signature; 64×44 pt natural ink). */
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

    /** The FR-17 anchor of [page] in the OPEN document's own geometry. */
    private fun autoAnchor(graph: AppGraph, page: Int): PdfPoint =
        SignatureGeometry.autoPlacementPoint(graph.surface.mediaBoxes[page])

    // ---- event synthesis (real dispatch on the production surface) ---------------

    private fun screenOf(graph: AppGraph, page: Int, user: PdfPoint): Pair<Float, Float> =
        graph.surface.surfaceTransform!!.userToScreen(page, user)

    private fun tapAt(graph: AppGraph, user: PdfPoint, page: Int = 0) {
        val (sx, sy) = screenOf(graph, page, user)
        var t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, sx, sy, 0))
        SystemClock.sleep(40)
        t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, sx, sy, 0))
        idleMain()
    }

    /** A single-finger drag by ([dxPx], [dyPx]) SCREEN pixels from [user] (page 0). */
    private fun dragFrom(graph: AppGraph, user: PdfPoint, dxPx: Float, dyPx: Float) {
        val (sx, sy) = screenOf(graph, 0, user)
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

    /** The minimum two-finger span the REAL ScaleGestureDetector begins past. */
    private val minScalingSpan: Float
        get() = 4f * ViewConfiguration.get(appContext).scaledMinimumScalingSpan

    /** A REAL two-finger pinch at a user-space focus on page 0 ([span0] → [span1]). */
    private fun pinchAt(graph: AppGraph, user: PdfPoint, span0: Float, span1: Float) {
        val (fx, fy) = screenOf(graph, 0, user)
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
                InputDevice.SOURCE_TOUCHSCREEN, 0,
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
                    InputDevice.SOURCE_TOUCHSCREEN, 0,
                ),
            )
        }
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(
                t0, t, MotionEvent.ACTION_POINTER_UP or (1 shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
                2, props, coords(span1), 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_TOUCHSCREEN, 0,
            ),
        )
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t0, t, MotionEvent.ACTION_UP, fx + span1 / 2f, fy, 0),
        )
        idleMain()
    }

    /**
     * The frame rect the PRODUCTION overlay lays out for [placement] — exactly what
     * `PdfSignerApp.PlacementFrameOverlay` computes (the placement's own-snapshot
     * bounds mapped through the single transform) — in SCREEN px:
     * `[0]=left, [1]=top, [2]=right, [3]=bottom` (screen y-down).
     */
    private fun overlayFrameRectPx(graph: AppGraph, placement: SignaturePlacement): FloatArray {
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

    /** The shape of the W-S04b contract placement the production entry must produce. */
    private fun expectedPlacement(graph: AppGraph, page: Int): SignaturePlacement = SignaturePlacement(
        page = page,
        position = autoAnchor(graph, page),
        scale = 1f,
        rotationDegrees = 0f,
        ink = sigA.asPlacementInk(),
    )

    // ---------------------------------------------------------------- W-AUTO-PLACE

    @Test
    fun `W-AUTO-PLACE - Place on page places the stored signature centred in the bottom third of the page the viewport shows, with no page tap`() {
        val graph = openDoc("multipage.pdf") // 6 pages, A4
        val target = 2
        // The viewport shows page 3 (0-based 2): the quick jump's aligned stop.
        graph.surface.scrollToPage(target, smooth = false)
        idleMain()
        assertEquals("precondition: the viewport shows page $target", target, graph.surface.currentPage)
        val transform = graph.surface.surfaceTransform!!
        // … the very page a tap in the middle of the viewport resolves to (the tap flow's rule).
        assertEquals(target, transform.screenToUserOnCenteredPage(viewportW / 2f)!!.page)

        // "Place on page" (S04c: the STORED signature) — and NOTHING else: no touch event.
        graph.setSavedSignatureForTesting(sigA)
        graph.placeSavedSignature()

        assertEquals("S04b (SignPlace) opens", AppMode.SignPlace, graph.mode)
        val draft = graph.activePlacement
        assertNotNull("FR-17: the signature is placed WITHOUT a page tap", draft)
        draft!!
        assertEquals("on the page the viewport shows at commit time", target, draft.page)
        assertEquals("at the FR-17 anchor of that page", autoAnchor(graph, target), draft.position)
        assertEquals(1f, draft.scale, 0f) // OW-1 natural size
        assertEquals(0f, draft.rotationDegrees, 0f)
        assertEquals("the STORED signature's ink, as the placement's OWN snapshot (FR-3)", sigA.asPlacementInk(), draft.ink)
        assertEquals("the whole contract shape", expectedPlacement(graph, target), draft)
        assertNull("a NEW draft — not an edit", graph.editingPlacementIndex)
        assertEquals("nothing is committed before Done", 0, graph.signaturePlacements.size)

        // Real-surface geometry (the single transform): the ink's centre sits on the
        // page's screen middle, at the middle of the bottom-third band, on screen.
        val mb = graph.surface.mediaBoxes[target]
        val (cx, cy) = transform.userToScreen(target, draft.position)
        val pageLeftX = transform.userToScreen(target, PdfPoint(mb.left, draft.position.y)).first
        val pageRightX = transform.userToScreen(target, PdfPoint(mb.right, draft.position.y)).first
        assertEquals("horizontally centred on the page", (pageLeftX + pageRightX) / 2f, cx, 0.01f)
        // The bottom third of the page, on screen: between the screen y of the user-space
        // line y = bottom + height/3 (the band's upper boundary) and the page bottom.
        val bandTopY = transform.userToScreen(target, PdfPoint(mb.left, mb.bottom + mb.height / 3f)).second
        val pageBottomY = transform.userToScreen(target, PdfPoint(mb.left, mb.bottom)).second
        assertTrue(
            "inside the page's bottom third (screen y grows downwards): $bandTopY < $cy < $pageBottomY",
            bandTopY < cy && cy < pageBottomY,
        )
        assertEquals("at the middle of the bottom-third band", (bandTopY + pageBottomY) / 2f, cy, 0.01f)
        assertTrue("visible in the 1080×1920 viewport: ($cx, $cy)", cx in 0f..viewportW.toFloat() && cy in 0f..viewportH.toFloat())
        val ink = draft.ink!!
        val bounds = SignatureGeometry.placedBounds(ink, draft)
        assertTrue(
            "the natural ink stays inside the page's MediaBox: $bounds vs $mb",
            bounds.left >= mb.left && bounds.right <= mb.right && bounds.bottom >= mb.bottom && bounds.top <= mb.top,
        )
    }

    // ---------------------------------------------------------------- W-AUTO-STATE

    @Test
    fun `W-AUTO-STATE - S04b opens in the handles state with no page tap (the tapped-insert state), a later tap inserts nothing, drag and pinch still work, Done commits`() {
        val graph = openDoc()
        assertEquals("precondition: the fresh viewport shows page 0", 0, graph.surface.currentPage)
        graph.setSavedSignatureForTesting(sigA)
        graph.placeSavedSignature() // no tap
        val draft = graph.activePlacement!!
        assertEquals(0, draft.page)
        assertEquals(expectedPlacement(graph, 0), draft)

        // (1) The S04b state IS the tapped-insert state. The production frame overlay
        //     (PdfSignerApp.PlacementFrameOverlay) renders iff SignPlace holds an active
        //     placement with an ink snapshot — exactly what the machine holds here: the
        //     draft itself (a NEW draft, not an edit), nothing committed yet.
        assertEquals(AppMode.SignPlace, graph.mode)
        assertEquals(draft, graph.placementController.activePlacement)
        assertTrue("the machine holds the draft", graph.placementController.phase is Phase.Placing)
        assertNull("a NEW draft — not an edit", graph.editingPlacementIndex)
        assertEquals("nothing is committed before Done", 0, graph.signaturePlacements.size)
        val frame = overlayFrameRectPx(graph, draft)
        assertTrue(
            "the frame + corner handles are laid out inside the viewport: ${frame.toList()}",
            frame[0] >= 0f && frame[1] >= 0f && frame[2] <= viewportW.toFloat() && frame[3] <= viewportH.toFloat(),
        )
        // … and it is the state a REAL tap at the same page point produces through the
        //     pre-FR-17 entry (the twin starts from a clean WIP: AppGraph restores a
        //     persisted session of the same document on open).
        sessionFile.delete()
        val twin = openDoc()
        twin.setSavedSignatureForTesting(sigA)
        twin.beginPlacementForTesting(sigA)
        assertNull("precondition: the tap entry opens idle", twin.activePlacement)
        tapAt(twin, draft.position)
        assertEquals(graph.mode, twin.mode)
        assertSamePlacement("S04b state: auto == tapped", draft, twin.activePlacement!!)
        assertTrue(twin.placementController.phase is Phase.Placing)
        assertEquals(graph.editingPlacementIndex, twin.editingPlacementIndex)
        assertEquals(graph.signaturePlacements.toList(), twin.signaturePlacements.toList())
        twin.exitToBrowse()

        // (2) A later page tap (here: elsewhere on the page, real dispatch) inserts
        //     NOTHING and leaves the auto-placed draft untouched — exactly as a tap
        //     after a tapped insert: one draft at a time.
        val mb = graph.surface.mediaBoxes[0]
        tapAt(graph, PdfPoint(mb.left + 40f, mb.top - 40f))
        assertEquals("one draft — the tap did not insert or move anything", draft, graph.activePlacement)
        assertEquals(0, graph.signaturePlacements.size)

        // (3) The S04b gestures still apply (real dispatch through the production
        //     router): drag anywhere on the page moves the signature …
        dragFrom(graph, draft.position, dxPx = 60f, dyPx = -30f)
        val moved = graph.activePlacement!!
        assertTrue("moved right: ${draft.position.x} → ${moved.position.x}", moved.position.x > draft.position.x)
        assertTrue("moved up (user space is y-up): ${draft.position.y} → ${moved.position.y}", moved.position.y > draft.position.y)
        assertEquals(1f, moved.scale, 0.001f)
        assertEquals("the snapshot rides along (FR-3)", draft.ink, moved.ink)
        // … and the two-finger pinch rescales it (anchored at the focus).
        pinchAt(graph, moved.position, span0 = minScalingSpan, span1 = 2f * minScalingSpan)
        val rescaled = graph.activePlacement!!
        assertTrue("the pinch rescaled the auto-placed signature (scale=${rescaled.scale})", rescaled.scale > moved.scale + 0.2f)
        assertEquals("still on the same page", 0, rescaled.page)

        // (4) Done commits exactly that draft and returns to Browse.
        graph.finalizePlacement()
        idleMain()
        assertEquals(AppMode.Browse, graph.mode)
        assertNull(graph.activePlacement)
        assertEquals(listOf(rescaled), graph.signaturePlacements.toList())
        assertEquals(listOf(rescaled), graph.docState!!.signaturePlacements)
    }

    // ---------------------------------------------------------------- C2 readout consumers

    @Test
    fun `W-C2-SESSION - persisted DocState currentPage uses the readout rule at a wide non-aligned rest`() {
        val graph = openDocWithMediaBoxes("multipage.pdf", List(6) { PdfRect(0f, 0f, 595.276f, 841.89f) })
        val expected = scrollWideToNonAlignedCentrePage(graph)
        assertEquals("the surface hook feeds the graph's page", expected, graph.page)

        graph.rebuildDocStateForTesting()
        assertEquals("contract DocState currentPage", expected, graph.docState!!.currentPage)
        val persisted = de.ii.pdfsigner.session.SessionStoreImpl(
            AppSessionStorage(sessionFile),
        ).load()!!.doc.currentPage
        assertEquals("persisted session currentPage", expected, persisted)
    }

    @Test
    fun `W-C2-AUTO-PLACE - FR-17 auto-place uses the readout rule's page at a wide non-aligned rest`() {
        val graph = openDocWithMediaBoxes("multipage.pdf", List(6) { PdfRect(0f, 0f, 595.276f, 841.89f) })
        val expected = scrollWideToNonAlignedCentrePage(graph)
        graph.setSavedSignatureForTesting(sigA)
        graph.placeSavedSignature()

        val draft = graph.activePlacement
        assertNotNull("FR-17: the signature is placed without a page tap", draft)
        assertEquals("auto-place page is the readout rule's page", expected, draft!!.page)
        assertEquals("at the FR-17 anchor of that page", autoAnchor(graph, expected), draft.position)
    }

    // ---------------------------------------------------------------- W-SESSION

    @Test
    fun `W-SESSION - Done carries the auto placement into the contract state and the WIP session exactly like a tapped placement`() {
        // (a) The production entry — auto, no tap.
        val auto = openDoc()
        auto.setSavedSignatureForTesting(sigA)
        auto.placeSavedSignature()
        val draft = auto.activePlacement!!
        assertEquals(expectedPlacement(auto, 0), draft)
        auto.finalizePlacement()
        idleMain()
        assertEquals(AppMode.Browse, auto.mode)
        val committedAuto = auto.signaturePlacements.single()
        assertEquals("the committed placement is the natural-size FR-17 anchor placement", expectedPlacement(auto, 0), committedAuto)
        assertEquals(listOf(committedAuto), auto.docState!!.signaturePlacements)
        assertTrue("session.pss written (v3 placements)", sessionFile.isFile)
        val bytesAuto = sessionFile.readBytes()
        val stateAuto = de.ii.pdfsigner.session.SessionStoreImpl(AppSessionStorage(sessionFile)).load()!!
        assertEquals(listOf(committedAuto), stateAuto.doc.signaturePlacements)
        // The twin must start from a clean slate: AppGraph restores a persisted WIP of
        // the same document on open (the cold-start restore path).
        sessionFile.delete()

        // (b) The twin: the pre-FR-17 entry — a REAL tap on the surface at the same
        //     page point (the tap's screen → user round trip is float-noisy, hence
        //     the tolerance on the position; everything else is compared exactly).
        val tapped = openDoc()
        tapped.setSavedSignatureForTesting(sigA)
        tapped.beginPlacementForTesting(sigA)
        assertNull("precondition: the tap entry opens idle", tapped.activePlacement)
        tapAt(tapped, expectedPlacement(tapped, 0).position)
        val tappedDraft = tapped.activePlacement!!
        assertSamePlacement("draft: auto == tapped", committedAuto, tappedDraft)
        tapped.finalizePlacement()
        idleMain()
        val committedTapped = tapped.signaturePlacements.single()
        assertSamePlacement("committed: auto == tapped", committedAuto, committedTapped)
        assertEquals("the rest of the contract state is identical", auto.docState!!.copy(signaturePlacements = emptyList()), tapped.docState!!.copy(signaturePlacements = emptyList()))
        assertEquals(auto.docState, tapped.docState!!.copy(signaturePlacements = auto.docState!!.signaturePlacements))

        // (c) The persisted WIP session — the same codec path for both: decoded, the
        //     records agree (position to float noise, everything else exactly).
        val bytesTapped = sessionFile.readBytes()
        val stateTapped = de.ii.pdfsigner.session.SessionStoreImpl(AppSessionStorage(sessionFile)).load()!!
        assertEquals(stateAuto.schemaVersion, stateTapped.schemaVersion)
        assertEquals(stateAuto.documentUri, stateTapped.documentUri)
        assertEquals(stateAuto.doc.copy(signaturePlacements = emptyList()), stateTapped.doc.copy(signaturePlacements = emptyList()))
        assertSamePlacementList(stateAuto.doc.signaturePlacements, stateTapped.doc.signaturePlacements)
        assertEquals("the persisted ink snapshot is identical", stateAuto.doc.signaturePlacements.single().ink, stateTapped.doc.signaturePlacements.single().ink)
        // Same length; and where the raw bytes differ at all, it is only inside ONE
        // 8-byte window — the position pair of the single placement record (the real
        // tap's screen → user round trip is float-noisy; nothing else differs).
        assertEquals(bytesAuto.size, bytesTapped.size)
        val differing = bytesAuto.indices.filter { bytesAuto[it] != bytesTapped[it] }
        assertTrue(
            "payload differences confined to the placement position pair: $differing",
            differing.size <= 8 && (differing.isEmpty() || differing.max() - differing.min() <= 7),
        )
    }

    private fun assertSamePlacement(what: String, auto: SignaturePlacement, tapped: SignaturePlacement) {
        assertEquals("$what — page", auto.page, tapped.page)
        assertEquals("$what — position.x", auto.position.x, tapped.position.x, 1e-3f)
        assertEquals("$what — position.y", auto.position.y, tapped.position.y, 1e-3f)
        assertEquals("$what — scale", auto.scale, tapped.scale, 0f)
        assertEquals("$what — rotation", auto.rotationDegrees, tapped.rotationDegrees, 0f)
        assertEquals("$what — own ink snapshot", auto.ink, tapped.ink)
    }

    private fun assertSamePlacementList(auto: List<SignaturePlacement>, tapped: List<SignaturePlacement>) {
        assertEquals(auto.size, tapped.size)
        auto.zip(tapped).forEach { (a, t) -> assertSamePlacement("session record", a, t) }
    }

    // ---------------------------------------------------------------- W-FALLBACK

    @Test
    fun `W-FALLBACK - without page geometry Place on page guesses nothing and the tap-to-insert entry stays available`() {
        // No document attached: the surface has no page geometry at all.
        val graph = AppGraph(appContext, DocumentSurface(appContext))
        graph.setSavedSignatureForTesting(sigA)
        graph.placeSavedSignature()
        assertEquals(AppMode.SignPlace, graph.mode)
        assertNull("no page frame → nothing is placed (and nothing crashes)", graph.activePlacement)
        // The machine is idle: the pre-FR-17 tap insert takes over once a page is hit.
        assertEquals(de.ii.pdfsigner.ui.document.signature.SignaturePlacementController.Phase.Idle, graph.placementController.phase)
        // … and the edit bookkeeping of a fresh session is clean.
        assertNull(graph.editingPlacementIndex)
    }
}
