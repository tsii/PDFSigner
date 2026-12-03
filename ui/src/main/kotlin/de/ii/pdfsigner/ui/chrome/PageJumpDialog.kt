package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.body
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.fieldText

/**
 * FR-16 page-jump dialog (UX_FR16 §4 P2): "Go to page…" — the masters' 56×48 outlined field
 * (15 sp centred, numeric keyboard) + the filled 64×48 "Go" pill, "of N" suffix, inside the app's
 * standard M3 dialog; same validation/clamping as the pager (1..N, [onJump] receives the
 * 1-based page). Opened from the overflow item and from the dock's page label (tap/long-press).
 */
@Composable
fun PageJumpDialog(
    pageCount: Int,
    onJump: (Int) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    currentPage: Int = 1,
) {
    var input by rememberSaveable { mutableStateOf(currentPage.toString()) }
    val parsed = input.trim().toIntOrNull()
    val valid = parsed != null && parsed >= 1 && parsed <= maxOf(pageCount, 1)
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        title = { Text(stringResource(R.string.ps_dialog_go_to_page_title)) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PdfSignerTextField(
                    value = input,
                    onValueChange = { raw -> input = raw.filter { it.isDigit() }.take(6) },
                    modifier = Modifier.width(FullWidthDimensions.JumpFieldWidth),
                    fill = Color.Transparent,
                    borderColor = MaterialTheme.colorScheme.outline,
                    textStyle = MaterialTheme.typography.fieldText,
                    contentPadding = PaddingValues(0.dp),
                    textAlign = TextAlign.Center,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    imeAction = ImeAction.Go,
                    contentDescription = stringResource(R.string.ps_dialog_go_to_page_title),
                )
                Spacer(Modifier.width(FullWidthDimensions.JumpFieldGap))
                Text(
                    text = stringResource(R.string.ps_pages_of, pageCount),
                    style = MaterialTheme.typography.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            PdfSignerButton(
                text = stringResource(R.string.ps_action_go),
                onClick = { if (valid) onJump(parsed!!) },
                modifier = Modifier.width(FullWidthDimensions.JumpButtonWidth),
                enabled = valid,
            )
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.ps_action_cancel)) }
        },
    )
}

/**
 * FR-16 transient zoom-% chip (UX_FR16 Z5/A3): display-only, never interactive, centred-top over
 * the page viewport — `surfaceContainerHighest` + `onSurface` (never bare text on document
 * pixels), the master's transient-pill form (120×40, rx 20, 13 sp, elevation 3). It announces
 * zoom changes politely to TalkBack (the pinch has no other announcement; A4 keeps the slider as
 * the accessible control). Show/hide is instant — fades are out of the FR-16 de-scope.
 */
@Composable
fun ZoomChip(percent: Int, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.ps_zoom_percent, percent)
    Surface(
        modifier = modifier.semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = label
        },
        shape = PdfSignerShape.pill,
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 3.dp,
    ) {
        Box(
            Modifier.size(FullWidthDimensions.ZoomChipWidth, FullWidthDimensions.ZoomChipHeight),
            contentAlignment = Alignment.Center,
        ) {
            Text(text = label, style = MaterialTheme.typography.caption, maxLines = 1)
        }
    }
}
