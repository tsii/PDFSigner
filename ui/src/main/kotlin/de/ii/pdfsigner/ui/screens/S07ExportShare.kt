package de.ii.pdfsigner.ui.screens

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.ii.pdfsigner.ui.chrome.ExportMode
import de.ii.pdfsigner.ui.chrome.ExportShareDialog
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.placeholder.SampleData

/**
 * S07 — Export / share dialog. Matching state: document open (page 3) with the
 * dialog: top bar with back + overflow (NO share action), the "Page 3 of 12" subtitle dimmed
 * under the full-viewport scrim, NO bottom bar (plain surface below the dialog);
 * "Flattened final PDF" selected, file name `contract-signed.pdf` with the trailing
 * edit icon, Cancel / Save / Share... (OW-92: the save-to-SAF entry slots into the
 * master's action row), single save-and-share caption.
 */
@Composable
fun ExportShareScreen(
    onCancel: () -> Unit = {},
    onSave: () -> Unit = {},
    onShare: () -> Unit = {},
    onBack: () -> Unit = {},
    onOpenPdf: () -> Unit = {},
    onExportShare: () -> Unit = {},
    onAbout: () -> Unit = {},
    onModeChange: (ExportMode) -> Unit = {},
    onExportFileNameChange: (String) -> Unit = {},
    modifier: Modifier = Modifier,
    fileName: String = SampleData.ContractPdf,
    page: Int = SampleData.SamplePage,
    pageCount: Int = SampleData.SamplePageCount,
    mode: ExportMode = ExportMode.Flattened,
    exportFileName: String = SampleData.SignedPdf,
    onDismissRequest: (() -> Unit)? = onCancel,
    /** T13 wiring: the real document surface behind the scrim (default = sample page). */
    pageContent: @Composable androidx.compose.foundation.layout.BoxScope.() -> Unit = {},
) {
    DocumentScreenScaffold(
        fileName = fileName,
        chrome = PdfSignerTopBarChrome.BackOverflow,
        page = page,
        pageCount = pageCount,
        onBack = onBack,
        onShare = onExportShare, // not reachable on S07: the chrome has no share action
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
        pageContent = pageContent,
        overlay = {
            ExportShareDialog(
                mode = mode,
                onModeChange = onModeChange,
                fileName = exportFileName,
                onFileNameChange = onExportFileNameChange,
                onCancel = onCancel,
                onSave = onSave,
                onShare = onShare,
                onDismissRequest = onDismissRequest,
            )
        },
    )
}
