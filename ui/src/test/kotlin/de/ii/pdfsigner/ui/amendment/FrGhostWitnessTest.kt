package de.ii.pdfsigner.ui.amendment

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ii.pdfsigner.ui.chrome.FreeTextItemTextStyle
import de.ii.pdfsigner.ui.screens.FreeTextPreviewState
import de.ii.pdfsigner.ui.screens.S06PreviewSampleState
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.BandHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.FreeTextSheetHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.MasterImeHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.MasterStatusBar
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.PageHeight
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.PageHorizontalInset
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.PageTopBelowTopBar
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions.PageWidth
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
 */
class FrGhostWitnessTest {

    /** The document window's origin on the master screen: x 36, y 140 (24+64+52). */
    private val windowX = PageHorizontalInset.value
    private val windowY = MasterStatusBar.value + TopBarHeight.value + PageTopBelowTopBar.value

    // ---------------------------------------------------------------- FR-7: the slot geometry

    @Test
    fun `the document window origin is the master's x 36 y 140`() {
        assertEquals(36f, windowX, 0.01f)
        assertEquals(140f, windowY, 0.01f)
        // PageTopBelowTopBar covers band + gap whatever the band splits into:
        assertTrue(PageTopBelowTopBar.value > BandHeight.value)
    }

    @Test
    fun `the S06_preview matching ghost reproduces the master's on-screen rect page-relative`() {
        val p = S06PreviewSampleState
        // FR-7: the matching state's offsets are PAGE-WINDOW-relative now (the ghost
        // is slotted into the document window).
        assertEquals("page-relative x = master 90 − window 36", 54f, p.offsetX.value, 0.01f)
        assertEquals("page-relative y = master 300 − window 140", 160f, p.offsetY.value, 0.01f)
        assertEquals(220f, p.width.value, 0.01f)
        assertEquals(64f, p.height.value, 0.01f)
        // The slot reproduces the accepted on-screen ghost rect BY THE SAME NUMBERS:
        // window origin + page offset = the master's x90 y300 (FR-5 unchanged).
        assertEquals(90f, windowX + p.offsetX.value, 0.01f)
        assertEquals(300f, windowY + p.offsetY.value, 0.01f)
    }

    @Test
    fun `the matching ghost lies inside the document window - the FR-7 clip keeps the accepted appearance`() {
        val p = S06PreviewSampleState
        val ghostRight = windowX + p.offsetX.value + p.width.value
        val ghostBottom = windowY + p.offsetY.value + p.height.value
        assertTrue(
            "ghost right $ghostRight <= window right ${windowX + PageWidth.value}",
            ghostRight <= windowX + PageWidth.value + 0.01f,
        )
        assertTrue(
            "ghost bottom $ghostBottom <= window bottom ${windowY + PageHeight.value}",
            ghostBottom <= windowY + PageHeight.value + 0.01f,
        )
    }

    @Test
    fun `a ghost clipped to the document window can never reach the sheet band`() {
        // The master's S06 sheet top: 916 − 276 = 640; the window bottom: 140 + 480 = 620.
        val windowBottom = windowY + PageHeight.value
        val sheetTop = ViewportHeight.value - FreeTextSheetHeight.value
        assertEquals(620f, windowBottom, 0.01f)
        assertEquals(640f, sheetTop, 0.01f)
        assertTrue(
            "the clip alone guarantees the sheet band is unreachable in the master state",
            windowBottom < sheetTop,
        )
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
            liftedSheetTop < windowY + PageHeight.value,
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
