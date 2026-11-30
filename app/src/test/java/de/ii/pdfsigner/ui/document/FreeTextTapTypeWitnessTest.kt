package de.ii.pdfsigner.ui.document

import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.freetext.FreeTextDefaults
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.font.SurroundingTextRuns
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import de.ii.pdfsigner.ui.document.fake.FakeTileSource
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * T7 — the minimal tap-type witness (D-F4-freetext, Robolectric on the fake page
 * provider, the T3R UI-tier pattern):
 *
 * 1. **Single-transform discipline:** the tap resolves through
 *    [SurfaceTransform.screenToUser] — the ONE screen→user-space conversion (OW-9) —
 *    under a non-identity transform (zoom + scroll), onto a page with a non-zero
 *    MediaBox origin (OW-13, fake page 8); the engine places at the hit verbatim.
 *    The engine's own tests pin that it converts nothing itself.
 * 2. **Tap → place → type on the real DocumentSurface:** the surface (fake tiles,
 *    pan regime untouched — T13 wires the free-text tool) is scrolled to page 8 via
 *    its public quick-jump API; the tap position resolves through a seam transform
 *    synced to the surface's public [DocumentSurface.docScrollY]; the item lands in
 *    DocState.freeTexts with stage-3 defaults (run-less fake pages).
 * 3. A gap tap places nothing (no guessed page).
 *
 * What remains for T13 (noted per brief): the emulator tap wiring — the free-text
 * tool toggle routing taps inside the surface, the text/size editor affordances and
 * the on-surface rendering of the items.
 */
@RunWith(RobolectricTestRunner::class)
class FreeTextTapTypeWitnessTest {

    private val viewportW = 1080
    private val viewportH = 1920
    private val layout = PageLayout(FakeDocumentPages.MEDIA_BOXES)

    /** Run-less defaults (the fake pages carry no text): stage-3 12pt everywhere. */
    private val engine = FreeTextEngine(
        FreeTextDefaults(surrounding = SurroundingTextRuns { _ -> emptyList() }),
    )

    private fun seamTransform(): SurfaceTransform {
        // NOTE: locals first — inside `apply { ... }` the unqualified viewportW/viewportH
        // would resolve to SurfaceTransform's OWN (zero-initialized) properties, not
        // this test's fields (Kotlin receiver scoping).
        val w = viewportW.toFloat()
        val h = viewportH.toFloat()
        return SurfaceTransform(layout).apply {
            setViewport(w, h)
            reset()
        }
    }

    private fun buildSurface(): DocumentSurface {
        val surface = DocumentSurface(RuntimeEnvironment.getApplication())
        surface.attach(FakeTileSource(), FakeDocumentPages.MEDIA_BOXES)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(viewportW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(viewportH, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, viewportW, viewportH)
        return surface
    }

    private fun tap(surface: DocumentSurface, x: Float, y: Float) {
        val t = SystemClock.uptimeMillis()
        surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, x, y, 0))
        surface.dispatchTouchEvent(
            MotionEvent.obtain(t, t + 48, MotionEvent.ACTION_UP, x, y, 0),
        )
        shadowOf(Looper.getMainLooper()).idle()
    }

    // ------------------------------------------------- 1: single-transform discipline

    @Test
    fun `tap through a non-identity transform places at the user-space hit verbatim`() {
        val transform = seamTransform()
        // Non-identity: zoom in 2x anchored mid-viewport, then scroll deep into the
        // document onto the OW-13 page (non-zero MediaBox origin 36/24).
        transform.zoomAt(540f, 960f, transform.scale * 2f)
        transform.scrollTo(137f, transform.scrollTargetForPage(8))

        val sx = 300f
        val sy = 500f
        val docX = transform.scrollX + sx / transform.scale
        val docY = transform.scrollY + sy / transform.scale
        val expectedPage = layout.pageAt(docX, docY)
        assertTrue("tap should hit a page for this witness", expectedPage != null)
        assertEquals(8, expectedPage) // aimed at the non-zero-origin page
        // Independent arithmetic over the layout model (not via the transform):
        val expectedUser = layout.docToUser(expectedPage!!, docX, docY)
        assertTrue(expectedUser.x > FakeDocumentPages.MEDIA_BOXES[8].left) // OW-13 honored

        val placed = FreeTextTapHook(transform, engine).tap(sx, sy)!!
        assertEquals(expectedPage, placed.item.page)
        assertEquals(expectedUser.x, placed.item.position.x, 0.001f)
        assertEquals(expectedUser.y, placed.item.position.y, 0.001f)
        assertEquals(12f, placed.item.fontSizePt, 0f) // stage-3 default (run-less page)
        assertEquals(ResolutionStage.HEURISTIC_FALLBACK, placed.defaultStage)
    }

    // ------------------------------------------------- 2: tap → place → type on the surface

    @Test
    fun `tap on the scrolled surface places and types onto the hit page`() {
        val surface = buildSurface()
        surface.scrollToPage(8, smooth = false) // quick jump onto the OW-13 page
        shadowOf(Looper.getMainLooper()).idle()

        // The seam transform, synced to the surface's public scroll observation hook —
        // T13's wiring will route this conversion inside the surface itself.
        val transform = seamTransform().apply { scrollTo(0f, surface.docScrollY) }

        // Aim mid-page: certainly on page 8 (its band spans the scrolled viewport).
        val sx = 540f
        val sy = 700f
        tap(surface, sx, sy) // the real input path consumes the tap (pan regime, no-op)

        val hook = FreeTextTapHook(transform, engine)
        val placed = hook.tap(sx, sy)!!
        assertEquals(8, placed.item.page)

        // Independent expected-user arithmetic over the layout model (OW-13 honored).
        val docX = transform.scrollX + sx / transform.scale
        val docY = transform.scrollY + sy / transform.scale
        val expected = layout.docToUser(8, docX, docY)
        assertEquals(expected.x, placed.item.position.x, 0.001f)
        assertEquals(expected.y, placed.item.position.y, 0.001f)
        // The fake page's non-zero MediaBox origin must show in the user-space anchor.
        assertTrue(placed.item.position.x > FakeDocumentPages.MEDIA_BOXES[8].left)

        // Then type — §F4 "tap a position, then type" — into the document state.
        val typed = engine.commitText(placed, "Typed on page 8")
        val doc = DocState(
            pageCount = FakeDocumentPages.PAGE_COUNT,
            currentPage = 8,
            fieldValues = emptyMap(),
            inkStrokes = emptyList(),
            freeTexts = listOf(typed.item),
            signaturePlacements = emptyList(),
        )
        assertEquals("Typed on page 8", doc.freeTexts.single().text)
        assertEquals(8, doc.freeTexts.single().page)
        assertEquals(PdfPoint(placed.item.position.x, placed.item.position.y), doc.freeTexts.single().position)
    }

    // ------------------------------------------------- 3: gaps place nothing

    @Test
    fun `a tap into an inter-page gap places nothing - no guessed page`() {
        val transform = seamTransform()
        transform.scrollTo(0f, transform.scrollTargetForPage(8)) // page 8 top at viewport top

        // Aim into the 16pt gap just below page 8 (computed from the layout, not magic).
        val gapCentreDocY = layout.pageTop[8] + layout.pageHeights[8] + layout.gapPt / 2f
        val sy = (gapCentreDocY - transform.scrollY) * transform.scale
        assertNull(FreeTextTapHook(transform, engine).tap(540f, sy))
    }
}
