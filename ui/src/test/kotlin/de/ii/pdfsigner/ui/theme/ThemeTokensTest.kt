package de.ii.pdfsigner.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.ii.pdfsigner.ui.chrome.PenColour
import de.ii.pdfsigner.ui.chrome.snapToInt
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Witnesses the token table of reports/T13a.md against the masters: every value
 * below is an SVG fill/stroke/font-size/rx literal from docs/design (baseline 54b6890).
 */
class ThemeTokensTest {

    private fun assertArgb(expected: Long, actual: Color, role: String) =
        assertEquals(role, expected.toInt(), actual.toArgb())

    @Test
    fun lightRoles_matchTheLightMasters() {
        val c = PdfSignerLightColorScheme
        assertArgb(0xFF6750A4, c.primary, "primary (S02 Go button)")
        assertArgb(0xFFFFFFFF, c.onPrimary, "onPrimary (S02 Go label)")
        assertArgb(0xFFEADDFF, c.primaryContainer, "primaryContainer (S02 Pen pill)")
        assertArgb(0xFF21005D, c.onPrimaryContainer, "onPrimaryContainer (S02 Pen label)")
        assertArgb(0xFFFEF7FF, c.surface, "surface (S02 viewport)")
        assertArgb(0xFF1D1B20, c.onSurface, "onSurface (S02 title)")
        assertArgb(0xFF49454F, c.onSurfaceVariant, "onSurfaceVariant (S02 band)")
        assertArgb(0xFFF7F2FA, c.surfaceContainerLow, "surfaceContainerLow (S02 bar, S03 sheet)")
        assertArgb(0xFFECE6F0, c.surfaceContainerHigh, "surfaceContainerHigh (S07 dialog)")
        assertArgb(0xFFE6E0E9, c.surfaceContainerHighest, "surfaceContainerHighest (S02 pills)")
        assertArgb(0xFF79747E, c.outline, "outline (S02 outlined field)")
        assertArgb(0xFFCAC4D0, c.outlineVariant, "outlineVariant (S02 page stroke)")
        assertArgb(0xFFFFFFFF, PdfSignerLightPalette.page, "page (S02 page fill)")
    }

    @Test
    fun darkRoles_matchTheDarkMasters() {
        val c = PdfSignerDarkColorScheme
        assertArgb(0xFFD0BCFF, c.primary, "primary")
        assertArgb(0xFF381E72, c.onPrimary, "onPrimary")
        assertArgb(0xFF4F378B, c.primaryContainer, "primaryContainer")
        assertArgb(0xFFEADDFF, c.onPrimaryContainer, "onPrimaryContainer")
        assertArgb(0xFF141218, c.surface, "surface")
        assertArgb(0xFFE6E0E9, c.onSurface, "onSurface")
        assertArgb(0xFFCAC4D0, c.onSurfaceVariant, "onSurfaceVariant")
        assertArgb(0xFF1D1B20, c.surfaceContainerLow, "surfaceContainerLow")
        assertArgb(0xFF2B2930, c.surfaceContainerHigh, "surfaceContainerHigh")
        assertArgb(0xFF37343E, c.surfaceContainerHighest, "surfaceContainerHighest")
        assertArgb(0xFF938F99, c.outline, "outline")
        assertArgb(0xFF49454F, c.outlineVariant, "outlineVariant")
        assertArgb(0xFF2B2930, PdfSignerDarkPalette.page, "page")
    }

    @Test
    fun scrimAndInk_areThemeIndependent() {
        // S03–S07 <rect … fill='rgba(0,0,0,0.32)'> in both themes
        // Colour alpha is 8-bit: 0.32 → 82/255 (the same quantisation any rasteriser applies to the SVG)
        assertEquals(82, Math.round(PdfSignerScrimColor.alpha * 255f))
        assertEquals(0xFF000000.toInt(), PdfSignerScrimColor.copy(alpha = 1f).toArgb())
        // S04/S04b pen-ink blue, both themes
        assertArgb(0xFF1D4ED8, PdfSignerLightPalette.ink, "ink light")
        assertArgb(0xFF1D4ED8, PdfSignerDarkPalette.ink, "ink dark")
    }

    @Test
    fun penColours_matchS03Swatches() {
        val expected = listOf(0xFF000000, 0xFF1D4ED8, 0xFFDC2626, 0xFF047857, 0xFF7C3AED).map { it.toInt() }
        assertEquals(expected, PenColour.entries.map { it.colour.toArgb() })
    }

    @Test
    fun typeScale_matchesTheMasters() {
        val t = PdfSignerTypography
        assertEquals(22.sp, t.titleLarge.fontSize) // app-bar title
        assertEquals(20.sp, t.headlineSmall.fontSize) // sheet/dialog titles
        assertEquals(16.sp, t.bodyLarge.fontSize) // A-/A+
        assertEquals(15.sp, t.bodyMedium.fontSize) // field text
        assertEquals(13.sp, t.bodySmall.fontSize) // onSurfaceVariant captions
        assertEquals(15.sp, t.labelLarge.fontSize) // button labels
        assertEquals(FontWeight.Medium, t.labelLarge.fontWeight)
        assertEquals(12.sp, t.labelMedium.fontSize) // hints
        assertEquals(11.sp, t.labelSmall.fontSize) // PDF page label
        assertEquals(14.sp, t.titleSmall.fontSize) // pills, "Go to page:"
    }

