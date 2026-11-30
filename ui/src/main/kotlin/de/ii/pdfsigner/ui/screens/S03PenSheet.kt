package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PenColour
import de.ii.pdfsigner.ui.chrome.PenSheet
import de.ii.pdfsigner.ui.chrome.PenSheetDefaults
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.chrome.SheetOverlay
import de.ii.pdfsigner.ui.placeholder.SampleData
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import de.ii.pdfsigner.ui.chrome.SideSheetOverlay
import de.ii.pdfsigner.ui.theme.LandscapeDimensions

/**
 * S03 — Pen sheet. Matching state: document open (page 3) with the pen sheet:
 * top bar with back + overflow (NO share action), NO indicator band, NO bottom
 * bar; black swatch selected, thickness 3.0 pt, velocity preview, Cancel/Done;
 * full-viewport scrim dims the page behind.
 *
 * T13 wiring: [pageContent] hosts the real document surface behind the scrim
 * (default = the sample page, matching-state renders unchanged).
 */
@Composable
fun PenSheetScreen(
    onCancel: () -> Unit = {},
    onDone: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    onColourSelect: (PenColour) -> Unit = {},
    onThicknessChange: (Float) -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.ContractPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    selectedColour: PenColour = PenColour.Black,
    thicknessPt: Float = SampleData.SampleThicknessPt,
    thicknessRange: ClosedFloatingPointRange<Float> = PenSheetDefaults.ThicknessRange,
    onDismissRequest: (() -> Unit)? = onCancel,
    pageContent: @Composable BoxScope.() -> Unit = {},
    velocityInkPolygon: List<Float>? = null,
) {
    DocumentScreenScaffold(
        fileName = fileName,
        chrome = PdfSignerTopBarChrome.BackOverflow,
        showBand = false,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onExportShare, // not reachable on S03: the chrome has no share action
        onMenuItem = { item ->
            when (item) {
                OverflowMenuItem.OpenPdf -> onOpenPdf()
                OverflowMenuItem.ExportShare -> onExportShare()
                OverflowMenuItem.About -> onAbout()
            }
        },
        modifier = modifier,
        landscapePageWidth = LandscapeDimensions.SheetPageWidth,
        pageContent = pageContent,
        overlay = {
            // DR-11 (S03_landscape master): the pen sheet docks right (348 wide,
            // 38%) over the full-viewport scrim; the document keeps 520/916 = 57%.
            if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                SideSheetOverlay(onDismissRequest = onDismissRequest) {
                    PenSheet(
                        selectedColour = selectedColour,
                        onColourSelect = onColourSelect,
                        thicknessPt = thicknessPt,
                        onThicknessChange = onThicknessChange,
                        onCancel = onCancel,
                        onDone = onDone,
                        thicknessRange = thicknessRange,
                        velocityInkPolygon = velocityInkPolygon,
                    )
                }
            } else {
                SheetOverlay(onDismissRequest = onDismissRequest) {
                    PenSheet(
                        selectedColour = selectedColour,
                        onColourSelect = onColourSelect,
                        thicknessPt = thicknessPt,
                        onThicknessChange = onThicknessChange,
                        onCancel = onCancel,
                        onDone = onDone,
                        thicknessRange = thicknessRange,
                        velocityInkPolygon = velocityInkPolygon,
                    )
                }
            }
        },
    )
}
