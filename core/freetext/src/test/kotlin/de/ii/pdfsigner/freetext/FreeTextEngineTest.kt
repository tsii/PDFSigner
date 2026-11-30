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
}
