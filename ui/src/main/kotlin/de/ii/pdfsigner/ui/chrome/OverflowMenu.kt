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
 */
enum class OverflowMenuItem(val labelRes: Int) {
    OpenPdf(R.string.ps_action_open_pdf),
    ExportShare(R.string.ps_menu_export_share),
    About(R.string.ps_menu_about),
}

/** Menu anchored to the overflow target; exactly the three [OverflowMenuItem]s. */
@Composable
fun PdfSignerOverflowMenu(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onItemClick: (OverflowMenuItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismissRequest, modifier = modifier) {
        OverflowMenuItem.entries.forEach { item ->
            DropdownMenuItem(
                text = { Text(stringResource(item.labelRes)) },
                onClick = { onItemClick(item) },
            )
        }
    }
}
