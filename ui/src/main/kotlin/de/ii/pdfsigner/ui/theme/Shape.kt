package de.ii.pdfsigner.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

// Shapes measured from the masters (DESIGN_COMPARISON_BRIEF §Geometry standard and the
// SVG rx attributes cited per shape). The M3 scale slots happen to equal the measured
// corner radii, so MaterialTheme.shapes carries them for any stock M3 widget; the
// named shapes below are the exact forms the chrome draws.

/** M3 scale: extraSmall 4 (page frame, text fields, checkbox r 2 is separate), small 8 (S01 illustration),
 *  medium 12 (S04 capture box), large 16 (not drawn), extraLarge 28 (S07 dialog, sheet tops). */
val PdfSignerShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

object PdfSignerShape {
    /** Bottom sheet: top corners 28 dp, bottom corners square (S03 path Q0 480 28 480 … V916 Z). */
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)

    /** S07 dialog container, rx 28. */
    val dialog = RoundedCornerShape(28.dp)

    /** Full pill, radius = half height (all 48 dp buttons, pills, drag handle). */
    val pill = RoundedCornerShape(percent = 50)

    /** PDF page frame, rx 4 (S02 <rect x='36' y='140' … rx='4'>). */
    val page = RoundedCornerShape(4.dp)

    /** Text fields, rx 4 (S05, S06, S07, S02 page-jump field). */
    val textField = RoundedCornerShape(4.dp)

    /** Checkbox, 18 dp with r 2 (S02 page content). */
    val checkbox = RoundedCornerShape(2.dp)

    /** Signature capture box, rx 12 (S04 <rect x='24' y='364' … rx='12'>). */
    val captureBox = RoundedCornerShape(12.dp)

    /** Placement frames, rx 6 (S04b signature, S06 free-text item). */
    val frame = RoundedCornerShape(6.dp)

    /** S01 empty-state illustration, rx 8. */
    val illustration = RoundedCornerShape(8.dp)
}
