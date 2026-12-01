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
import de.ii.pdfsigner.ui.theme.LandscapeDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.body
import de.ii.pdfsigner.ui.theme.fieldText
import de.ii.pdfsigner.ui.theme.pillSelected

/**
 * S02 landscape right rail (DR-11, accepted master `S02_landscape_{light,dark}.svg`):
 * `surfaceContainerLow` panel x 660–916, y 88–388 (256×300, 28% of the viewport —
 * the rationale's ≤40% controls floor; the document keeps 620/916 = 68%). Rows per
 * the master: prev/next 48×44 targets (y 98) with the 104×8 progress track + r 10
 * thumb between them; "Go to page:" row (y 150, field 56×48 + "Go" 64×48); the three
 * Pen/Text/Sign pills 216×48 stacked 8 dp apart (y 206/262/318). Same behaviour as
 * the portrait [DocumentBottomBar] — same callbacks, same jump semantics.
 */
@Composable
fun DocumentSideRail(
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
    val range = 0f..pageCount.toFloat().coerceAtLeast(1f)
    val colors = MaterialTheme.colorScheme
    // ACC R4 Group B iter-2 P1: the icon buttons must inherit the theme's onSurface
    // (the top bar wraps its own LocalContentColor; the rail must too — untinted
    // icons rendered #000000 on the dark rail, contrast 1.2:1).
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.material3.LocalContentColor provides colors.onSurface,
    ) {
    Column(
        modifier
            .width(LandscapeDimensions.RailWidth)
            .height(LandscapeDimensions.RailHeight)
            .background(colors.surfaceContainerLow),
    ) {
        Spacer(Modifier.height(LandscapeDimensions.RailRowTop))
        Row(
            Modifier
                .fillMaxWidth()
                .height(LandscapeDimensions.RailIconTargetHeight)
                .padding(horizontal = LandscapeDimensions.RailInset),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PdfSignerIconButton(
                icon = PdfSignerIcons.PagerPrevious,
                contentDescription = stringResource(R.string.ps_action_previous_page),
                onClick = { onPageChange((page - 1).coerceAtLeast(1)) },
                enabled = page > 1,
                glyphOffset = DpOffset((-6).dp, (-6).dp),
                modifier = Modifier.height(LandscapeDimensions.RailIconTargetHeight),
            )
            Spacer(Modifier.weight(1f))
            PdfSignerSlider(
                value = page.toFloat(),
                onValueChange = { onPageChange(range.snapToInt(it).coerceIn(1, pageCount)) },
                valueRange = range,
                modifier = Modifier.width(LandscapeDimensions.RailTrackWidth),
            )
            Spacer(Modifier.weight(1f))
            PdfSignerIconButton(
                icon = PdfSignerIcons.PagerNext,
                contentDescription = stringResource(R.string.ps_action_next_page),
                onClick = { onPageChange((page + 1).coerceAtMost(pageCount)) },
                enabled = page < pageCount,
                glyphOffset = DpOffset((-6).dp, (-6).dp),
                modifier = Modifier.height(LandscapeDimensions.RailIconTargetHeight),
            )
        }
        Spacer(Modifier.height(LandscapeDimensions.GoRowTop - LandscapeDimensions.RailRowTop - LandscapeDimensions.RailIconTargetHeight))
        Row(
            Modifier
                .fillMaxWidth()
                .height(PdfSignerDimensions.ButtonHeight)
                .padding(horizontal = LandscapeDimensions.RailInset),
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
        Spacer(Modifier.height(LandscapeDimensions.PillsTop - LandscapeDimensions.GoRowTop - PdfSignerDimensions.ButtonHeight))
        Column(
            Modifier
                .padding(horizontal = LandscapeDimensions.RailInset)
                .fillMaxHeight()
                .selectableGroup(),
            verticalArrangement = Arrangement.spacedBy(LandscapeDimensions.PillsGap),
        ) {
            DocumentTool.entries.forEach { tool ->
                val isSelected = tool == selectedTool
                val colors = MaterialTheme.colorScheme
                Box(
                    Modifier
                        .width(LandscapeDimensions.PillsWidth)
                        .height(PdfSignerDimensions.ButtonHeight)
                        .clip(PdfSignerShape.pill)
                        .background(if (isSelected) colors.primaryContainer else colors.surfaceContainerHighest)
                        .selectable(selected = isSelected, role = Role.Tab, onClick = { onToolSelect(tool) }),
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
    }
}
