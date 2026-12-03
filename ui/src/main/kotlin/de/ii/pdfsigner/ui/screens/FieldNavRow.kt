package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.theme.PdfSignerShape
import de.ii.pdfsigner.ui.theme.body

/**
 * FR-14 successor of the removed S05 all-fields mask: a small step control that
 * lives in the PER-FIELD editor sheet (reports/DESIGN_FORM_FIELDS.md — "Previous /
 * Next walks the fields of the opened form in reading order") and lets the user
 * hop to the neighbouring field without closing the sheet.
 *
 * Pure UI: no AppGraph wiring here (L4 owns the call site — see
 * reports/FR14_L4_PATCH.md). [fieldReadingOrder] is the one piece of logic this
 *_FR-14 lane books: the reading order used for Previous/Next.
 */

/**
 * Geometry-neutral field step: the tapped field's primary widget, expressed in
 * PDF **user space** coordinates (the :ui module has no form-engine dependency,
 * so L4 maps `FormField.widgets` onto `[FieldStep]` at the call site).
 */
data class FieldStep(
    /** 0-based page index of the field's primary widget (`-1` pages sort last). */
    val pageIndex: Int,
    /** Left edge of the widget rect, PDF user space. */
    val left: Float,
    /** Top edge of the widget rect, PDF user space (y grows upward). */
    val top: Float,
)

/**
 * Reading order across pages: sort by page index ascending, then topmost first
 * (PDF user space: larger `top` = higher on the page), then leftmost first.
 * Stable for equal keys — the engine's field order stands in.
 */
fun fieldReadingOrder(steps: List<FieldStep>): List<FieldStep> =
    steps.sortedWith(
        compareBy(
            // -1 (page not determinable) must not jump ahead of page 0 — demote it.
            { if (it.pageIndex < 0) Int.MAX_VALUE else it.pageIndex },
            { -it.top },
            { it.left },
        ),
    )

/** S08 / S05-amended per-field sheet: 916 − sheet top 600. The IME master lifts the SAME 316 above the IME (top 460). */
val FieldEditorSheetHeight = 316.dp

/** Master step pills: 176×44 (`<rect x='24' y='680' width='176' height='44' rx='22'>` and its twin at x 212). */
val FieldNavPillHeight = 44.dp

/**
 * The Previous / Next step row of the per-field editor sheet, exactly as the frozen
 * masters draw it (S08_field_fill, S05_field_editors_amended; ACC it-1 P1): two fixed
 * 176×44 TONAL pills — `surfaceContainerHighest` #E6E0E9 / #37343E with a 14 sp
 * `onSurface` label #1D1B20 / #E6E0E9 — at x 24–200 and 212–388 (12 dp apart inside
 * the 24 dp content inset), placed directly UNDER the subtitle and ABOVE the input.
 * No centre caption. At the first/last field the exhausted pill is the master's
 * disabled state (S05 amended `<g opacity='0.38'>`: the whole pill at 0.38).
 *
 * [index] and [count] are positions in [fieldReadingOrder] order (0-based, `count >= 1`).
 */
@Composable
fun FieldNavRow(
    index: Int,
    count: Int,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        FieldNavPill(text = "< Previous", enabled = index > 0, onClick = onPrevious, modifier = Modifier.weight(1f))
        FieldNavPill(text = "Next >", enabled = index < count - 1, onClick = onNext, modifier = Modifier.weight(1f))
    }
}

/** One 176×44 tonal step pill (full-pill shape, 14 sp label centred, disabled = 0.38 alpha). */
@Composable
private fun FieldNavPill(text: String, enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val alpha = if (enabled) 1f else 0.38f
    Box(
        modifier
            .height(FieldNavPillHeight)
            .clip(PdfSignerShape.pill)
            .background(colors.surfaceContainerHighest.copy(alpha = alpha), PdfSignerShape.pill)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.body,
            color = colors.onSurface.copy(alpha = alpha),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
