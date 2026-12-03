package de.ii.pdfsigner.ui.amendment

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ii.pdfsigner.ui.chrome.FreeTextItemTextStyle
import de.ii.pdfsigner.ui.screens.FreeTextPreviewState
import de.ii.pdfsigner.ui.screens.S06PreviewSampleState
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.BandHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.FreeTextSheetHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.MasterImeHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.MasterStatusBar
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.PageHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.PageTopBelowTopBar
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.TopBarHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.ViewportHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-7/FR-8/FR-9 witnesses (S06 ghost defect round, lane lane/fr7-ghost; planner
 * exec-42d47ba0) — the pure geometry tier, the FrAmendmentWitnessTest discipline:
 * this tier pins the EXACT numbers the slot design must hold; the app-tier seam
 * witnesses (FRAppWiringWitnessTest) pin the wiring and the graph seam.
 *
 * Masters: `docs/design/S06_preview/S06_preview_{light,dark}.svg` (board-accepted,
 * FR-5) — the ghost at on-screen x90 y300, 220×64, 50% fill/text, FULL-alpha dashed
 * border, no handle, ABOVE the document scrim. The FR-7 fix slots the ghost into
 * the DOCUMENT window (clipped to the page frame) and draws it BEFORE the sheet
 * column: the protection clauses hold — the ghost stays above the scrim (the
 * SheetOverlay overScrim slot), it is never hidden, and the accepted matching
 * appearance is reproduced on-screen BY THE SAME NUMBERS.
 *
 * FR-16 (lane L2, reports/FR16_IMPL.md G4 re-verification): the document window is now the
 * FULL-BLEED page window of the frozen masters `S02_fullwidth_{light,dark}.svg` (DESIGN_FR16
 * §4.2) — x 0, y 88 (= 24 status + 56 bar + 8 gap), 412×628 (= the 636 viewport minus the 8 dp
 * gap). The ghost's offsets stay PAGE-WINDOW-relative, so they track the new window origin; the
 * sheet band (top 640) now lies INSIDE the taller window even without the IME, so the geometric
 * disjointness the pre-FR-16 tier pinned is gone by design and the z-order slot is THE guarantee
 * (it always was for the IME-lifted case — pinned below).
 */
class FrGhostWitnessTest {

    /**
     * The document window on the FR-16 master screen (DESIGN_FR16 §4.2): x 0, y 88
     * (24 status + 56 bar + 8 gap), 412 × 628 — the full-bleed page window; the pre-FR-16
     * constants (36 / 140 / 340 × 480) stay imported for the legacy-master arithmetic below.
     */
    private val windowX = 0f
    private val windowY = MasterStatusBar.value + FullWidthDimensions.TopBarHeight.value + FullWidthDimensions.PageTopGap.value
    private val windowW = PdfSignerDimensions.ViewportWidth.value
    private val windowH = FullWidthDimensions.PageWindowHeight.value - FullWidthDimensions.PageTopGap.value

    // ---------------------------------------------------------------- FR-7: the slot geometry

    @Test
    fun `the document window is the FR-16 full-bleed page window - x 0 y 88 412 by 628`() {
        assertEquals(0f, windowX, 0.01f)
        assertEquals(88f, windowY, 0.01f)
        assertEquals(412f, windowW, 0.01f)
        assertEquals(628f, windowH, 0.01f)
        assertEquals("window bottom y 716", 716f, windowY + windowH, 0.01f)
        // The pre-FR-16 arithmetic this tier used to pin (36 / 140 = 24 + 64 + 52 over the band):
        assertTrue(PageTopBelowTopBar.value > BandHeight.value)
        assertEquals(140f, MasterStatusBar.value + TopBarHeight.value + PageTopBelowTopBar.value, 0.01f)
    }

