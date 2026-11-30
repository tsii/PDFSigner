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
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.placeholder.SampleData
import de.ii.pdfsigner.ui.placeholder.SampleDocumentPageContent

/**
 * S02 — Document surface with top/bottom bars. Matching state: `contract.pdf`
 * (12 pages) at page 3, back + share + overflow, "Page 3 of 12" band, the S02
 * bottom bar (pager with the thumb at 3/12, page-jump row with field "3" + Go,
 * Pen/Text/Sign pills with Pen selected), no scrim.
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
    pageContent: @Composable BoxScope.() -> Unit = { SampleDocumentPageContent() },
) {
    var jumpInput by rememberSaveable(page) { mutableStateOf(page.toString()) }
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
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
        onBandClick = null, // the S02 bar carries the page-jump affordance
        bottomBar = {
            if (landscape) {
                DocumentSideRail(
                    page = page,
                    pageCount = pageCount,
                    jumpInput = jumpInput,
                    onJumpInputChange = { jumpInput = it },
                    onJump = {
                        jumpInput.toIntOrNull()?.let { target -> onPageChange(target.coerceIn(1, pageCount)) }
                    },
                    selectedTool = selectedTool,
                    onToolSelect = onToolSelect,
                    onPageChange = onPageChange,
                )
            } else {
                DocumentBottomBar(
                    page = page,
                    pageCount = pageCount,
                    jumpInput = jumpInput,
                    onJumpInputChange = { jumpInput = it },
                    onJump = {
                        jumpInput.toIntOrNull()?.let { target -> onPageChange(target.coerceIn(1, pageCount)) }
                    },
                    selectedTool = selectedTool,
                    onToolSelect = onToolSelect,
                    onPageChange = onPageChange,
                )
            }
        },
        pageContent = pageContent,
    )
}
