package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.body
import de.ii.pdfsigner.ui.theme.fieldText
import de.ii.pdfsigner.ui.theme.pillSelected

/** Segmented tools of the S02 bottom bar: Pen / Text / Sign (Pen selected in the master). */
enum class DocumentTool(val labelRes: Int) {
    Pen(R.string.ps_tool_pen),
    Text(R.string.ps_tool_text),
    Sign(R.string.ps_tool_sign),
}

/** Glyph offsets of the S02 pager arrows inside their 48 dp targets (master quirk, see reports/T13a.md). */
private val PagerGlyphOffset = DpOffset((-6).dp, (-6).dp)

/**
 * S02 bottom bar (y 636–892, 256 dp, `surfaceContainerLow`): pager row (prev /
 * slider / next), page-jump row ("Go to page:" + 56 dp outlined field + filled
 * "Go"), and the three equal Pen/Text/Sign segmented pills. S02 ONLY — no other
 * master draws it. The bar ends 24 dp above the viewport bottom (gesture inset).
 */
@Composable
fun DocumentBottomBar(
    page: Int,
    pageCount: Int,
    jumpInput: String,
    onJumpInputChange: (String) -> Unit,
    onJump: () -> Unit,
    selectedTool: DocumentTool?,
    onToolSelect: (DocumentTool) -> Unit,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .fillMaxWidth()
            .height(PdfSignerDimensions.BottomBarHeight)
            .background(MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Spacer(Modifier.height(PdfSignerDimensions.BottomBarTopInset))
        PagerRow(page = page, pageCount = pageCount, onPageChange = onPageChange)
        Spacer(Modifier.height(PdfSignerDimensions.BottomBarJumpRowTop))
        PageJumpRow(jumpInput = jumpInput, onJumpInputChange = onJumpInputChange, onJump = onJump)
        Spacer(Modifier.height(PdfSignerDimensions.BottomBarPillsTop))
        ToolPills(selected = selectedTool, onSelect = onToolSelect)
    }
}

/** Prev / slider / next: targets x 24–72 and 340–388, track x 88–324, thumb at page/pageCount. */
@Composable
fun PagerRow(
    page: Int,
    pageCount: Int,
    onPageChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val range = 0f..pageCount.toFloat().coerceAtLeast(1f)
    Row(
        modifier
            .fillMaxWidth()
            .height(PdfSignerDimensions.TopBarIconTarget)
            .padding(horizontal = PdfSignerDimensions.BottomBarHorizontalInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PdfSignerIconButton(
            icon = PdfSignerIcons.PagerPrevious,
            contentDescription = stringResource(R.string.ps_action_previous_page),
            onClick = { onPageChange((page - 1).coerceAtLeast(1)) },
            enabled = page > 1,
            glyphOffset = PagerGlyphOffset,
        )
        Spacer(Modifier.width(PdfSignerDimensions.BottomBarPagerGap))
        PdfSignerSlider(
            value = page.toFloat(),
            onValueChange = { onPageChange(range.snapToInt(it).coerceIn(1, pageCount)) },
            valueRange = range,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(PdfSignerDimensions.BottomBarPagerGap))
        PdfSignerIconButton(
            icon = PdfSignerIcons.PagerNext,
            contentDescription = stringResource(R.string.ps_action_next_page),
            onClick = { onPageChange((page + 1).coerceAtMost(pageCount)) },
            enabled = page < pageCount,
            glyphOffset = PagerGlyphOffset,
        )
    }
}

/**
 * "Go to page:" at x 88 (track start); field 56×48 and "Go" 64×48, 8 dp apart, ending at the
 * slider track end (x 324 = 412 − 88) — not right-aligned to the 24 dp edge inset (ACC T13a F3).
 */
@Composable
fun PageJumpRow(
    jumpInput: String,
    onJumpInputChange: (String) -> Unit,
    onJump: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .height(PdfSignerDimensions.ButtonHeight)
            .padding(start = PdfSignerDimensions.BottomBarPageJumpStart, end = PdfSignerDimensions.BottomBarPageJumpEndInset),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.ps_go_to_page),
            style = MaterialTheme.typography.body,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.weight(1f))
        PdfSignerTextField(
            value = jumpInput,
            onValueChange = onJumpInputChange,
            modifier = Modifier.width(PdfSignerDimensions.PageJumpFieldWidth),
            fill = Color.Transparent,
            borderColor = MaterialTheme.colorScheme.outline,
            textStyle = MaterialTheme.typography.fieldText,
            contentPadding = PaddingValues(0.dp),
            textAlign = TextAlign.Center,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            imeAction = ImeAction.Go,
        )
        Spacer(Modifier.width(PdfSignerDimensions.PageJumpGap))
        PdfSignerButton(
            text = stringResource(R.string.ps_action_go),
            onClick = onJump,
            modifier = Modifier.width(PdfSignerDimensions.PageJumpButtonWidth),
        )
    }
}

/**
 * Three 48 dp pills 12 dp apart: x 36–140 / 152–256 / 268–372 on the master (104 dp each, start
 * inset 36, end inset 40 — not symmetric; ACC T13a F8). Equal shares of the remaining width on
 * other viewports. Selected = primaryContainer/onPrimaryContainer 14 sp medium; others
 * surfaceContainerHighest/onSurface.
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
            .height(PdfSignerDimensions.ButtonHeight)
            .padding(start = PdfSignerDimensions.BottomBarPillsInset, end = PdfSignerDimensions.BottomBarPillsEndInset)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(PdfSignerDimensions.BottomBarPillsGap),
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
