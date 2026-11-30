package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The placement interaction state machine (D-F3-store): insert-by-tap placement math
 * THROUGH the single surface transform (incl. a non-zero MediaBox origin page — the
 * OW-13 concern), drag move, pinch rescale anchored and unanchored, finalize → DocState,
 * delete, and the illegal transitions.
 */
class SignaturePlacementControllerTest {

    // Two pages: page 0 zero-origin 100×100; page 1 non-zero origin (50, 20), 70×130 —
    // pageTop[1] = 100 + 16 (default gap) = 116; all expectations hand-computed.
    private val layout = PageLayout(
        listOf(
            PdfRect(left = 0f, bottom = 0f, top = 100f, right = 100f),
            PdfRect(left = 50f, bottom = 20f, top = 150f, right = 120f),
        ),
    )

    private fun transform(): SurfaceTransform = SurfaceTransform(layout).apply {
        setViewport(200f, 400f)
        reset() // reading-width fit, then a fixed, hand-checkable state:
        scrollTo(0f, 0f)
        setScale(2f)
        scrollTo(0f, 0f)
    }

    private val signature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(StrokePoint(0f, 0f, 2f), StrokePoint(10f, 0f, 2f)),
                colorArgb = 0xFF1A1A1A.toInt(),
                baseWidth = 2f,
            ),
        ),
    )

    private fun controller(): SignaturePlacementController =
        SignaturePlacementController().apply { use(this@SignaturePlacementControllerTest.signature) }

    // ------------------------------------------------------------------ insert by tap

    @Test
    fun tapInsertsAtTheTransformHitWithNaturalSize() {
        val t = transform()
        val controller = controller()
        // Screen (80, 60) → doc (40, 30) → page 0 user (40, 100 − 30) = (40, 70).
        val hit = t.screenToUser(80f, 60f)!!
        val placement = controller.insertAt(hit)
        assertEquals(0, placement.page)
        assertEquals(PdfPoint(40f, 70f), placement.position)
        assertEquals(1f, placement.scale, 0f) // OW-1: scale = 1.0 = natural size
        assertEquals(0f, placement.rotationDegrees, 0f)
        assertEquals(placement, controller.activePlacement)
    }

    @Test
    fun tapOnNonZeroOriginPageResolvesThroughTheSameTransform() {
        val t = transform()
        val controller = controller()
        // Screen (100, 300) → doc (50, 150) → page 1 (band 116..246) → user
        // (50 + 50, 150 − (150 − 116)) = (100, 116).
        val hit = t.screenToUser(100f, 300f)!!
        val placement = controller.insertAt(hit)
        assertEquals(1, placement.page)
        assertEquals(PdfPoint(100f, 116f), placement.position)
    }

    @Test
    fun insertWithoutASavedSignatureIsRejected() {
        val t = transform()
        val controller = SignaturePlacementController()
        val hit = t.screenToUser(80f, 60f)!!
        assertThrows(IllegalStateException::class.java) { controller.insertAt(hit) }
    }

    @Test
    fun onlyOnePlacementIsPlacedAtATime() {
        val t = transform()
        val controller = controller()
        controller.insertAt(t.screenToUser(80f, 60f)!!)
        assertThrows(IllegalStateException::class.java) {
            controller.insertAt(t.screenToUser(90f, 60f)!!)
        }
    }

    // ------------------------------------------------------------------ move (drag)

    @Test
    fun dragMovesThePlacementByUserSpaceDeltas() {
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        val moved = controller.moveBy(10f, -5f)
        assertEquals(PdfPoint(50f, 65f), moved.position)
        assertEquals(moved, controller.activePlacement)
    }

    @Test
    fun moveWithoutActivePlacementIsRejected() {
        assertThrows(IllegalStateException::class.java) { controller().moveBy(1f, 1f) }
    }

    // ------------------------------------------------------------------ rescale (pinch / handle)

    @Test
    fun pinchRescaleIsAnchoredAtTheFocus() {
        val controller = controller()
        val inserted = controller.insertAt(transform().screenToUser(80f, 60f)!!)
        val focus = PdfPoint(inserted.position.x + 10f, inserted.position.y - 10f)
        controller.beginRescale(focus)
        val rescaled = controller.rescaleBy(2f)
        assertEquals(2f, rescaled.scale, 1e-4f)
        // θ = 0 collapse: c' = f − (s'/s)·(f − c) = (50, 60) − 2·(10, −10) = (30, 80).
        assertEquals(PdfPoint(30f, 80f), rescaled.position)
    }

    @Test
    fun unanchoredRescaleKeepsThePosition() {
        val controller = controller()
        val inserted = controller.insertAt(transform().screenToUser(80f, 60f)!!)
        controller.beginRescale(null) // focus not on the placement's page
        val rescaled = controller.rescaleBy(1.5f)
        assertEquals(1.5f, rescaled.scale, 1e-4f)
        assertEquals(inserted.position, rescaled.position)
    }

    @Test
    fun rescaleWithoutBeginIsRejectedAndFactorMustBePositive() {
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        assertThrows(IllegalStateException::class.java) { controller.rescaleBy(2f) }
        controller.beginRescale(null)
        assertThrows(IllegalArgumentException::class.java) { controller.rescaleBy(0f) }
        controller.endRescale()
        assertThrows(IllegalStateException::class.java) { controller.rescaleBy(2f) }
    }

    @Test
    fun incrementalPinchFactorsAccumulate() {
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        val centre = controller.activePlacement!!.position
        controller.beginRescale(centre) // focus on the centre: it must stay fixed
        controller.rescaleBy(1.25f)
        val rescaled = controller.rescaleBy(1.6f)
        assertEquals(2f, rescaled.scale, 1e-4f)
        assertEquals(centre, rescaled.position)
    }

    // ------------------------------------------------------------------ finalize / delete / DocState

    private fun emptyState(): DocState = DocState(
        pageCount = 2,
        currentPage = 0,
        fieldValues = emptyMap(),
        inkStrokes = emptyList(),
        freeTexts = emptyList(),
        signaturePlacements = emptyList(),
    )

    @Test
    fun finalizeCommitsThePlacementIntoDocState() {
        val controller = controller()
        val inserted = controller.insertAt(transform().screenToUser(80f, 60f)!!)
        controller.moveBy(5f, 5f)
        controller.beginRescale(null)
        controller.rescaleBy(2f)
        val finalized = controller.finalize()
        val state = commitSignaturePlacement(emptyState(), finalized)
        assertEquals(listOf(finalized), state.signaturePlacements)
        assertEquals(2f, state.signaturePlacements.single().scale, 0f)
        assertTrue(controller.activePlacement == null)
        assertEquals(SignaturePlacementController.Phase.Idle, controller.phase)
        // Machine is reusable after finalize: the next tap starts the next placement.
        val next = controller.insertAt(transform().screenToUser(90f, 60f)!!)
        assertEquals(1f, next.scale, 0f)
    }

    @Test
    fun finalizeWithoutActivePlacementIsRejected() {
        assertThrows(IllegalStateException::class.java) { controller().finalize() }
    }

    @Test
    fun deleteActiveDiscardsWithoutCommitting() {
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        controller.deleteActive()
        assertEquals(SignaturePlacementController.Phase.Idle, controller.phase)
        val state = emptyState()
        assertEquals(emptyList<de.ii.pdfsigner.core.SignaturePlacement>(), state.signaturePlacements)
    }

    @Test
    fun deleteCommittedPlacementRemovesItFromDocState() {
        val controller = controller()
        val finalized = controller.run {
            insertAt(transform().screenToUser(80f, 60f)!!)
            finalize()
        }
        val state = commitSignaturePlacement(emptyState(), finalized)
        val kept = SignaturePlacement(page = 1, position = PdfPoint(1f, 1f), scale = 1f, rotationDegrees = 0f)
        val withBoth = commitSignaturePlacement(state, kept)
        val removed = removeSignaturePlacement(withBoth, finalized)
        assertEquals(listOf(kept), removed.signaturePlacements)
        // Removing an absent placement is a no-op copy.
        assertEquals(removed, removeSignaturePlacement(removed, finalized))
    }

    // ------------------------------------------------------------------ placed geometry hand-off

    @Test
    fun placedBoundsExposeTheActivePlacementExtent() {
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        val bounds = controller.placedBounds()
        // Natural bounds (−1, −1, 1, 11) centred on (40, 70): left 34, right 46,
        // bottom 69, top 71.
        assertEquals(34f, bounds.left, 1e-3f)
        assertEquals(46f, bounds.right, 1e-3f)
        assertEquals(69f, bounds.bottom, 1e-3f)
        assertEquals(71f, bounds.top, 1e-3f)
    }
}
