package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.freetext.FreeTextPlacement
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppMode
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.chrome.FreeTextFrameMetrics
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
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
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * FR-11 REPRODUCTION-HARNESS witness (L0 lane, fail-before: every test below is
 * expected RED on ef5c99e — see reports/FR11_HARNESS.md for the observed result
 * lines). Same harness family as [Fr78910HarnessTest]: end-to-end over the
 * PRODUCTION wiring (real touch dispatch on an attached, laid-out 1080×1920
 * surface) plus the FRAppWitness source-pin pattern for the contracts that live
 * INSIDE the Compose composition.
 *
 * DEFECT FR-11: after DONE on a free-text placement the committed text sits
 * ~20dp × density LEFT of where the ghost preview showed it. The ghost (S06
 * preview / the S06 frame overlay, [FreeTextFrameMetrics]) paints the text at
 * frame.left + contentPaddingStart (20dp); the final browse overlay
 * (PdfSignerApp DocumentStateOverlay) paints the text at the RAW contract anchor
 * `userToScreen(item.position).x` — and the shared frame-rect seam
 * ([AppGraph.freeTextFrameRectFor]) maps left = anchorX although the contract
 * anchor is the TEXT's LEFT BASELINE (not the frame's left edge). So the ghost
 * text left edge is anchorX + 20dp×density while the committed text left edge is
 * anchorX — a left-jump of exactly 20dp × density on DONE.
 *
 * THE PIN (the planner's equation):
 * `committedTextAnchorX == ghostFrameLeft + FreeTextFrameMetrics.contentPaddingStart × density`
 * i.e. GHOST TEXT LEFT-EDGE == FINAL TEXT LEFT-EDGE: the ghost preview's text
 * content offset WITHIN the frame and the final overlay's text offset must agree.
 *
 * NOT A CONTRADICTION OF THE FR-9 WITNESSES (made explicit for the review): the
 * FR-9 pins in [Fr78910HarnessTest] assert FRAME-RECT equality (ghost rect ==
 * final item rect through the ONE seam [AppGraph.freeTextFrameRectFor]) and
 * TEXT-STYLE equality (one seam [AppGraph.freeTextStyleFor]). BOTH REMAIN TRUE
 * under FR-11 — and this witness does not touch them. FR-11 pins a DIFFERENT
 * property: the TEXT-CONTENT offset INSIDE/RELATIVE TO that frame across the
 * ghost → committed boundary. The frame rects can be byte-identical (FR-9 green)
 * while the committed browse text — which draws OUTSIDE any frame, at the raw
 * contract anchor — lands 20dp × density left of where the ghost showed the
 * text inside the very same rect. No FR-9 assertion is weakened or reinterpreted.
 *
 * Coverage: (1) the FRESH tap-placement flow (S06 open, ghost visible), (2) the
 * ACTIVATED re-edit flow (a real tap on the committed item re-opens S06 over it),
 * (3) one zoom variation (a REAL pinch changes the surface transform scale — the
 * frame rect re-derives through the single transform; the pin must hold at the
 * new scale too).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Fr11JumpHarnessTest {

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
    }

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    // ---- fixtures (the Fr78910HarnessTest harness) ----------------------

    private class NoTiles(override val pageCount: Int) : TileSource {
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

    /**
     * Pinch spans derived from the framework's own scaling constants (the
     * SignaturePlacementInputTest discipline): Robolectric runs the REAL
     * ScaleGestureDetector, which only begins past `scaledMinimumScalingSpan`.
     */
    private val minScalingSpan: Float
        get() = 4f * ViewConfiguration.get(appContext).scaledMinimumScalingSpan

    /** A REAL two-finger pinch at a user-space focus ([span0] → [span1]). */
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

    // ---- production-source pins (the FRAppWiringWitnessTest pattern) -------------

    private fun repoRoot(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "app").isDirectory) return dir
            dir = dir.parentFile
        }
        error("repo root not found above ${File(".").absolutePath}")
    }

    private fun appSource(name: String): String =
        File(repoRoot(), "app/src/main/java/de/ii/pdfsigner/ui/app/$name").readText()

    private fun chromeSource(name: String): String =
        File(repoRoot(), "ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/$name").readText()

    private fun sourceBlock(source: String, startMarker: String, endMarker: String): String {
        val start = source.indexOf(startMarker)
        assertTrue("harness witness: '$startMarker' not found in the production source", start >= 0)
        val end = source.indexOf(endMarker, start)
        assertTrue("harness witness: '$endMarker' not found after '$startMarker'", end > start)
        return source.substring(start, end)
    }

    // ---- the FR-11 pin: the planner's equation -----------------------------------

    /**
     * The measured LEFT-JUMP in screen px: ghost text left edge minus the committed
     * text left edge. The ghost paints the text at frame.left + contentPaddingStart
     * ([FreeTextPreviewFrame]/[FreeTextItemFrame] pad their content Column); the
     * committed browse overlay paints it at the raw contract anchor. FR-11 pins the
     * equation `committedTextAnchorX == ghostFrameLeft + contentPaddingStart × density`
     * — a healthy build measures 0.
     */
    private fun ghostToCommittedJumpPx(graph: AppGraph, placement: FreeTextPlacement): Float {
        val density = appContext.resources.displayMetrics.density
        val transform = graph.surface.surfaceTransform!!
        val frame = graph.freeTextFrameRectFor(placement)
        assertNotNull("the shared frame-rect seam must produce the ghost frame rect", frame)
        val ghostFrameLeftPx = frame!!.left
        val ghostTextLeftPx = ghostFrameLeftPx + FreeTextFrameMetrics.contentPaddingStart.value * density
        val (committedTextAnchorXPx, _) = transform.userToScreen(
            placement.item.page,
            PdfPoint(placement.item.position.x, placement.item.position.y),
        )
        return ghostTextLeftPx - committedTextAnchorXPx
    }

    /** Asserts the planner's equation at the production seams (RED on ef5c99e). */
    private fun assertGhostFinalTextAgreement(
        graph: AppGraph,
        placement: FreeTextPlacement,
        label: String,
        note: String = "",
    ) {
        val density = appContext.resources.displayMetrics.density
        val scale = graph.surface.surfaceTransform!!.scale
        val jumpPx = ghostToCommittedJumpPx(graph, placement)
        assertEquals(
            "FR-11 [$label]: committedTextAnchorX == ghostFrameLeft + " +
                "FreeTextFrameMetrics.contentPaddingStart × density (ghost text left-edge == final " +
                "text left-edge) — the ghost preview must not lie about where DONE lands the text. " +
                "Measured: the committed text sits $jumpPx px LEFT of the ghost text " +
                "(≈ ${FreeTextFrameMetrics.contentPaddingStart.value}dp × density=$density px at " +
                "scale=$scale).$note",
            0f,
            jumpPx,
            0.1f,
        )
    }

    // ------------------------------------------- FR-11 precondition source pins (GREEN on ef5c99e)

    /**
     * GREEN precondition pins — the two sides of the equivalence, pinned at their
     * production sites so the RED equation below is bound to what really renders:
     * (a) the GHOST side: [FreeTextPreviewFrame] pads its content Column by
     * `FreeTextFrameMetrics.contentPaddingStart` — the ghost text starts 20dp INSIDE
     * the frame (true today, must stay true);
     * (b) the COMMITTED side: the browse overlay's free-text Text maps at the RAW
     * contract anchor `userToScreen(item.position).x` (true today — the anchor IS
     * the text's left baseline, so this site is CORRECT; the defect is the frame
     * rect's left mapping, see the RED seam pin in the fresh-flow test).
     */
    private fun assertFr11ProductionSites() {
        // (a) the ghost frame's content padding (the ghost text offset within the frame).
        val previewFrameBlock = sourceBlock(
            chromeSource("PlacementFrame.kt"),
            startMarker = "fun FreeTextPreviewFrame(",
            endMarker = "previewAlpha",
        )
        assertTrue(
            "FR-11 precondition: the ghost frame must pad its content by " +
                "FreeTextFrameMetrics.contentPaddingStart (the ghost text starts 20dp inside the " +
                "frame) — got:\n$previewFrameBlock",
            previewFrameBlock.contains("padding(start = FreeTextFrameMetrics.contentPaddingStart"),
        )
        // (b) the committed overlay paints the text at the raw contract anchor.
        val committedBlock = sourceBlock(
            appSource("PdfSignerApp.kt"),
            startMarker = "Free-text items at their anchors",
            endMarker = "Placed signatures (committed ones",
        )
        assertTrue(
            "FR-11 precondition: the committed browse overlay must map the text at the contract " +
                "anchor (userToScreen(item.position).x — the text's left baseline):\n$committedBlock",
            committedBlock.contains("IntOffset(anchorX.toInt()"),
        )
    }

    // ------------------------------------------------------- FR-11 fresh tap-placement flow

    /**
     * FR-11, FRESH tap-placement flow: while S06 is open over a freshly tapped
     * free-text item, the ghost's text left edge and the final overlay's text left
     * edge must AGREE (the planner's equation). Expected RED on ef5c99e: the ghost
     * shows the text at frame.left + 20dp×density, the committed text lands at the
     * raw anchorX — a measured left-jump of exactly 20dp × density px.
     *
     * Also pins the RED SOURCE side of the defect: the shared frame-rect seam
     * ([AppGraph.freeTextFrameRectFor]) must map the frame's left edge so that
     * `frame.left + contentPaddingStart × density == the text's left baseline`
     * (the contract anchor is the TEXT's left baseline, not the frame's left edge).
     * On ef5c99e the seam returns `RectF(anchorX, …)` — the raw anchor as the frame
     * LEFT, which is exactly the mismatch.
     */
    @Test
    fun `FR-11 - fresh tap placement - the committed text anchor equals ghost frame left plus content padding start`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(150f, 500f))
        graph.editSelectedFreeText("Fresh placement")
        assertEquals(AppMode.FreeText, graph.mode)
        assertNotNull("the S06 ghost state exists for the freshly placed item", graph.freeTextPreviewState())

        // The two production sites of the equivalence (GREEN preconditions).
        assertFr11ProductionSites()

        // The measured left-jump (RED evidence, carried into every failure below).
        val jumpPx = ghostToCommittedJumpPx(graph, graph.selectedFreeText!!)

        // The RED source pin: the frame-rect seam must account for the content
        // padding when it maps the frame's left edge from the text's anchor.
        val frameSeamBlock = sourceBlock(
            appSource("AppGraph.kt"),
            startMarker = "fun freeTextFrameRectFor(",
            endMarker = "fun freeTextPreviewState(",
        )
        assertTrue(
            "FR-11: the shared frame-rect seam must map left so that frame.left + " +
                "FreeTextFrameMetrics.contentPaddingStart × density == the text's left baseline " +
                "(the contract anchor is the TEXT's left baseline, not the frame's left edge); " +
                "reproduced: the seam maps left = the RAW anchorX, so the committed text sits " +
                "$jumpPx px LEFT of the ghost text (~${FreeTextFrameMetrics.contentPaddingStart.value}dp × " +
                "density px) — got:\n$frameSeamBlock",
            frameSeamBlock.contains("contentPaddingStart"),
        )

        // The equation, while the ghost is visible (S06 open) …
        assertGhostFinalTextAgreement(graph, graph.selectedFreeText!!, "fresh tap-placement, S06 ghost")

        // … and after DONE, when the final overlay renders the committed text.
        graph.commitFreeText()
        assertEquals(AppMode.Browse, graph.mode)
        assertGhostFinalTextAgreement(graph, graph.freeTexts[0], "fresh tap-placement, after DONE")
    }

    // ------------------------------------------------------- FR-11 activated re-edit flow

    /**
     * FR-11, ACTIVATED re-edit flow: a REAL tap on a committed item re-opens the S06
     * editor over it (OW-88 hit order) — the ghost again shows the text at
     * frame.left + 20dp×density while the item's committed anchor (where the final
     * overlay will paint it on DONE) stays at the raw anchorX. Same equation, same
     * expected RED: a measured left-jump of 20dp × density px.
     */
    @Test
    fun `FR-11 - activated re-edit - the ghost text left edge equals the re-committed text left edge`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(150f, 500f))
        graph.editSelectedFreeText("Re-edit me")
        graph.commitFreeText()
        assertEquals(AppMode.Browse, graph.mode)
        val committed = graph.freeTexts[0]

        // The ACTIVATED (re-edit) flow: a REAL tap on the item re-opens S06.
        tapAt(graph, PdfPoint(committed.item.position.x + 3f, committed.item.position.y))
        assertEquals("the tap re-activates the S06 editor", AppMode.FreeText, graph.mode)
        assertEquals("the ACTIVATED item is the committed one", committed.item, graph.selectedFreeText!!.item)
        assertNotNull("the activated item has a ghost", graph.freeTextPreviewState())

        assertGhostFinalTextAgreement(graph, graph.selectedFreeText!!, "activated re-edit")
    }

    // ------------------------------------------------------- FR-11 zoom variation

    /**
     * FR-11, ZOOM variation: a REAL pinch (the S06 fall-through regime — the focus
     * sits far outside the item frame) changes the surface transform scale; the
     * frame rect re-derives through the single transform and the equation must hold
     * at the new scale too. Expected RED on ef5c99e at BOTH scales (the failure
     * message carries the fit-scale and the zoomed measurements): the ghost's 20dp
     * composition-space padding does not scale with the transform, so the committed
     * text sits 20dp × density px left of the ghost text at every zoom level.
     */
    @Test
    fun `FR-11 - after a zoom the pin still requires ghost and committed text left edges to agree`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(200f, 40f)) // low on the page, far from the pinch focus
        graph.editSelectedFreeText("Zoom me")
        assertEquals(AppMode.FreeText, graph.mode)

        val selected = graph.selectedFreeText!!
        val fitScale = graph.surface.surfaceTransform!!.scale
        val fitJumpPx = ghostToCommittedJumpPx(graph, selected)

        // A REAL pinch zooms the document while S06 is open (the FR-7 regime).
        pinchAt(graph, PdfPoint(300f, 700f), span0 = minScalingSpan, span1 = 2f * minScalingSpan)
        val zoomedScale = graph.surface.surfaceTransform!!.scale
        assertTrue(
            "precondition: the document zoomed while S06 is open (fit=$fitScale → $zoomedScale)",
            zoomedScale > fitScale,
        )

        assertGhostFinalTextAgreement(
            graph, selected, "zoomed ×${"%.2f".format(zoomedScale / fitScale)}",
            note = " Fit-scale measurement: $fitJumpPx px left-jump at scale=$fitScale.",
        )
    }
}
