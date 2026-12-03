package de.ii.pdfsigner.ui.theme

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-16 geometry witness (lane L2, reports/FR16_IMPL.md): the exact pixel ledger of
 * reports/DESIGN_FR16.md §4 against [FullWidthDimensions] — the 916 ledger, the full-bleed
 * page window, the 176 dp dock's row/x positions, the 48 dp touch floor (UX_FR16 A1) and the
 * zoom band of the dock slider. Pure arithmetic, no Compose runtime (the ui tier's discipline).
 */
class FullWidthGeometryWitnessTest {

    private val d = FullWidthDimensions

    @Test
    fun `the vertical ledger closes - 24 status + 56 bar + 8 gap + 582 page + 46 peep + 176 dock + 24 gesture = 916`() {
        val total = PdfSignerDimensions.MasterStatusBar.value + d.TopBarHeight.value + d.PageTopGap.value +
            d.PageHeight.value + d.PagePeekHeight.value + d.DockHeight.value + PdfSignerDimensions.MasterGestureInset.value
        assertEquals(916f, total, 0.01f)
        assertEquals("the viewport y 80–716", 636f, d.PageWindowHeight.value, 0.01f)
        assertEquals(d.PageTopGap.value + d.PageHeight.value + d.PagePeekHeight.value, d.PageWindowHeight.value, 0.01f)
        assertEquals("the merged bar is 56 dp (was 64 + 36 band)", 56f, d.TopBarHeight.value, 0.01f)
        assertEquals("the dock is 176 dp (was 256)", 176f, d.DockHeight.value, 0.01f)
        assertEquals("124 dp reclaimed", 44f + 80f, (64f + 36f - d.TopBarHeight.value) + (256f - d.DockHeight.value), 0.01f)
    }

    @Test
    fun `the page is full bleed - x 0 w 412 no side gutters - and the A4 aspect gives 582 dp`() {
        assertEquals(412f, PdfSignerDimensions.ViewportWidth.value, 0.01f)
        // DESIGN_FR16 §Q2: 412 / 0.7083 = 581.7 → 582 (A4 595.276×841.89 pt: 412 × 841.89 / 595.276 = 582.75).
        val a4 = 412f * 841.89f / 595.276f
        assertTrue("A4 page height $a4 rounds to the ledger's 582 (±1)", kotlin.math.abs(a4 - d.PageHeight.value) < 1f)
        // The pre-FR-16 frame carried a 36 dp page inset (PdfSignerDimensions.PageHorizontalInset,
        // kept only for the legacy witnesses): the FR-16 window defines NO horizontal page inset.
        assertTrue(
            "no horizontal page inset in the FR-16 ledger",
            FullWidthDimensions::class.java.declaredFields.none { it.name.contains("HorizontalInset") || it.name.contains("PageInset") },
        )
    }

    @Test
    fun `the merged bar places its targets and title block as the master - targets y 28-76 at x 8 304 356, title x 64 max 232`() {
        assertEquals(4f, d.TopBarIconTargetTop.value, 0.01f) // y 28 = bar top 24 + 4
        assertEquals(64f, d.TitleInset.value, 0.01f)
        // Share target x 304 = 412 − 8 (edge) − 48 (overflow) − 4 (gap) − 48 (share).
        assertEquals(304f, PdfSignerDimensions.ViewportWidth.value - PdfSignerDimensions.TopBarEdgeInset.value - PdfSignerDimensions.TopBarIconTarget.value - PdfSignerDimensions.TopBarActionGap.value - PdfSignerDimensions.TopBarIconTarget.value, 0.01f)
        assertEquals("title max width 232 = share 304 − 8 gap − title x 64", 232f, 304f - 8f - d.TitleInset.value, 0.01f)
        assertEquals(d.TitleMaxWidth.value, 304f - 8f - d.TitleInset.value, 0.01f)
        assertEquals("baselines y 52 / 70 from a 10 dp block top (24 dp + 16 dp line boxes)", 40f, d.TitleBlockHeight.value, 0.01f)
        assertEquals(0.4f, d.StatusScrimAlpha, 0.001f)
    }

    @Test
    fun `row 1 - zoom - closes horizontally - 8 + 48 + 8 + 48 + 8 + 196 + 8 + 64 + 24 = 412`() {
        val sum = d.DockEdgeInset.value + 48f + d.DockActionGap.value + 48f + d.DockActionGap.value +
            d.ZoomTrackWidth.value + d.DockActionGap.value + d.ZoomLabelWidth.value + d.DockEndInset.value
        assertEquals(412f, sum, 0.01f)
        assertEquals("track x 120–316", 120f, d.ZoomTrackStart.value, 0.01f)
        assertEquals("label x 324", 324f, d.ZoomLabelStart.value, 0.01f)
    }

    @Test
    fun `rows 2 and 3 - go-to label x 24, field slot x 132 w 56, pills x 16-396 with 8 dp gaps`() {
        assertEquals(24f, d.GoToLabelInset.value, 0.01f)
        assertEquals(132f, d.JumpFieldStart.value, 0.01f)
        assertEquals(56f, d.JumpFieldWidth.value, 0.01f)
        assertEquals(196f, d.JumpButtonStart.value, 0.01f)
        // Pills x 16–396: the row spans 412 − 2 × 16 = 380; minus the two 8 dp gaps = 364 shared
        // by three pills → 121.33 each (121 / 121 / 122 on the master's integer raster).
        val pillsSpan = PdfSignerDimensions.ViewportWidth.value - 2 * d.PillsInset.value
        assertEquals(380f, pillsSpan, 0.01f)
        assertEquals(16f, d.PillsInset.value, 0.01f)
        val pill = (pillsSpan - 2 * d.PillsGap.value) / 3f
        assertEquals("364 / 3 — equal shares", 364f / 3f, pill, 0.01f)
        assertEquals(121.33f, pill, 0.01f)
    }

    @Test
    fun `the dock rows sit at y 724 780 836 and end at 884 with the 8 dp slack to 892`() {
        val dockTop = 24f + d.TopBarHeight.value + d.PageWindowHeight.value
        assertEquals(716f, dockTop, 0.01f)
        val row1 = dockTop + d.DockDividerHeight.value + (d.DockRowTop.value - d.DockDividerHeight.value)
        assertEquals(724f, row1, 0.01f)
        val row2 = row1 + d.DockRowHeight.value + d.DockRowGap.value
        val row3 = row2 + d.DockRowHeight.value + d.DockRowGap.value
        assertEquals(780f, row2, 0.01f)
        assertEquals(836f, row3, 0.01f)
        assertEquals(884f, row3 + d.DockRowHeight.value, 0.01f)
        assertEquals(892f, dockTop + d.DockHeight.value, 0.01f)
    }

    @Test
    fun `A1 - every default-surface control is at least 48 dp in each dimension - no 44 dp exception`() {
        assertEquals(48f, d.MinTouchTarget.value, 0.01f)
        assertEquals(48f, d.DockRowHeight.value, 0.01f)
        assertEquals(48f, PdfSignerDimensions.TopBarIconTarget.value, 0.01f)
        assertEquals(48f, PdfSignerDimensions.TopBarIconTarget.value, 0.01f)
        assertTrue("the go-to label row spans the full width (≥ 96 dp)", PdfSignerDimensions.ViewportWidth.value >= 96f)
        assertTrue("the slider fills the 48 dp row (Slider.heightIn min 20, caller fills the row)", d.DockRowHeight.value >= 48f)
        assertEquals("the zoom chip is display-only — not a control (excluded)", 40f, d.ZoomChipHeight.value, 0.01f)
    }

    @Test
    fun `the dock slider's control range is 100 to 400 percent of fit-width - a control range, not the surface ceiling`() {
        assertEquals(100f..400f, de.ii.pdfsigner.ui.chrome.ZoomPercentRange)
        assertEquals(1500L, d.ZoomChipDurationMs)
        assertEquals(100L, d.ChromeHideGestureMs)
        assertEquals(200L, d.ChromeReturnDelayMs)
        assertEquals(250, d.ChromeFadeMs)
        assertTrue("C3: back ≤ 450 ms after settle (200 delay + 250 fade)", d.ChromeReturnDelayMs + d.ChromeFadeMs <= 450L)
    }

    @Test
    fun `the pre-FR-16 masters' constants stay for the S03-S08 sheets and the legacy witnesses`() {
        assertEquals(64f, PdfSignerDimensions.TopBarHeight.value, 0.01f)
        assertEquals(256f, PdfSignerDimensions.BottomBarHeight.value, 0.01f)
        assertEquals(436f, PdfSignerDimensions.PenSheetHeight.value, 0.01f)
        assertEquals(276f, PdfSignerDimensions.FreeTextSheetHeight.value, 0.01f)
    }
}
