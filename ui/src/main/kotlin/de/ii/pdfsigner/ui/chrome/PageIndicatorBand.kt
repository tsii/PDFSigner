package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.caption

/**
 * Page-indicator band of the masters (y 88–124, 36 dp, `surfaceContainerLow`,
 * "Page 3 of 12" 13 sp `onSurfaceVariant` centred). Drawn on S02/S04b/S06/S07
 * only; absent on S01/S03/S04/S05 — callers decide.
 *
 * [onClick] turns the band into the page-jump affordance on screens that have no
 * bottom bar (S04b/S06/S07); with a null [onClick] the band is a plain indicator.
 */
@Composable
fun PageIndicatorBand(
    page: Int,
    pageCount: Int,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(PdfSignerDimensions.BandHeight)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .then(
                if (onClick != null) {
                    Modifier.clickable(role = Role.Button, onClick = onClick)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = stringResource(R.string.ps_page_of, page, pageCount),
            style = MaterialTheme.typography.caption,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
