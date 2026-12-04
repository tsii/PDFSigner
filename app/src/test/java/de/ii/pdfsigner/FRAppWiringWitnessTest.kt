package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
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
import de.ii.pdfsigner.ui.chrome.DocumentTool
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.signature.SavedSignature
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
 * FR-APP-WIRING witnesses (lane L3-app, planner exec-9cd04a49; FR-6 spec
 * exec-89d4eda1) — the WIRING of the app to the :ui APIs merged by L3-UI:
 *
 * - FR-4: the wired S04b call site passes `onCancel` (the Cancel pill is live in the
 *   shipped app) and the bound AppGraph seam ([AppGraph.cancelPlacementEdit] — the
 *   EXACT method reference PdfSignerApp binds) rolls an existing edit back to its
 *   committed original and returns to Browse.
 * - FR-5: [AppGraph.freeTextPreviewState] — the S06 placement-preview ghost's state —
 *   is null without a selection (the pre-FR-5 behaviour) and, while the editor is
 *   open, carries the SELECTED item's target rect from the ONE frame geometry seam
 *   ([AppGraph.freeTextFrameRectFor] + the live drag preview offset — the same
 *   geometry the final item overlay renders: preview rect == final item rect, the
 *   fidelity requirement), with the item's text and size; the wired S06 call site
 *   passes it.
 * - FR-6: the S03 velocity preview builds from [AppGraph.penPreviewInkParameters] —
 *   the SAME expressive curve the wired pen renders — and the schedule's EMA
 *   inversion uses the PARAMETER OBJECT's speedSmoothing (never a hardcoded 0.35).
 * - FR-7/FR-8/FR-9 (S06 ghost defect round, lane lane/fr7-ghost, planner
 *   exec-42d47ba0): the ghost never paints inside the sheet's bounds (incl.
 *   IME-lifted) — pinned over the production :ui sources (overScrim slot before the
 *   sheet column, clip to the document window); the preview seam recomposes on size
 *   changes (the stale remember(surfaceFrame) is gone — the direct call subscribes
 *   through the state reads) carrying the new sizePt + the scaled style; ghost rect ==
 *   final rect + style equality hold in BOTH flows (fresh tap-placement and
 *   activated-existing) through the one geometry seam ([AppGraph.freeTextFrameRectFor])
 *   and the one style seam ([AppGraph.freeTextStyleFor]).
 *
 * App unit tests run without resources (T3R, app/build.gradle.kts) so full-screen
 * Compose composition is infeasible on the JVM; the call-site claims are witnessed by
 * source pins over the PRODUCTION PdfSignerApp.kt plus behavioral tests through the
 * exact bound seams.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class FRAppWiringWitnessTest {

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

    // ---- fixtures (the FrPlaceEditWitnessTest harness) ----------------------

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

    /** The PRODUCTION app source (source pins for the wiring claims). */
    private fun appSource(name: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "app/src/main/java/de/ii/pdfsigner/ui/app/$name")
            if (candidate.isFile) return candidate.readText()
            dir = dir.parentFile
        }
        error("app source $name not found above ${File(".").absolutePath}")
    }

    /**
     * The PRODUCTION :ui source (FR-7 ghost-round source pins — the app unit tests
     * run without resources (T3R) so the screen cannot be composed on the JVM; the
     * slot/z-order claims are pinned over the production sources).
     */
    private fun uiSource(path: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "ui/src/main/kotlin/de/ii/pdfsigner/ui/$path")
            if (candidate.isFile) return candidate.readText()
            dir = dir.parentFile
        }
        error("ui source $path not found above ${File(".").absolutePath}")
    }

    private fun sourceBlock(source: String, startMarker: String, endMarker: String): String {
        val start = source.indexOf(startMarker)
        assertTrue("wiring witness: '$startMarker' not found in the production source", start >= 0)
        val end = source.indexOf(endMarker, start)
        assertTrue("wiring witness: '$endMarker' not found after '$startMarker'", end > start)
        return source.substring(start, end)
    }

    // ---------------------------------------------------------------- FR-4: S04b Cancel wiring

    @Test
    fun `FR-4 wiring - the wired S04b call site passes a non-null onCancel (the Cancel pill is live)`() {
        val source = appSource("PdfSignerApp.kt")
        val host = sourceBlock(
            source,
            startMarker = "private fun SignPlaceHost",
            endMarker = "The active placement's dashed frame",
        )
        assertTrue(
            "FR-4: SignPlaceHost must wire onCancel to the AppGraph cancel seam; got:\n${host.substring(host.indexOf("SignaturePlacementScreen"))}",
            host.contains("onCancel = graph::cancelPlacementEdit"),
        )
    }

    @Test
    fun `FR-4 seam - the app-bound cancel reference rolls an edit back to the committed original and returns to Browse`() {
        val graph = openDoc()
        graph.setSavedSignatureForTesting(sigA)
        // The tap-to-insert entry (FR-17: the production "Place on page" auto-places —
        // Fr17AutoPlaceWitnessTest); the cancel seam under test is position-independent.
        graph.beginPlacementForTesting(sigA)
        tapAt(graph, PdfPoint(150f, 650f))
        assertNotNull("the tap must insert a placement", graph.activePlacement)
        graph.finalizePlacement()
        val original: SignaturePlacement = graph.signaturePlacements.single()

        // FR-1: the tap on the finalized placement re-enters S04b as an EDIT; the
        // draft is moved so the rollback is observable.
        tapAt(graph, PdfPoint(150f, 650f))
        assertEquals(AppMode.SignPlace, graph.mode)
        dragFrom(graph, PdfPoint(150f, 650f), dxPx = 100f, dyPx = 40f)
        assertTrue("the draft moved", graph.activePlacement!!.position.x > 150f)

        // The EXACT method reference the wired call site binds:
        val wiredCancel: () -> Unit = graph::cancelPlacementEdit
        wiredCancel()
        assertEquals("cancel returns to Browse", AppMode.Browse, graph.mode)
        assertEquals(
            "the edit is ROLLED BACK to the committed original object",
            listOf(original),
            graph.signaturePlacements.toList(),
        )
        assertNull("the edit bookkeeping is cleared", graph.editingPlacementIndex)

        // The machine stays reusable: a fresh placement session works afterwards — the
        // PRODUCTION entry, FR-17: placed at once, without a page tap.
        graph.placeSavedSignature()
        assertNotNull("a fresh session still places a draft (FR-17: no tap)", graph.activePlacement)
    }

    // ---------------------------------------------------------------- FR-5: S06 preview wiring

    @Test
    fun `FR-5 wiring - the wired S06 call site passes the preview seam`() {
        val source = appSource("PdfSignerApp.kt")
        val host = sourceBlock(
            source,
            startMarker = "private fun FreeTextHost",
            endMarker = "The selected free-text item's frame",
        )
        assertTrue(
            "FR-5: FreeTextHost must wire previewState to the AppGraph preview seam; got:\n${host.substring(host.indexOf("FreeTextScreen"))}",
            host.contains("previewState = graph.freeTextPreviewState()"),
        )
        assertTrue(
            "FR-8 (ghost defect round): the surface-frame consumption must stay (pan/zoom recomposes the ghost)",
            host.contains("@Suppress(\"UNUSED_EXPRESSION\") graph.surfaceFrame"),
        )
        assertFalse(
            "FR-8: the delivered remember(surfaceFrame) was STALE for text/size edits — resizeSelectedFreeText " +
                "replaces the selected placement WITHOUT bumping the frame counter; the ghost must recompute " +
                "through the state reads on EVERY editor change",
            host.contains("remember(graph.surfaceFrame)"),
        )
    }

    // ------------------------------------------------- FR-7: ghost never paints inside the sheet

    @Test
    fun `FR-7 - the ghost slots over the scrim clipped to the document window and the sheet paints after it`() {
        // Slot + z-order over the PRODUCTION sources (app unit tests run without
        // resources — no screen composition on the JVM, T3R; the geometry numbers
        // are pinned by the ui tier, FrGhostWitnessTest).
        val sheet = uiSource("chrome/Sheet.kt")
        val overlayBlock = sourceBlock(
            sheet,
            startMarker = "fun SheetOverlay(",
            endMarker = "Landscape side-sheet overlay",
        )
        val scrimIdx = overlayBlock.indexOf("if (scrim) Scrim(onDismissRequest = onDismissRequest)")
        val overScrimIdx = overlayBlock.indexOf("overScrim()")
        val sheetColumnIdx = overlayBlock.indexOf(".imePadding()")
        assertTrue("SheetOverlay must draw a scrim (the FR-5 document scrim stays)", scrimIdx >= 0)
        assertTrue(
            "FR-5 protection: the ghost slot draws AFTER the scrim — the ghost stays ABOVE the document scrim",
            overScrimIdx > scrimIdx,
        )
        assertTrue(
            "FR-7: the ghost slot draws BEFORE the sheet column — the OPAQUE sheet (incl. its " +
                "imePadding-LIFTED position) always paints over the ghost, so it can never land " +
                "inside the sheet's bounds, IME-lifted bounds included",
            overScrimIdx in 0 until sheetColumnIdx,
        )

        val s06 = uiSource("screens/S06FreeText.kt")
        val ghostBlock = sourceBlock(
            s06,
            startMarker = "overScrim = {",
            endMarker = "sheet = {",
        )
        assertTrue(
            "FR-7: the ghost must render inside the overScrim slot",
            ghostBlock.contains("FreeTextPreviewFrame("),
        )
        assertTrue(
            "FR-7: the ghost must clip to the document window (it can never paint outside it)",
            ghostBlock.contains("LocalDocumentPageWindow") && ghostBlock.contains("clipToBounds()"),
        )
        assertTrue(
            "FR-9: the ghost must render the SHARED style from the preview state",
            ghostBlock.contains("textStyle = p.textStyle ?: FreeTextItemTextStyle"),
        )
        assertFalse(
            "FR-7: the ghost must NOT draw after the sheet overlay (the delivered defect: " +
                "full-screen unclipped ghost painting over the sheet)",
            s06.contains("previewState?.let { p ->\n                Box(Modifier.offset(p.offsetX, p.offsetY).size(p.width, p.height)) {\n                    FreeTextPreviewFrame(text = p.text"),
        )

        // The final overlay shares the ONE style seam (FR-9) and the ghost's rect seam
        // is the final overlay's rect seam.
        val frameOverlay = sourceBlock(
            appSource("PdfSignerApp.kt"),
            startMarker = "private fun BoxScope.FreeTextFrameOverlay",
            endMarker = "shared chrome pieces",
        )
        assertTrue(
            "FR-9: FreeTextFrameOverlay must render graph.freeTextStyleFor — the ONE style seam " +
                "the ghost also renders (the delivered overlay computed its own inline copy)",
            frameOverlay.contains("graph.freeTextStyleFor(selected)"),
        )
    }

    // ------------------------------------------------- FR-8: resize recomposes the ghost

    @Test
    fun `FR-8 - resize updates the preview seam immediately with the new sizePt and the scaled style`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(120f, 500f))
        assertEquals(AppMode.FreeText, graph.mode)
        val before = graph.freeTextPreviewState()!!
        val frameBefore = graph.surfaceFrame

        // The EXACT bound seam the S06 stepper wires (onSizeChange):
        val wiredResize: (Int) -> Unit = graph::resizeSelectedFreeText
        val oldSizePt = graph.selectedFreeText!!.effectiveSizePt.toInt()
        val newSizePt = (oldSizePt + 9).coerceIn(6, 72)
        wiredResize(newSizePt)

        // NO scroll/zoom in between — the frame counter is untouched (the exact
        // conditions under which the delivered remember(surfaceFrame) froze the ghost).
        assertEquals("no pan/zoom ran between the resize and the read", frameBefore, graph.surfaceFrame)

        val after = graph.freeTextPreviewState()!!
        assertEquals("the ghost carries the NEW sizePt", newSizePt, after.sizePt)
        val selected = graph.selectedFreeText!!
        // The ghost's size-dependent geometry follows (box height = the content-measured
        // formula at the NEW em — paint-free, deterministic):
        assertTrue("bigger em -> taller ghost box", after.height > before.height)

        // FR-9: the SCALED style rides along — the same em the FINAL overlay renders:
        val density = appContext.resources.displayMetrics.density
        val scale = graph.surface.surfaceTransform!!.scale
        assertEquals(
            "the ghost's style em = fontSizePt * transform scale / density (single conversion)",
            newSizePt * scale / density,
            after.textStyle!!.fontSize.value,
            0.01f,
        )
        assertEquals(
            "ghost style == final item style (one seam: freeTextStyleFor)",
            graph.freeTextStyleFor(selected),
            after.textStyle,
        )
        assertEquals(
            "ghost line height keeps the master's 22/17 ratio",
            after.textStyle!!.fontSize.value * (22f / 17f),
            after.textStyle!!.lineHeight.value,
            0.01f,
        )

        // And the ghost's rect is STILL the final rect (the one geometry seam):
        val rect = graph.freeTextFrameRectFor(selected)!!
        assertEquals(rect.left / density, after.offsetX.value, 0.01f)
        assertEquals(rect.top / density, after.offsetY.value, 0.01f)
        assertEquals(rect.width() / density, after.width.value, 0.01f)
        assertEquals(rect.height() / density, after.height.value, 0.01f)
    }

    // ------------------------------------------------- FR-9: fidelity in BOTH flows

    @Test
    fun `FR-9 - ghost rect and style equal the final item's in both flows (fresh placement and activated existing)`() {
        val graph = openDoc()
        val density = appContext.resources.displayMetrics.density
        val scale = graph.surface.surfaceTransform!!.scale

        // Flow 1 — FRESH TAP-PLACEMENT: the Text tool armed, a tap on the page.
        graph.onToolSelect(DocumentTool.Text)
        tapAt(graph, PdfPoint(120f, 500f))
        assertEquals(AppMode.FreeText, graph.mode)
        var selected = graph.selectedFreeText!!
        var preview = graph.freeTextPreviewState()!!
        var rect = graph.freeTextFrameRectFor(selected)!!
        assertEquals("ghost x == final rect x", rect.left / density, preview.offsetX.value, 0.01f)
        assertEquals("ghost y == final rect y", rect.top / density, preview.offsetY.value, 0.01f)
        assertEquals("ghost w == final rect w", rect.width() / density, preview.width.value, 0.01f)
        assertEquals("ghost h == final rect h", rect.height() / density, preview.height.value, 0.01f)
        assertEquals("ghost style == final style (fresh flow)", graph.freeTextStyleFor(selected), preview.textStyle)

        // Done: the FINAL item lands exactly where the ghost showed (same seam, same
        // numbers — the activated-flow divergence is gone at the source).
        graph.commitFreeText()
        val placement = graph.freeTexts.single()
        val afterDone = graph.freeTextFrameRectFor(placement)!!
        assertEquals("final x == ghost x", rect.left, afterDone.left, 0.01f)
        assertEquals("final y == ghost y", rect.top, afterDone.top, 0.01f)
        assertEquals("final w == ghost w", rect.width(), afterDone.width(), 0.01f)
        assertEquals("final h == ghost h", rect.height(), afterDone.height(), 0.01f)
        assertNull("after Done no ghost shows", graph.freeTextPreviewState())

        // Flow 2 — ACTIVATED EXISTING: the tap re-selects the placed item (OW-88).
        tapAt(graph, PdfPoint(120f, 500f))
        assertEquals(AppMode.FreeText, graph.mode)
        selected = graph.selectedFreeText!!
        preview = graph.freeTextPreviewState()!!
        rect = graph.freeTextFrameRectFor(selected)!!
        assertEquals("ghost x == final rect x (activated flow)", rect.left / density, preview.offsetX.value, 0.01f)
        assertEquals("ghost y == final rect y (activated flow)", rect.top / density, preview.offsetY.value, 0.01f)
        assertEquals("ghost w == final rect w (activated flow)", rect.width() / density, preview.width.value, 0.01f)
        assertEquals("ghost h == final rect h (activated flow)", rect.height() / density, preview.height.value, 0.01f)
        assertEquals(
            "ghost style == final style (activated flow — the delivered ghost kept the DEFAULT 17 sp style here)",
            graph.freeTextStyleFor(selected),
            preview.textStyle,
        )
        assertEquals(
            "the style is the ZOOM/size-scaled em, not the raw master default",
            selected.item.fontSizePt * scale / density,
            preview.textStyle!!.fontSize.value,
            0.01f,
        )
    }

    // ---------------------------------------------------------------- FR-5/FR-7: seam behaviour

    @Test
    fun `FR-5 - previewState is null without a selection and carries the selected item's frame rect while editing`() {
        val graph = openDoc()
        assertNull("pre-FR-5: no item selected -> no preview", graph.freeTextPreviewState())

        // The production placement path: place selects the item and opens the editor.
        graph.placeFreeText(0, PdfPoint(120f, 500f))
        assertEquals(AppMode.FreeText, graph.mode)
        val item = graph.selectedFreeText!!
        graph.editSelectedFreeText("Preview text")
        val base = graph.freeTextFrameRectFor(item)!!

        val preview = graph.freeTextPreviewState()
        assertNotNull("an item is being placed -> the preview carries its target rect", preview)
        val density = appContext.resources.displayMetrics.density
        // FIDELITY: the preview rect IS the final item's rect — the SAME seam the
        // final item overlay renders (freeTextFrameRectFor + drag preview), dp-converted.
        assertEquals("preview x == final item rect x", base.left / density, preview!!.offsetX.value, 0.01f)
        assertEquals("preview y == final item rect y", base.top / density, preview.offsetY.value, 0.01f)
        assertEquals("preview width == final item rect width", base.width() / density, preview.width.value, 0.01f)
        assertEquals("preview height == final item rect height", base.height() / density, preview.height.value, 0.01f)
        assertEquals("preview text == the item's text", "Preview text", preview.text)
        assertEquals("preview size == the item's final size", item.item.fontSizePt.toInt(), preview.sizePt)

        // The live drag preview carries the ghost with the finger (same offset the
        // final item overlay renders mid-drag) — a REAL drag through the production
        // S06 drag path: DOWN inside the item's frame, one MOVE, read, UP.
        val startX = base.centerX()
        val startY = base.centerY()
        var t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, startX, startY, 0),
        )
        SystemClock.sleep(20)
        t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, startX + 30f, startY - 20f, 0),
        )
        idleMain()
        val livePreviewOffset = graph.freeTextDragPreview
        assertNotNull("the drag is in flight (live preview offset set)", livePreviewOffset)
        val dragged = graph.freeTextPreviewState()!!
        assertEquals(
            "mid-drag the ghost rides the frame rect + the live drag offset",
            (base.left + livePreviewOffset!!.x) / density,
            dragged.offsetX.value,
            0.01f,
        )
        assertEquals(
            (base.top + livePreviewOffset.y) / density,
            dragged.offsetY.value,
            0.01f,
        )
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, startX + 30f, startY - 20f, 0),
        )
        idleMain()
        assertNull("drag ended - no live preview offset", graph.freeTextDragPreview)
        // After the release the ENGINE moved the item: the ghost rides the NEW base
        // rect — after Done the final item lands exactly where the ghost shows.
        val movedBase = graph.freeTextFrameRectFor(graph.selectedFreeText!!)!!
        val after = graph.freeTextPreviewState()!!
        assertEquals(movedBase.left / density, after.offsetX.value, 0.01f)
        assertEquals(movedBase.top / density, after.offsetY.value, 0.01f)
        assertEquals(movedBase.width() / density, after.width.value, 0.01f)
        assertEquals(movedBase.height() / density, after.height.value, 0.01f)

        // Done closes the editor: no item is being placed -> null again.
        graph.commitFreeText()
        assertNull("after Done no preview shows", graph.freeTextPreviewState())
    }

    // ---------------------------------------------------------------- FR-6: S03 preview wiring

    @Test
    fun `FR-6 - the preview ink parameters are the wired pen's expressive curve in dp space`() {
        val graph = openDoc()
        val params = graph.penPreviewInkParameters()
        assertEquals("FR-6 minWidthRatio (same curve as the wired pen)", 0.22f, params.minWidthRatio, 0.0001f)
        assertEquals("FR-6 maxWidthRatio", 1.90f, params.maxWidthRatio, 0.0001f)
        assertEquals("FR-6 contrastExponent", 1.5f, params.contrastExponent, 0.0001f)
        assertEquals("FR-6 speedSmoothing (EMA)", 0.50f, params.speedSmoothing, 0.0001f)
        // The preview space is dp: the half-speed is the DENSITY-FREE 630 dp/s — the
        // same physical signing band the surface renders at 630 dp/s x density.
        assertEquals("halfWidthSpeed = 630 dp/s (preview dp space, DR-6 band)", 630f, params.halfWidthSpeed, 0.01f)
        assertTrue("the master's wedge starts flush (butt caps)", !params.roundCaps)

        // The built polygon is a closed variable-width outline in the wedge's space.
        val polygon = graph.penVelocityPreviewPolygon()
        assertTrue("the preview polygon is non-empty", polygon.size >= 6)
        assertTrue("the polygon is an xy pair list", polygon.size % 2 == 0)
        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var i = 0
        while (i < polygon.size) {
            minX = minOf(minX, polygon[i])
            maxX = maxOf(maxX, polygon[i])
            i += 2
        }
        // Butt caps keep the wedge flush at the master's extents; the smoothing
        // tolerance covers the quadratic outline's slight back-bulge at the (now
        // thicker) touch-down end — no half-width round-cap overshoot.
        assertEquals("the wedge starts flush at x 16 (butt cap)", 16f, minX, 1.5f)
        assertEquals("the wedge ends flush at x 348 (butt cap)", 348f, maxX, 1.5f)
    }

    @Test
    fun `FR-6 - the preview schedule inverts the parameter object's EMA, never a hardcoded alpha`() {
        val graph = openDoc()
        // For TWO different EMA factors: the schedule built from a parameter object
        // with speedSmoothing s, fed through ink.VelocityFilter(s), must reproduce
        // the symmetric target speed profile. A hardcoded alpha (the old 0.35) would
        // break the s = 0.50 case — the wired pen's actual EMA.
        for (smoothing in floatArrayOf(0.50f, 0.35f)) {
            val params = ink.InkParameters(
                baseThickness = 6.67f,
                speedSmoothing = smoothing,
                roundCaps = false,
            )
            val samples = graph.penVelocityPreviewSamples(params)
            assertEquals("the schedule has the tuned sample count", 40, samples.size)
            val filter = ink.VelocityFilter(smoothing)
            for ((index, sample) in samples.withIndex()) {
                val filtered = filter.speedAt(sample.x, sample.y, sample.t)
                if (index == 0) {
                    assertEquals("touch-down reports speed 0", 0f, filtered, 0.01f)
                    continue
                }
                val t = (sample.x - 16f) / 332f
                val target = 110f + (395f - 110f) *
                    Math.pow(kotlin.math.abs(2f * t - 1f).toDouble(), 0.7).toFloat()
                assertEquals(
                    "smoothed speed == target profile at alpha=$smoothing (sample $index)",
                    target,
                    filtered,
                    1.0f,
                )
            }
        }
    }
}
