package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.ui.document.surface.PageHit
import de.ii.pdfsigner.ui.document.surface.PageLayout
import de.ii.pdfsigner.ui.document.surface.SurfaceTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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

    /** A controller with the test layout's MediaBoxes wired in via the transform seam (P2-1). */
    private fun clampedController(
        minScale: Float = SignaturePlacementController.DEFAULT_MIN_PLACEMENT_SCALE,
        maxScale: Float = SignaturePlacementController.DEFAULT_MAX_PLACEMENT_SCALE,
    ): SignaturePlacementController =
        SignaturePlacementController(minScale, maxScale, pageMediaBox = { layout.mediaBoxes[it] })
            .apply { use(this@SignaturePlacementControllerTest.signature) }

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

    @Test
    fun dragClampsAtAllFourPageEdges() {
        // Natural ink bounds at scale 1: position ± (6, 1) (centre-anchored 12×2 ink).
        // Page 0 MediaBox (0, 0, 100, 100) — every drag overshoot parks the ink flush
        // at the violated edge (P2-1 witness, all four edges).
        fun fresh(): SignaturePlacementController {
            val c = clampedController()
            c.insertAt(PageHit(0, PdfPoint(40f, 70f)))
            return c
        }
        assertEquals(PdfPoint(94f, 70f), fresh().moveBy(1000f, 0f).position) // right edge
        assertEquals(PdfPoint(6f, 70f), fresh().moveBy(-1000f, 0f).position) // left edge
        assertEquals(PdfPoint(40f, 99f), fresh().moveBy(0f, 1000f).position) // top edge
        assertEquals(PdfPoint(40f, 1f), fresh().moveBy(0f, -1000f).position) // bottom edge
    }

    @Test
    fun dragClampsOnANonZeroOriginMediaBox() {
        // Page 1 MediaBox (50, 20)-(120, 150) — the clamp is in USER space (OW-13):
        // ink bounds left must land on the MediaBox left edge 50, not on doc 0.
        val c = clampedController()
        c.insertAt(PageHit(1, PdfPoint(100f, 116f)))
        assertEquals(PdfPoint(56f, 116f), c.moveBy(-1000f, 0f).position)
    }

    // ------------------------------------------------------------------ crop clamp (review P2-3)

    private fun cropClampedController(rotation: Int = 0): SignaturePlacementController {
        val g = PageGeometry(
            mediaBox = PdfRect(left = 0f, bottom = 0f, top = 200f, right = 200f),
            cropBox = PdfRect(left = 40f, bottom = 50f, top = 170f, right = 160f),
            rotation = rotation,
        )
        return SignaturePlacementController(pageGeometry = { g }).apply {
            use(this@SignaturePlacementControllerTest.signature)
        }
    }

    @Test
    fun dragClampsToEffectiveRawCropBoxInsteadOfMediaBox() {
        // Crop (40,50)-(160,170) inside MediaBox (0,0)-(200,200). Natural ink bounds
        // are position ±(6,1), so the flush positions are crop edges, not media edges.
        fun fresh(): SignaturePlacementController =
            cropClampedController().apply { insertAt(PageHit(0, PdfPoint(100f, 100f))) }
        assertEquals(PdfPoint(46f, 100f), fresh().moveBy(-1000f, 0f).position) // crop left 40
        assertEquals(PdfPoint(154f, 100f), fresh().moveBy(1000f, 0f).position) // crop right 160
        assertEquals(PdfPoint(100f, 169f), fresh().moveBy(0f, 1000f).position) // crop top 170
        assertEquals(PdfPoint(100f, 51f), fresh().moveBy(0f, -1000f).position) // crop bottom 50
    }

    @Test
    fun tapInTheCroppedOutMarginClampsIntoTheCrop() {
        val c = cropClampedController()
        // Raw tap (0,100) is inside MediaBox but outside the CropBox: clamp to crop.
        assertEquals(PdfPoint(46f, 100f), c.insertAt(PageHit(0, PdfPoint(0f, 100f))).position)
    }

    @Test
    fun cropClampIsRawForRotatedPages() {
        val g = PageGeometry(
            mediaBox = PdfRect(left = 0f, bottom = 0f, top = 791.968f, right = 611.976f),
            cropBox = PdfRect(left = 36f, bottom = 48f, top = 719.968f, right = 575.976f),
            rotation = 90,
        )
        val c = SignaturePlacementController(pageGeometry = { g }).apply {
            use(this@SignaturePlacementControllerTest.signature)
        }
        c.insertAt(PageHit(0, PdfPoint(300f, 400f)))
        val moved = c.moveBy(-1000f, 0f)
        val bounds = SignatureGeometry.placedBounds(signature.asPlacementInk(), moved)
        assertEquals(g.cropBox.left, bounds.left, 0.01f)
        assertTrue(bounds.right <= g.cropBox.right + 0.01f)
    }

    @Test
    fun insertNearThePageEdgeClampsTheNaturalInkInsideTheMediaBox() {
        val c = clampedController()
        // Tapped user (2, 70): ink bounds would start at −4 — clamped flush to 0.
        assertEquals(PdfPoint(6f, 70f), c.insertAt(PageHit(0, PdfPoint(2f, 70f))).position)
        // Without page geometry (the default provider) the exact hit is kept.
        assertEquals(PdfPoint(2f, 70f), controller().insertAt(PageHit(0, PdfPoint(2f, 70f))).position)
    }

    // ------------------------------------------------------------------ insert (auto, FR-17)

    @Test
    fun autoInsertIsTheEquivalentTapInsertCentredInTheBottomThird() {
        val auto = clampedController()
        val tapped = clampedController()
        val placement = auto.insertAuto(1) ?: error("FR-17: page geometry is wired — must insert")
        // Page 1 (left 50, bottom 20, top 150, right 120): x = 50 + 70/2 = 85,
        // y = 20 + 130/6 = 41.667.
        assertEquals(PdfPoint(85f, 20f + 130f / 6f), placement.position)
        assertEquals(SignatureGeometry.autoPlacementPoint(layout.mediaBoxes[1]), placement.position)
        // … and it IS the tap insert of that page point: same page, natural size, no
        // rotation, the placement's OWN ink snapshot (FR-3), same machine state.
        assertEquals(placement, tapped.insertAt(PageHit(1, placement.position)))
        assertEquals(1, placement.page)
        assertEquals(1f, placement.scale, 0f) // OW-1
        assertEquals(0f, placement.rotationDegrees, 0f)
        assertEquals(signature.asPlacementInk(), placement.ink)
        assertEquals(placement, auto.activePlacement)
        assertEquals(SignaturePlacementController.Phase.Placing(placement), auto.phase)
        // The natural ink (12 × 2) lies centred in the page's bottom third band (20 .. 63.33).
        val bounds = auto.placedBounds()
        assertEquals(79f, bounds.left, 1e-3f)
        assertEquals(91f, bounds.right, 1e-3f)
        assertTrue(bounds.bottom >= 20f && bounds.top <= 20f + 130f / 3f)
    }

    @Test
    fun autoInsertClampsOversizedInkInsideTheMediaBoxLikeATap() {
        fun machine(vararg points: StrokePoint) = InkStroke(
            page = 0,
            points = points.toList(),
            colorArgb = 0xFF1A1A1A.toInt(),
            baseWidth = 3f,
        ).let { stroke ->
            SavedSignature.capture(listOf(stroke)).let { sig ->
                SignaturePlacementController(pageMediaBox = { layout.mediaBoxes[it] }).apply { use(sig) }
            }
        }
        // Wider than page 0 (100 pt): a 142 pt ink centred on x = 50 would start at −21 —
        // shifted flush to the left edge (P2-1), like a tapped one.
        val wideMachine = machine(StrokePoint(0f, 0f, 2f), StrokePoint(140f, 0f, 2f))
        val wideAuto = wideMachine.insertAuto(0)!!
        assertEquals(PdfPoint(71f, 100f / 6f), wideAuto.position)
        assertEquals(0f, wideMachine.placedBounds().left, 1e-3f)
        assertEquals(
            wideAuto.position,
            machine(StrokePoint(0f, 0f, 2f), StrokePoint(140f, 0f, 2f))
                .insertAt(PageHit(0, PdfPoint(50f, 100f / 6f))).position,
        )
        // Taller than the band: a 62 pt ink centred on y = 16.67 would start at −14.33 —
        // lifted flush to the bottom edge.
        val tallMachine = machine(StrokePoint(0f, 0f, 2f), StrokePoint(0f, 60f, 2f))
        val tallAuto = tallMachine.insertAuto(0)!!
        assertEquals(PdfPoint(50f, 31f), tallAuto.position)
        assertEquals(0f, tallMachine.placedBounds().bottom, 1e-3f)
    }

    @Test
    fun autoAndTappedPlacementsTakeIdenticalMoveRescaleFinalizePaths() {
        val auto = clampedController()
        val tapped = clampedController()
        val placement = auto.insertAuto(1)!!
        assertEquals(placement, tapped.insertAt(PageHit(1, placement.position)))
        // The S04b gestures (rescale behaves identically: same anchor semantics).
        auto.moveBy(3f, -2f)
        tapped.moveBy(3f, -2f)
        assertEquals(tapped.activePlacement, auto.activePlacement)
        val focus = PdfPoint(85f, 41f)
        auto.beginRescale(focus)
        tapped.beginRescale(focus)
        assertEquals(tapped.rescaleBy(1.5f), auto.rescaleBy(1.5f))
        auto.endRescale()
        tapped.endRescale()
        assertEquals(tapped.moveBy(-40f, 30f), auto.moveBy(-40f, 30f))
        // Finalize hands back the same contract placement → the same session record.
        assertEquals(tapped.finalize(), auto.finalize())
        assertEquals(SignaturePlacementController.Phase.Idle, auto.phase)
    }

    @Test
    fun autoInsertWithoutPageGeometryInsertsNothingAndKeepsTheTapAvailable() {
        val controller = controller() // the default provider: no page geometry
        assertNull(controller.insertAuto(0))
        assertNull(controller.activePlacement)
        assertEquals(SignaturePlacementController.Phase.Idle, controller.phase)
        // … the tap insert stays available (the fallback entry).
        assertNotNull(controller.insertAt(transform().screenToUser(80f, 60f)!!))
    }

    @Test
    fun autoInsertGuardsMatchTheTapInsert() {
        // No saved signature → refused loudly (nothing to insert).
        assertThrows(IllegalStateException::class.java) { SignaturePlacementController().insertAuto(0) }
        // A draft is already active → refused (exactly one placement at a time).
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        assertThrows(IllegalStateException::class.java) { controller.insertAuto(0) }
        // Unknown page index → no geometry → nothing inserted, machine untouched.
        assertEquals(PdfPoint(40f, 70f), controller.activePlacement!!.position)
        // A page the geometry seam knows nothing about (out of range under a getOrNull
        // provider — the production shape) → no insert, the machine stays Idle.
        val productionShape = SignaturePlacementController(pageMediaBox = { layout.mediaBoxes.getOrNull(it) })
            .apply { use(this@SignaturePlacementControllerTest.signature) }
        assertNull(productionShape.insertAuto(7))
        assertEquals(SignaturePlacementController.Phase.Idle, productionShape.phase)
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

    @Test
    fun pinchRescaleIsClampedToTheScaleBandAtBothEnds() {
        // Default band mirrors the surface's own zoom band (SurfaceTransform 0.5..24).
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        controller.beginRescale(null)
        // Lower end: 1 · 0.01 would collapse the ink to invisible — clamped to 0.5.
        assertEquals(0.5f, controller.rescaleBy(0.01f).scale, 0f)
        // Upper end: 0.5 · 1000 = 500 would blow it up — clamped to 24.
        assertEquals(24f, controller.rescaleBy(1000f).scale, 0f)
        // And back down through the whole band to the lower end again.
        assertEquals(0.5f, controller.rescaleBy(0.001f).scale, 0f)
    }

    @Test
    fun anInjectedScaleBandClampsPinchRescale() {
        // The wiring may inject its own band (P2-1): 2..3 clamps a 4× and a 0.01× step.
        val controller = clampedController(minScale = 2f, maxScale = 3f)
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        controller.beginRescale(null)
        assertEquals(3f, controller.rescaleBy(4f).scale, 0f)
        assertEquals(2f, controller.rescaleBy(0.01f).scale, 0f)
    }

    @Test
    fun anchoredRescaleClampsTheInkBackInsideThePageMediaBox() {
        // Focus right of the placement: a scale-up anchoring on it swings the ink
        // across the page's left edge — the clamp parks it flush inside (P2-1).
        val controller = clampedController()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        controller.beginRescale(PdfPoint(98f, 70f))
        val rescaled = controller.rescaleBy(2f)
        assertEquals(2f, rescaled.scale, 0f)
        assertEquals(PdfPoint(12f, 70f), rescaled.position) // bounds [0, 24] × [68, 72]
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

    @Test
    fun structurallyIdenticalCommittedPlacementsAreDeletedByIndex() {
        // P3-3: two equal committed placements are indistinguishable by value — the
        // stable delete removes exactly the SELECTED index (the selection state owns
        // it), never an arbitrary equal entry.
        val controller = controller()
        val a = SignaturePlacement(page = 0, position = PdfPoint(1f, 1f), scale = 1f, rotationDegrees = 0f)
        val b = SignaturePlacement(page = 1, position = PdfPoint(2f, 2f), scale = 1f, rotationDegrees = 0f)
        val state = emptyState().copy(signaturePlacements = listOf(a, b, a))
        assertEquals(listOf(a, b), controller.deleteCommittedAt(state, 2).signaturePlacements)
        assertEquals(listOf(b, a), controller.deleteCommittedAt(state, 0).signaturePlacements)
        // Out-of-range indices are refused, never silently ignored.
        assertThrows(IllegalArgumentException::class.java) { controller.deleteCommittedAt(state, 3) }
        assertThrows(IllegalArgumentException::class.java) { controller.deleteCommittedAt(state, -1) }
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

    // ------------------------------------------- FR-2: edit reseed (tap-on-placed → S04b)

    /** A committed placement carrying its OWN ink snapshot (the FR-3 shape). */
    private fun committedWithInk(
        position: PdfPoint = PdfPoint(50f, 50f),
        scale: Float = 1f,
    ): SignaturePlacement = SignaturePlacement(
        page = 0,
        position = position,
        scale = scale,
        rotationDegrees = 0f,
        ink = signature.asPlacementInk(),
    )

    @Test
    fun resumeReseedsTheMachineFromTheCommittedPlacementOwnSnapshot() {
        val controller = controller()
        val committed = committedWithInk()
        assertEquals(committed, controller.resume(committed))
        assertEquals(committed, controller.activePlacement)
        assertTrue(controller.phase is SignaturePlacementController.Phase.Placing)

        // The edit session transforms the draft like a fresh one — and finalize
        // returns the placement with its OWN ink identity preserved (never re-stamped).
        controller.moveBy(10f, 5f)
        val finalized = controller.finalize()
        assertEquals(PdfPoint(60f, 55f), finalized.position)
        assertTrue("the snapshot instance rides along unchanged (FR-3)", finalized.ink === committed.ink)

        // Machine reusable: the next resume is legal once Idle again.
        assertEquals(SignaturePlacementController.Phase.Idle, controller.phase)
        controller.resume(committedWithInk(PdfPoint(20f, 20f)))
    }

    @Test
    fun resumeRejectsWhileADraftIsActive() {
        val controller = controller()
        controller.insertAt(transform().screenToUser(80f, 60f)!!)
        assertThrows(IllegalStateException::class.java) {
            controller.resume(committedWithInk())
        }
    }

    @Test
    fun pinchOnAResumedEditWorksWithoutALoadedSignature() {
        // FR-2: an edit-reseeded placement carries its OWN ink (FR-3) — the live saved
        // signature is NOT required for rescale (it may be absent after a cold
        // restore); the geometry comes from the placement's snapshot alone.
        val controller = SignaturePlacementController() // NO use(): no loaded signature
        controller.resume(committedWithInk())
        val centre = controller.activePlacement!!.position
        controller.beginRescale(centre)
        assertEquals(2f, controller.rescaleBy(2f).scale, 1e-4f)
        assertEquals(centre, controller.activePlacement!!.position) // centre-anchored
    }
}
