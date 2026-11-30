package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.pdmodel.PDDocument
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.ResolutionStage
import de.ii.pdfsigner.freetext.FreeTextEngine
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * T7 — the free-text default-size witnesses on the authoritative T0a fixtures
 * (duty D-F4-freetext, JVM tier on the T2R parity pattern; emulator tap wiring is
 * T13's):
 *
 * - font-undeclared.pdf → an item placed near the 11pt runs defaults to **11pt at
 *   stage 2** (SURROUNDING_TEXT), evidence names the winning run; the 18/14/8pt
 *   decoys are rejected; a tap by the 18pt title defaults to 18pt (nearest wins).
 * - font-declared.pdf → free text ignores the FORM field's /DA declaration (stage 1
 *   is structurally N/A for user-typed text) and follows the 12pt page body at
 *   stage 2.
 * - curved-text.pdf → zero extractable runs (vector strokes) → **stage 3**, the
 *   documented no-geometry 12pt.
 * - an explicit user size overrides every stage and is recorded as such.
 */
class FreeTextDefaultsChainTest {

    @BeforeTest
    fun initPort() = PortTestInit.init()

    private fun engine(doc: PDDocument): FreeTextEngine =
        FreeTextEngine(freeTextDefaults(doc))

    // ------------------------------------------------- font-undeclared.pdf (stage 2)

    @Test
    fun `item near the 11pt runs defaults to 11pt stage 2 with run evidence`() {
        assertEquals(T0aFixtures.FONT_UNDECLARED_SHA256, T0aFixtures.sha256(T0aFixtures.FONT_UNDECLARED))
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_UNDECLARED)).use { doc ->
            // Fixture geometry (decoded from the bytes): three 11pt runs around
            // Rect [150 610 400 640] — above (100,660), left (40,630), below (100,590);
            // decoys: 18pt title (72,720), 14pt header (72,790), 8pt small print (72,550).
            val placed = engine(doc).place(page = 0, position = PdfPoint(150f, 600f))
            assertEquals(11f, placed.defaultSizePt, 0f)
            assertEquals(ResolutionStage.SURROUNDING_TEXT, placed.defaultStage)
            assertEquals("Helvetica", placed.family)
            // Evidence: the winning run is named (the "below" run's rect contains the tap).
            assertTrue(placed.defaultEvidence.contains("Below the field"), placed.defaultEvidence)
            assertTrue(placed.defaultEvidence.contains("stage 1"), placed.defaultEvidence)
            // The item is contract-shaped and the effective size IS the default.
            assertEquals(11f, placed.item.fontSizePt, 0f)
        }
    }

    @Test
    fun `item by the 18pt title defaults to 18pt - nearest run wins`() {
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_UNDECLARED)).use { doc ->
            val placed = engine(doc).place(page = 0, position = PdfPoint(80f, 712f))
            assertEquals(18f, placed.defaultSizePt, 0f)
            assertEquals(ResolutionStage.SURROUNDING_TEXT, placed.defaultStage)
            assertTrue(placed.defaultEvidence.contains("Title at 18 pt"), placed.defaultEvidence)
        }
    }

    // ------------------------------------------------- font-declared.pdf (stage 1 is N/A for free text)

    @Test
    fun `free text follows the page body, not the form field's DA declaration`() {
        assertEquals(T0aFixtures.FONT_DECLARED_SHA256, T0aFixtures.sha256(T0aFixtures.FONT_DECLARED))
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_DECLARED)).use { doc ->
            // The field declares "/Helv 16 Tf"; the page body around the tap is 12pt.
            // Free text has no declaration — the surrounding runs decide.
            val placed = engine(doc).place(page = 0, position = PdfPoint(120f, 600f))
            assertEquals(ResolutionStage.SURROUNDING_TEXT, placed.defaultStage)
            assertEquals(12f, placed.defaultSizePt, 0f)
            assertTrue(placed.defaultEvidence.contains("stage 1"), placed.defaultEvidence)
        }
    }

    // ------------------------------------------------- curved-text.pdf (stage 3)

    @Test
    fun `curved-text page - zero runs, heuristic stage with the no-geometry 12pt`() {
        assertEquals(T0aFixtures.CURVED_TEXT_SHA256, T0aFixtures.sha256(T0aFixtures.CURVED_TEXT))
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.CURVED_TEXT)).use { doc ->
            val placed = engine(doc).place(page = 0, position = PdfPoint(300f, 400f))
            assertEquals(ResolutionStage.HEURISTIC_FALLBACK, placed.defaultStage)
            assertEquals(12f, placed.defaultSizePt, 0f) // no field geometry to fit
            assertNull(placed.family)
            assertTrue(placed.defaultEvidence.contains("no field geometry"), placed.defaultEvidence)
        }
    }

    // ------------------------------------------------- the user override

    @Test
    fun `explicit user size overrides every stage and is recorded as such`() {
        PDDocument.load(T0aFixtures.bytes(T0aFixtures.FONT_UNDECLARED)).use { doc ->
            val e = engine(doc)
            val placed = e.place(0, PdfPoint(150f, 600f))
            val resized = e.resize(placed, 24f)
            assertEquals(24f, resized.item.fontSizePt, 0f) // override wins over stage 2
            assertEquals(24f, resized.userSizePt!!, 0f) // recorded as an override
            assertEquals(11f, resized.defaultSizePt, 0f) // default + evidence preserved
            assertEquals(ResolutionStage.SURROUNDING_TEXT, resized.defaultStage)
        }
    }
}
