package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PenColour
import de.ii.pdfsigner.ui.chrome.ColourSwatchRow
import de.ii.pdfsigner.ui.chrome.PdfSignerButton
import de.ii.pdfsigner.ui.chrome.PdfSignerSlider
import de.ii.pdfsigner.ui.chrome.PenSheet
import de.ii.pdfsigner.ui.chrome.VelocityPreview
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import androidx.compose.ui.Alignment
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.hint
import de.ii.pdfsigner.ui.theme.sheetTitle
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
        landscapePageIndicator = false,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onExportShare, // not reachable on S03: the chrome has no share action
        onMenuItem = { item ->
            when (item) {
                OverflowMenuItem.OpenPdf -> onOpenPdf()
                OverflowMenuItem.ExportShare -> onExportShare()
                // FR-16: "Go to page…" is offered on S02 only (this screen keeps the classic menu).
                OverflowMenuItem.GoToPage -> Unit
                OverflowMenuItem.About -> onAbout()
            }
        },
        modifier = modifier,
        landscapePageWidth = LandscapeDimensions.SheetPageWidth,
        pageContent = pageContent,
        overlay = {
            // DR-11 (S03_landscape master): the pen sheet docks right (348 wide,
            // 38%) over the full-viewport scrim; the document keeps 520/916 = 57%.
            // ACC R4 Group B iter-2: the portrait PenSheet carries its own 436-dp
            // container rhythm — inside the 300-dp side sheet its content overflowed
            // below the sheet (buttons/value/preview painted into the gesture inset).
            // The landscape variant hosts the CONTENT in the master's compact rhythm
            // (S03_landscape: title baseline 134, Colour 160, Thickness 230, track
            // 240-248 x 592-772 (180 dp), preview 606-870 y 250-289, hint 308,
            // buttons 316-364 (142+8+142)).
            if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                SideSheetOverlay(onDismissRequest = onDismissRequest) {
                    PenSheetSideContent(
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

/**
 * S03 landscape side-sheet content (ACC R4 Group B, iteration 3): the master's
 * compact rhythm inside the 300-dp side sheet — every slot cites its
 * `S03_landscape_{light,dark}.svg` element; the atoms (swatches, slider, velocity
 * preview) are the portrait components; the button pair is the master's fixed
 * 142+8+142 (PdfSignerSheetButtonPair's fraction layout does not fit the 348-dp
 * sheet and carries its own inset).
 */
@Composable
private fun PenSheetSideContent(
    selectedColour: PenColour,
    onColourSelect: (PenColour) -> Unit,
    thicknessPt: Float,
    onThicknessChange: (Float) -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    thicknessRange: ClosedFloatingPointRange<Float>,
    velocityInkPolygon: List<Float>?,
) {
    val colors = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(horizontal = PdfSignerDimensions.ContentInset)) {
        // ACC R4 Group B iteration-4 (deputy-authorized exec-8f8aa9c0): the rhythm is
        // MASTER-SLOT-EXACT (S03_landscape: title baseline 134, Colour 160, swatches
        // 76-126, Thickness 230, track 240-248, preview 250-289 (39 dp), hint 308,
        // buttons 316-364 — iteration 3 drifted +44 dp and clipped the buttons at the
        // sheet bottom 388; the velocity preview renders in its master 39 dp slot via
        // a vertical scale of the portrait component's 54 dp canvas).
        Spacer(Modifier.height(11.dp)) // title top 27 inside the sheet
        Text(stringResource(R.string.ps_sheet_pen_title), style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
        Spacer(Modifier.height(5.dp)) // Colour top 58
        Text(stringResource(R.string.ps_sheet_pen_colour), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(2.dp)) // swatches top 76
        ColourSwatchRow(selected = selectedColour, onSelect = onColourSelect)
        Spacer(Modifier.height(2.dp)) // Thickness top 128
        Text(stringResource(R.string.ps_sheet_pen_thickness), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(6.dp)) // track top 152 (240-248)
        // Track 592-772 = 180 dp wide with the "3.0 pt" value right of it (x 786).
        Row(verticalAlignment = Alignment.CenterVertically) {
            PdfSignerSlider(
                value = thicknessPt,
                onValueChange = onThicknessChange,
                valueRange = thicknessRange,
                modifier = Modifier.width(180.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.ps_thickness_pt, thicknessPt), style = MaterialTheme.typography.caption, color = colors.onSurface)
        }
        Spacer(Modifier.height(2.dp)) // preview top 162 (250-289 = 39 dp)
        Box(Modifier.padding(start = 14.dp).width(289.dp)) {
            VelocityPreview(polygon = velocityInkPolygon, heightDp = 39.dp)
        }
        Spacer(Modifier.height(10.dp)) // hint top 211 (baseline 308-88=220)
        Text(stringResource(R.string.ps_sheet_pen_velocity_hint), style = MaterialTheme.typography.hint, color = colors.onSurfaceVariant)
        Spacer(Modifier.height(2.dp)) // buttons top 228 (316-364)
        // Buttons 592..884 = 142+8+142; Cancel OUTLINED (the master's secondary).
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PdfSignerButton(text = stringResource(R.string.ps_action_cancel), onClick = onCancel, modifier = Modifier.width(142.dp), style = de.ii.pdfsigner.ui.chrome.PdfSignerButtonStyle.Outlined)
            PdfSignerButton(text = stringResource(R.string.ps_action_done), onClick = onDone, modifier = Modifier.width(142.dp))
        }
    }
}
