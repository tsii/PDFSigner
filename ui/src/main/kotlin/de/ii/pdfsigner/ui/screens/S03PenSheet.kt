package de.ii.pdfsigner.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PenColour
import de.ii.pdfsigner.ui.chrome.PenSheet
import de.ii.pdfsigner.ui.chrome.PenSheetDefaults
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.chrome.SheetOverlay
import de.ii.pdfsigner.ui.placeholder.SampleData

/**
 * S03 — Pen sheet. Matching state: document open (page 3) with the pen sheet:
 * top bar with back + overflow (NO share action), NO indicator band, NO bottom
 * bar; black swatch selected, thickness 3.0 pt, velocity preview, Cancel/Done;
 * full-viewport scrim dims the page behind.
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
        overlay = {
            SheetOverlay(onDismissRequest = onDismissRequest) {
                PenSheet(
                    selectedColour = selectedColour,
                    onColourSelect = onColourSelect,
                    thicknessPt = thicknessPt,
                    onThicknessChange = onThicknessChange,
                    onCancel = onCancel,
                    onDone = onDone,
                    thicknessRange = thicknessRange,
                )
            }
        },
    )
}
