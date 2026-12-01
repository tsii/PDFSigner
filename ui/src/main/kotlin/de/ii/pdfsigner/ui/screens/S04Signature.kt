package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PdfSignerSheet
import de.ii.pdfsigner.ui.chrome.PdfSignerSheetButtonPair
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.chrome.SheetOverlay
import de.ii.pdfsigner.ui.chrome.SignaturePlacementFrame
import de.ii.pdfsigner.ui.placeholder.PlaceholderInkStroke
import de.ii.pdfsigner.ui.placeholder.SignatureCaptureBox
import de.ii.pdfsigner.ui.placeholder.PlaceholderStroke
import de.ii.pdfsigner.ui.placeholder.SampleData
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.hint
import de.ii.pdfsigner.ui.theme.sheetTitle
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.chrome.PdfSignerButton
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import de.ii.pdfsigner.ui.chrome.SideSheetOverlay
import de.ii.pdfsigner.ui.theme.LandscapeDimensions

/**
 * S04 — Signature capture sheet. Matching state: sheet open with one drawn stroke in
 * the dotted box, Clear / "Place on page"; top bar with back + overflow (NO share),
 * NO band, NO bottom bar; the page behind is plain and dimmed by the scrim.
 * Sheet top 300 (616 dp): handle 312, "Draw signature" 350, box 364–544, hint 570,
 * buttons 586–634, note 668.
 *
 * S04c variant (DR-4, accepted master `S04c_signature_recapture_{light,dark}.svg`):
 * with [reviewVariant], the SAME sheet geometry shows the STORED signature instead —
 * title "Your signature", the saved ink in the dotted box (via [savedInkContent]),
 * hint "Saved signature, shown as placed…", pills "Capture new" (outlined, Clear's
 * slot) / "Place on page" (filled), note "Capturing a new signature replaces the one
 * above." One tap on "Capture new" re-enters the classic capture; saving replaces.
 */
@Composable
fun SignatureCaptureScreen(
    onClear: () -> Unit = {},
    onPlaceOnPage: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.ContractPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    onDismissRequest: (() -> Unit)? = null,
    /** T13 wiring: the real capture surface inside the dotted box (default = sample stroke). */
    captureContent: @Composable BoxScope.() -> Unit = { PlaceholderInkStroke(PlaceholderStroke.Capture, Modifier.fillMaxSize()) },
    /** T13 wiring: "Place on page" is only actionable with captured ink. */
    placeEnabled: Boolean = true,
    /** T13 wiring: the real document surface behind the scrim (default = plain placeholder page). */
    pageContent: @Composable BoxScope.() -> Unit = {},
    /** S04c (DR-4): show the review variant — the SAVED signature instead of capture. */
    reviewVariant: Boolean = false,
    /** S04c (DR-4): the saved signature's ink drawn inside the dotted box. */
    savedInkContent: @Composable BoxScope.() -> Unit = {},
    /** S04c (DR-4): "Capture new" — re-enter the classic capture flow. */
    onCaptureNew: () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.ps_sheet_signature_title)
    DocumentScreenScaffold(
        fileName = fileName,
        chrome = PdfSignerTopBarChrome.BackOverflow,
        showBand = false,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onExportShare, // not reachable on S04: the chrome has no share action
        onMenuItem = { item ->
            when (item) {
                OverflowMenuItem.OpenPdf -> onOpenPdf()
                OverflowMenuItem.ExportShare -> onExportShare()
                OverflowMenuItem.About -> onAbout()
            }
        },
        modifier = modifier,
        pageContent = pageContent,
        overlay = {
            SheetOverlay(onDismissRequest = onDismissRequest) {
                PdfSignerSheet(
                    minHeight = PdfSignerDimensions.SignatureCaptureSheetHeight,
                    paneTitle = title,
                ) {
                    Column(Modifier.padding(horizontal = PdfSignerDimensions.ContentInset)) {
                        Spacer(Modifier.height(PdfSignerDimensions.SheetTitleGap))
                        Text(
                            if (reviewVariant) stringResource(R.string.ps_sheet_signature_review_title) else title,
                            style = MaterialTheme.typography.sheetTitle,
                            color = colors.onSurface,
                        )
                        Spacer(Modifier.height(9.dp))
                        SignatureCaptureBox(
                            Modifier.fillMaxWidth().height(180.dp),
                            content = if (reviewVariant) savedInkContent else captureContent,
                        )
                        Spacer(Modifier.height(15.dp))
                        Text(
                            if (reviewVariant) stringResource(R.string.ps_sheet_signature_review_hint)
                            else stringResource(R.string.ps_sheet_signature_hint),
                            style = MaterialTheme.typography.hint,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(13.dp))
                    }
                    PdfSignerSheetButtonPair(
                        secondaryText = stringResource(
                            if (reviewVariant) R.string.ps_action_capture_new else R.string.ps_action_clear,
                        ),
                        primaryText = stringResource(R.string.ps_action_place_on_page),
                        onSecondaryClick = if (reviewVariant) onCaptureNew else onClear,
                        onPrimaryClick = onPlaceOnPage,
                        primaryEnabled = placeEnabled,
                    )
                    Spacer(Modifier.height(24.dp))
                    Text(
                        text = stringResource(
                            if (reviewVariant) R.string.ps_sheet_signature_review_note
                            else R.string.ps_sheet_signature_note,
                        ),
                        style = MaterialTheme.typography.hint,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = PdfSignerDimensions.ContentInset),
                    )
                }
            }
        },
    )
}

