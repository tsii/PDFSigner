package de.ii.pdfsigner.ui.chrome

import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import de.ii.pdfsigner.ui.R

/**
 * Overflow menu content, strictly "Open PDF · Export / Share… · About" in this
 * order (DESIGN_COMPARISON_BRIEF §Insets and exemptions). The masters specify
 * the menu but do not draw it open; the visible share icon on S02/S04b/S06 is
 * the primary export entry point (F5).
 *
 * FR-16 (UX_FR16 §4 P2): [GoToPage] joins the S02 menu — the page-jump input left the
 * default surface, so the overflow dialog is its non-gesture home (A4). Screens that do
 * not pass it keep the classic three ([OverflowMenuItem.Default]).
 */
enum class OverflowMenuItem(val labelRes: Int) {
    OpenPdf(R.string.ps_action_open_pdf),
    ExportShare(R.string.ps_menu_export_share),
    GoToPage(R.string.ps_menu_go_to_page),
    About(R.string.ps_menu_about);

    companion object {
        /** The pre-FR-16 menu (every screen but S02). */
        val Default: List<OverflowMenuItem> = listOf(OpenPdf, ExportShare, About)

        /** The S02 menu: the classic three plus "Go to page…" before About. */
        val Document: List<OverflowMenuItem> = listOf(OpenPdf, ExportShare, GoToPage, About)
    }
}

/**
 * Menu anchored to the overflow target: [items] in order (default: the classic three
 * [OverflowMenuItem.Default]; S02 passes [OverflowMenuItem.Document]).
 */
@Composable
fun PdfSignerOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onItemClick: (OverflowMenuItem) -> Unit,
    modifier: Modifier = Modifier,
    items: List<OverflowMenuItem> = OverflowMenuItem.Default,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier) {
        items.forEach { item ->
            DropdownMenuItem(
                text = { Text(stringResource(item.labelRes)) },
                onClick = { onItemClick(item) },
            )
        }
    }
}
