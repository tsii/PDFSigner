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
 *   carries the new sizePt + the proportionally scaled text style. Production
 *   model: `previewState = remember(graph.surfaceFrame) { freeTextPreviewState() }`
 *   (PdfSignerApp FreeTextHost) — a size change does NOT bump `surfaceFrame`, so the
 *   remembered ghost stays at the OLD size/rect. The test models EXACTLY that
 *   remember semantic at the seam and asserts the recomposed ghost carries the
 *   new size (RED today; green once the invalidation key covers size changes).
 * - FR-9: ghost rect/text geometry == final overlay rect/text style through the
 *   SAME computed seam, in the ACTIVATED (re-edit) flow too. The rect half is a
 *   pure seam compare in the real tap-activation flow; the TEXT-STYLE half is RED:
 *   the ghost renders the master-default 17 sp [de.ii.pdfsigner.ui.chrome
 *   .FreeTextItemTextStyle] while the final overlay scales its style through
 *   [AppGraph.freeTextItemTextPx] — the FreeTextHost wiring must feed the ghost
 *   the seam-computed style.
 * - FR-10: the REAL S04b handle defect — the corner handles of the S04b frame
 *   ([de.ii.pdfsigner.ui.chrome.SignaturePlacementFrame] in ui/chrome/PlacementFrame.kt)
 *   are VISUAL-ONLY today (drawBehind circles, zero pointer input): a real drag
 *   starting ON a corner handle of a re-activated placement must drive the
 *   rescale path ([de.ii.pdfsigner.ui.document.signature.SignaturePlacementController]
 *   .beginRescale/rescaleBy) — today the same drag reaches the MOVE path and the
 *   scale never changes. (The pinch path on a re-activated placement is INTACT and
 *   stays pinned by FrPlaceEditWitnessTest W-EDIT.)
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

    /** The production S04b insert flow: stored signature → tap → Done. */
    private fun placeStoredSignature(graph: AppGraph, at: PdfPoint) {
        graph.setSavedSignatureForTesting(sigA)
        graph.placeSavedSignature()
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
            startMarker = "previewState?.let",
            endMarker = "data class FreeTextPreviewState",
        )
        assertTrue(
            "FR-7: the ghost must be clipped/bounded to the document area and must exclude the " +
                "IME-lifted sheet's input-field bounds [$fieldTopDp..$fieldBottomDp dp]; reproduced: " +
                "the ghost rect ($ghostLeft,$ghostTop..$ghostRight,$ghostBottom) lands in the sheet band " +
                "and the paint site draws it unclipped above the sheet — got:\n$ghostBlock",
            ghostBlock.contains("clip") && ghostBlock.contains("ime"),
        )
    }

    // ------------------------------------------------------------- FR-8 (stale ghost after resize)

    /**
     * FR-8: after [AppGraph.resizeSelectedFreeText] (a size change) the NEXT
     * recomposed previewState carries the new sizePt + the proportionally scaled text
     * style. Production wiring (PdfSignerApp FreeTextHost):
     * `previewState = remember(graph.surfaceFrame) { graph.freeTextPreviewState() }`
     * — the ONLY cache key is the surface's frame counter, and a free-text size
     * change does NOT bump it (only [DocumentSurface.onScrollChanged] does), so the
     * remembered ghost stays at the OLD size/rect until the next pan/zoom. The test
     * models EXACTLY that remember semantic at the seam (the composition cannot run
     * in :app unit tests) and asserts the recomposed ghost carries the new size.
     */
    @Test
    fun `FR-8 - after resizeSelectedFreeText the next recomposed ghost carries the new size and scaled text`() {
        val graph = openDoc()
        graph.placeFreeText(0, PdfPoint(200f, 600f))
        graph.editSelectedFreeText("Resize me")
        assertEquals(AppMode.FreeText, graph.mode)
        val scale = graph.surface.surfaceTransform!!.scale
        val sizeBefore = graph.selectedFreeText!!.effectiveSizePt.toInt()
        val rectBefore = graph.freeTextFrameRectFor(graph.selectedFreeText!!)!!

        // The production ghost cache: value + key as the composition sees them now.
        val keyBefore = graph.surfaceFrame
        val ghostBefore = graph.freeTextPreviewState()!!

        val newSize = (sizeBefore + 6).coerceIn(FreeTextSizeRange.start, FreeTextSizeRange.endInclusive)
        graph.resizeSelectedFreeText(newSize)
        assertEquals(
            "precondition: the engine applied the resize (the item carries the new size)",
            newSize,
            graph.selectedFreeText!!.effectiveSizePt.toInt(),
        )

        // The NEXT recomposed previewState under the PRODUCTION remember semantic:
        // remember(graph.surfaceFrame) — the cached value survives while the key is
        // unchanged; only a key change recomputes the seam.
        val recomposed: de.ii.pdfsigner.ui.screens.FreeTextPreviewState =
            if (graph.surfaceFrame == keyBefore) ghostBefore else graph.freeTextPreviewState()!!

        assertEquals(
            "FR-8: the NEXT recomposed ghost must carry the new sizePt (stale remember(graph.surfaceFrame) " +
                "cache: before=$sizeBefore pt, recomposed=${recomposed.sizePt} pt, item=${graph.selectedFreeText!!.effectiveSizePt.toInt()} pt)",
            newSize,
            recomposed.sizePt,
        )
        // The recomposed ghost's RECT must follow the resized item's frame too (the
        // box grows/shrinks with the text em — the SAME seam the final overlay reads).
        val rectAfter = graph.freeTextFrameRectFor(graph.selectedFreeText!!)!!
        assertEquals(
            "FR-8: the recomposed ghost width must track the resized frame",
            rectAfter.width() / appContext.resources.displayMetrics.density,
            recomposed.width.value,
            0.01f,
        )
        // Proportionally scaled text style: the ghost's text em follows the size
        // change through the SAME computed seam the final overlay renders
        // ([AppGraph.freeTextItemTextPx] = fontSizePt × transform.scale).
        val textPxAfter = graph.freeTextItemTextPx(graph.selectedFreeText!!)!!
        assertEquals(
            "FR-8: the final overlay's text em scales with the new size",
            newSize.toFloat(),
            textPxAfter / scale,
            0.05f,
        )
        assertEquals(
            "FR-8: the recomposed ghost's text em must equal the resized item's (sizePt × scale)",
            textPxAfter,
            recomposed.sizePt * scale,
            0.05f,
        )
        // Rect sanity: the base seam really changed with the resize (the ghost's
        // staleness is a CACHE defect, not a seam defect).
        assertTrue("precondition: the resized frame differs from before", rectAfter != rectBefore)
    }

    // ------------------------------------------------------------- FR-9 (activated-flow ghost fidelity)

    /**
     * FR-9: ghost rect/text geometry == final overlay rect/text style through the
     * SAME computed seam, in the ACTIVATED (re-edit) flow too — not just the
     * tap-placement flow FR-5 pinned. The rect half is asserted at the pure seam in
     * the REAL tap-activation flow; the text-style half is RED today: the ghost
     * renders the master-default 17 sp style while the final overlay scales its
     * style through [AppGraph.freeTextItemTextPx] — FreeTextHost must feed the ghost
     * the seam-computed style (source pin: composition-level contract).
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

        // (b) TEXT-STYLE fidelity (RED today): the ghost's text style must come from
        // the SAME computed seam as the final overlay's — [AppGraph.freeTextItemTextPx]
        // (fontSizePt × transform.scale) → sp, exactly what FreeTextFrameOverlay feeds
        // [de.ii.pdfsigner.ui.chrome.FreeTextItemFrame]. Today the ghost paints the
        // master-default 17 sp [de.ii.pdfsigner.ui.chrome.FreeTextItemTextStyle]
        // (the ghost call site passes NO text style), so at the current zoom the ghost
        // text diverges from the final overlay text.
        val overlayTextEmPx = graph.freeTextItemTextPx(selected)!!
        val masterGhostEmPx = 17f * density // FreeTextItemTextStyle.fontSize (the default the ghost paints)
        val host = sourceBlock(
            appSource("PdfSignerApp.kt"),
            startMarker = "private fun FreeTextHost",
            endMarker = "The selected free-text item's frame",
        )
        assertTrue(
            "FR-9: the ghost's text style must be derived through the SAME computed seam as the final " +
                "overlay's ([AppGraph.freeTextItemTextPx] → sp): today the ghost paints the master-default " +
                "17 sp (${masterGhostEmPx}px) while the final overlay renders ${overlayTextEmPx}px at the current " +
                "zoom — FreeTextHost must feed the ghost the seam-computed text style (as FreeTextFrameOverlay " +
                "does for the final item); got:\n${host.substring(host.indexOf("FreeTextScreen"))}",
            host.contains("textStyle"),
        )
    }

    // ------------------------------------------------------------- FR-10 (visual-only corner handles)

    /**
     * FR-10: the REAL S04b handle defect — the corner handles of the placement frame
     * (ui/chrome/PlacementFrame.kt [de.ii.pdfsigner.ui.chrome.SignaturePlacementFrame])
     * are VISUAL-ONLY today: they are drawn (drawBehind circles at the frame's
     * corners) but carry NO pointer input, so a handle drag never reaches the rescale
     * path. The witness drives a REAL drag that starts ON the top-right corner
     * handle of a RE-ACTIVATED placement (the editPlacement→resume flow) and drags it
     * outward: the handle pointer input must drive
     * [de.ii.pdfsigner.ui.document.signature.SignaturePlacementController.beginRescale]
     * → [rescaleBy] — the placement's scale must grow. Today the same drag reaches
     * the MOVE path (a drag anywhere moves the draft) and the scale never changes.
     * (The pinch rescale on a re-activated placement is INTACT — pinned green by
     * FrPlaceEditWitnessTest W-EDIT.)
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

        // The top-right corner handle's REAL screen position (the frame overlay
        // draws [SignaturePlacementFrame] over the placement's screen bounds; the
        // handles sit at the box corners — drawHandle(Offset(size.width, 0f), …)).
        val transform = graph.surface.surfaceTransform!!
        val bounds = SignatureGeometry.placedBounds(before.ink!!, before)
        val (hx, hy) = transform.userToScreen(before.page, PdfPoint(bounds.right, bounds.top))

        // A REAL drag starting on the handle, outward (away from the placement's
        // centre): this is the handle pointer input that must rescale the draft.
        dragFromScreen(graph, sx = hx, sy = hy, dxPx = 140f, dyPx = -100f)

        val after = graph.activePlacement
        assertNotNull("the edit session survived the handle drag", after)
        assertTrue(
            "FR-10: a drag on the corner handle must RESCALE the placement (handle pointer input → " +
                "beginRescale/rescaleBy); the handles are visual-only today — the drag moved the draft " +
                "(position ${before.position} → ${after!!.position}) and the scale stayed ${after.scale}",
            after.scale > before.scale,
        )
    }
}
