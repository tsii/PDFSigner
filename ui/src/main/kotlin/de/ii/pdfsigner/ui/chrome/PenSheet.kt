package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.InkBlue
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.caption
import de.ii.pdfsigner.ui.theme.hint
import de.ii.pdfsigner.ui.theme.sheetTitle

/**
 * Pen colours of S03: five 44 dp swatches at 56 dp pitch — black (selected in both
 * themes), `#1D4ED8`, `#DC2626`, `#047857`, `#7C3AED`. Ink colours are page content
 * and identical in both themes; only the selection ring is theme chrome.
 */
enum class PenColour(val label: String, val colour: Color) {
    Black("Black", Color(0xFF000000)),
    Blue("Blue", InkBlue),
    Red("Red", Color(0xFFDC2626)),
    Green("Green", Color(0xFF047857)),
    Purple("Purple", Color(0xFF7C3AED)),
}

object PenSheetDefaults {
    /**
     * Thickness range in points. The masters only fix the displayed value (3.0 pt at
     * the track centre, S03); the ink lane's min/max is an open question
     * (reports/T13a.md). The default keeps 3.0 pt at the midpoint.
     */
    val ThicknessRange: ClosedFloatingPointRange<Float> = 0.5f..5.5f
}

/**
 * Pen sheet (S03): sheet container (436 dp on the 916 dp master) + title,
 * colour swatches, thickness slider with "3.0 pt" label, velocity-pen preview and
 * Cancel / Done. Scaffolding only: colour and thickness are plain state handed
 * back through callbacks; the ink engine is another lane's.
 *
 * Layout from S03 (sheet top 480): handle 492, "Pen" baseline 530, "Colour" 562,
 * swatches cy 596, "Thickness" 644, track 656–664, preview 670–724, hint 744,
 * buttons 764–812.
 */
@Composable
fun PenSheet(
    selectedColour: PenColour,
    onColourSelect: (PenColour) -> Unit,
    thicknessPt: Float,
    onThicknessChange: (Float) -> Unit,
    onCancel: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    thicknessRange: ClosedFloatingPointRange<Float> = PenSheetDefaults.ThicknessRange,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.ps_sheet_pen_title)
    PdfSignerSheet(
        modifier = modifier,
        minHeight = PdfSignerDimensions.PenSheetHeight,
        bottomPadding = PdfSignerDimensions.PenSheetBottomSlack,
        paneTitle = title,
    ) {
        Column(Modifier.padding(horizontal = PdfSignerDimensions.ContentInset)) {
            Spacer(Modifier.height(PdfSignerDimensions.SheetTitleGap))
            Text(title, style = MaterialTheme.typography.sheetTitle, color = colors.onSurface)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.ps_sheet_pen_colour), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            ColourSwatchRow(selected = selectedColour, onSelect = onColourSelect)
            Spacer(Modifier.height(14.dp))
            Text(stringResource(R.string.ps_sheet_pen_thickness), style = MaterialTheme.typography.caption, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(3.dp))
            ThicknessSliderRow(thicknessPt = thicknessPt, onThicknessChange = onThicknessChange, range = thicknessRange)
            VelocityPreview()
            Spacer(Modifier.height(9.dp))
            Text(stringResource(R.string.ps_sheet_pen_velocity_hint), style = MaterialTheme.typography.hint, color = colors.onSurfaceVariant)
            Spacer(Modifier.height(17.dp))
        }
        PdfSignerSheetButtonPair(
            secondaryText = stringResource(R.string.ps_action_cancel),
            primaryText = stringResource(R.string.ps_action_done),
            onSecondaryClick = onCancel,
            onPrimaryClick = onDone,
        )
    }
}

/** Five swatches, 56 dp slots from x 24 (centres 52, 108, 164, 220, 276). */
@Composable
fun ColourSwatchRow(selected: PenColour, onSelect: (PenColour) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier) {
        PenColour.entries.forEach { colour ->
            ColourSwatch(
                colour = colour,
                selected = colour == selected,
                onClick = { onSelect(colour) },
                modifier = Modifier.width(PdfSignerDimensions.SwatchSlot),
            )
        }
    }
}

/**
 * One swatch: 44 dp circle (touch target 44×44, ≥ 44 dp per the brief) inside a
 * 56 dp slot. Selected: 3 dp `primary` ring (S03 `<circle … stroke='#6750A4' stroke-width='3'>`);
 * unselected: 1 dp `outlineVariant` ring.
 */
@Composable
fun ColourSwatch(
    colour: PenColour,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val description = stringResource(R.string.ps_cd_pen_colour, colour.label)
    val ringColour: Color
    val ringWidth: Float
    if (selected) {
        ringColour = colors.primary
        ringWidth = 3f
    } else {
        ringColour = colors.outlineVariant
        ringWidth = 1f
    }
    Box(
        modifier = modifier.height(PdfSignerDimensions.MinimumTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .size(PdfSignerDimensions.SwatchDiameter)
                .clip(CircleShape)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = description },
        ) {
            val centre = Offset(size.width / 2f, size.height / 2f)
            val outer = size.minDimension / 2f
            drawCircle(colour.colour, outer, centre)
            drawCircle(ringColour, outer - ringWidth / 2f, centre, style = Stroke(ringWidth))
        }
    }
}

/** Track 236 dp (x 24–260), value label 16 dp after it (x 276), 13 sp `onSurface`, "3.0 pt" format. */
@Composable
fun ThicknessSliderRow(
    thicknessPt: Float,
    onThicknessChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    range: ClosedFloatingPointRange<Float> = PenSheetDefaults.ThicknessRange,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        PdfSignerSlider(
            value = thicknessPt,
            onValueChange = onThicknessChange,
            valueRange = range,
            modifier = Modifier.width(PdfSignerDimensions.ThicknessSliderWidth),
        )
        Spacer(Modifier.width(PdfSignerDimensions.ThicknessLabelGap))
        Text(
            text = stringResource(R.string.ps_thickness_pt, thicknessPt),
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * Velocity-pen preview of S03: the tapered stroke `M40 716 C150 694, 260 694, 372 670
 * L372 678 C260 704, 150 704, 40 724 Z` (54 dp tall, x 40–372) in `onSurface`.
 * Scaled horizontally to the content width (332 dp in the master).
 */
@Composable
fun VelocityPreview(modifier: Modifier = Modifier) {
    val colour = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(54.dp)) {
        val sx = size.width / 332f
        val path = Path().apply {
            moveTo(16f * sx, 46f)
            cubicTo(126f * sx, 24f, 236f * sx, 24f, 348f * sx, 0f)
            lineTo(348f * sx, 8f)
            cubicTo(236f * sx, 34f, 126f * sx, 34f, 16f * sx, 54f)
            close()
        }
        drawPath(path, colour)
    }
}
