package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.buttonLabel

enum class PdfSignerButtonStyle { Filled, Outlined }

/**
 * Pill button of the masters: 48 dp tall, full-pill (r = 24), 15 sp medium label.
 * Filled = primary / onPrimary (primary action); outlined = 1 dp outline stroke
 * + primary label (secondary). Masters: S02 "Go", S03 "Cancel"/"Done", S07
 * "Cancel"/"Share...". Not drawn in the masters: disabled state (alpha 0.38).
 */
@Composable
fun PdfSignerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: PdfSignerButtonStyle = PdfSignerButtonStyle.Filled,
    enabled: Boolean = true,
) {
    val colors = MaterialTheme.colorScheme
    // Outlined buttons draw no fill at all (the container shows through, S07 Cancel
    // centre = surfaceContainerHigh); `Color.Transparent.copy(alpha = 1f)` would be opaque black (ACC T13a F2).
    val container: Color?
    val content: Color
    val outline: Color?
    when (style) {
        PdfSignerButtonStyle.Filled -> {
            container = colors.primary
            content = colors.onPrimary
            outline = null
        }
        PdfSignerButtonStyle.Outlined -> {
            container = null
            content = colors.primary
            outline = colors.outline
        }
    }
    val alpha = if (enabled) 1f else 0.38f
    Box(
        modifier = modifier
            .height(PdfSignerDimensions.ButtonHeight)
            .then(
                if (outline != null) {
                    Modifier.border(1.dp, outline.copy(alpha = alpha), PdfSignerShape.pill)
                } else {
                    Modifier
                },
            )
            .clip(PdfSignerShape.pill)
            .then(
                if (container != null) {
                    Modifier.background(container.copy(alpha = container.alpha * alpha), PdfSignerShape.pill)
                } else {
                    Modifier
                },
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.buttonLabel,
            color = content.copy(alpha = alpha),
            maxLines = 1,
            textAlign = TextAlign.Center,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The two-button row every sheet uses: outlined secondary + filled primary,
 * each 176 dp wide with 12 dp between (S03/S04/S04b: x 24–200 and 212–388).
 */
@Composable
fun PdfSignerSheetButtonPair(
    secondaryText: String,
    primaryText: String,
    onSecondaryClick: () -> Unit,
    onPrimaryClick: () -> Unit,
    modifier: Modifier = Modifier,
    /** T13 wiring: primary actionable only with real input (e.g. captured ink). */
    primaryEnabled: Boolean = true,
) {
    Row(modifier.fillMaxWidth().padding(horizontal = PdfSignerDimensions.ContentInset)) {
        PdfSignerButton(
            text = secondaryText,
            onClick = onSecondaryClick,
            modifier = Modifier.weight(1f),
            style = PdfSignerButtonStyle.Outlined,
        )
        Spacer(Modifier.width(PdfSignerDimensions.SheetButtonGap))
        PdfSignerButton(
            text = primaryText,
            onClick = onPrimaryClick,
            modifier = Modifier.weight(1f),
            enabled = primaryEnabled,
        )
    }
}

/**
 * 48 dp icon target (S02: back x 8–56, share 304–352, overflow 356–404; pager
 * targets x 24–72 / 340–388) with a 24 dp glyph centred.
 *
 * [glyphOffset] shifts the glyph inside its target for the master quirks the
 * board has yet to rule on (see reports/T13a.md): the S02 pager glyphs sit at
 * (+6, +6) from the target's top-left corner, i.e. (−6, −6) from centre.
 */
@Composable
fun PdfSignerIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    glyphOffset: DpOffset = DpOffset.Zero,
) {
    Box(
        modifier = modifier
            .size(PdfSignerDimensions.TopBarIconTarget)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier
                .size(PdfSignerDimensions.IconSize)
                .offset(x = glyphOffset.x, y = glyphOffset.y),
        )
    }
}
