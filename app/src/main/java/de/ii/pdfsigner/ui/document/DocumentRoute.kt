package de.ii.pdfsigner.ui.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import de.ii.pdfsigner.R
import de.ii.pdfsigner.ui.document.fake.FakeDocumentPages
import de.ii.pdfsigner.ui.document.fake.FakeTileSource
import de.ii.pdfsigner.ui.theme.PDFSignerTheme

/**
 * Compose host for the document surface.
 *
 * T3R: the surface is a real tiled multi-page view (pan/zoom/fling + quick page
 * jump) fed by the deterministic FAKE page provider until the engine lane (T2R)
 * supplies a real TileSource. The page indicator consumes the surface's
 * [DocumentSurface.onPageChanged] hook (D-F1-multipage quick-jump observation).
 */
@Composable
fun DocumentRoute(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.document_surface_description)
    var currentPage by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(0) }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            factory = { context ->
                DocumentSurface(context).also { surface ->
                    surface.onPageChanged = { page, count ->
                        currentPage = page
                        pageCount = count
                    }
                    surface.attach(FakeTileSource(), FakeDocumentPages.MEDIA_BOXES)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                .semantics { contentDescription = description },
        )

        if (pageCount > 0) {
            Text(
                text = stringResource(R.string.page_indicator, currentPage + 1, pageCount),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun DocumentRoutePreview() {
    PDFSignerTheme {
        DocumentRoute()
    }
}
