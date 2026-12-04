package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.body
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.fieldText
import de.ii.pdfsigner.ui.theme.pillSelected

/** Segmented tools of the S02 dock: Pen / Text / Sign (Pen selected in the master). */
enum class DocumentTool(val labelRes: Int) {
    Pen(R.string.ps_tool_pen),
    Text(R.string.ps_tool_text),
    Sign(R.string.ps_tool_sign),
}

/**
 * Control range of the dock slider in percent of fit-width (master labels "100 %" … "400 %") —
 * the same band the surface enforces for every user zoom (UX_FR16 Z2: floor fit-width, ceiling
 * 400 %, `SurfaceTransform.clampToZoomBand`). The value is still coerced into the range so the
 * slider can never crash on an out-of-band readout.
 */
val ZoomPercentRange: ClosedFloatingPointRange<Float> = 100f..400f

/**
 * FR-16 bottom dock (DESIGN_FR16 §4.3; frozen masters S02_fullwidth): y 716–892 (176 dp,
 * `surfaceContainerLow` over a 1 dp `outlineVariant` divider) — three 48 dp rows 8 dp apart:
 * the zoom row (prev / next page chevrons, the zoom slider x 120–316, the zoom label x 324),
 * the "Go to page: N of M" label row and the Pen / Text / Sign pills (x 16–396, 8 dp gaps).
 * The annotation tools stay one tap away (no control moved into menus); the page-jump INPUT
 * left the default surface (UX_FR16 P2, wallclock de-scope exec-f64f93d2): the label row
 * opens the jump dialog on tap and long-press, the overflow offers "Go to page…".
 * The dock ends 24 dp above the viewport bottom (gesture inset) — the scaffold pads it.
 */
@Composable
fun DocumentBottomBar(
    page: Int,
    pageCount: Int,
    zoomPercent: Int,
    onZoomPercentChange: (Int) -> Unit,
    selectedTool: DocumentTool?,
    onToolSelect: (DocumentTool) -> Unit,
    onPageChange: (Int) -> Unit,
    onGoToPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    // ACC FR-16 iter-2 F6 (deputy ruling exec-ceb198e9): the dock's icon buttons (the zoom row's
    // pager arrows) must inherit the theme's onSurface — the top bar and the rail wrap their own
    // LocalContentColor; the dock must too (untinted icons rendered #000000 on the #1D1B20 dark
    // dock, contrast 1.23:1 — the master inks them #E6E0E9 / #1D1B20).
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
    Column(
        modifier
            .fillMaxWidth()
            .height(FullWidthDimensions.DockHeight)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        // 1 dp divider at y 716 (master <rect x='0' y='716' width='412' height='1'>).
        Box(
            Modifier
                .fillMaxWidth()
                .height(FullWidthDimensions.DockDividerHeight)
                .background(MaterialTheme.colorScheme.outlineVariant),
        )
        Spacer(Modifier.height(FullWidthDimensions.DockRowTop - FullWidthDimensions.DockDividerHeight))
        ZoomRow(page = page, pageCount = pageCount, zoomPercent = zoomPercent, onZoomPercentChange = onZoomPercentChange, onPageChange = onPageChange)
        Spacer(Modifier.height(FullWidthDimensions.DockRowGap))
        PageLabelRow(page = page, pageCount = pageCount, onGoToPage = onGoToPage)
        Spacer(Modifier.height(FullWidthDimensions.DockRowGap))
        ToolPills(selected = selectedTool, onSelect = onToolSelect)
    }
    }
}

/**
 * Row 1 — zoom: prev target x 8, next x 64 (48 dp each, 8 dp apart) with the 24 dp chevrons
 * CENTRED in their targets — the frozen master's `<g transform='translate(20,736)'>` /
 * `(76,736)` put the triangles at x 27–35 / 85–93, y 742–754, centres (31, 748) / (89, 748) on
 * the slider axis (ACC FR-16 F3: the legacy −6/−6 dp quirk of the pre-FR-16 S02 master is not in
 * `S02_fullwidth_*`; the landscape rail keeps its own, G8). Then the slider track x 120–316
 * (the thumb centre maps linearly over the track; 100 % = fit-width at the left end, 400 % at
 * the right), the zoom label "100 %" 13 sp `onSurface` at x 324, 24 dp end inset. The slider
 * fills the row height so its touch target is the full 48 dp (A1).
 */