/**
 * S04b — Placed-signature state. Matching state: dashed placement frame (x 90–290,
 * y 300–380) with four corner handles on the page, sheet with "Drag to move…",
 * Delete / Done; back + share + overflow, "Page 3 of 12" band, NO bottom bar and
 * NO scrim (the signature stays directly draggable). Sheet top 640 (276 dp).
 */
@Composable
fun SignaturePlacementScreen(
    onDelete: () -> Unit = {},
    onDone: () -> Unit = {},
    onBack: () -> Unit = {},
    onShare: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.ContractPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    onBandClick: (() -> Unit)? = null,
    /** T13 wiring: the real document surface (default = plain placeholder page). */
    pageContent: @Composable BoxScope.() -> Unit = {},
    /**
     * T13 wiring: the placed signature's frame + ink at its REAL page position — a
     * sized/positioned overlay drawn over the surface (S04b master: frame + handles on
     * the page). `null` keeps the accepted sample overlay (frame at page offset
     * (54, 160), 200×80).
     */
    placementOverlay: (@Composable BoxScope.() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.ps_sheet_placed_title)
    DocumentScreenScaffold(
        fileName = fileName,
        chrome = PdfSignerTopBarChrome.BackShareOverflow,
        showBand = true,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onShare,
        onMenuItem = { item ->
            when (item) {
                OverflowMenuItem.OpenPdf -> onOpenPdf()
                OverflowMenuItem.ExportShare -> onExportShare()
                OverflowMenuItem.About -> onAbout()
            }
        },
        modifier = modifier,
        onBandClick = onBandClick,
        landscapePageWidth = LandscapeDimensions.SheetPageWidth,
        pageContent = pageContent,
        pageOverlay = {
            val overlay = placementOverlay
            if (overlay == null) {
                // S04b frame x 90–290, y 300–380 → page offset (54, 160), 200×80.
                Box(Modifier.offset(54.dp, 160.dp).size(200.dp, 80.dp)) {
                    PlaceholderInkStroke(PlaceholderStroke.Placed, Modifier.fillMaxSize())
                    SignaturePlacementFrame(Modifier.fillMaxSize())
                }
            } else {
                overlay()
            }
        },
        overlay = {
            // DR-11 (S04b_landscape master): the placement sheet docks right (348,
            // 38%), NO scrim (the signature stays directly draggable); the document
            // keeps 520/916 = 57%.
            // ACC R4 Group B iter-2: the portrait body's fraction button pair renders
            // 120+12+120 inside the 348-dp sheet; the landscape branch uses the
            // master's fixed geometry (S04b_landscape: Delete/Done rects 142+8+142
            // at x 592/742, y 244-292 — content insets 24 start / 32 end).
            val sheetBodyPortrait: @Composable () -> Unit = {
                Column(Modifier.padding(horizontal = PdfSignerDimensions.ContentInset)) {
                    Spacer(Modifier.height(PdfSignerDimensions.SheetTitleGap))
                    Text(title, style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.ps_sheet_placed_hint), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
                    Spacer(Modifier.height(17.dp))
                }
                PdfSignerSheetButtonPair(
                    secondaryText = stringResource(R.string.ps_action_delete),
                    primaryText = stringResource(R.string.ps_action_done),
                    onSecondaryClick = onDelete,
                    onPrimaryClick = onDone,
                )
            }
            val sheetBodyLandscape: @Composable () -> Unit = {
                Column(Modifier.padding(start = 24.dp, end = 32.dp)) {
                    Spacer(Modifier.height(10.dp)) // title baseline 140 = sheet 88 + 52
                    Text(title, style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.ps_sheet_placed_hint), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
                    // ACC R4 iteration 4 (deputy exec-8f8aa9c0): iteration 3 measured the
                    // row at y 185-233 (master 244-292 = +59 dp) — the spacer is measured
                    // accordingly; Delete is the master's OUTLINED secondary.
                    Spacer(Modifier.height(83.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PdfSignerButton(text = stringResource(R.string.ps_action_delete), onClick = onDelete, modifier = Modifier.width(142.dp), style = de.ii.pdfsigner.ui.chrome.PdfSignerButtonStyle.Outlined)
                        PdfSignerButton(text = stringResource(R.string.ps_action_done), onClick = onDone, modifier = Modifier.width(142.dp))
                    }
                }
            }
            if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
                SideSheetOverlay(scrim = false) { sheetBodyLandscape() }
            } else {
                SheetOverlay(scrim = false) {
                    PdfSignerSheet(
                        minHeight = PdfSignerDimensions.PlacedSignatureSheetHeight,
                        paneTitle = title,
                    ) { sheetBodyPortrait() }
                }
            }
        },
    )
}
