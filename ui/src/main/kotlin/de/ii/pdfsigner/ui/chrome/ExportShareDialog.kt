package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.fieldText
import de.ii.pdfsigner.ui.theme.hint
import de.ii.pdfsigner.ui.theme.sheetTitle
import de.ii.pdfsigner.ui.theme.body

/**
 * Export modes of F5 as drawn in S07 (radio rows with a one-line caption each).
 */
enum class ExportMode(val labelRes: Int, val captionRes: Int) {
    Flattened(R.string.ps_export_mode_flattened, R.string.ps_export_mode_flattened_caption),
    Prefilled(R.string.ps_export_mode_prefilled, R.string.ps_export_mode_prefilled_caption),
}

/**
 * Export / share dialog of S07 (x 36, y 240, 340×392, r 28, `surfaceContainerHigh`):
 * title, both export modes as radio rows, the file-name field with a trailing edit
 * icon, Cancel / Save / Share... (R-EXPORT OW-92: the master shows Cancel + Share...
 * — the wallclock-mandated save-to-SAF entry slots between them as a third pill of
 * the master's row idiom; the row keeps its master y-position and the filled
 * Share... primary) and the single save-and-share caption. Scrim included; anchored
 * 216 dp below the status band as in the master.
 *
 * Layout from S07: "Export" baseline 290, option 1 cy 330, option 2 cy 386,
 * field 430–478, buttons 494–542, caption 576.
 */
@Composable
fun ExportShareDialog(
    mode: ExportMode,
    onModeChange: (ExportMode) -> Unit,
    fileName: String,
    onFileNameChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    onDismissRequest: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.ps_dialog_export_title)
    PdfSignerDialog(modifier = modifier, onDismissRequest = onDismissRequest, paneTitle = title) {
        Column(Modifier.fillMaxWidth().padding(horizontal = PdfSignerDimensions.DialogContentInset)) {
            Spacer(Modifier.height(PdfSignerDimensions.DialogTopPadding))
            Text(title, style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
            Spacer(Modifier.height(18.dp))
            PdfSignerRadioRowSlot(PdfSignerRadioRowHeights.TwoLine) {
                ExportModeRow(ExportMode.Flattened, mode == ExportMode.Flattened, onModeChange, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(19.dp))
            PdfSignerRadioRowSlot(PdfSignerRadioRowHeights.TwoLine) {
                ExportModeRow(ExportMode.Prefilled, mode == ExportMode.Prefilled, onModeChange, Modifier.fillMaxWidth())
            }
            Spacer(Modifier.height(24.dp))
            FileNameField(fileName = fileName, onFileNameChange = onFileNameChange, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            Row {
                PdfSignerButton(
                    text = stringResource(R.string.ps_action_cancel),
                    onClick = onCancel,
                    modifier = Modifier.weight(1f),
                    style = PdfSignerButtonStyle.Outlined,
                )
                Spacer(Modifier.width(PdfSignerDimensions.DialogButtonGap))
                // OW-92 (R-EXPORT): the save-to-SAF entry — a peer pill of the master
                // row idiom between Cancel and Share...; the master's labels, y-row
                // and the filled Share... primary stay untouched.
                PdfSignerButton(
                    text = stringResource(R.string.ps_action_save),
                    onClick = onSave,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(PdfSignerDimensions.DialogButtonGap))
                PdfSignerButton(
                    text = stringResource(R.string.ps_action_share_ellipsis),
                    onClick = onShare,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        // One line, centred on the dialog (S07 <text x='206' y='576' text-anchor='middle'>). The 13 sp
        // string is ≈294 dp wide — wider than the 292 dp inset content column — so the caption gets
        // the whole 340 dp container width like the SVG text, which never wraps (ACC T13a F7).
        Text(
            text = stringResource(R.string.ps_dialog_export_caption),
            style = MaterialTheme.typography.caption,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 15 sp `onSurface` label over a 12 sp `onSurfaceVariant` caption (S07 `<text x='102' y='327|347'>`). */
@Composable
private fun ExportModeRow(
    mode: ExportMode,
    selected: Boolean,
    onModeChange: (ExportMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    PdfSignerRadioRow(
        label = stringResource(mode.labelRes),
        selected = selected,
        onClick = { onModeChange(mode) },
        modifier = modifier,
        labelStyle = MaterialTheme.typography.fieldText,
        caption = stringResource(mode.captionRes),
        captionStyle = MaterialTheme.typography.hint,
    )
}

/**
 * File-name field: 292×48, page fill, 1 dp `outlineVariant`, 14 sp `onSurfaceVariant`
 * text at x +16, trailing edit glyph (24 dp, `onSurfaceVariant`) centred in a 48 dp
 * target flush with the field's end edge (target x 304–352, glyph box 316–340 =
 * `<g transform='translate(316,438)'>`, i.e. 12 dp before the field edge — no extra
 * inset; ACC T13a F6). The master draws the glyph centred at y 450 in a field spanning
 * 430–478, i.e. 4 dp above the field centre — reproduced (ACC ruling: keep-as-master).
 */
@Composable
private fun FileNameField(
    fileName: String,
    onFileNameChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    PdfSignerTextField(
        value = fileName,
        onValueChange = onFileNameChange,
        modifier = modifier,
        height = PdfSignerDimensions.TextFieldHeight,
        textStyle = MaterialTheme.typography.body,
        textColor = colors.onSurfaceVariant,
        contentPadding = PaddingValues(start = 16.dp),
        contentDescription = stringResource(R.string.ps_export_file_name),
        trailing = {
            Box(Modifier.size(PdfSignerDimensions.TopBarIconTarget), contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = PdfSignerIcons.Edit,
                    contentDescription = stringResource(R.string.ps_action_edit),
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(PdfSignerDimensions.IconSize).offset(y = (-4).dp),
                )
            }
        },
    )
}
