package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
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
    /**
     * T13 wiring: the velocity preview from the REAL ink profile — the flat polygon
     * (x0, y0, x1, y1, …) of a stroke rendered through the production ink pipeline at
     * the current colour/thickness. `null` (default) keeps the master's sample path.
     */
    velocityInkPolygon: List<Float>? = null,
) {
    val colors = MaterialTheme.colorScheme
    val title = stringResource(R.string.ps_sheet_pen_title)
    PdfSignerSheet(
        modifier = modifier,
        minHeight = PdfSignerDimensions.PenSheetHeight,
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
            // ACC3 F3: the velocity hint is an ILLUSTRATION of the pipeline, not ink —
            // it renders in `onSurface` (the master's colour), never the pen colour
            // (the black pen was invisible on the dark sheet).
            VelocityPreview(polygon = velocityInkPolygon)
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
 * One swatch: 44 dp fill circle (touch target ≥ 44 dp per the brief) inside a 56 dp slot.
 * The ring is an SVG stroke centred on the circle's edge: selected = 3 dp `primary`
 * (S03 `<circle cx='52' cy='596' r='22' stroke='#6750A4' stroke-width='3'>`, reaching r 23.5);
 * unselected = 1 dp `outlineVariant`. The canvas is 47 dp so the selected ring is not
 * clipped; the fill stays 44 dp. (T13a-R1: the ring widths were given in px — 1 dp instead
 * of 3 — and the ring was drawn inside the circle.)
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
    val ringColour = if (selected) colors.primary else colors.outlineVariant
    val ringWidth = if (selected) PdfSignerDimensions.SwatchSelectedRing else PdfSignerDimensions.SwatchRing
    Box(
        modifier = modifier.height(PdfSignerDimensions.MinimumTouchTarget),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            Modifier
                .requiredSize(PdfSignerDimensions.SwatchRingCanvas)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .semantics { contentDescription = description },
        ) {
            val centre = Offset(size.width / 2f, size.height / 2f)
            val radius = PdfSignerDimensions.SwatchDiameter.toPx() / 2f
            drawCircle(colour.colour, radius, centre)
            drawCircle(ringColour, radius, centre, style = Stroke(ringWidth.toPx()))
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
 * L372 678 C260 704, 150 704, 40 724 Z` (8 dp at both ends, ≈9.5 dp mid-stroke,
 * x 40–372, y 670–724) in `onSurface`. The canvas is the sheet's content width
 * (x 24–388 on the master), so the path runs from 16 to 348 inside it; all
 * coordinates are dp (the earlier px/dp mix-up drew it a third tall and 10 % wide,
 * ACC T13a F5). Horizontally proportional on other viewport widths.
 *
 * T13 wiring: [polygon] — the flat coordinate list (x0, y0, x1, y1, …, preview-local
 * dp, x 0..364, y 0..54) of a stroke rendered through the REAL ink pipeline at the
 * current pen settings — replaces the sample path when non-null (the masters'
 * velocity preview demands the real ink profile); [strokeColour] defaults to the
 * master's `onSurface` and is used ONLY for the real polygon (the sample stays as
 * accepted).
 */
@Composable
fun VelocityPreview(
    modifier: Modifier = Modifier,
    polygon: List<Float>? = null,
    strokeColour: Color? = null,
    /**
     * ACC R4 (S03 landscape): the side-sheet preview slot is the master's 39 dp
     * (portrait 54); the path scales vertically proportionally — default 54 keeps
     * every portrait render byte-identical.
     */
    heightDp: Dp = 54.dp,
) {
    val colour = MaterialTheme.colorScheme.onSurface
    Canvas(modifier.fillMaxWidth().height(heightDp)) {
        // Master content width 364 dp (412 − 2 × 24); the factor is 1 on the master viewport.
        val sx = size.width / 364.dp.toPx()
        val sy = size.height / 54.dp.toPx()
        if (polygon != null && polygon.size >= 6) {
            val path = Path().apply {
                moveTo(polygon[0].dp.toPx() * sx, polygon[1].dp.toPx() * sy)
                for (i in 2 until polygon.size - 1 step 2) {
                    lineTo(polygon[i].dp.toPx() * sx, polygon[i + 1].dp.toPx() * sy)
                }
                close()
            }
            drawPath(path, strokeColour ?: colour)
            return@Canvas
        }
        val x = { v: Float -> v.dp.toPx() * sx }
        val y = { v: Float -> v.dp.toPx() * sy }
        val path = Path().apply {
            moveTo(x(16f), y(46f))
            cubicTo(x(126f), y(24f), x(236f), y(24f), x(348f), y(0f))
            lineTo(x(348f), y(8f))
            cubicTo(x(236f), y(34f), x(126f), y(34f), x(16f), y(54f))
            close()
        }
        drawPath(path, colour)
    }
}
