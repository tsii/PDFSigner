package de.ii.pdfsigner.ui.document

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.theme.PDFSignerTheme

/**
 * Compose host for the document surface (T3: REAL engine wiring seam).
 *
 * With a [document] (handed over by the system via an ACTION_VIEW `application/pdf`
 * intent — T13 adds the full picker/share-in UI), the surface attaches the real
 * platform-renderer tile source (OW-21) with the document's page geometry (page count +
 * MediaBoxes via the T2R load API). Without one, the route shows the empty state.
 *
 * The page indicator consumes the surface's [DocumentSurface.onPageChanged] hook
 * (D-F1-multipage quick-jump observation).
 */
@Composable
fun DocumentRoute(
    document: RealDocumentSession?,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.document_surface_description)
    var currentPage by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableStateOf(0) }

    Box(modifier = modifier.fillMaxSize()) {
        if (document != null) {
            // A new session (new intent/document) rebuilds the embedded view — the
            // surface attaches exactly one (source, geometry) pair per document.
            key(document) {
                AndroidView(
                    factory = { context ->
                        DocumentSurface(context).also { surface ->
                            surface.onPageChanged = { page, count ->
                                currentPage = page
                                pageCount = count
                            }
                            surface.attach(document.tileSource, document.mediaBoxes)
                        }
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .semantics { contentDescription = description },
                )
            }
        } else {
            Text(
                text = stringResource(R.string.no_document_open),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(24.dp),
            )
        }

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
    // No real document in the tooling preview: the empty state (renders no PDF).
    PDFSignerTheme {
        DocumentRoute(document = null)
    }
}
