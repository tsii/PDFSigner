package de.ii.pdfsigner.ui.app

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.freetext.FreeTextFrameGeometry
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * ACC3-R1 repair witnesses (Robolectric wiring tier) — one per review finding with
 * a code-level assertion; the visual/whole-screen witnesses live in
 * reports/reviews/renders_acc3_r1/ (emulator):
 *
 * - OW-88 (ACC ruling): after Done a tap on a placed free-text item RE-SELECTS it;
 *   with the Text tool armed the same tap selects instead of stacking a new item.
 * - F8/OW-84: the frame rect is CONTENT-MEASURED (text + caption + 20/14 paddings,
 *   [FreeTextFrameGeometry]) — the old len·size·0.55 heuristic is gone; hit rect
 *   and rendered frame are one source (freeTextFrameRectFor), slop-inflated only.
 * - F6 (deputy ruling A): the S05 editor is the UNIFIED sheet — every text draft
 *   commits on Done; the tapped field routes into the same unified editor.
 * - F1: the Pen pill is selected while the pen is armed.
 * - F10: the S07 entry prefills the suggested file name (enterExportShare wired).
 * - X1: the manifest keeps the activity singleTask (ACTION_VIEW/SEND into a running
 *   instance must route through onNewIntent, never re-parent the singleton surface).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Acc3RepairWitnessTest {

    private lateinit var graph: AppGraph

    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: TileRequest, onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit) {
            onReady(null)
        }
        override fun cancel(request: TileRequest) {}
    }

    @Before
    fun setUp() {
        SaveShareTestSupport.initPortAssets()
    }

    private fun openFixture(fixture: String) {
        val root = walkToWorktreeRoot()
        val pdf = Path.of(root, "fixtures", "out", fixture)
        assertTrue("fixture missing: $pdf", Files.isRegularFile(pdf))
        val formsEngine = PdfBoxFormEngine()
        val source = PdfBoxDocumentSource(
            UriStreamOpener { uri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(uri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(de.ii.pdfsigner.core.Uri(pdf.toUri().toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        val session = de.ii.pdfsigner.ui.document.real.RealDocumentSession(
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

    private fun tap(at: Pair<Float, Float>) {
        var t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, at.first, at.second, 0),
        )
        SystemClock.sleep(20)
        t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, at.first, at.second, 0),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun placementCentre(placement: de.ii.pdfsigner.freetext.FreeTextPlacement): Pair<Float, Float> {
        val rect = graph.freeTextFrameRectFor(placement)!!
        return Pair(rect.centerX(), rect.centerY())
    }

    // ---------------------------------------------------------------- OW-88 (re-selection)

    @Test
    fun `a tap on a placed item after Done re-selects it (OW-88)`() {
        openFixture("form.pdf")
        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Text)
        graph.surface.surfaceTransform!!.let { transform ->
            val hit = transform.screenToUser(200f, 600f)!!
            tap(Pair(200f, 600f))
            assertNotNull(graph.selectedFreeText)
            assertEquals(AppMode.FreeText, graph.mode)
            val item = graph.selectedFreeText!!
            assertEquals(hit.page, item.item.page)
        }
        val placed = graph.selectedFreeText!!
        val centre = placementCentre(placed)
        graph.editSelectedFreeText("Received, thanks!")
        graph.commitFreeText() // Done → back to Browse, selection cleared
        assertEquals(AppMode.Browse, graph.mode)
        assertNull(graph.selectedFreeText)
        assertEquals(1, graph.freeTexts.size)

        // OW-88: the tap on the placed item RE-SELECTS it — no new item stacked.
        tap(centre)
        assertEquals(AppMode.FreeText, graph.mode)
        assertEquals(1, graph.freeTexts.size)
        val reselected = graph.selectedFreeText!!
        assertEquals("Received, thanks!", reselected.item.text)
        assertEquals(placed.item.position, reselected.item.position)
    }

    @Test
    fun `a Text-armed tap on an existing item selects it - never stacks an empty item (OW-88)`() {
        openFixture("form.pdf")
        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Text)
        tap(Pair(200f, 600f))
        graph.editSelectedFreeText("one")
        val placed = graph.selectedFreeText!!
        val centre = placementCentre(placed)
        graph.commitFreeText()
        assertEquals(1, graph.freeTexts.size)

        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Text)
        tap(centre)
        assertEquals("the tap must SELECT, not place", 1, graph.freeTexts.size)
        assertEquals(AppMode.FreeText, graph.mode)
        assertEquals("one", graph.selectedFreeText!!.item.text)
    }

    @Test
    fun `a Text-armed tap off the item still places a new item (D-F4 unchanged)`() {
        openFixture("form.pdf")
        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Text)
        tap(Pair(200f, 600f))
        val centre = placementCentre(graph.selectedFreeText!!)
        graph.commitFreeText()
        assertEquals(1, graph.freeTexts.size)

        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Text)
        // 400 px away from the item's frame — off any item's slop rect.
        tap(Pair(centre.first + 400f, centre.second + 400f))
        assertEquals(2, graph.freeTexts.size)
        assertEquals(AppMode.FreeText, graph.mode)
    }

    // ---------------------------------------------------------------- F8/OW-84 (frame geometry)

    @Test
    fun `the frame box is content-measured - text and caption fit, hit rect adds only slop`() {
        openFixture("form.pdf")
        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Text)
        tap(Pair(200f, 600f))
        graph.editSelectedFreeText("Received, thanks!")
        val placement = graph.selectedFreeText!!

        val base = graph.freeTextFrameRectFor(placement)!!
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        // The geometry source's formula, recomputed for the on-screen em size:
        val item = placement.item
        // Height: 14 + line(22/17·em) + 8 + 16 + 4 — all in dp at screen scale.
        val emDp = item.fontSizePt * graph.surface.surfaceTransform!!.scale / density
        val expectedH = FreeTextFrameGeometry.boxHeightDp(emDp) * density
        assertEquals(expectedH, base.height(), 1f)
        // Width wraps the content: leading 20 + max(text, caption) + trailing 20 —
        // so the box must be WIDER than the caption alone + 40 dp.
        assertTrue(base.width() > 40f * density)
        // The rendered text fits: leading pad 20 dp + text width ≤ box width.
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.textSize = item.fontSizePt * graph.surface.surfaceTransform!!.scale
        val textWidth = paint.measureText("Received, thanks!")
        assertTrue(
            "text must fit inside the box with the 20 dp leading pad",
            base.width() >= FreeTextFrameGeometry.PAD_LEADING_DP * density + textWidth,
        )
        // The anchor (baseline, left edge) lies INSIDE the box (text starts there).
        val transform = graph.surface.surfaceTransform!!
        val (ax, ay) = transform.userToScreen(item.page, item.position)
        assertTrue(ax >= base.left - 1f && ax <= base.right)
        assertTrue(ay >= base.top && ay <= base.bottom)
        // OW-84 one source: the drag hit rect is the base rect + symmetric slop only.
        val hit = graph.freeTextFrameRect()!!
        val slop = de.ii.pdfsigner.ui.theme.PdfSignerDimensions.HandleRadius.value * density
        assertEquals(base.left - slop, hit.left, 0.5f)
        assertEquals(base.top - slop, hit.top, 0.5f)
        assertEquals(base.right + slop, hit.right, 0.5f)
        assertEquals(base.bottom + slop, hit.bottom, 0.5f)
    }

    // ------------------------------------------------ F6 (per-field editor, FR-14)

    @Test
    fun `field tap opens the per-field editor and Done commits only that field (F6, FR-14)`() {
        openFixture("form.pdf")
        val textField = graph.fields.first { it.type == de.ii.pdfsigner.forms.FormFieldType.TEXT }
        val widget = textField.widgets.first { it.pageIndex >= 0 }
        val centre = PdfPoint(
            (widget.rect.left + widget.rect.right) / 2f,
            (widget.rect.bottom + widget.rect.top) / 2f,
        )
        val (sx, sy) = graph.surface.surfaceTransform!!
            .userToScreen(widget.pageIndex, centre)
        tap(Pair(sx, sy))
        assertEquals(AppMode.FieldEditor, graph.mode)
        assertEquals("exactly the tapped field", textField, graph.editingField)

        // FR-14: any stray draft on a DIFFERENT text field must not ride along —
        // Done commits the opened field only (per-field semantics).
        graph.fields.firstOrNull { it.type == de.ii.pdfsigner.forms.FormFieldType.TEXT && it.qualifiedName != textField.qualifiedName }
            ?.let { unTargeted -> graph.setFieldEditorText(unTargeted, "side draft must not land") }

        graph.setFieldEditorText(textField, "per-field draft")
        // The editingText property aliases the tapped field's draft (compat seam).
        assertEquals("per-field draft", graph.editingText)
        graph.commitFieldEditor()

        assertEquals(AppMode.Browse, graph.mode)
        val value = graph.fieldValues[textField.qualifiedName]
        assertTrue(value is de.ii.pdfsigner.core.FieldValue.Text)
        assertEquals("per-field draft", (value as de.ii.pdfsigner.core.FieldValue.Text).text)
        graph.fields
            .filter { it.type == de.ii.pdfsigner.forms.FormFieldType.TEXT && it.qualifiedName != textField.qualifiedName }
            .forEach { other ->
                assertTrue("Done must not commit the side draft", graph.fieldValues[other.qualifiedName] !is de.ii.pdfsigner.core.FieldValue.Text)
            }
    }

    // ---------------------------------------------------------------- F1 (pen pill)

    @Test
    fun `the Pen pill is selected while the pen is armed (F1)`() {
        openFixture("form.pdf")
        graph.onToolSelect(de.ii.pdfsigner.ui.chrome.DocumentTool.Pen)
        assertEquals(AppMode.PenSheet, graph.mode)
        assertNull("the pill is not selected while only the sheet is open", graph.selectedTool)
        graph.enterMode(AppMode.PenArmed)
        assertEquals(de.ii.pdfsigner.ui.chrome.DocumentTool.Pen, graph.selectedTool)
        graph.exitToBrowse()
        assertNull(graph.selectedTool)
    }

    // ---------------------------------------------------------------- F10 (export entry)

    @Test
    fun `the S07 entry prefills the suggested file name (F10)`() {
        openFixture("form.pdf")
        assertTrue(graph.exportFileName.isEmpty()) // dead enterExportShare left it empty
        graph.enterExportShare()
        assertEquals(AppMode.ExportShare, graph.mode)
        assertTrue("ExportNaming's suggestion must be prefilled", graph.exportFileName.isNotEmpty())
    }

    // ---------------------------------------------------------------- X1 (singleTask)

    @Test
    fun `the activity is singleTask - a hand-over into a running instance never re-parents the surface (X1)`() {
        // Source-level witness (the Robolectric sandbox has no merged manifest);
        // the RUNTIME witness is the on-device repro: ACTION_VIEW into a running
        // instance (renders_acc3_r1/crash_actionview_running_witness).
        val manifest = java.io.File(walkToWorktreeRoot(), "app/src/main/AndroidManifest.xml").readText()
        val activity = manifest.substringAfter("<activity").substringBefore("</activity>")
        assertTrue(
            "MainActivity must be singleTask (ACC3 X1: a second activity instance would re-parent the singleton DocumentSurface)",
            Regex("android:launchMode=\"singleTask\"").containsMatchIn(activity),
        )
    }
}
