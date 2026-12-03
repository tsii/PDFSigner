package de.ii.pdfsigner.ui.screens

import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-16 scaffold witness (lane L2, reports/FR16_IMPL.md): source pins over the PRODUCTION
 * portrait/landscape branches of [DocumentScreenScaffold] and the S02 screen — the full-bleed
 * window, the shared window across modes (G3/G4), the inert hidden chrome (C2/C3), the 48 dp
 * touch floor wiring (A1) and the untouched landscape branch (G8). The ui tier has no Compose
 * runtime: geometry numbers are pinned by FullWidthGeometryWitnessTest, behaviour by the app
 * tier (Fr16ZoomBandWitnessTest).
 */
class Fr16ScaffoldWitnessTest {

    private fun source(rel: String): String {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "ui").isDirectory) return File(dir, rel).readText()
            dir = dir.parentFile
        }
        error("repo root not found")
    }

    private fun block(src: String, start: String, end: String): String {
        val s = src.indexOf(start)
        assertTrue("'$start' not found", s >= 0)
        val e = src.indexOf(end, s)
        assertTrue("'$end' not found after '$start'", e > s)
        return src.substring(s, e)
    }

    @Test
    fun `portrait - the merged bar, the breathing gap, the full-bleed weight window and the 176 dp dock slot`() {
        val scaffold = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/DocumentScreenScaffold.kt")
        val portrait = block(scaffold, "if (!landscape) {", "} else {\n                // Landscape (DR-11)")
        assertTrue(portrait.contains("PdfSignerSlimTopBar("))
        assertFalse("the 36 dp band is gone — the page position lives in the bar subtitle", portrait.contains("PageIndicatorBand"))
        assertTrue(portrait.contains("subtitle = subtitle"))
        assertTrue(portrait.contains("Spacer(Modifier.height(FullWidthDimensions.PageTopGap))"))
        val window = block(portrait, "// y 88–716 on the master frame", "pageOverlay()")
        assertTrue("the page window takes every pixel between bar and dock (628 dp on the master frame)", window.contains(".fillMaxWidth()") && window.contains(".weight(1f)"))
        assertTrue("the page window is clipped (FR-7 ghost slot / DR-10)", window.contains(".clipToBounds()"))
        assertTrue("no horizontal inset on the page window", !portrait.contains("PageHorizontalInset"))
        assertTrue("the LIVE surface owns the whole window; the master's page card frames previews only", window.contains("if (livePageContent) {") && window.contains("pageContent()") && window.contains("FullWidthPlaceholderPage(content = pageContent)"))
        // LocalDocumentPageWindow is reported from the full-bleed page window itself (G4 ghost slot).
        assertTrue(window.contains("pageWindow.value = coords.boundsInRoot()"))
        assertTrue(portrait.contains(".height(FullWidthDimensions.DockHeight)"))
        assertTrue("the portrait column no longer pads the status bar — the bar draws behind it (Q4)", !portrait.contains("Column(Modifier.fillMaxSize().statusBarsPadding())"))
        assertTrue(portrait.contains("Column(Modifier.fillMaxSize().navigationBarsPadding())"))
        // S02: a live pageContent (the app's AndroidView) → livePageContent; previews → the card.
        val s02 = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/S02DocumentSurface.kt")
        assertTrue(s02.contains("livePageContent = pageContent != null"))
        assertTrue(s02.contains("pageContent: (@Composable BoxScope.() -> Unit)? = null"))
        // The fake peep art must never sit over a live surface: it lives in the placeholder only.
        val placeholder = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/placeholder/PlaceholderPage.kt")
        assertTrue(block(placeholder, "fun FullWidthPlaceholderPage(", "/** S05 page content").contains("FullWidthDimensions.PeekTop"))
        assertTrue("no peep art in the scaffold", !source("ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/DocumentScreenScaffold.kt").contains("PeekTop"))
    }

    @Test
    fun `every portrait document screen shares the one window - the sheet screens pass no dock and no band`() {
        val s02 = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/S02DocumentSurface.kt")
        assertTrue(s02.contains("menuItems = OverflowMenuItem.Document"))
        assertTrue(s02.contains("onGoToPage = { showJumpDialog = true }"))
        assertTrue(s02.contains("OverflowMenuItem.GoToPage -> showJumpDialog = true"))
        assertTrue(s02.contains("PageJumpDialog("))
        assertTrue(s02.contains("chromeHidden = chromeHidden"))
        assertTrue(s02.contains("zoomPercent = zoomPercent"))
        for (screen in listOf("S03PenSheet.kt", "S04Signature.kt", "S06FreeText.kt", "S07ExportShare.kt")) {
            val s = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/$screen")
            assertFalse("$screen: no band", s.contains("showBand"))
            assertFalse("$screen: no dock", s.contains("bottomBar ="))
            assertTrue("$screen: the classic overflow menu (no Go to page…)", !s.contains("OverflowMenuItem.Document"))
        }
    }

    @Test
    fun `C2 C3 - the hidden chrome is inert and the page window never grows - no tap toggles the chrome`() {
        val scaffold = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/DocumentScreenScaffold.kt")
        val alpha = block(scaffold, "private fun Modifier.chromeAlpha(", "private fun ZoomChipHost(")
        assertTrue(alpha.contains(".clearAndSetSemantics { }"))
        assertTrue(alpha.contains("awaitPointerEvent(PointerEventPass.Initial)"))
        assertTrue(alpha.contains("graphicsLayer { this.alpha = alpha }"))
        val fade = block(scaffold, "private fun rememberChromeAlpha(", "/** The system's animator-disabled")
        assertTrue("A5 reduced motion: snap instead of fade", fade.contains("alpha.snapTo(0f)") && fade.contains("alpha.snapTo(1f)"))
        assertTrue("C3: 200 ms after settle", fade.contains("delay(FullWidthDimensions.ChromeReturnDelayMs)"))
        assertTrue(fade.contains("tween(FullWidthDimensions.ChromeFadeMs)"))
        assertFalse("no clickable anywhere in the chrome-visibility modifier", alpha.contains("clickable"))
        // The dock slot keeps its height while the bar fades: no size change (variant B stays out).
        assertTrue(scaffold.contains("Box(Modifier.fillMaxWidth().height(FullWidthDimensions.DockHeight).chromeAlpha(chromeAlpha))"))
    }

    @Test
    fun `Z5 - the zoom chip is display-only, transient and never composed as a control`() {
        val chip = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/PageJumpDialog.kt")
        val zoomChip = block(chip, "fun ZoomChip(", "\n}\n")
        assertTrue(zoomChip.contains("color = MaterialTheme.colorScheme.surfaceContainerHighest"))
        assertTrue(zoomChip.contains("contentColor = MaterialTheme.colorScheme.onSurface"))
        assertFalse(zoomChip.contains("clickable"))
        assertFalse(zoomChip.contains("pointerInput"))
        assertEquals(120f, FullWidthDimensions.ZoomChipWidth.value, 0.01f)
        assertEquals(40f, FullWidthDimensions.ZoomChipHeight.value, 0.01f)
    }

    @Test
    fun `A1 - the dock slider fills its 48 dp row and every row is 48 dp tall`() {
        val bar = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/BottomBar.kt")
        assertTrue(bar.contains(".weight(1f)\n                .fillMaxHeight()"))
        assertEquals(3, Regex("\\.height\\(FullWidthDimensions\\.DockRowHeight\\)").findAll(bar).count())
        val slider = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/Slider.kt")
        assertTrue(slider.contains(".heightIn(min = thumbRadius * 2)"))
        // The displayed value is bound to the slider's range (label + chip show the true percent).
        assertTrue(bar.contains("value = zoomPercent.toFloat().coerceIn(ZoomPercentRange)"))
        assertTrue(bar.contains("stringResource(R.string.ps_zoom_percent, zoomPercent)"))
    }

    @Test
    fun `G8 - the landscape branch keeps the accepted 64 dp bar, the 340-style window and the rail caps`() {
        val scaffold = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/screens/DocumentScreenScaffold.kt")
        val landscape = block(scaffold, "} else {\n                // Landscape (DR-11)", "overlay()\n            }\n        }\n    }\n}")
        assertTrue(landscape.contains("PdfSignerTopBar("))
        assertTrue(landscape.contains("Column(Modifier.fillMaxWidth().statusBarsPadding())"))
        assertTrue(landscape.contains("width = landscapePageWidth"))
        assertTrue(landscape.contains("height = LandscapeDimensions.PageWindowHeight"))
        assertTrue(landscape.contains(".offset(y = LandscapeDimensions.RailY - PdfSignerDimensions.MasterStatusBar)"))
        assertFalse(landscape.contains("FullWidthPlaceholderPage"))
        assertFalse(landscape.contains("PdfSignerSlimTopBar"))
    }

    @Test
    fun `A2 - the bar merges title and page position into one TalkBack node and the dock label is the polite page announcement`() {
        val topBar = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/TopBar.kt")
        val slim = block(topBar, "fun PdfSignerSlimTopBar(", "\n}\n")
        assertTrue(slim.contains(".semantics(mergeDescendants = true) {}"))
        assertEquals("exactly one merged node in the slim bar", 1, Regex("mergeDescendants = true").findAll(slim).count())
        val bar = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/BottomBar.kt")
        val label = block(bar, "fun PageLabelRow(", "/**\n * Row 3")
        assertTrue(label.contains("liveRegion = LiveRegionMode.Polite"))
        assertTrue(label.contains("onLongClick = onGoToPage"))
        assertTrue(label.contains("onClick = onGoToPage"))
        assertTrue(label.contains("role = Role.Button"))
    }
}
