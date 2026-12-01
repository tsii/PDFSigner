package de.ii.pdfsigner.ui.document.signature

import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.ui.document.surface.PageHit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * FR-3 witnesses (chain exec-9cd04a49, lane FR-INK-SNAPSHOT): **recapture must not
 * alter previously placed signatures** — every placement carries its OWN ink
 * snapshot stamped at insertion ([SignaturePlacement.ink]), and all placement
 * geometry derives from that snapshot, never from the live saved signature.
 *
 * Pure controller-level semantics (the move UX itself is L2's scope — the snapshot
 * semantics under `moveBy` are exercised here because moveBy already exists):
 * - insertion stamps the placement's own snapshot (deep copy, same geometry);
 * - placing A twice, then RECAPTURING (replacing the ONE saved signature with B):
 *   both A-placements' snapshots stay byte-identical and their export-ready
 *   [SignatureGeometry.placedStrokes] are unchanged; only the NEW placement uses B;
 * - a move translates the rendered strokes but never touches the snapshot.
 */
class Fr3PlacementSnapshotTest {

    private fun signature(ink: Int, vararg pts: Pair<Float, Float>): SavedSignature =
        SavedSignature.capture(
            listOf(
                InkStroke(
                    page = 0,
                    points = pts.map { StrokePoint(it.first, it.second, 3f) },
                    colorArgb = ink,
                    baseWidth = 3f,
                ),
            ),
        )

    private val a = signature(0xFF1A1A1A.toInt(), 0f to 0f, 20f to 5f)
    private val b = signature(0xFF0000FF.toInt(), 50f to 50f, 90f to 60f)

    private fun controller(sig: SavedSignature): SignaturePlacementController =
        SignaturePlacementController().apply { use(sig) }

    /** insert → finalize → the committed placement (the S04b Done shape). */
    private fun placeOnce(c: SignaturePlacementController, at: PdfPoint) =
        c.insertAt(PageHit(0, at)).also { c.finalize() }

    // ------------------------------------------------------------------ insertion stamps

    @Test
    fun `insertion stamps the placements own ink snapshot`() {
        val c = controller(a)
        val placement = c.insertAt(PageHit(0, PdfPoint(100f, 100f)))
        val ink = placement.ink
        if (ink == null) throw AssertionError("insertAt must stamp the placement's ink snapshot (FR-3)")
        assertEquals("the snapshot freezes the saved signature's geometry", a.strokes, ink.strokes)
        assertEquals("the snapshot freezes the OW-1 natural size", a.naturalBounds, ink.naturalBounds)
        assertFalse(
            "the snapshot owns its stroke list (no aliasing into the store's signature)",
            ink.strokes === a.strokes,
        )
    }

    // ------------------------------------------------------------------ the FR-3 headline

    @Test
    fun `recapture does not alter previously placed signatures`() {
        val c = controller(a)
        val p1 = placeOnce(c, PdfPoint(80f, 60f))
        val p2 = placeOnce(c, PdfPoint(200f, 500f))
        val strokesP1Before = SignatureGeometry.placedStrokes(p1.ink!!, p1)
        val strokesP2Before = SignatureGeometry.placedStrokes(p2.ink!!, p2)

        // Recapture: the ONE saved signature is REPLACED (the store's invariant)…
        c.use(b)

        // …but both A-placements' snapshots are untouched and IDENTICAL:
        assertEquals("both A-placements carry the same snapshot", p1.ink, p2.ink)
        assertEquals("snapshot A is frozen at insertion", a.asPlacementInk(), p1.ink)
        assertEquals(
            "the first placement's export-ready ink is unchanged by the recapture",
            strokesP1Before,
            SignatureGeometry.placedStrokes(p1.ink!!, p1),
        )
        assertEquals(
            "the second placement's export-ready ink is unchanged by the recapture",
            strokesP2Before,
            SignatureGeometry.placedStrokes(p2.ink!!, p2),
        )
        // The geometry derives from the SNAPSHOT — the new signature never reaches back:
        assertEquals(
            "export ink still equals the OLD signature's geometry (bridge parity)",
            SignatureGeometry.placedStrokes(a, p1),
            SignatureGeometry.placedStrokes(p1.ink!!, p1),
        )

        // …while the NEW placement (inserted after the recapture) uses B:
        val p3 = placeOnce(c, PdfPoint(400f, 300f))
        assertEquals("the new placement snapshots the recaptured signature", b.asPlacementInk(), p3.ink)
        assertNotEquals("A-placements and the B-placement differ", p1.ink, p3.ink)
        assertEquals(
            "the new placement's export ink derives from B",
            SignatureGeometry.placedStrokes(b, p3),
            SignatureGeometry.placedStrokes(p3.ink!!, p3),
        )
    }

    // ------------------------------------------------------------------ move semantics (pure)

    @Test
    fun `a move translates the render but never the snapshot`() {
        val c = controller(a)
        c.insertAt(PageHit(0, PdfPoint(100f, 100f)))
        val inkBefore = c.activePlacement!!.ink
        val boundsBefore = c.placedBounds()

        c.moveBy(5f, 7f)

        val moved = c.activePlacement!!
        assertSame("moveBy keeps the same snapshot instance (nothing re-stamped)", inkBefore, moved.ink)
        assertEquals("the snapshot geometry is untouched by the move", a.asPlacementInk(), moved.ink)
        val boundsAfter = c.placedBounds()
        assertEquals(
            "the rendered bounds translate by exactly the move delta",
            boundsBefore.left + 5f,
            boundsAfter.left,
            0f,
        )
        assertEquals(boundsBefore.bottom + 7f, boundsAfter.bottom, 0f)
    }

    // ------------------------------------------------------------------ legacy shape

    @Test
    fun `a legacy ink-less placement is never silently substituted`() {
        // The v1/v2 session-restore shape: geometry only, ink = null. The placement is
        // PRESERVED and honest — it carries no snapshot, so no geometry API may invent
        // ink for it; the controller can never hold it (placements in the machine are
        // born from insertAt, which stamps a snapshot).
        val legacy = de.ii.pdfsigner.core.SignaturePlacement(
            page = 0,
            position = PdfPoint(10f, 10f),
            scale = 1f,
            rotationDegrees = 0f,
        )
        org.junit.Assert.assertNull(legacy.ink)
        // Commit/delete stay structural (the placement is preserved, not dropped):
        val state = de.ii.pdfsigner.core.DocState(
            pageCount = 1,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = emptyList(),
            freeTexts = emptyList(),
            signaturePlacements = listOf(legacy),
        )
        assertEquals(listOf(legacy, legacy), commitSignaturePlacement(state, legacy).signaturePlacements)
        assertEquals(state, removeSignaturePlacement(commitSignaturePlacement(state, legacy), legacy))
    }
}
