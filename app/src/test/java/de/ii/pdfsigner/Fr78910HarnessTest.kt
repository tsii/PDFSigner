package de.ii.pdfsigner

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
import de.ii.pdfsigner.ui.screens.FreeTextSizeRange
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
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
 * FR-7..FR-10 REPRODUCTION-HARNESS witnesses (L0 lane, fail-before: every test below
 * is expected RED on 702651c — see reports/FR0_HARNESS.md for the observed result
 * lines). Same harness family as [FrPlaceEditWitnessTest]/[FRAppWiringWitnessTest]:
 * END-TO-END over the PRODUCTION wiring (real touch dispatch on an attached,
 * laid-out 1080×1920 surface), plus the FRAppWiringWitnessTest source-pin pattern
 * for the contracts that live INSIDE the Compose composition (no Compose test
 * infrastructure exists in :app unit tests — resources are off, see
 * app/build.gradle.kts T3R note).
 *
 * - FR-7: with a free-text item in edit mode the placement-preview ghost paints
 *   ONLY on the document area — never inside the sheet's input-field bounds
 *   (including the IME-lifted sheet). Reproduced by really zooming + panning the
 *   page while S06 is open (the S06 fall-through regime) so the selected item's
 *   ghost rect lands in the sheet band; pinned at the ghost PAINT site.
 * - FR-8: after [AppGraph.resizeSelectedFreeText] the NEXT recomposed previewState
 *   carries the new sizePt + the proportionally scaled text style. RECONCILED
 *   (2026-12-02, lane/fr-rec): L1 removed the stale `remember(graph.surfaceFrame)`
 *   cache — FreeTextHost now feeds the ghost via the DIRECT call
 *   `previewState = graph.freeTextPreviewState()` (PdfSignerApp.kt), so the pin now
 *   drives that production seam: wiring pin (direct call, no stale key) + the
 *   recomposed ghost (the fresh seam read) carries new size/rect/style.
 * - FR-9: ghost rect/text geometry == final overlay rect/text style through the
 *   SAME computed seam, in the ACTIVATED (re-edit) flow too. RECONCILED (2026-12-02,
 *   lane/fr-rec): the merged fix routes the style through the ONE seam
 *   [AppGraph.freeTextStyleFor] (feeds BOTH freeTextPreviewState.textStyle and
 *   FreeTextFrameOverlay) — the pin now asserts VALUE equality with that seam plus
 *   the composition consumption site (S06 ghost uses p.textStyle), replacing the
 *   pre-merge `host.contains("textStyle")` name pin (the call-site param moved).
 * - FR-10: the S04b corner-handle drag on a re-activated placement must drive the
 *   rescale path ([SignaturePlacementController].beginRescale/rescaleBy) with the
 *   OPPOSITE corner anchored. RECONCILED (2026-12-02, lane/fr-rec): L2 wired the
 *   handles as Compose pointerInput hit areas INSIDE PlacementFrameOverlay
 *   (PlacementFrame.kt PlacementHandleHitArea) — a drag dispatched on the
 *   DocumentSurface View can never reach them (the pre-merge reproduction did
 *   exactly that and only exercised the move path). The pin now composes the
 *   PRODUCTION overlay in a real ComposeView over the same viewport and dispatches
 *   the drag at the real handle position (the FR10HandleResizeWitnessTest
 *   discipline), asserting rescale + opposite-corner anchor + FR-1/FR-2
 *   protection (the committed list untouched).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Fr78910HarnessTest {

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

    /** A single-finger drag by ([dxPx], [dyPx]) SCREEN pixels from a SCREEN point. */
    private fun dragFromScreen(graph: AppGraph, sx: Float, sy: Float, dxPx: Float, dyPx: Float) {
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

    private fun uiScreensSource(name: String): String =
        File(repoRoot(), "ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/$name").readText()

    private fun sourceBlock(source: String, startMarker: String, endMarker: String): String {
        val start = source.indexOf(startMarker)
        assertTrue("harness witness: '$startMarker' not found in the production source", start >= 0)
        val end = source.indexOf(endMarker, start)
        assertTrue("harness witness: '$endMarker' not found after '$startMarker'", end > start)
        return source.substring(start, end)
    }

    // ------------------------------------------------------------- FR-7 (ghost paint area)

    /**
     * FR-7: the S06 placement-preview ghost paints ONLY on the document area — never
     * inside the sheet's input-field bounds (incl. the IME-lifted sheet).
     *
     * Reproduction (real dispatch): place a free-text item low on the page, then —
     * while S06 is open — REALLY zoom and pan the page (the S06 fall-through regime:
     * touches outside the item frame are the surface's pan/zoom). The selected item's
     * ghost rect (what the composition paints, [FreeTextScreen]'s ghost Box) lands
     * INSIDE the sheet's input-field band — today the ghost is drawn in the
     * full-screen `overlay` slot, ABOVE the sheet, unclipped, so it paints right
     * over the field. The pin is at the ghost PAINT site (the composition-level
     * contract; the FRAppWiringWitnessTest source-pin pattern — no Compose test
     * infrastructure exists in :app unit tests).
     */
    @Test
    fun `FR-7 - the ghost paints only on the document area, never inside the sheet input-field bounds`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(200f, 40f)) // low on the page
        graph.editSelectedFreeText("Low note")
        assertEquals(AppMode.FreeText, graph.mode)

        // Zoom ×2 while S06 is open (focus far above the item frame — the S06
        // fall-through: the surface's own zoom regime). This unlocks the pan range
        // (at fit scale the page is SHORTER than the viewport and cannot scroll).
        pinchAt(graph, PdfPoint(300f, 700f), span0 = minScalingSpan, span1 = 2f * minScalingSpan)
        val zoomed = graph.surface.surfaceTransform!!.scale
        assertTrue("precondition: the document zoomed while S06 is open (scale=$zoomed)", zoomed > 3f)

        // Pan the page DOWN (content follows the finger) so the item's frame rect
        // moves into the sheet band.
        dragFromScreen(graph, sx = 100f, sy = 200f, dxPx = 0f, dyPx = 700f)

        // The ghost rect the composition paints (the preview seam, dp == px here):
        val preview = graph.freeTextPreviewState()
        assertNotNull("the S06 ghost state exists while an item is selected", preview)
        val ghostTop = preview!!.offsetY.value
        val ghostBottom = ghostTop + preview.height.value
        val ghostLeft = preview.offsetX.value
        val ghostRight = ghostLeft + preview.width.value

        // The sheet's input-field bounds in the SAME dp space (the S06 master:
        // sheet top 640 (276 dp tall), field 704–756 → the field starts 64 dp below
        // the sheet top and is FieldEditorHeight tall; the sheet is bottom-anchored
        // — and lifts ABOVE the IME via imePadding, so the band RISES with the IME).
        val density = appContext.resources.displayMetrics.density
        val screenHDp = graph.surface.height.toFloat() / density
        val sheetTopDp = screenHDp - PdfSignerDimensions.FreeTextSheetHeight.value
        val fieldTopDp = sheetTopDp + 64f
        val fieldBottomDp = fieldTopDp + PdfSignerDimensions.FieldEditorHeight.value

        // RED pin — the ghost PAINT site must constrain the ghost to the document
        // area: no part of the ghost may paint inside the sheet's input-field bounds
        // (clip/exclude the sheet band, ime-aware for the lifted sheet). Today the
        // ghost Box in FreeTextScreen's overlay slot has NO clipping at all.
        val ghostBlock = sourceBlock(
            uiScreensSource("S06FreeText.kt"),
            // Start at the SheetOverlay call so the pin proves the ghost lives in the
            // OVER-SCRIM slot (BEFORE the opaque, IME-lifted sheet column) — the old
            // `contains("ime")` pin was vacuous (review P2: the substring "ime" matches
            // `PdfSignerDimensions`, not IME-awareness; the z-order seam is the slot).
            startMarker = "SheetOverlay(",
            endMarker = "data class FreeTextPreviewState",
        )
        assertTrue(
            "FR-7: the ghost must be clipped/bounded to the document area and must exclude the " +
                "IME-lifted sheet's input-field bounds [$fieldTopDp..$fieldBottomDp dp]; reproduced: " +
                "the ghost rect ($ghostLeft,$ghostTop..$ghostRight,$ghostBottom) lands in the sheet band " +
                "and the paint site draws it unclipped above the sheet — got:\n$ghostBlock",
            ghostBlock.contains("overScrim") && ghostBlock.contains("clipToBounds"),
        )
    }

    // ------------------------------------------------------------- FR-8 (stale ghost after resize)

    /**
     * FR-8: after [AppGraph.resizeSelectedFreeText] (a size change) the NEXT
     * recomposed previewState carries the new sizePt + the proportionally scaled text
     * style. RECONCILED (2026-12-02): the production wiring (PdfSignerApp FreeTextHost)
     * now feeds the ghost via the DIRECT call `previewState = graph.freeTextPreviewState()`
     * — L1 removed the stale `remember(graph.surfaceFrame)` cache that kept the ghost
     * at the OLD size until the next pan/zoom. The pin drives that seam: (1) the wiring
     * pin — the composition must subscribe DIRECTLY (no stale key between the seam
     * and the ghost), and (2) the recomposed ghost — the fresh seam read — carries
     * the new size, the resized frame rect and the scaled text style.
     */
    @Test
    fun `FR-8 - after resizeSelectedFreeText the next recomposed ghost carries the new size and scaled text`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(200f, 600f))
        graph.editSelectedFreeText("Resize me")
        assertEquals(AppMode.FreeText, graph.mode)
        val density = appContext.resources.displayMetrics.density
        val scale = graph.surface.surfaceTransform!!.scale
        val sizeBefore = graph.selectedFreeText!!.effectiveSizePt.toInt()
        val rectBefore = graph.freeTextFrameRectFor(graph.selectedFreeText!!)!!

        // The PRODUCTION wiring (the composition-level contract; the FRAppWiring
        // source-pin pattern — no Compose test infrastructure in :app unit tests).
        val host = sourceBlock(
            appSource("PdfSignerApp.kt"),
            startMarker = "private fun FreeTextHost",
            endMarker = "The selected free-text item's frame",
        )
        assertTrue(
            "FR-8 wiring pin: FreeTextHost must feed the ghost via the DIRECT freeTextPreviewState " +
                "call (L1's fix; a return to a remember-cached value would re-open the stale-ghost " +
                "defect — every recomposition must re-read the seam):\n${host.substring(host.indexOf("FreeTextScreen"))}",
            host.contains("previewState = graph.freeTextPreviewState()"),
        )
        assertTrue(
            "FR-8 wiring pin: the stale remember(graph.surfaceFrame) ghost cache must not come " +
                "back (a size change does NOT bump the frame counter)",
            !host.contains("remember(graph.surfaceFrame)"),
        )

        val newSize = (sizeBefore + 6).coerceIn(FreeTextSizeRange.start, FreeTextSizeRange.endInclusive)
        graph.resizeSelectedFreeText(newSize)
        assertEquals(
            "precondition: the engine applied the resize (the item carries the new size)",
            newSize,
            graph.selectedFreeText!!.effectiveSizePt.toInt(),
        )

        // The NEXT recomposed ghost under the production direct-subscription wiring:
        // exactly what the composition renders on the next frame — a FRESH seam read
        // (no cached value survives the resize).
        val recomposed: de.ii.pdfsigner.ui.screens.FreeTextPreviewState = graph.freeTextPreviewState()!!

        assertEquals(
            "FR-8: the NEXT recomposed ghost must carry the new sizePt (direct seam read: " +
                "before=$sizeBefore pt, recomposed=${recomposed.sizePt} pt, " +
                "item=${graph.selectedFreeText!!.effectiveSizePt.toInt()} pt)",
            newSize,
            recomposed.sizePt,
        )
        // The recomposed ghost's RECT must follow the resized item's frame too (the
        // box grows/shrinks with the text em — the SAME seam the final overlay reads).
        val rectAfter = graph.freeTextFrameRectFor(graph.selectedFreeText!!)!!
        assertEquals(
            "FR-8: the recomposed ghost x must track the resized frame",
            rectAfter.left / density,
            recomposed.offsetX.value,
            0.01f,
        )
        assertEquals(
            "FR-8: the recomposed ghost y must track the resized frame",
            rectAfter.top / density,
            recomposed.offsetY.value,
            0.01f,
        )
        assertEquals(
            "FR-8: the recomposed ghost width must track the resized frame",
            rectAfter.width() / density,
            recomposed.width.value,
            0.01f,
        )
        assertEquals(
            "FR-8: the recomposed ghost height must track the resized frame",
            rectAfter.height() / density,
            recomposed.height.value,
            0.01f,
        )
        // Proportionally scaled text style: the ghost's text em follows the size
        // change through the SAME computed seam the final overlay renders
        // ([AppGraph.freeTextStyleFor] — fontSizePt × transform.scale px → sp).
        val textPxAfter = graph.freeTextItemTextPx(graph.selectedFreeText!!)!!
        assertEquals(
            "FR-8: the final overlay's text em scales with the new size",
            newSize.toFloat(),
            textPxAfter / scale,
            0.05f,
        )
        assertNotNull(
            "FR-8: the recomposed ghost carries the seam-computed (non-null) text style",
            recomposed.textStyle,
        )
        assertEquals(
            "FR-8: the recomposed ghost's text em must equal the resized item's (the shared " +
                "freeTextStyleFor seam: fontSizePt × scale)",
            textPxAfter,
            recomposed.textStyle!!.fontSize.value * density,
            0.05f,
        )
        // Rect sanity: the base seam really changed with the resize (the ghost's
        // staleness was a CACHE defect, not a seam defect).
        assertTrue("precondition: the resized frame differs from before", rectAfter != rectBefore)
    }

    // ------------------------------------------------------------- FR-9 (activated-flow ghost fidelity)

    /**
     * FR-9: ghost rect/text geometry == final overlay rect/text style through the
     * SAME computed seam, in the ACTIVATED (re-edit) flow too — not just the
     * tap-placement flow FR-5 pinned. RECONCILED (2026-12-02): the merged fix routes
     * the style through the ONE seam [AppGraph.freeTextStyleFor] — it feeds BOTH the
     * ghost ([freeTextPreviewState].textStyle) and the final item overlay
     * (FreeTextFrameOverlay). The pin asserts (a) rect fidelity at the pure seam in
     * the real tap-activation flow (unchanged), and (b) VALUE equality of the ghost's
     * text style with that one seam plus the composition consumption site (the S06
     * ghost renders p.textStyle) — strictly stronger than the pre-merge
     * `host.contains("textStyle")` name pin (the FreeTextScreen call-site never
     * gained a textStyle param; the style moved into the preview state).
     */
    @Test
    fun `FR-9 - in the activated flow the ghost rect and text style equal the final overlay through the same seam`() {
        val graph = openDoc()
        // The placement flow (FR-5's pinned path) produces the committed item …
        graph.placeFreeText(0, PdfPoint(150f, 500f))
        graph.editSelectedFreeText("Activated item")
        val committed = graph.selectedFreeText!!
        graph.commitFreeText()
        assertEquals(AppMode.Browse, graph.mode)

        // … the ACTIVATED (re-edit) flow: a REAL tap on the item (OW-88 hit order —
        // free texts first) re-opens the S06 editor over the SAME committed item.
        tapAt(graph, PdfPoint(committed.item.position.x + 3f, committed.item.position.y))
        assertEquals("the tap re-activates the S06 editor", AppMode.FreeText, graph.mode)
        val selected = graph.selectedFreeText!!
        assertEquals("the ACTIVATED item is the committed one", committed.item, selected.item)

        // (a) RECT fidelity in the activated flow: the ghost rect IS the final item
        // rect — the SAME computed seam the final overlay renders, dp-converted.
        val density = appContext.resources.displayMetrics.density
        val base = graph.freeTextFrameRectFor(selected)!!
        val previewNullable = graph.freeTextPreviewState()
        assertNotNull("the activated item has a ghost", previewNullable)
        val preview = previewNullable!!
        assertEquals("ghost x == final item rect x", base.left / density, preview.offsetX.value, 0.01f)
        assertEquals("ghost y == final item rect y", base.top / density, preview.offsetY.value, 0.01f)
        assertEquals("ghost width == final item rect width", base.width() / density, preview.width.value, 0.01f)
        assertEquals("ghost height == final item rect height", base.height() / density, preview.height.value, 0.01f)
        assertEquals("ghost text == the item's text", selected.item.text, preview.text)
        assertEquals("ghost size == the item's size", selected.item.fontSizePt.toInt(), preview.sizePt)

        // (b) TEXT-STYLE fidelity: the ghost's text style must come from the SAME
        // computed seam as the final overlay's — [AppGraph.freeTextStyleFor] feeds
        // BOTH the ghost ([freeTextPreviewState].textStyle) and the final item
        // overlay (FreeTextFrameOverlay renders `graph.freeTextStyleFor(selected)`).
        // RECONCILED pin: VALUE equality through the one seam (the pre-merge
        // `host.contains("textStyle")` name pin went stale — the style moved into the
        // preview state, no call-site param).
        val overlayStyle = graph.freeTextStyleFor(selected)!!
        val overlayTextEmPx = graph.freeTextItemTextPx(selected)!!
        assertNotNull("the ghost carries a computed text style", preview.textStyle)
        assertEquals(
            "FR-9: the ghost's text style must equal the final overlay's style through the ONE " +
                "computed seam ([AppGraph.freeTextStyleFor] feeds both the ghost and the final " +
                "item overlay)",
            overlayStyle,
            preview.textStyle,
        )
        assertEquals(
            "FR-9: the shared style's em equals the overlay's computed em (freeTextItemTextPx)",
            overlayTextEmPx,
            preview.textStyle!!.fontSize.value * density,
            0.01f,
        )
        // The composition must actually FEED the ghost the carried style (the paint
        // site consumes p.textStyle — no default fallback while the state carries one).
        val ghostPaint = sourceBlock(
            uiScreensSource("S06FreeText.kt"),
            startMarker = "previewState?.let",
            endMarker = "data class FreeTextPreviewState",
        )
        assertTrue(
            "FR-9: the S06 ghost paint site must render the state's carried text style " +
                "(textStyle = p.textStyle), not a locally recomputed one",
            ghostPaint.contains("textStyle = p.textStyle"),
        )
    }

    // --------------------------------------------- FR-10 (corner-handle rescale)

    /**
     * The PRODUCTION placement-frame overlay composed in a bare ComponentActivity at
     * density 3 — the FreeTextOverlayRenderWitnessTest / FR10HandleResizeWitnessTest
     * discipline: the composed overlay covers the SAME 1080×1920 px viewport the
     * surface maps into, so a pointer dispatched on the ComposeView at the surface's
     * screen coordinates lands on the REAL handle hit areas (PlacementFrame.kt
     * PlacementHandleHitArea — Compose pointerInput elements that a touch dispatched
     * on the DocumentSurface View can never reach).
     */
    private fun composeFrameOverlay(graph: AppGraph): View {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        activity.setContentView(view, ViewGroup.LayoutParams(1080, 1920))
        view.setContent {
            MaterialTheme {
                CompositionLocalProvider(LocalDensity provides Density(3f, 1f)) {
                    Box(Modifier.size((1080 / 3f).dp, (1920 / 3f).dp)) {
                        PlacementFrameOverlay(graph)
                    }
                }
            }
        }
        idleMain()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, 1080, 1920)
        idleMain()
        return view
    }

    /** The placement's frame rect in SCREEN px (the overlay's own mapping, OW-9):
     * `[0]=left, [1]=top, [2]=right, [3]=bottom` (screen y-down). */
    private fun frameRectPx(graph: AppGraph, placement: de.ii.pdfsigner.core.SignaturePlacement): FloatArray {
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

    /** A real single-finger drag on the Compose overlay: DOWN at ([fromX],[fromY]),
     * MOVEs by ([dx],[dy]) in 8 steps, UP — real Compose pointer dispatch. */
    private fun dragOnOverlay(view: View, fromX: Float, fromY: Float, dx: Float, dy: Float) {
        // Hermetic dispatch: drain any pending main-looper messages left by earlier
        // tests BEFORE the gesture starts — a mid-gesture message can recompose the
        // overlay and cancel the running drag coroutine (order-dependence probe
        // 2026-12-02: Fr10+Fr3 residue, trio repro).
        idleMain()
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

    /**
     * FR-10: the S04b corner-handle drag on a RE-ACTIVATED placement must drive the
     * rescale path — [de.ii.pdfsigner.ui.document.signature.SignaturePlacementController]
     * .beginRescale/rescaleBy — with the OPPOSITE corner anchored. RECONCILED
     * (2026-12-02): L2 wired the handles as Compose pointerInput hit areas inside
     * [PlacementFrameOverlay] (PlacementFrame.kt PlacementHandleHitArea) — the
     * pre-merge reproduction dispatched the drag on the DocumentSurface View (the
     * handle events can never arrive there; it only exercised the MOVE path). The
     * pin now composes the PRODUCTION overlay and dispatches a REAL drag starting ON
     * the top-right corner handle, outward along the frame diagonal: the placement
     * must RESCALE (not move), the opposite corner must stay anchored, and the
     * committed list must stay untouched (FR-1/FR-2 protection — the same guard
     * FR10HandleResizeWitnessTest W-HANDLE-REACT pins). The pinch path on a
     * re-activated placement stays pinned by FrPlaceEditWitnessTest W-EDIT.
     */
    @Test
    fun `FR-10 - a corner-handle drag on a re-activated placement drives beginRescale-rescaleBy`() {
        val graph = openDoc()
        // The production resume flow: insert → Done, then tap the finalized
        // placement → the S04b edit session over the SAME placement.
        placeStoredSignature(graph, PdfPoint(150f, 650f))
        assertEquals(AppMode.Browse, graph.mode)
        tapAt(graph, PdfPoint(150f, 650f))
        assertEquals("the tap re-activated the placement edit", AppMode.SignPlace, graph.mode)
        val before = graph.activePlacement!!
        assertEquals("precondition: the draft starts unscaled", 1f, before.scale, 0.001f)
        val boundsBefore = SignatureGeometry.placedBounds(before.ink!!, before)

        // The composed PRODUCTION overlay (the handle hit areas live here).
        val view = composeFrameOverlay(graph)

        // The top-right corner handle's REAL screen position, dragged ~60% of the
        // frame diagonal OUTWARD (away from the placement's centre — the user's
        // natural resize gesture on a corner handle).
        val frame = frameRectPx(graph, before)
        val diagX = frame[2] - frame[0]
        val diagY = frame[3] - frame[1]
        val diag = kotlin.math.sqrt(diagX * diagX + diagY * diagY)
        val drag = 0.6f * diag
        dragOnOverlay(
            view,
            frame[2], frame[1], // the top-right corner (the hit area centres on it)
            diagX / diag * drag, -diagY / diag * drag, // outward along the diagonal
        )

        val after = graph.activePlacement
        assertNotNull("the edit session survived the handle drag", after)
        assertTrue(
            "FR-10: a drag on the corner handle must RESCALE the placement (handle pointer input → " +
                "beginRescale/rescaleBy), with the opposite corner anchored — " +
                "scale ${before.scale} → ${after!!.scale}",
            after.scale > before.scale,
        )
        // Corner-anchored scaling from the dragged (screen top-right = user-space
        // TOP-right — user y is UP) corner: the OPPOSITE user-space (left, bottom)
        // corner stays put (same mapping discipline as FR10HandleResizeWitnessTest's
        // bottom-right drag: screen bottom = user minimum-y).
        val boundsAfter = SignatureGeometry.placedBounds(after.ink!!, after)
        assertEquals(
            "FR-10: the opposite corner's left stays fixed (corner-anchored rescale)",
            boundsBefore.left,
            boundsAfter.left,
            0.1f,
        )
        assertEquals(
            "FR-10: the opposite corner's bottom stays fixed (corner-anchored rescale)",
            boundsBefore.bottom,
            boundsAfter.bottom,
            0.1f,
        )
        assertTrue(
            "FR-10: the dragged corner moved outward (right: ${boundsBefore.right} → ${boundsAfter.right})",
            boundsAfter.right > boundsBefore.right,
        )
        assertTrue(
            "FR-10: the dragged corner moved outward (user top rose: " +
                "${boundsBefore.top} → ${boundsAfter.top})",
            boundsAfter.top > boundsBefore.top,
        )
        // FR-1/FR-2 protection: the committed list is untouched while the draft
        // rescales (Done replaces — the draft never mutates the entry in place).
        assertEquals(
            "FR-1/FR-2: the committed placement is untouched while the draft rescales",
            1f,
            graph.signaturePlacements[0].scale,
            0.001f,
        )
    }
}
