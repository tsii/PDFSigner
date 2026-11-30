package de.ii.pdfsigner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PageIndicatorBand
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBar
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.placeholder.PlaceholderPage
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions

/**
 * Common frame of every document screen (S02–S07, S04b): `surface` window
 * background (also behind the status bar), the top bar 64 dp below the status
 * inset, the optional page-indicator band, and the PDF page frame at y 140
 * (52 dp below the top bar, band included), x 36, 340×480. The S02 bottom bar
 * and scrim/sheet overlays are slots so each screen shows exactly its master's
 * chrome.
 */
@Composable
internal fun DocumentScreenScaffold(
    fileName: String,
    chrome: PdfSignerTopBarChrome,
    showBand: Boolean,
    page: Int,
    pageCount: Int,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onMenuItem: (OverflowMenuItem) -> Unit,
    modifier: Modifier = Modifier,
    onBandClick: (() -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    pageOverlay: @Composable BoxScope.() -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    pageContent: @Composable BoxScope.() -> Unit = {},
) {
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().statusBarsPadding()) {
            PdfSignerTopBar(
                title = fileName,
                chrome = chrome,
                onBack = onBack,
                onShare = onShare,
                onMenuItem = onMenuItem,
            )
            if (showBand) {
                PageIndicatorBand(page = page, pageCount = pageCount, onClick = onBandClick)
            }
            Spacer(
                Modifier.height(
                    PdfSignerDimensions.PageTopBelowTopBar - (if (showBand) PdfSignerDimensions.BandHeight else 0.dp),
                ),
            )
            Box(Modifier.padding(horizontal = PdfSignerDimensions.PageHorizontalInset)) {
                PlaceholderPage(content = pageContent)
                pageOverlay()
            }
        }
        bottomBar?.let { bar ->
            Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { bar() }
        }
        overlay()
    }
}
