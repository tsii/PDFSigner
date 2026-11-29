package de.ii.pdfsigner.ui.document

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.viewinterop.AndroidView
import de.ii.pdfsigner.R
import de.ii.pdfsigner.ui.theme.PDFSignerTheme

/**
 * Compose host for the document surface.
 *
 * Embeds the plain-Android [DocumentSurface] via `AndroidView`. At T1 the
 * surface is empty; T2 (document load) and T3 (tiled rendering) fill it.
 * The view is created once per composition (`factory`); later tasks add an
 * `update` block for state hand-off.
 */
@Composable
fun DocumentRoute(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.document_surface_description)
    AndroidView(
        factory = ::DocumentSurface,
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = description },
    )
}

@Preview(showBackground = true)
@Composable
private fun DocumentRoutePreview() {
    PDFSignerTheme {
        DocumentRoute()
    }
}
