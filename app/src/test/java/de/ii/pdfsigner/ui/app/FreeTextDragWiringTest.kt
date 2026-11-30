package de.ii.pdfsigner.ui.app

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import java.io.ByteArrayInputStream
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * T13-R2 witness battery: the S06 "drag to move" wiring over the REAL engine seam
 * (FTMOVE §7, binding) — the Robolectric mirrors of the FTMOVE engine witnesses at
 * the wiring level:
 *
 * - down-move-up on the selected item → the position changes; the placement-time
 *   default (size/stage/evidence), the resolved family, the user size override and
 *   the text ride along UNCHANGED — no re-resolution observable, even across the
 *   fixture's 11pt-run → 18pt-title text-run boundary (where a re-place WOULD have
 *   re-resolved to 18pt).
 * - a cross-page drag = remove + place: a NEW item with the FRESH placement-time
 *   resolution of its new position, the typed text re-applied.
 * - gap releases, off-item drags and frame taps do NOTHING; the drag router is
 *   mounted only in FreeText mode (single-regime discipline).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class FreeTextDragWiringTest {

    private lateinit var graph: AppGraph
    private lateinit var document: de.ii.pdfsigner.pdfbox.PdfBoxDocument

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
    }

    /** Opens a real fixture through the SAME path as a real open (test seam). */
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
        document = source.openDocument(de.ii.pdfsigner.core.Uri(pdf.toUri().toString()))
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

    // ---------------------------------------------------------------- drag helpers

    private fun transform() = graph.surface.surfaceTransform!!

    private fun screenOf(page: Int, user: PdfPoint): Pair<Float, Float> =
        transform().userToScreen(page, user)

    /** Dispatches a full drag: DOWN at [from], one MOVE, UP at [to] (screen px). */
    private fun drag(from: Pair<Float, Float>, to: Pair<Float, Float>) {
        var t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, from.first, from.second, 0),
        )
        SystemClock.sleep(20)
        t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(
                t, t, MotionEvent.ACTION_MOVE,
                (from.first + to.first) / 2f, (from.second + to.second) / 2f, 0,
            ),
        )
        SystemClock.sleep(20)
        t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t, MotionEvent.ACTION_UP, to.first, to.second, 0),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Dispatches a tap (DOWN + UP at the same point). */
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

    // ---------------------------------------------------------------- intra-page drag (FTMOVE §7)

    @Test
    fun `drag across the 18pt-title zone keeps the 11pt placement-time default - no re-resolution`() {
        openFixture("font-undeclared.pdf")
        // Fixture geometry (FTMOVE/FreeTextDefaultsChainTest): the (150, 600) tap sits
        // in the 11pt-run zone (stage 1, evidence "Below the field"); (80, 712) sits
        // by the 18pt title — a re-place there WOULD re-resolve to 18pt.
        graph.placeFreeText(0, PdfPoint(150f, 600f))
        graph.editSelectedFreeText("typed")
        graph.resizeSelectedFreeText(20) // the user override must ride the drag verbatim
        val before = graph.selectedFreeText!!
        assertEquals(11f, before.defaultSizePt, 0f) // sanity: the 11pt zone resolved
        assertEquals(ResolutionStage.SURROUNDING_TEXT, before.defaultStage)
        assertTrue(before.defaultEvidence.contains("Below the field"))

        // The drag grabs the item's anchor (the frame's bottom-left corner, inside the
        // hit rect) and drops it at the screen position of (80, 712) — the 18pt zone.
        val from = screenOf(0, before.item.position)
        val to = screenOf(0, PdfPoint(80f, 712f))
        drag(from, to)

        val after = graph.selectedFreeText!!
        // Position: the release hit + the grab offset — here exactly (80, 712).
        assertEquals(80f, after.item.position.x, 0.01f)
        assertEquals(712f, after.item.position.y, 0.01f)
        assertNotEquals(before.item.position, after.item.position) // the drag moved it
        // NO re-resolution observable: default size/stage/evidence byte-identical.
        assertEquals(before.defaultSizePt, after.defaultSizePt, 0f)
        assertEquals(before.defaultStage, after.defaultStage)
        assertEquals(before.defaultEvidence, after.defaultEvidence)
        assertEquals(before.family, after.family)
        assertEquals(before.item.family, after.item.family)
        // Everything else rides along: text, override, effective size, page.
        assertEquals("typed", after.item.text)
        assertEquals(20f, after.userSizePt!!, 0f)
        assertEquals(20f, after.item.fontSizePt, 0f)
        assertEquals(0, after.item.page)
        // Selection tracks; the preview is cleared; DocState carries the new anchor.
        assertSame(after, graph.freeTexts.single())
        assertNull(graph.freeTextDragPreview)
        assertEquals(after.item, graph.docState!!.freeTexts.single())
        // Sharpness: a re-place at the new position WOULD have resolved 18pt — the
        // drag provably did not take the place path.
        val rePlaced = FreeTextEngine(freeTextDefaults(document.pdf)).place(0, PdfPoint(80f, 712f))
        assertEquals(18f, rePlaced.defaultSizePt, 0f)
        assertEquals(11f, after.defaultSizePt, 0f)
    }

    @Test
    fun `cross-page drag = remove and place - fresh placement-time resolution, text carried`() {
        openFixture("multipage.pdf") // 6 A4 pages
        assertTrue(document.pageCount >= 2)
        graph.placeFreeText(0, PdfPoint(150f, 700f))
        graph.editSelectedFreeText("cross page")
        val before = graph.selectedFreeText!!

        // Both pages visible at fit-width (A4): drag from the item's anchor on page 0
        // to the screen position of (150, 800) on page 1.
        val from = screenOf(0, before.item.position)
        val to = screenOf(1, PdfPoint(150f, 800f))
        assertTrue("page 1 must be visible for the drag: $to", to.second in 0f..1920f)
        assertTrue("the item must be visible for the drag: $from", from.second in 0f..1920f)
        drag(from, to)

        // ONE item, now on page 1 at the drop anchor — a NEW placement.
        assertEquals(1, graph.freeTexts.size)
        val after = graph.freeTexts.single()
        assertEquals(1, after.item.page)
        assertEquals(150f, after.item.position.x, 0.01f)
        assertEquals(800f, after.item.position.y, 0.01f)
        // The typed text is content, not resolution — re-applied through the edit path.
        assertEquals("cross page", after.item.text)
        assertSame(after, graph.selectedFreeText) // selection tracks the new item
        assertEquals(AppMode.FreeText, graph.mode)
        assertNull(graph.freeTextDragPreview)
        // FRESH placement-time resolution: the wrapper equals a place() at the new
        // position through the SAME defaults (the conscious re-resolve of FTMOVE §7).
        val fresh = FreeTextEngine(freeTextDefaults(document.pdf)).place(1, PdfPoint(150f, 800f))
        assertEquals(fresh.defaultSizePt, after.defaultSizePt, 0f)
        assertEquals(fresh.defaultStage, after.defaultStage)
        assertEquals(fresh.defaultEvidence, after.defaultEvidence)
        assertEquals(fresh.family, after.family)
        assertEquals(fresh.item.fontSizePt, after.item.fontSizePt, 0f)
        // DocState (what T11 persists) carries the moved item.
        assertEquals(after.item, graph.docState!!.freeTexts.single())
    }

    @Test
    fun `a release in an inter-page gap does nothing - the item stays`() {
        openFixture("form.pdf")
        graph.placeFreeText(0, PdfPoint(150f, 600f))
        graph.editSelectedFreeText("stays")
        val before = graph.selectedFreeText!!

        // A screen point with NO page under it (below the fitted page bottom).
        val anchorScreen = screenOf(0, before.item.position)
        var gapY = -1f
        var y = 1200f
        while (y < 1900f && gapY < 0f) {
            if (transform().screenToUser(anchorScreen.first, y) == null) gapY = y
            y += 20f
        }
        assertTrue("expected a gap below the fitted page", gapY > 0f)
        drag(anchorScreen, Pair(anchorScreen.first, gapY))

        val after = graph.selectedFreeText!!
        assertEquals(before.item.position, after.item.position) // nothing happened
        assertEquals(before.defaultEvidence, after.defaultEvidence)
        assertEquals(before.item.text, after.item.text)
        assertSame(before, after)
        assertNull(graph.freeTextDragPreview)
        assertEquals(AppMode.FreeText, graph.mode)
    }

    @Test
    fun `a drag starting off the item is the pan regime - the item is untouched`() {
        openFixture("form.pdf")
        graph.placeFreeText(0, PdfPoint(150f, 600f))
        val before = graph.selectedFreeText!!

        // Zoom in so the surface HAS pan room (the fitted single page clamps at
        // scrollY 0 — no pan observable); the frame rect re-derives at the new scale.
        transform().setScale(4f)
        assertEquals(4f, transform().scale, 0f)

        // DOWN well outside the frame rect (300 px left of the frame centre): the
        // drag router must NOT consume it — the pan/zoom regime owns the gesture.
        val frame = graph.freeTextFrameRect()!!
        val offItem = Pair(frame.centerX() - 300f, frame.centerY())
        val scrollBefore = graph.surface.docScrollY
        // Finger moves UP (the pan direction that has room — scrollY grows).
        drag(offItem, Pair(offItem.first, offItem.second - 200f))

        assertEquals(before.item.position, graph.selectedFreeText!!.item.position)
        assertSame(before, graph.selectedFreeText)
        assertTrue(
            "the off-item gesture must have run the PAN regime",
            graph.surface.docScrollY != scrollBefore,
        )
    }

    @Test
    fun `a tap on the frame is not a drag - no move, no re-resolution`() {
        openFixture("form.pdf")
        graph.placeFreeText(0, PdfPoint(150f, 600f))
        val before = graph.selectedFreeText!!

        tap(screenOf(0, before.item.position))

        val after = graph.selectedFreeText!!
        assertEquals(before.item.position, after.item.position) // zero delta: no engine call
        assertEquals(before.defaultEvidence, after.defaultEvidence)
        assertSame(before, after)
        assertNull(graph.freeTextDragPreview)
        assertEquals(AppMode.FreeText, graph.mode)
    }

    // ---------------------------------------------------------------- regime discipline

    @Test
    fun `the drag router mounts only in FreeText mode - browse keeps the tap regime`() {
        openFixture("form.pdf")
        assertNull(graph.surface.touchRouter) // Browse: taps route, no drag router
        assertNotNull(graph.surface.onSingleTap)

        graph.placeFreeText(0, PdfPoint(150f, 600f))
        assertEquals(AppMode.FreeText, graph.mode)
        assertNotNull("the S06 drag router must be mounted", graph.surface.touchRouter)
        assertNull("no tap routing while the drag router owns page touches", graph.surface.onSingleTap)

        graph.commitFreeText()
        assertEquals(AppMode.Browse, graph.mode)
        assertNull(graph.surface.touchRouter)
        assertNotNull(graph.surface.onSingleTap)
        assertNull(graph.freeTextDragPreview)
    }

    @Test
    fun `an intra-page drag moves the item on the real form - wiring-level FTMOVE mirror`() {
        openFixture("form.pdf")
        graph.placeFreeText(0, PdfPoint(150f, 600f))
        graph.editSelectedFreeText("Received, thanks!")
        val before = graph.selectedFreeText!!

        // Grab the frame's centre, drop 120 px right / 80 px up (screen) — the anchor
        // moves by the grab-relative release delta (the round trip through the single
        // transform is exactly what this asserts).
        val frame = graph.freeTextFrameRect()!!
        val grabHit: PageHit = transform().screenToUser(frame.centerX(), frame.centerY())!!
        val to = Pair(frame.centerX() + 120f, frame.centerY() - 80f)
        drag(Pair(frame.centerX(), frame.centerY()), to)
        val releaseHit: PageHit = transform().screenToUser(to.first, to.second)!!

        val after = graph.selectedFreeText!!
        val expected = PdfPoint(
            before.item.position.x + (releaseHit.user.x - grabHit.user.x),
            before.item.position.y + (releaseHit.user.y - grabHit.user.y),
        )
        assertEquals(expected.x, after.item.position.x, 0.01f)
        assertEquals(expected.y, after.item.position.y, 0.01f)
        assertEquals(0, after.item.page) // intra-page: same page, no remove + place
        // The FTMOVE mirror: everything but the position is unchanged.
        assertEquals("Received, thanks!", after.item.text)
        assertEquals(before.item.fontSizePt, after.item.fontSizePt, 0f)
        assertEquals(before.item.family, after.item.family)
        assertEquals(before.defaultSizePt, after.defaultSizePt, 0f)
        assertEquals(before.defaultStage, after.defaultStage)
        assertEquals(before.defaultEvidence, after.defaultEvidence)
        assertEquals(before.userSizePt, after.userSizePt)
        assertEquals(after.item, graph.docState!!.freeTexts.single())
    }
}
