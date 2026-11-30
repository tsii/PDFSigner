package de.ii.pdfsigner.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DR-11 witness (D-R1, pure geometry tier): the landscape layout constants are the
 * accepted masters' (`docs/design/S02/S03/S04b_landscape_{light,dark}.svg`, 916×412)
 * EXACT numbers and satisfy the rationale floors
 * (`docs/design/R1_MASTERS_RATIONALE.md`): document ≥55% of the viewport width,
 * controls ≤40%, touch targets ≥44 dp, pills 48 dp tall — and the control planes
 * never overlap the page rect (the client's DR-11: "the menu covers the document").
 */
class LandscapeGeometryWitnessTest {

    private val w = 916f
    private val h = 412f

    private fun pct(part: Float) = part / w * 100f

    // ---------------------------------------------------------------- master coordinates

    @Test
    fun `page windows match the master rects`() {
        assertEquals(24f, LandscapeDimensions.PageWindowX.value)
        assertEquals(104f, LandscapeDimensions.PageWindowY.value)
        assertEquals(268f, LandscapeDimensions.PageWindowHeight.value)
        assertEquals(620f, LandscapeDimensions.S02PageWidth.value) // S02 <rect width='620'>
        assertEquals(520f, LandscapeDimensions.SheetPageWidth.value) // S03/S04b <rect width='520'>
    }

    @Test
    fun `S02 rail matches the master rect`() {
        assertEquals(660f, LandscapeDimensions.RailX.value)
        assertEquals(88f, LandscapeDimensions.RailY.value)
        assertEquals(256f, LandscapeDimensions.RailWidth.value)
        assertEquals(300f, LandscapeDimensions.RailHeight.value)
        assertEquals(216f, LandscapeDimensions.PillsWidth.value)
        assertEquals(8f, LandscapeDimensions.PillsGap.value)
    }

    @Test
    fun `side sheet matches the master path`() {
        assertEquals(568f, LandscapeDimensions.SideSheetX.value)
        assertEquals(88f, LandscapeDimensions.SideSheetY.value)
        assertEquals(348f, LandscapeDimensions.SideSheetWidth.value)
        assertEquals(300f, LandscapeDimensions.SideSheetHeight.value) // y 88..388
        assertEquals(28f, LandscapeDimensions.SideSheetCornerRadius.value) // Q568 88 → 568 116
        assertEquals(12f, LandscapeDimensions.SideSheetHandleTop.value) // handle y 100 = 88+12
        assertEquals(24f, LandscapeDimensions.SideSheetInset.value) // content x 592
        assertEquals(142f, LandscapeDimensions.LandscapeButtonWidth.value)
        assertEquals(8f, LandscapeDimensions.LandscapeButtonGap.value)
    }

    // ---------------------------------------------------------------- rationale floors

    @Test
    fun `document keeps at least 55 percent in every landscape state`() {
        assertTrue("S02: 620/916 = ${pct(620f)}%", pct(LandscapeDimensions.S02PageWidth.value) >= 55f)
        assertTrue("S03/S04b: 520/916 = ${pct(520f)}%", pct(LandscapeDimensions.SheetPageWidth.value) >= 55f)
    }

    @Test
    fun `controls stay within 40 percent in every landscape state`() {
        assertTrue("rail: 256/916 = ${pct(256f)}%", pct(LandscapeDimensions.RailWidth.value) <= 40f)
        assertTrue("sheet: 348/916 = ${pct(348f)}%", pct(LandscapeDimensions.SideSheetWidth.value) <= 40f)
    }

    @Test
    fun `touch targets meet the 44-48-44 floors`() {
        assertTrue(LandscapeDimensions.RailIconTargetWidth.value >= 44f)
        assertTrue(LandscapeDimensions.RailIconTargetHeight.value >= 44f) // master 48x44
        assertTrue(LandscapeDimensions.RailTrackWidth.value >= 44f) // slider span
        assertTrue(LandscapeDimensions.PillsWidth.value >= 44f)
        // The pills' and jump buttons' height source is the 48 dp button height
        // (master <rect ... height='48' rx='24'> rows).
        assertEquals(48f, PdfSignerDimensions.ButtonHeight.value)
    }

    @Test
    fun `no control plane overlaps the page rect`() {
        // S02: page 24..644 vs rail 660..916 — a 16 dp gutter between them.
        assertTrue(
            "S02: page right 644 < rail left 660",
            LandscapeDimensions.PageWindowX.value + LandscapeDimensions.S02PageWidth.value < LandscapeDimensions.RailX.value,
        )
        // S03/S04b: page 24..544 vs sheet 568..916 — a 24 dp gutter.
        assertTrue(
            "S03/S04b: page right 544 < sheet left 568",
            LandscapeDimensions.PageWindowX.value + LandscapeDimensions.SheetPageWidth.value < LandscapeDimensions.SideSheetX.value,
        )
        // Vertical: the page window y 104..372 never enters the top bar (24..88) or
        // the gesture inset (388..412); the rail/sheet y 88..388 sit beside, not on it.
        assertTrue(LandscapeDimensions.PageWindowY.value >= 88f)
        assertTrue(LandscapeDimensions.PageWindowY.value + LandscapeDimensions.PageWindowHeight.value <= 388f)
    }
}
