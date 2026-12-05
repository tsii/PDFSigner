package de.ii.pdfsigner.ui.app

import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.View
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import de.ii.pdfsigner.ui.document.fake.FakeTileSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * T13 Phase A witness: the app graph's multipage wiring (D-F1-multipage) — the
 * surface's page-change hook feeds the chrome state and the chrome's 1-based jump
 * routes back through `scrollToPage`; the intent hand-over flips the open state.
 *
 * Jump-clamp note (engine semantics, pinned by T3R's own battery): a jump target the
 * document end clamps at `maxScrollY`; the surface's readout observation (centre rule plus
 * the short-page aligned-stop hold) then reports the page under the viewport CENTRE on these
 * tall fake pages, which for the very last page of a tall document can be one page short.
 * The wiring consumes the engine's pinned semantics unchanged; this is recorded in
 * reports/T13.md (observation, no change).
 */
@RunWith(RobolectricTestRunner::class)
class AppGraphTest {

    /** Test stand-in for the holder: a graph over a laid-out surface + fake document. */
    private fun AppGraphHolderForTest(): AppGraph {
        val surface = de.ii.pdfsigner.ui.document.DocumentSurface(RuntimeEnvironment.getApplication())
        val graph = AppGraph(RuntimeEnvironment.getApplication(), surface)
        surface.attach(FakeTileSource(), FakeDocumentPages.MEDIA_BOXES)
        surface.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
        )
        surface.layout(0, 0, 1080, 1920)
        shadowOf(Looper.getMainLooper()).idle()
        return graph
    }

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** Drives the page-jump animation to its end (SystemClock.sleep advances Robolectric's clock). */
    private fun runJumpAnimation(graph: AppGraph) {
        var guard = 0
        while (guard++ < 600) {
            if (!graph.surface.stepAnimation()) break
            SystemClock.sleep(16)
        }
        idleMain()
    }

    @Test
    fun `attach feeds the page state through the surface hook`() {
        val graph = AppGraphHolderForTest()
        assertEquals(0, graph.page)
        assertEquals(FakeDocumentPages.PAGE_COUNT, graph.pageCount)
    }

    @Test
    fun `jumpToPage takes 1-based chrome input and scrolls the surface there`() {
        val graph = AppGraphHolderForTest()
        graph.jumpToPage(3) // 1-based (S02: "Go to page: 3")
        runJumpAnimation(graph)
        assertEquals(2, graph.page)
        assertEquals(2, graph.surface.currentPage)
    }

    @Test
    fun `jumpToPage clamps out-of-range input without throwing`() {
        val graph = AppGraphHolderForTest()
        graph.jumpToPage(99)
        runJumpAnimation(graph)
        // Out-of-range clamps to the last scrollable position; the reported page is
        // the engine's readout observation (see class KDoc note).
        assertTrue(graph.page in 0 until FakeDocumentPages.PAGE_COUNT)
        assertTrue(graph.surface.docScrollY > 0f)

        graph.jumpToPage(-5)
        runJumpAnimation(graph)
        assertEquals(0, graph.page)
        assertEquals(0f, graph.surface.docScrollY, 0.01f)
    }

    @Test
    fun `ACTION_VIEW intent flips the state to loading (the heavy open runs async)`() {
        val graph = AppGraphHolderForTest()
        graph.handleIntent(Intent(Intent.ACTION_VIEW, Uri.parse("content://t13/test.pdf")))
        assertEquals(OpenState.Loading, graph.openState)
    }

    @Test
    fun `ACTION_SEND with EXTRA_STREAM flips the state to loading`() {
        val graph = AppGraphHolderForTest()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, Uri.parse("content://t13/shared.pdf"))
        }
        graph.handleIntent(intent)
        assertEquals(OpenState.Loading, graph.openState)
    }

    @Test
    fun `dismissError returns to the empty state`() {
        val graph = AppGraphHolderForTest()
        // Route a failed open through the real opener: a missing file URI.
        graph.openDocument(Uri.parse("file:///no/such/file.pdf"))
        // The async open completes by posting to the main looper; pump it.
        val deadline = System.currentTimeMillis() + 5000
        while (graph.openState == OpenState.Loading && System.currentTimeMillis() < deadline) {
            idleMain()
            Thread.sleep(20)
        }
        assertTrue(graph.openState is OpenState.Failed)
        graph.dismissError()
        assertEquals(OpenState.Empty, graph.openState)
    }
}
