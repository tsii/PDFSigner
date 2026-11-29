package de.ii.pdfsigner.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable

/**
 * Material 3 theme of PDF Signer: colour roles, type scale and shapes measured
 * from the approved screen masters (docs/design), plus the content palette
 * (page surface, ink) via [PdfSignerTheme.palette].
 *
 * Chrome is flat: no tonal elevation anywhere (the masters draw no shadows).
 */
@Composable
fun PdfSignerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) PdfSignerDarkColorScheme else PdfSignerLightColorScheme
    val palette = if (darkTheme) PdfSignerDarkPalette else PdfSignerLightPalette
    CompositionLocalProvider(LocalPdfSignerPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PdfSignerTypography,
            shapes = PdfSignerShapes,
            content = content,
        )
    }
}

object PdfSignerTheme {
    /** Content colours that are not Material roles (page surface, ink). */
    val palette: PdfSignerPalette
        @Composable @ReadOnlyComposable get() = LocalPdfSignerPalette.current
}