    @Test
    fun shapes_matchTheMeasuredRadii() {
        assertEquals(4.dp, PdfSignerDimensions.PageCorner)
        assertEquals(28.dp, PdfSignerDimensions.SheetTopRadius)
        assertEquals(28.dp, PdfSignerDimensions.DialogCorner)
        assertEquals(64.dp, PdfSignerDimensions.TopBarHeight)
        assertEquals(36.dp, PdfSignerDimensions.BandHeight)
        assertEquals(256.dp, PdfSignerDimensions.BottomBarHeight)
        assertEquals(340.dp, PdfSignerDimensions.PageWidth)
        assertEquals(480.dp, PdfSignerDimensions.PageHeight)
        assertEquals(340.dp, PdfSignerDimensions.DialogWidth)
        assertEquals(392.dp, PdfSignerDimensions.DialogHeight)
    }

    @Test
    fun pagerSlider_snapsToPages() {
        val range = 0f..12f
        assertEquals(3, range.snapToInt(3.49f))
        assertEquals(4, range.snapToInt(3.5f))
        assertEquals(12, range.snapToInt(40f))
        assertEquals(0, range.snapToInt(-5f))
    }

    /** ACC T13a F1: fixed-height sheets are exactly 916 − sheet top tall; the master's slack lies inside. */
    @Test
    fun sheetHeights_matchMasterTopsWithTheSlackInside() {
        // last master element bottom − sheet top + slack (to the gesture inset) + 24 dp inset
        fun height(lastElementBottom: Int, sheetTop: Int, slack: Dp): Dp =
            (lastElementBottom - sheetTop).dp + slack + PdfSignerDimensions.MasterGestureInset
        assertEquals(PdfSignerDimensions.PenSheetHeight, height(812, 480, PdfSignerDimensions.PenSheetBottomSlack)) // S03 buttons end 812
        assertEquals(PdfSignerDimensions.SignatureCaptureSheetHeight, height(634, 300, PdfSignerDimensions.SignatureCaptureSheetBottomSlack)) // S04 buttons end 634
        assertEquals(PdfSignerDimensions.PlacedSignatureSheetHeight, height(784, 640, PdfSignerDimensions.PlacedSignatureSheetBottomSlack)) // S04b buttons end 784
        assertEquals(PdfSignerDimensions.FreeTextSheetHeight, height(844, 640, PdfSignerDimensions.FreeTextSheetBottomSlack)) // S06 buttons end 844
        assertEquals(PdfSignerDimensions.PenSheetHeight, PdfSignerDimensions.ViewportHeight - 480.dp) // S03 sheet top 480
    }

    /** ACC4 R3: the S05 inter-group gaps are the master's non-uniform pair (22 / 14 dp). */
    @Test
    fun s05FieldGroupGaps_matchTheMaster() {
        // field→"Country" ≈ 24 dp ink gap (22 dp spacer + caption ascent),
        // "Germany"→"Delivery preference" ≈ 16 dp (14 dp spacer + ascent).
        assertEquals(22.dp, PdfSignerDimensions.FieldGroupGap)
        assertEquals(14.dp, PdfSignerDimensions.FieldGroupGapAfterDropdown)
    }

    /** ACC T13a F3/F4/F8: S02 chrome x/y positions measured from the master. */
    @Test
    fun s02Chrome_matchesTheMasterPositions() {
        val d = PdfSignerDimensions
        // Icon targets y 28–76 in the bar y 24–88 (<rect x='8' y='28'>): glyph centre y 52
        assertEquals(4.dp, d.TopBarIconTargetTop)
        assertEquals(28.dp, d.MasterStatusBar + d.TopBarIconTargetTop)
        // Page-jump group ends at the slider track end 324 (<rect x='260' width='64'>): field 196–252, Go 260–324
        assertEquals(324.dp, d.ViewportWidth - d.BottomBarPageJumpEndInset)
        assertEquals(324.dp, d.BottomBarPageJumpStart + d.ThicknessSliderWidth)
        assertEquals(196.dp, d.ViewportWidth - d.BottomBarPageJumpEndInset - d.PageJumpButtonWidth - d.PageJumpGap - d.PageJumpFieldWidth)
        // Pills x 36–140 / 152–256 / 268–372 (<rect x='36' width='104'>)
        assertEquals(104.dp, (d.ViewportWidth - d.BottomBarPillsInset - d.BottomBarPillsEndInset - d.BottomBarPillsGap * 2) / 3)
        assertEquals(40.dp, d.ViewportWidth - d.BottomBarPillsInset - d.BottomBarPillsGap * 2 - 104.dp * 3)
    }
}
