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
import androidx.compose.foundation.layout.offset
import android.content.res.Configuration
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import de.ii.pdfsigner.ui.theme.LandscapeDimensions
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
 * FR-7 (S06 ghost defect round): the DOCUMENT window's bounds in root px — the page
 * frame's rect (x 36 / y status+116, 340×480 in the portrait masters), reported by
 * [DocumentScreenScaffold] via `onGloballyPositioned`. The S06 placement ghost slots
 * into a box offset+clipped to this rect: its PAGE-WINDOW-relative offsets (the
 * surface view's coordinate space — the SAME space the final item overlay renders
 * in) land exactly where the final item lands, and the ghost can never paint
 * outside the document window (e.g. over the S06 sheet, FR-7). `null` until the
 * first layout pass reports the window.
 */
val LocalDocumentPageWindow = staticCompositionLocalOf<Rect?> { null }

/**
 * Common frame of every document screen (S02–S07, S04b): `surface` window
 * background (also behind the status bar), the top bar 64 dp below the status
 * inset, the optional page-indicator band, and the PDF page frame at y 140
 * (52 dp below the top bar, band included), x 36, 340×480. The S02 bottom bar
 * and scrim/sheet overlays are slots so each screen shows exactly its master's
 * chrome.
 *
 * Landscape (DR-11, accepted master set `S02/S03/S04b_landscape_{light,dark}.svg`,
 * 916×412): the page window sits at (24, 104) sized [landscapePageWidth]×268
 * (S02 620 = 68%; S03/S04b 520 = 57% — both ≥ the rationale's 55% floor); the
 * page indicator centers in the TOP BAR (no band); the [bottomBar] slot renders
 * as the right-side rail region (x 660–916 — the S02 rail; ≤40% controls floor).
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
    landscapePageWidth: Dp = LandscapeDimensions.S02PageWidth,
    pageOverlay: @Composable BoxScope.() -> Unit = {},
    overlay: @Composable BoxScope.() -> Unit = {},
    pageContent: @Composable BoxScope.() -> Unit = {},
) {
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // FR-7: the live page-window bounds (root px) — provided to every slot below so
    // overlay-tier ghosts can slot+clip into the document window.
    val pageWindow = remember { mutableStateOf<Rect?>(null) }
    Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        CompositionLocalProvider(LocalDocumentPageWindow provides pageWindow.value) {
            if (!landscape) {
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
                        PlaceholderPage(
                            modifier = Modifier.onGloballyPositioned { coords ->
                                pageWindow.value = coords.boundsInRoot()
                            },
                            content = pageContent,
                        )
                        pageOverlay()
                    }
                }
                bottomBar?.let { bar ->
                    Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) { bar() }
                }
                overlay()
            } else {
                // Landscape (DR-11): window top y 104 = status 24 + top bar 64 + gap 16.
                Column(Modifier.fillMaxWidth().statusBarsPadding()) {
                    PdfSignerTopBar(
                        title = fileName,
                        chrome = chrome,
                        onBack = onBack,
                        onShare = onShare,
                        onMenuItem = onMenuItem,
                        pageIndicator = if (showBand) page to pageCount else null,
                    )
                    Spacer(Modifier.height(LandscapeDimensions.PageWindowY - PdfSignerDimensions.MasterStatusBar - PdfSignerDimensions.TopBarHeight))
                    Box(Modifier.padding(horizontal = LandscapeDimensions.PageWindowX)) {
                        PlaceholderPage(
                            width = landscapePageWidth,
                            height = LandscapeDimensions.PageWindowHeight,
                            modifier = Modifier.onGloballyPositioned { coords ->
                                pageWindow.value = coords.boundsInRoot()
                            },
                            content = pageContent,
                        )
                        pageOverlay()
                    }
                }
                // The S02 rail region: right edge, top = window top (y 88 − status 24).
                bottomBar?.let { bar ->
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset(y = LandscapeDimensions.RailY - PdfSignerDimensions.MasterStatusBar)
                            .statusBarsPadding(),
                    ) { bar() }
                }
                overlay()
            }
        }
    }
}