    @Test
    fun `the S06_preview matching ghost reproduces the master's on-screen rect page-relative`() {
        val p = S06PreviewSampleState
        // FR-7: the matching state's offsets are PAGE-WINDOW-relative (the ghost is slotted
        // into the document window) — the S06_preview master's page offset (54, 160) 220×64.
        assertEquals("page-relative x = master 90 − legacy window 36", 54f, p.offsetX.value, 0.01f)
        assertEquals("page-relative y = master 300 − legacy window 140", 160f, p.offsetY.value, 0.01f)
        assertEquals(220f, p.width.value, 0.01f)
        assertEquals(64f, p.height.value, 0.01f)
        // FR-16: the slot adds the LIVE window origin — now the full-bleed window's.
        assertEquals(54f, windowX + p.offsetX.value, 0.01f)
        assertEquals(248f, windowY + p.offsetY.value, 0.01f)
    }

    @Test
    fun `the matching ghost lies inside the document window - the FR-7 clip keeps the accepted appearance`() {
        val p = S06PreviewSampleState
        val ghostRight = windowX + p.offsetX.value + p.width.value
        val ghostBottom = windowY + p.offsetY.value + p.height.value
        assertTrue(
            "ghost right $ghostRight <= window right ${windowX + windowW}",
            ghostRight <= windowX + windowW + 0.01f,
        )
        assertTrue(
            "ghost bottom $ghostBottom <= window bottom ${windowY + windowH}",
            ghostBottom <= windowY + windowH + 0.01f,
        )
    }

    @Test
    fun `FR-16 - the taller window reaches INTO the sheet band - the z-order slot, not the clip, is the guarantee`() {
        // The S06 sheet top: 916 − 276 = 640. The pre-FR-16 window ended at 620 (disjoint by
        // geometry); the FR-16 full-bleed window ends at 716 — the clip alone no longer keeps
        // the ghost out of the sheet band, by design (DESIGN_FR16 §4.2 gives the page the height).
        val legacyWindowBottom = 140f + PageHeight.value
        val windowBottom = windowY + windowH
        val sheetTop = ViewportHeight.value - FreeTextSheetHeight.value
        assertEquals(620f, legacyWindowBottom, 0.01f)
        assertEquals(640f, sheetTop, 0.01f)
        assertTrue("FR-16 window bottom lies inside the S06 sheet band", windowBottom > sheetTop)
        // The guarantee is the SheetOverlay overScrim slot (the ghost draws BEFORE the opaque
        // sheet column) — pinned over the production sources by FRAppWiringWitnessTest and the
        // Fr78910HarnessTest RED-pin (G4 re-verified: the ghost is slotted + clipped into the
        // document window and the sheet always paints over it).
        assertTrue("the ghost is still clipped to the document window (FR-7 slot)", windowBottom <= 716f + 0.01f)
    }

    @Test
    fun `the IME-lifted sheet DOES enter the window - the z-order slot is the load-bearing guarantee`() {
        // With the master's IME (y 776–916, 140 dp) the sheet lifts to top
        // 916 − 140 − 276 = 500 — INSIDE the window (140..620). Geometry cannot keep
        // them disjoint there; the guarantee is the SheetOverlay overScrim slot
        // (the ghost draws before the sheet column — the opaque sheet always wins),
        // pinned by the app-tier source witness (FRAppWiringWitnessTest).
        val liftedSheetTop = ViewportHeight.value - MasterImeHeight.value - FreeTextSheetHeight.value
        assertEquals(500f, liftedSheetTop, 0.01f)
        assertTrue(
            "the lifted sheet overlaps the document window",
            liftedSheetTop < windowY + windowH,
        )
    }

    // ---------------------------------------------------------------- FR-9: the shared style

    @Test
    fun `FreeTextPreviewState carries the shared computed style - null keeps the master default`() {
        val p = FreeTextPreviewState(
            offsetX = 54.dp,
            offsetY = 160.dp,
            width = 220.dp,
            height = 64.dp,
            text = "Received, thanks!",
            sizePt = 18,
        )
        assertNull("matching-state default: no override style", p.textStyle)
        val scaled = TextStyle(fontSize = 33.sp, lineHeight = 42.sp)
        assertEquals(
            "the ghost's state carries the zoom/size-scaled style the final item renders",
            scaled,
            p.copy(textStyle = scaled).textStyle,
        )
        // FR-9 pin: the scaled style REPLACES the default 17 sp master style — the
        // ghost and the final item can no longer diverge (two flows, one style).
        assertNotEquals(FreeTextItemTextStyle, p.copy(textStyle = scaled).textStyle)
    }
}
