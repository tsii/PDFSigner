package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import de.ii.pdfsigner.ui.chrome.PdfSignerButton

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

/**
 * The Previous / Next step row for the per-field editor sheet. [index] and
 * [count] are positions in [fieldReadingOrder] order (0-based index, `count >= 1`).
 */
@Composable
fun FieldNavRow(
    index: Int,
    count: Int,
    fieldLabel: String,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PdfSignerButton(text = "Previous", onClick = onPrevious, enabled = index > 0)
        Spacer(modifier = Modifier.weight(1f))
        Text(
            text = "$fieldLabel · ${index + 1} of $count",
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.weight(1f))
        PdfSignerButton(text = "Next", onClick = onNext, enabled = index < count - 1)
    }
}
