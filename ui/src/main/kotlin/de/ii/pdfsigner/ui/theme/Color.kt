package de.ii.pdfsigner.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

// Material 3 colour roles measured from the approved screen masters
// (docs/design/*_light.svg / *_dark.svg, baseline 54b6890; DESIGN_COMPARISON_BRIEF
// §Colour roles). Every literal below is an SVG fill/stroke value; the token
// table in reports/T13a.md names the measuring element per role. Roles the
// masters never draw (secondary, error, surfaceContainer, ...) keep the M3
// baseline defaults that lightColorScheme()/darkColorScheme() install — the
// masters use exactly that baseline palette.

/** Light theme (every `*_light.svg`). */
val PdfSignerLightColorScheme = lightColorScheme(
    primary = Color(0xFF6750A4),              // S02 filled "Go" button
    onPrimary = Color(0xFFFFFFFF),            // S02 "Go" label
    primaryContainer = Color(0xFFEADDFF),     // S02 selected "Pen" pill
    onPrimaryContainer = Color(0xFF21005D),   // S02 "Pen" label
    surface = Color(0xFFFEF7FF),              // S02 viewport + status band
    onSurface = Color(0xFF1D1B20),            // S02 app-bar title
    onSurfaceVariant = Color(0xFF49454F),     // S02 band "Page 3 of 12"
    surfaceContainerLow = Color(0xFFF7F2FA),  // S02 app bar, band, bottom bar; S03 sheet
    surfaceContainerHigh = Color(0xFFECE6F0), // S07 dialog container
    surfaceContainerHighest = Color(0xFFE6E0E9), // S02 unselected pills, slider inactive track
    outline = Color(0xFF79747E),              // S02 outlined page-jump field, outlined buttons
    outlineVariant = Color(0xFFCAC4D0),       // S02 page frame stroke, sheet drag handle
)

/** Dark theme (every `*_dark.svg`). */
val PdfSignerDarkColorScheme = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    onPrimary = Color(0xFF381E72),
    primaryContainer = Color(0xFF4F378B),
    onPrimaryContainer = Color(0xFFEADDFF),
    surface = Color(0xFF141218),
    onSurface = Color(0xFFE6E0E9),
    onSurfaceVariant = Color(0xFFCAC4D0),
    surfaceContainerLow = Color(0xFF1D1B20),
    surfaceContainerHigh = Color(0xFF2B2930),
    surfaceContainerHighest = Color(0xFF37343E),
    outline = Color(0xFF938F99),
    outlineVariant = Color(0xFF49454F),
)

/**
 * Full-viewport scrim, `rgba(0,0,0,0.32)` in both themes (S03–S07
 * `<rect x='0' y='0' width='412' height='916' fill='rgba(0,0,0,0.32)'>`).
 */
val PdfSignerScrimColor: Color = Color.Black.copy(alpha = 0.32f)

/** Pen-ink blue `#1D4ED8`: page content, identical in both themes (S04 stroke). */
val InkBlue: Color = Color(0xFF1D4ED8)

/**
 * Content colours that are not Material roles: the PDF page surface, the ink colour and the
 * page card's drop-shadow alpha (FR-16: 0.18 light / 0.45 dark, DESIGN_FR16 §4.2). Page:
 * `#FFFFFF` light / `#2B2930` dark (S02 page frame fill).
 */
@Immutable
data class PdfSignerPalette(val page: Color, val ink: Color, val pageShadowAlpha: Float = 0.18f)

val PdfSignerLightPalette = PdfSignerPalette(page = Color(0xFFFFFFFF), ink = InkBlue)
val PdfSignerDarkPalette = PdfSignerPalette(page = Color(0xFF2B2930), ink = InkBlue, pageShadowAlpha = 0.45f)

val LocalPdfSignerPalette = staticCompositionLocalOf { PdfSignerLightPalette }
