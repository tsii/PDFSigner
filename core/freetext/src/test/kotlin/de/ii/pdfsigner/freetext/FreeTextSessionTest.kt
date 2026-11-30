package de.ii.pdfsigner.freetext

import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.font.SurroundingTextRuns
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * T7 — the minimal edit session over the free-text items (D-F4-freetext): place →
 * select → edit text / size → remove, with the contract view feeding DocState.
 * The final UI affordances are T13's; this is the engine + selection model they wire.
 */
class FreeTextSessionTest {

    private fun session(): FreeTextSession {
        val defaults = FreeTextDefaults(
            surrounding = SurroundingTextRuns { _ -> emptyList() }, // stage-3 pages
        )
        return FreeTextSession.withDefaults(defaults)
    }

    @Test
    fun `place creates selects and exposes the contract item`() {
        val s = session()
        val placed = s.place(1, PdfPoint(50f, 60f))
        assertEquals(listOf(placed), s.all)
        assertEquals(placed, s.selected)
        // Stage-3 default on a run-less page: the T6 no-geometry 12pt.
        assertEquals(12f, placed.defaultSizePt, 0f)
        assertEquals(ResolutionStage.HEURISTIC_FALLBACK, placed.defaultStage)
    }

    @Test
    fun `edit path - select then edit text and size`() {
        val s = session()
        s.place(0, PdfPoint(10f, 20f))
        s.select(0)
        val typed = s.editSelectedText("hello")
        assertEquals("hello", typed.item.text)
        assertEquals("hello", s.contractItems().single().text)
        val resized = s.resizeSelected(18f)
        assertEquals(18f, resized.item.fontSizePt, 0f)
        assertEquals(18f, s.contractItems().single().fontSizePt, 0f)
        s.resetSelectedSize()
        assertEquals(12f, s.contractItems().single().fontSizePt, 0f)
    }

    @Test
    fun `contract items land in DocState - the session feeds the document state`() {
        val s = session()
        s.place(0, PdfPoint(10f, 20f))
        s.editSelectedText("note")
        s.place(2, PdfPoint(30f, 40f))
        val doc = DocState(
            pageCount = 5,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = emptyList(),
            freeTexts = s.contractItems(),
            signaturePlacements = emptyList(),
        )
        assertEquals(2, doc.freeTexts.size)
        assertEquals("note", doc.freeTexts[0].text)
        assertEquals(2, doc.freeTexts[1].page)
    }

    @Test
    fun `the placement to item mapping carries the resolved family - OW-55 seam`() {
        // A page whose surrounding text yields a face: the contract item (what T9/T11
        // consume from DocState.freeTexts) must carry it, not just the placement.
        val defaults = FreeTextDefaults(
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
        val s = FreeTextSession.withDefaults(defaults)
        s.place(0, PdfPoint(150f, 600f))
        s.select(0)
        s.editSelectedText("typed")
        s.resizeSelected(24f)

        val item = s.contractItems().single()

        assertEquals("Helvetica", item.family) // resolved face on the frozen contract
        assertEquals(s.all.single().family, item.family) // identical to the placement's
    }

    @Test
    fun `unresolved face stays null - stage-3 fallback rides the contract unchanged`() {
        val s = session() // run-less pages: stage 3, family null
        s.place(0, PdfPoint(10f, 20f))

        val item = s.contractItems().single()

        assertEquals(null, item.family) // unresolved — consumers use their fallback
    }

    @Test
    fun `moveSelected - drag repositions the selected item, position only`() {
        // S06 drag seam: the session's engine call for the drag affordance. The moved
        // item keeps its placement-time default (stage-3 12pt on run-less pages) and
        // the selection tracks it.
        val s = session()
        s.place(0, PdfPoint(10f, 20f))
        s.editSelectedText("note")
        s.resizeSelected(18f)
        val moved = s.moveSelected(PdfPoint(70f, 80f))
        assertEquals(PdfPoint(70f, 80f), moved.item.position)
        assertEquals(PdfPoint(70f, 80f), s.selected!!.item.position)
        assertEquals("note", moved.item.text) // everything but position unchanged
        assertEquals(18f, moved.item.fontSizePt, 0f)
        assertEquals(12f, moved.defaultSizePt, 0f) // stage-3 default carried verbatim
        assertTrue(moved.hasUserOverride)
    }

    @Test
    fun `moved items round-trip into DocState - the session persistence view`() {
        // What T11 persists is DocState.freeTexts = contractItems(): after a move the
        // persisted position is the NEW anchor, everything else unchanged.
        val s = session()
        s.place(2, PdfPoint(10f, 20f))
        s.editSelectedText("typed")
        s.moveSelected(PdfPoint(55.5f, 66.25f))
        val doc = DocState(
            pageCount = 5,
            currentPage = 0,
            fieldValues = emptyMap(),
            inkStrokes = emptyList(),
            freeTexts = s.contractItems(),
            signaturePlacements = emptyList(),
        )
        val item = doc.freeTexts.single()
        assertEquals(PdfPoint(55.5f, 66.25f), item.position)
        assertEquals(2, item.page)
        assertEquals("typed", item.text)
    }

    @Test
    fun `remove drops the selected item and clears the selection`() {
        val s = session()
        s.place(0, PdfPoint(10f, 20f))
        s.removeSelected()
        assertTrue(s.all.isEmpty())
        try {
            s.editSelectedText("x")
            fail("expected rejection — nothing selected")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun `select is bounds-checked`() {
        val s = session()
        try {
            s.select(0)
            fail("expected rejection — no items")
        } catch (expected: IllegalArgumentException) {
        }
        s.place(0, PdfPoint(1f, 2f))
        try {
            s.select(1)
            fail("expected rejection — index out of range")
        } catch (expected: IllegalArgumentException) {
        }
    }

    @Test
    fun `placement order is preserved and re-selection targets the right item`() {
        val s = session()
        s.place(0, PdfPoint(1f, 2f))
        s.place(0, PdfPoint(3f, 4f))
        s.select(0)
        s.editSelectedText("first")
        assertEquals("first", s.all[0].item.text)
        assertEquals("", s.all[1].item.text)
    }
}
