package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerShape

/**
 * Dialog container of S07: full-viewport scrim, then a 340×392 dp
 * `surfaceContainerHigh` surface with 28 dp corners, inset 36 dp all round with
 * its top at y 240 (216 dp below the 24 dp status band). In-tree like the sheets
 * so geometry is exact and nothing leaves the Compose hierarchy.
 */
@Composable
fun PdfSignerDialog(
    modifier: Modifier = Modifier,
    onDismissRequest: (() -> Unit)? = null,
    paneTitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize()) {
        Scrim(onDismissRequest = onDismissRequest)
        Surface(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = PdfSignerDimensions.DialogTopBelowStatusBar)
                .padding(horizontal = PdfSignerDimensions.DialogInset)
                .fillMaxWidth()
                .height(PdfSignerDimensions.DialogHeight)
                .then(if (paneTitle != null) Modifier.semantics { this.paneTitle = paneTitle } else Modifier),
            shape = PdfSignerShape.dialog,
            color = colors.surfaceContainerHigh,
            contentColor = colors.onSurface,
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
        ) {
            Column(content = content)
        }
    }
}