@Composable
fun ZoomRow(
    page: Int,
    pageCount: Int,
    zoomPercent: Int,
    onZoomPercentChange: (Int) -> Unit,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(FullWidthDimensions.DockRowHeight)
            .padding(start = FullWidthDimensions.DockEdgeInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PdfSignerIconButton(
            icon = PdfSignerIcons.PagerPrevious,
            contentDescription = stringResource(R.string.ps_action_previous_page),
            onClick = { onPageChange((page - 1).coerceAtLeast(1)) },
            enabled = page > 1,
        )
        Spacer(Modifier.width(FullWidthDimensions.DockActionGap))
        PdfSignerIconButton(
            icon = PdfSignerIcons.PagerNext,
            contentDescription = stringResource(R.string.ps_action_next_page),
            onClick = { onPageChange((page + 1).coerceAtMost(pageCount)) },
            enabled = page < pageCount,
        )
        Spacer(Modifier.width(FullWidthDimensions.DockActionGap))
        PdfSignerSlider(
            value = zoomPercent.toFloat().coerceIn(ZoomPercentRange),
            onValueChange = { onZoomPercentChange(it.roundToIntCoerced()) },
            valueRange = ZoomPercentRange,
            // A1: the slider's own box is 20 dp (thumb) — fill the 48 dp row for the touch target.
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight(),
        )
        Spacer(Modifier.width(FullWidthDimensions.DockActionGap))
        Text(
            text = stringResource(R.string.ps_zoom_percent, zoomPercent),
            style = MaterialTheme.typography.caption,
            color = colors.onSurface,
            maxLines = 1,
            modifier = Modifier.width(FullWidthDimensions.ZoomLabelWidth),
        )
        Spacer(Modifier.width(FullWidthDimensions.DockEndInset))
    }
}

private fun Float.roundToIntCoerced(): Int = ZoomPercentRange.snapToInt(this)

/**
 * Row 2 — "Go to page:" (x 24, 14 sp `onSurface`), the current page 15 sp centred in the hidden
 * field's slot (x 132–188), "of N" 14 sp `onSurfaceVariant` right after it. The master draws the
 * 56×48 outlined field + the 64×48 "Go" pill here; per the FR-16 de-scope the input is hidden by
 * default and the whole 48 dp row is the jump affordance: tap or long-press opens the same
 * dialog as the overflow's "Go to page…" (P2). The label is the page-change announcement for
 * TalkBack (A2 — polite live region).
 */
@Composable
fun PageLabelRow(
    page: Int,
    pageCount: Int,
    onGoToPage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val openLabel = stringResource(R.string.ps_dialog_go_to_page_title)
    Row(
        modifier
            .fillMaxWidth()
            .height(FullWidthDimensions.DockRowHeight)
            .combinedClickable(
                role = Role.Button,
                onClickLabel = openLabel,
                onLongClickLabel = openLabel,
                onLongClick = onGoToPage,
                onClick = onGoToPage,
            )
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(start = FullWidthDimensions.GoToLabelInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(FullWidthDimensions.JumpFieldStart - FullWidthDimensions.GoToLabelInset)) {
            Text(
                text = stringResource(R.string.ps_go_to_page),
                style = MaterialTheme.typography.body,
                color = colors.onSurface,
                maxLines = 1,
            )
        }
        Box(Modifier.width(FullWidthDimensions.JumpFieldWidth), contentAlignment = Alignment.Center) {
            Text(text = page.toString(), style = MaterialTheme.typography.fieldText, color = colors.onSurface, maxLines = 1)
        }
        Spacer(Modifier.width(FullWidthDimensions.JumpFieldGap))
        Text(
            text = stringResource(R.string.ps_pages_of, pageCount),
            style = MaterialTheme.typography.body,
            color = colors.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Row 3 — three 48 dp pills 8 dp apart, 16 dp outer margins (x 16–137 / 145–266 / 274–396 on the
 * master: 121 / 121 / 122 — equal shares of the remaining width on other viewports). Selected =
 * primaryContainer / onPrimaryContainer 14 sp medium; others surfaceContainerHighest / onSurface.
 */
@Composable
fun ToolPills(
    selected: DocumentTool?,
    onSelect: (DocumentTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .height(FullWidthDimensions.DockRowHeight)
            .padding(horizontal = FullWidthDimensions.PillsInset)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(FullWidthDimensions.PillsGap),
    ) {
        DocumentTool.entries.forEach { tool ->
            val isSelected = tool == selected
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(PdfSignerShape.pill)
                    .background(if (isSelected) colors.primaryContainer else colors.surfaceContainerHighest)
                    .selectable(selected = isSelected, role = Role.Tab, onClick = { onSelect(tool) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(tool.labelRes),
                    style = if (isSelected) MaterialTheme.typography.pillSelected else MaterialTheme.typography.body,
                    color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
                    maxLines = 1,
                )
            }
        }
    }
}
