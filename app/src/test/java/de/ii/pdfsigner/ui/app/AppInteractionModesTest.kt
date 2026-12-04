package de.ii.pdfsigner.ui.app

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import de.ii.pdfsigner.ui.document.signature.asPlacementInk
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * T13 Phase B witness battery: the interaction modes over the REAL engine document
 * (fixtures/out/form.pdf — the T0a authoritative set) with a fake tile source
 * (the Robolectric tier has no platform PdfRenderer).
 *
 * Covers: field enumeration → tap routing (sig field opens the pen per the T5
 * contract; text field opens the editor; fill lands in DocState), free-text
 * tap-to-place + edit through the T7 engine, the capture→store→place flow, and
 * OW-61's production page-geometry seam (insert near the page edge clamps inside
 * the MediaBox).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class AppInteractionModesTest {

    private lateinit var graph: AppGraph
    private lateinit var session: de.ii.pdfsigner.ui.document.real.RealDocumentSession
    private val formsEngine = PdfBoxFormEngine()

    /** A minimal tile source satisfying the surface (no tiles drawn in these tests). */
    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) {
            onReady(null)
        }
        override fun cancel(request: TileRequest) {}
    }

    @Before
    fun setUp() {
        SaveShareTestSupport.initPortAssets()
        val root = walkToWorktreeRoot()
        val pdf = Path.of(root, "fixtures", "out", "form.pdf")
        assertTrue("fixture missing: $pdf", Files.isRegularFile(pdf))

        val source = PdfBoxDocumentSource(
            UriStreamOpener { uri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(uri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(de.ii.pdfsigner.core.Uri(pdf.toUri().toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        session = de.ii.pdfsigner.ui.document.real.RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )

        val appContext = RuntimeEnvironment.getApplication()
        graph = AppGraph(
            appContext,
            DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(document.pageCount), mediaBoxes)
                surface.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, 1080, 1920)
            },
        )
        graph.injectSessionForTesting(
            session,
            Uri.parse(pdf.toUri().toString()),
            OpenedDocument(
                fields = formsEngine.enumerateFields(document),
                initialValues = formsEngine.readFieldValues(document),
                freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
            ),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    /**
     * `ParcelFileDescriptor(FileDescriptor)` is hidden from the compileSdk stub but
     * present at runtime (the same seam the T10 test provider uses); the descriptor is
     * never read here — the fake tile source replaces the platform renderer.
     */
    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(java.io.FileDescriptor::class.java)
            .newInstance(java.io.FileInputStream(java.io.File("/dev/null")).fd)

    private fun walkToWorktreeRoot(): String {
        var dir: java.io.File? = java.io.File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (Path.of(dir.path, "fixtures", "out").toFile().isDirectory) return dir.path
            dir = dir.parentFile
        }
        error("worktree root (fixtures/out) not found")
    }

    // ---------------------------------------------------------------- tap helpers

    /** Dispatches a single tap at the screen position of a user-space point on [page]. */
    private fun tapAt(page: Int, user: PdfPoint) {
        val transform = graph.surface.surfaceTransform!!
        val (sx, sy) = transform.userToScreen(page, user)
        val t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, sx, sy, 0))
        SystemClock.sleep(40)
        val t2 = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t2, t2, MotionEvent.ACTION_UP, sx, sy, 0))
        shadowOf(Looper.getMainLooper()).idle()
    }

    // ---------------------------------------------------------------- fields (D-F2)

    @Test
    fun `the form fixture enumerates with all in-scope field types`() {
        val types = graph.fields.map { it.type }.toSet()
        assertTrue(types.contains(FormFieldType.TEXT))
        assertTrue(types.contains(FormFieldType.SIGNATURE))
        assertTrue(types.isNotEmpty())
    }

    @Test
    fun `tapping a signature field opens the pen directly (D-F2-sigfield)`() {
        val sigField = graph.fields.first { it.type == FormFieldType.SIGNATURE }
        val widget = sigField.widgets.first { it.pageIndex >= 0 }
        val centre = PdfPoint(
            (widget.rect.left + widget.rect.right) / 2f,
            (widget.rect.bottom + widget.rect.top) / 2f,
        )
        tapAt(widget.pageIndex, centre)
        assertTrue("pen must be active after the contract call", graph.surface.penActive)
        assertEquals(AppMode.PenSheet, graph.mode)
    }

    @Test
    fun `tapping a text field opens the PER-FIELD editor and Done fills DocState (D-F2-fields, FR-14)`() {
        val textField = graph.fields.first { it.type == FormFieldType.TEXT }
        val widget = textField.widgets.first { it.pageIndex >= 0 }
        val centre = PdfPoint(
            (widget.rect.left + widget.rect.right) / 2f,
            (widget.rect.bottom + widget.rect.top) / 2f,
        )
        tapAt(widget.pageIndex, centre)
        assertEquals(AppMode.FieldEditor, graph.mode)
        assertEquals("one targeted field", textField, graph.editingField)

        // FR-14: a stray draft on another field must NOT be committed by this sheet's
        // Done — only the tapped field is.
        graph.fields.firstOrNull { it.type == FormFieldType.TEXT && it.qualifiedName != textField.qualifiedName }
            ?.let { unTargeted -> graph.setFieldEditorText(unTargeted, "side draft must not land") }

        graph.setFieldEditorText(textField, "T13 wiring witness")
        assertEquals("T13 wiring witness", graph.editingText)
        graph.commitFieldEditor()

        assertEquals(AppMode.Browse, graph.mode)
        val value = graph.fieldValues[textField.qualifiedName]
        assertTrue("fill must land in fieldValues", value is de.ii.pdfsigner.core.FieldValue.Text)
        assertEquals("T13 wiring witness", (value as de.ii.pdfsigner.core.FieldValue.Text).text)
        graph.fields
            .filter { it.type == FormFieldType.TEXT && it.qualifiedName != textField.qualifiedName }
            .forEach { other ->
                assertTrue("per-field Done must not commit other fields", graph.fieldValues[other.qualifiedName] !is de.ii.pdfsigner.core.FieldValue.Text)
            }
        val doc = graph.docState
        assertNotNull(doc)
        assertEquals("T13 wiring witness", (doc!!.fieldValues[textField.qualifiedName] as de.ii.pdfsigner.core.FieldValue.Text).text)
    }

    @Test
    fun `tapping a checkbox toggles it directly without a sheet (D-F2-fields)`() {
        val checkbox = graph.fields.first { it.type == FormFieldType.CHECKBOX }
        val widget = checkbox.widgets.first { it.pageIndex >= 0 }
        val centre = PdfPoint(
            (widget.rect.left + widget.rect.right) / 2f,
            (widget.rect.bottom + widget.rect.top) / 2f,
        )
        val before = (graph.fieldValues[checkbox.qualifiedName] as? de.ii.pdfsigner.core.FieldValue.Checkbox)?.checked ?: false
        tapAt(widget.pageIndex, centre)
        assertEquals("no editor sheet for checkboxes", AppMode.Browse, graph.mode)
        val after = (graph.fieldValues[checkbox.qualifiedName] as de.ii.pdfsigner.core.FieldValue.Checkbox).checked
        assertEquals(!before, after)
    }

    // ---------------------------------------------------------------- pen regime discipline

    @Test
    fun `pen regime discipline - exactly one input regime at a time`() {
        // Pen tool: sheet mode already has the pen active (sig-field contract path);
        // the pill path arms identically.
        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Pen)
        assertTrue(graph.surface.penActive)
        assertEquals(AppMode.PenSheet, graph.mode)
        assertNull("no tap routing while the pen regime owns events", graph.surface.onSingleTap)

        graph.enterMode(AppMode.PenArmed)
        assertTrue(graph.surface.penActive)
        assertNull(graph.surface.onSingleTap)

        // Switching to browse deactivates the pen (one regime at a time).
        graph.exitToBrowse()
        assertFalse(graph.surface.penActive)
        assertEquals(AppMode.Browse, graph.mode)
        assertNotNull("browse routes taps again", graph.surface.onSingleTap)
    }

    // ---------------------------------------------------------------- free text (D-F4)

    @Test
    fun `text tool tap places a free-text item and edits flow through the engine (D-F4)`() {
        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Text)
        assertEquals(AppMode.Browse, graph.mode)

        val page = 0
        val anchor = PdfPoint(100f, 500f)
        tapAt(page, anchor)
        assertEquals(AppMode.FreeText, graph.mode)
        assertEquals(1, graph.freeTexts.size)
        val placed = graph.freeTexts.first()
        assertEquals(page, placed.item.page)
        assertEquals(anchor.x, placed.item.position.x, 0.01f)
        assertEquals(anchor.y, placed.item.position.y, 0.01f)

        graph.editSelectedFreeText("Received, thanks!")
        graph.resizeSelectedFreeText(20)
        val item = graph.freeTexts.first().item
        assertEquals("Received, thanks!", item.text)
        assertEquals(20f, item.fontSizePt, 0.01f)
        assertNotNull(graph.docState)
        assertEquals("Received, thanks!", graph.docState!!.freeTexts.first().text)

        graph.commitFreeText()
        assertEquals(AppMode.Browse, graph.mode)
    }

    // ---------------------------------------------------------------- signature store (D-F3-store) + OW-61

    /** A synthetic saved signature: one horizontal stroke near the origin. */
    private fun syntheticSignature(): SavedSignature {
        val stroke = InkStroke(
            page = 0,
            points = listOf(
                StrokePoint(0f, 0f, 3f),
                StrokePoint(50f, 20f, 4f),
                StrokePoint(100f, 0f, 3f),
            ),
            colorArgb = AppGraph.SAVED_SIGNATURE_INK,
            baseWidth = 3.5f,
        )
        return SavedSignature.capture(listOf(stroke))
    }

    @Test
    fun `placement insertion clamps inside the page MediaBox (OW-61 production seam)`() {
        val signature = syntheticSignature()
        graph.beginPlacementForTesting(signature)
        assertEquals(AppMode.SignPlace, graph.mode)

        // Insert near the page's LEFT-BOTTOM corner — outside would be forbidden; the
        // production page-geometry seam must clamp the ink bounds inside the MediaBox.
        val mediaBox = graph.surface.mediaBoxes.first()
        tapAt(0, PdfPoint(mediaBox.left + 1f, mediaBox.bottom + 1f))
        val placement = graph.activePlacement
        assertNotNull("tap must insert a placement", placement)
        val bounds = SignatureGeometry.placedBounds(signature, placement!!)
        assertTrue(
            "ink bounds must stay inside the MediaBox (OW-61): $bounds vs $mediaBox",
            bounds.left >= mediaBox.left - 0.01f &&
                bounds.right <= mediaBox.right + 0.01f &&
                bounds.bottom >= mediaBox.bottom - 0.01f &&
                bounds.top <= mediaBox.top + 0.01f,
        )

        graph.finalizePlacement()
        assertEquals(AppMode.Browse, graph.mode)
        assertEquals(1, graph.signaturePlacements.size)
        assertEquals(1, graph.docState!!.signaturePlacements.size)
    }

    @Test
    fun `placement delete discards the active placement (S04b Delete)`() {
        graph.beginPlacementForTesting(syntheticSignature())
        val mediaBox = graph.surface.mediaBoxes.first()
        tapAt(0, PdfPoint((mediaBox.left + mediaBox.right) / 2f, (mediaBox.bottom + mediaBox.top) / 2f))
        assertNotNull(graph.activePlacement)
        graph.deleteActivePlacement()
        assertEquals(AppMode.Browse, graph.mode)
        assertEquals(0, graph.signaturePlacements.size)
    }

    // ---------------------------------------------------------------- capture (S04)

    @Test
    fun `capture ink commits y-up and Place stores the signature (S04 flow)`() {
        val capture = graph.captureSurface
        // Two short strokes in the detached capture surface (inkTransform = y-flip).
        drawStrokeOn(capture, 50f, 90f, 300f, 60f)
        assertTrue(graph.captureHasInk)

        graph.placeCapturedSignature()
        assertNotNull(graph.savedSignature)
        assertEquals(AppMode.SignPlace, graph.mode)
        // FR-17: "Place on page" places the CAPTURED signature at once — centred in
        // the bottom third of the current page, no page tap (its own ink snapshot).
        val auto = graph.activePlacement
        assertNotNull("FR-17: the captured signature is placed without a page tap", auto)
        assertEquals(0, auto!!.page)
        assertEquals(SignatureGeometry.autoPlacementPoint(graph.surface.mediaBoxes.first()), auto.position)
        assertEquals(graph.savedSignature!!.asPlacementInk(), auto.ink)
        // The captured ink commits in y-UP user space (a y-down capture would mirror).
        val strokes = graph.savedSignature!!.strokes
        val first = strokes.first().points.first()
        val last = strokes.first().points.last()
        assertTrue(
            "capture must be y-up (last point above the first in user space)",
            last.y > first.y,
        )
    }

    /** Draws one stroke (down → moves → up) on a pen-active surface. */
    private fun drawStrokeOn(surface: DocumentSurface, x0: Float, y0: Float, x1: Float, y1: Float) {
        var t = SystemClock.uptimeMillis()
        surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x0, y0, 0))
        val steps = 8
        for (i in 1..steps) {
            SystemClock.sleep(16)
            t = SystemClock.uptimeMillis()
            val x = x0 + (x1 - x0) * i / steps
            val y = y0 + (y1 - y0) * i / steps
            surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_MOVE, x, y, 0))
        }
        SystemClock.sleep(16)
        t = SystemClock.uptimeMillis()
        surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, x1, y1, 0))
        shadowOf(Looper.getMainLooper()).idle()
    }
}
