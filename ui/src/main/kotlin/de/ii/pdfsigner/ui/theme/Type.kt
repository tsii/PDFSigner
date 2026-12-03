package de.ii.pdfsigner.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp

// Material 3 type scale customised to the masters' scale (DESIGN_COMPARISON_BRIEF
// §Geometry standard: "app-bar title 22 sp; sheet/dialog titles 20 sp; body 14–15 sp;
// captions 11–13 sp"; exact sizes measured from the SVG font-size attributes cited
// per role below). Roboto (FontFamily.Default) as in the masters' font-family.
//
// Line heights follow the M3 pairs for these sizes; the first/last line of a block
// are trimmed (Trim.Both) so a single line's box equals its font metrics and the
// measured baselines are reproduced when text is centred in a master box.
// Letter spacing is 0 as in the SVGs.

private val MasterLineHeightStyle = LineHeightStyle(
    alignment = LineHeightStyle.Alignment.Center,
    trim = LineHeightStyle.Trim.Both,
)

private fun masterStyle(size: Int, lineHeight: Int, weight: FontWeight = FontWeight.Normal) =
    TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = 0.sp,
        lineHeightStyle = MasterLineHeightStyle,
    )

/** Installed by [PdfSignerTheme]; slots not listed keep the M3 baseline. */
val PdfSignerTypography = Typography(
    // 22 sp regular — app-bar title (S02 <text x='64' y='64' font-size='22'>), S01 headline.
    titleLarge = masterStyle(size = 22, lineHeight = 28),
    // 20 sp regular — sheet and dialog titles (S03 "Pen", S07 "Export": font-size='20').
    headlineSmall = masterStyle(size = 20, lineHeight = 26),
    // 14 sp regular — unselected pills, "Go to page:", S01 body captions, S05 radio labels,
    // S07 filename (font-size='14').
    titleSmall = masterStyle(size = 14, lineHeight = 20),
    // 16 sp regular — S06 "A-" / "A+" stepper labels (font-size='16').
    bodyLarge = masterStyle(size = 16, lineHeight = 24),
    // 15 sp regular — field text (S05 "Apt 5", S06 "Received, thanks!"), S07 option labels,
    // S06 "18 pt" (font-size='15').
    bodyMedium = masterStyle(size = 15, lineHeight = 20),
    // 13 sp regular — onSurfaceVariant captions: band, "Colour"/"Thickness"/"Country"/"Size",
    // S07 bottom caption (font-size='13').
    bodySmall = masterStyle(size = 13, lineHeight = 18),
    // 15 sp medium — pill button labels (font-size='15' font-weight='500').
    labelLarge = masterStyle(size = 15, lineHeight = 20, weight = FontWeight.Medium),
    // 12 sp regular — hint captions (S04 "Sign with your finger…", S07 option captions).
    labelMedium = masterStyle(size = 12, lineHeight = 16),
    // 11 sp regular — "PDF page" placeholder label, S06 item caption.
    labelSmall = masterStyle(size = 11, lineHeight = 16),
)

// Semantic names for the chrome. Each maps to the master role above.
val Typography.appBarTitle: TextStyle get() = titleLarge
val Typography.sheetTitle: TextStyle get() = headlineSmall
val Typography.body: TextStyle get() = titleSmall
val Typography.stepperLabel: TextStyle get() = bodyLarge
val Typography.fieldText: TextStyle get() = bodyMedium
val Typography.buttonLabel: TextStyle get() = labelLarge
val Typography.caption: TextStyle get() = bodySmall
val Typography.hint: TextStyle get() = labelMedium
val Typography.tiny: TextStyle get() = labelSmall

/** Selected pill label: 14 sp medium (S02 "Pen" font-weight='500'). */
val Typography.pillSelected: TextStyle get() = titleSmall.copy(fontWeight = FontWeight.Medium)

/**
 * FR-16 merged top bar (DESIGN_FR16 §4.1): filename 16 sp `onSurface` (baseline y 52) over
 * "Page 3 of 12" 12 sp `onSurfaceVariant` (baseline y 70). The line boxes are NOT trimmed
 * (unlike [masterStyle]) so the two-line block stacks at fixed 24 + 16 dp and its baselines land
 * on the master's — see [FullWidthDimensions.TitleBlockTop].
 */
val Typography.topBarTitle: TextStyle
    get() = masterStyle(size = 16, lineHeight = 24).copy(
        lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None),
    )

/** FR-16 top-bar subtitle: 12 sp, 16 dp untrimmed line box. */
val Typography.topBarSubtitle: TextStyle
    get() = masterStyle(size = 12, lineHeight = 16).copy(
        lineHeightStyle = LineHeightStyle(alignment = LineHeightStyle.Alignment.Center, trim = LineHeightStyle.Trim.None),
    )
