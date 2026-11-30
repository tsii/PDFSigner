package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.body
import de.ii.pdfsigner.ui.theme.hint

/**
 * Radio of the masters (brief §Component forms): selected = `primary` disc r 10 with a
 * `surface` inner dot r 4.5 (S07 `<circle cx='80' cy='330' r='10' fill='#6750A4'/>` +
 * `<circle … r='4.5' fill='#FEF7FF'/>`); unselected = 2 dp `outline` ring r 10. The M3
 * `RadioButton` draws a ring for the selected state instead, hence this exact form.
 * The disc sits centred in a slot ([slotWidth]; S07: slot x 60–100, label at 102).
 */
@Composable
fun PdfSignerRadioButton(selected: Boolean, modifier: Modifier = Modifier, slotWidth: Dp = PdfSignerDimensions.RadioSlot) {
    val colors = MaterialTheme.colorScheme
    Canvas(modifier.size(slotWidth)) {
        val centre = Offset(size.width / 2f, size.height / 2f)
        val radius = PdfSignerDimensions.RadioDiameter.toPx() / 2f
        if (selected) {
            drawCircle(colors.primary, radius, centre)
            drawCircle(colors.surface, 4.5.dp.toPx(), centre)
        } else {
            drawCircle(colors.outline, radius, centre, style = Stroke(2.dp.toPx()))
        }
    }
}

/**
 * A selectable option row: radio slot + label (+ optional caption under the label,
 * S07 option rows). The row is the touch target: it is laid out at its content height
 * but hit-tested at ≥ 44 dp (`requiredHeight` centres a 44 dp child inside the
 * content-sized slot it is placed in), so the master's row pitch is preserved.
 *
 * Master geometry — S05: 2 dp leading inset, 36 dp slot (disc cx 44 = 24 + 2 + 18),
 * label at x 62 (gap 0); S07: no inset, 40 dp slot, label at x 102 (gap 2).
 */
@Composable
fun PdfSignerRadioRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    slotWidth: Dp = PdfSignerDimensions.RadioSlot,
    labelGap: Dp = 2.dp,
    leadingInset: Dp = 0.dp,
    labelStyle: TextStyle = MaterialTheme.typography.body,
    caption: String? = null,
    captionStyle: TextStyle = MaterialTheme.typography.hint,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .requiredHeight(PdfSignerDimensions.MinimumTouchTarget)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leadingInset > 0.dp) Spacer(Modifier.width(leadingInset))
        PdfSignerRadioButton(selected, Modifier.width(slotWidth))
        Spacer(Modifier.width(labelGap))
        Column {
            Text(label, style = labelStyle, color = colors.onSurface)
            if (caption != null) {
                Spacer(Modifier.height(6.dp))
                Text(caption, style = captionStyle, color = colors.onSurfaceVariant)
            }
        }
    }
}

/** Content heights of the two master row forms, for the content-sized slot around [PdfSignerRadioRow]. */
object PdfSignerRadioRowHeights {
    /** S05 single line: 20 dp radio disc, label 14 sp centred on it (cy 690). */
    val SingleLine = 20.dp

    /** S07 two lines: 15 sp label over 12 sp caption (block 313–350). */
    val TwoLine = 37.dp
}

/** Wraps a [PdfSignerRadioRow] in a content-sized slot of [height] so the 44 dp touch target overlaps neighbours only. */
@Composable
fun PdfSignerRadioRowSlot(height: Dp, content: @Composable () -> Unit) {
    Box(Modifier.height(height)) { content() }
}
