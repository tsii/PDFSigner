package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.font.SurroundingTextRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * T7 — the free-text engine's placement math and override behaviour (D-F4-freetext):
 * tap-to-place produces a contract-shaped item positioned verbatim at the hit
 * (single-transform discipline: the engine consumes the seam's user-space hit and
 * converts nothing), the default size is resolved once at placement, and the user
 * size override re-renders the item while the recorded default + evidence stay intact.
 *
 * FTMOVE — the position-only move seam (S06 drag, deputy ruling): move updates ONLY
 * the position; the placement-time default evidence and the user override ride along
 * verbatim — no re-resolution, no re-anchoring.
 */
class FreeTextEngineTest {

    private val defaults = FreeTextDefaults(
        // One 11pt run next to the anchor, everywhere.
        surrounding = SurroundingTextRuns { _ ->
            listOf(
                de.ii.pdfsigner.font.TextRun(
                    text = "nearby 11pt",
                    rect = de.ii.pdfsigner.core.PdfRect(100f, 600f, 300f, 611f),
                    sizePt = 11f,
                    family = "Helvetica",
                ),
            )
        },
    )

    private val engine = FreeTextEngine(defaults)

    @Test
    fun `place - contract-shaped item at the hit, page from the hit, default size`() {
        val placed = engine.place(page = 3, position = PdfPoint(150.25f, 600.5f))
        // Single-transform discipline: the tapped user-space point IS the contract
        // anchor, verbatim — the engine performed no conversion of its own.
        assertEquals(150.25f, placed.item.position.x, 0f)
        assertEquals(600.5f, placed.item.position.y, 0f)
        assertEquals(3, placed.item.page)
        assertEquals("", placed.item.text) // §F4: tap, then type
        assertEquals(11f, placed.item.fontSizePt, 0f) // effective == default
        assertEquals(11f, placed.defaultSizePt, 0f)
        assertEquals(ResolutionStage.SURROUNDING_TEXT, placed.defaultStage)
        // OW-55: the contract item carries the resolved face itself.
        assertEquals("Helvetica", placed.item.family)
        assertEquals(placed.family, placed.item.family)
        assertTrue(placed.defaultEvidence.contains("nearby 11pt"))
        assertFalse(placed.hasUserOverride)
    }

    @Test
    fun `place is pure - a second identical tap yields an equal, independent item`() {
        val a = engine.place(0, PdfPoint(10f, 20f))
        val b = engine.place(0, PdfPoint(10f, 20f))
        assertEquals(a, b)
        assertNotSame(a, b)
    }

    @Test
    fun `commitText - multi-line text preserved, size and position untouched`() {
        val placed = engine.place(0, PdfPoint(10f, 20f))
        val typed = engine.commitText(placed, "first line\nsecond line")
        assertEquals("first line\nsecond line", typed.item.text)
        assertEquals(11f, typed.item.fontSizePt, 0f)
        assertEquals(PdfPoint(10f, 20f), typed.item.position)
        assertEquals(0, typed.item.page)
    }

    @Test
    fun `resize - explicit user size re-renders and is recorded as such`() {
        val placed = engine.place(0, PdfPoint(10f, 20f))
        val resized = engine.resize(placed, 24f)
        assertEquals(24f, resized.item.fontSizePt, 0f) // re-rendered at the override
        assertEquals(24f, resized.userSizePt!!, 0f) // recorded as an override
        assertTrue(resized.hasUserOverride)
        // The resolved default and its evidence are preserved, not overwritten:
        assertEquals(11f, resized.defaultSizePt, 0f)
        assertEquals(ResolutionStage.SURROUNDING_TEXT, resized.defaultStage)
        assertEquals(placed.defaultEvidence, resized.defaultEvidence)
        assertEquals(placed.family, resized.family)
        // OW-55: re-rendering never loses the resolved face on the contract item.
        assertEquals("Helvetica", resized.item.family)
    }

    @Test
    fun `resetSize - back to the recorded default without re-resolution`() {
        val placed = engine.place(0, PdfPoint(10f, 20f))
        val back = engine.resetSize(engine.resize(placed, 24f))
        assertEquals(11f, back.item.fontSizePt, 0f)
        assertFalse(back.hasUserOverride)
        assertEquals(placed.defaultSizePt, back.defaultSizePt, 0f)
        assertEquals(placed.defaultEvidence, back.defaultEvidence)
    }

    @Test
    fun `resize rejects absurd sizes - never guessed`() {
        val placed = engine.place(0, PdfPoint(10f, 20f))
        for (bad in listOf(0f, -12f, Float.NaN, Float.POSITIVE_INFINITY)) {
            try {
                engine.resize(placed, bad)
                fail("expected rejection of size $bad")
            } catch (expected: IllegalArgumentException) {
            }
        }
    }

    @Test
    fun `edits are pure - the source placement is never mutated`() {
        val placed = engine.place(0, PdfPoint(10f, 20f))
        engine.commitText(placed, "typed")
        engine.resize(placed, 40f)
        assertEquals("", placed.item.text)
        assertEquals(11f, placed.item.fontSizePt, 0f)
    }

