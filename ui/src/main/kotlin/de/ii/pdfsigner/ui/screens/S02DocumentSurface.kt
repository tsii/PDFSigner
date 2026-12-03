package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import de.ii.pdfsigner.ui.chrome.DocumentSideRail
import de.ii.pdfsigner.ui.chrome.DocumentBottomBar
import de.ii.pdfsigner.ui.chrome.DocumentTool
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PageJumpDialog
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.placeholder.SampleData
import de.ii.pdfsigner.ui.placeholder.SampleDocumentPageContent

/**
 * S02 — Document surface (FR-16, reports/DESIGN_FR16.md; frozen masters
 * `S02_fullwidth_{light,dark}.svg`). Matching state: `contract.pdf` (12 pages) at page 3,
 * the merged 56 dp bar (back + filename 16 sp + "Page 3 of 12" 12 sp + share + overflow,
 * 40 % status scrim), the full-bleed 412×582 page with the 46 dp next-page peep, and the
 * 176 dp dock (zoom row with the slider at the given zoom, the "Go to page: 3 of 12" label
 * row, Pen/Text/Sign with Pen selected), no scrim.
 *
 * FR-16 wiring: [zoomPercent] (100 = fit-width, UX_FR16 Z2) drives the slider and the
 * transient zoom chip; [chromeHidden] is the transient two-pointer hide (C2); "Go to page…"
 * (overflow) and the label row (tap / long-press) open [PageJumpDialog] — the jump INPUT is
 * no longer on the default surface (P2).
 */
@Composable
fun DocumentSurfaceScreen(
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    onBack: () -> Unit = {},
    onShare: () -> Unit = {},
    onPageChange: (Int) -> Unit = {},
    onToolSelect: (DocumentTool) -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.ContractPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    selectedTool: DocumentTool? = DocumentTool.Pen,
    zoomPercent: Int = 100,
    onZoomPercentChange: (Int) -> Unit = {},
    chromeHidden: Boolean = false,
    /**
     * The LIVE document surface (the app's AndroidView) — `null` in design previews, where the
     * master's page card frames [SampleDocumentPageContent] instead. A live surface fills the
     * whole 628 dp page window (it renders outline, shadow and next-page peep itself).
     */
    pageContent: (@Composable BoxScope.() -> Unit)? = null,
) {
    var jumpInput by rememberSaveable(page) { mutableStateOf(page.toString()) }
    var showJumpDialog by rememberSaveable { mutableStateOf(false) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val jump: (Int) -> Unit = { target -> onPageChange(target.coerceIn(1, maxOf(pageCount, 1))) }
    DocumentScreenScaffold(
        fileName = fileName,
        chrome = PdfSignerTopBarChrome.BackShareOverflow,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onShare,
        menuItems = OverflowMenuItem.Document,
        onMenuItem = { item ->
            when (item) {
                OverflowMenuItem.OpenPdf -> onOpenPdf()
                OverflowMenuItem.ExportShare -> onExportShare()
                OverflowMenuItem.GoToPage -> showJumpDialog = true
                OverflowMenuItem.About -> onAbout()
            }
        },
        modifier = modifier,
        bottomBar = {
            if (landscape) {
                // G8: the landscape rail keeps its accepted geometry (page slider + jump row).
                DocumentSideRail(
                    page = page,
                    pageCount = pageCount,
                    jumpInput = jumpInput,
                    onJumpInputChange = { jumpInput = it },
                    onJump = { jumpInput.toIntOrNull()?.let { target -> jump(target) } },
                    selectedTool = selectedTool,
                    onToolSelect = onToolSelect,
                    onPageChange = onPageChange,
                )
            } else {
                DocumentBottomBar(
                    page = page,
                    pageCount = pageCount,
                    zoomPercent = zoomPercent,
                    onZoomPercentChange = onZoomPercentChange,
                    selectedTool = selectedTool,
                    onToolSelect = onToolSelect,
                    onPageChange = onPageChange,
                    onGoToPage = { showJumpDialog = true },
                )
            }
        },
        chromeHidden = chromeHidden,
        zoomPercent = zoomPercent,
        livePageContent = pageContent != null,
        pageContent = pageContent ?: { SampleDocumentPageContent() },
    )
    if (showJumpDialog) {
        PageJumpDialog(
            pageCount = pageCount,
            currentPage = page,
            onJump = { target -> jump(target); showJumpDialog = false },
            onDismiss = { showJumpDialog = false },
        )
    }
}