    // ------------------------------------------------- FTMOVE: the position-only move seam

    @Test
    fun `move - position only, everything else verbatim`() {
        val placed = engine.commitText(engine.place(0, PdfPoint(150f, 600f)), "drag me")
        val moved = engine.move(placed, PdfPoint(80f, 712f))
        // The new anchor lands verbatim on the contract item (no conversion):
        assertEquals(PdfPoint(80f, 712f), moved.item.position)
        assertEquals(0, moved.item.page) // a move is not a page change either
        assertEquals("drag me", moved.item.text)
        assertEquals(11f, moved.item.fontSizePt, 0f) // default still effective
        // The placement-time resolution is carried over VERBATIM — no re-resolution,
        // no re-anchoring (the deputy ruling's Option A):
        assertEquals(placed.defaultSizePt, moved.defaultSizePt, 0f)
        assertEquals(placed.defaultStage, moved.defaultStage)
        assertEquals(placed.defaultEvidence, moved.defaultEvidence)
        assertEquals(placed.family, moved.family)
        assertEquals(moved.family, moved.item.family) // OW-55 face still mirrored
        assertFalse(moved.hasUserOverride)
    }

    @Test
    fun `move - a user size override and its recorded default ride along unchanged`() {
        val placed = engine.place(0, PdfPoint(150f, 600f))
        val resized = engine.resize(placed, 24f)
        val moved = engine.move(resized, PdfPoint(300f, 400f))
        assertEquals(24f, moved.item.fontSizePt, 0f) // override still in effect
        assertEquals(24f, moved.userSizePt!!, 0f) // still recorded as the override
        assertEquals(11f, moved.defaultSizePt, 0f) // default + evidence untouched
        assertEquals(resized.defaultEvidence, moved.defaultEvidence)
        assertEquals(ResolutionStage.SURROUNDING_TEXT, moved.defaultStage)
        // resetSize after the move still drops back to the placement-time default:
        val back = engine.resetSize(moved)
        assertEquals(11f, back.item.fontSizePt, 0f)
        assertEquals(PdfPoint(300f, 400f), back.item.position) // the move survives
    }

    @Test
    fun `move is pure - the source placement is never mutated`() {
        val placed = engine.place(0, PdfPoint(10f, 20f))
        engine.move(placed, PdfPoint(99f, 88f))
        assertEquals(PdfPoint(10f, 20f), placed.item.position)
    }

    @Test
    fun `move and resize are order-independent - both yield the same placement`() {
        val placed = engine.place(0, PdfPoint(150f, 600f))
        val movedThenResized = engine.resize(engine.move(placed, PdfPoint(80f, 712f)), 24f)
        val resizedThenMoved = engine.move(engine.resize(placed, 24f), PdfPoint(80f, 712f))
        assertEquals(movedThenResized, resizedThenMoved)
        assertEquals(PdfPoint(80f, 712f), movedThenResized.item.position)
        assertEquals(24f, movedThenResized.item.fontSizePt, 0f)
    }

    @Test
    fun `move rejects non-finite coordinates - never guessed`() {
        val placed = engine.place(0, PdfPoint(10f, 20f))
        for (bad in listOf(PdfPoint(Float.NaN, 20f), PdfPoint(10f, Float.POSITIVE_INFINITY))) {
            try {
                engine.move(placed, bad)
                fail("expected rejection of position $bad")
            } catch (expected: IllegalArgumentException) {
            }
        }
    }

    // ------------------------------------------------- OW-66: rebuildItem is item-first

    @Test
    fun `OW-66 - edits preserve the contract item's family even when the wrapper diverges`() {
        // Divergence is constructible ONLY via the public FreeTextPlacement ctor (every
        // engine path sets wrapper family == item family — see the engine witnesses).
        // rebuildItem is item-first: the frozen contract item's face (what T9/T11
        // consume from DocState.freeTexts) survives every edit unchanged.
        val base = engine.place(0, PdfPoint(10f, 20f)).item // family "Helvetica"
        val divergent = FreeTextPlacement(
            item = base,
            family = "Courier", // diverged wrapper face
            defaultSizePt = 11f,
            defaultStage = ResolutionStage.SURROUNDING_TEXT,
            defaultEvidence = "evidence",
            userSizePt = null,
        )
        val typed = engine.commitText(divergent, "typed")
        assertEquals("Helvetica", typed.item.family) // the ITEM's face, not the wrapper's
        val resized = engine.resize(typed, 30f)
        assertEquals("Helvetica", resized.item.family)
        val moved = engine.move(resized, PdfPoint(1f, 2f))
        assertEquals("Helvetica", moved.item.family)
        assertEquals("Courier", moved.family) // wrapper untouched — not rebuildItem's business
    }

    @Test
    fun `OW-66 - engine-produced placements keep wrapper and item family identical through moves`() {
        // The non-divergent case the engine actually produces: wrapper == item family,
        // and a move (like every edit) keeps them identical.
        val moved = engine.move(engine.place(0, PdfPoint(10f, 20f)), PdfPoint(5f, 6f))
        assertEquals(moved.family, moved.item.family)
        assertEquals("Helvetica", moved.item.family)
    }
}
