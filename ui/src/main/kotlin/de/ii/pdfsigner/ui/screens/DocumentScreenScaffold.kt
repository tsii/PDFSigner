package de.ii.pdfsigner.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import android.provider.Settings
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.chrome.OverflowMenuItem
import de.ii.pdfsigner.ui.chrome.PdfSignerSlimTopBar
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBar
import de.ii.pdfsigner.ui.chrome.PdfSignerTopBarChrome
import de.ii.pdfsigner.ui.chrome.ZoomChip
import de.ii.pdfsigner.ui.placeholder.FullWidthPlaceholderPage
import de.ii.pdfsigner.ui.placeholder.PlaceholderPage
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import de.ii.pdfsigner.ui.theme.LandscapeDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import kotlinx.coroutines.delay

/**
 * FR-7 (S06 ghost defect round): the DOCUMENT window's bounds in root px — the page
 * frame's rect (FR-16: x 0 / y status+64, 412×628 in the portrait masters — the viewport
 * y 80–716 minus the 8 dp breathing gap), reported by [DocumentScreenScaffold] via
 * `onGloballyPositioned`. The S06 placement ghost slots into a box offset+clipped to this
 * rect: its PAGE-WINDOW-relative offsets (the surface view's coordinate space — the SAME space
 * the final item overlay renders in) land exactly where the final item lands, and the ghost can
 * never paint outside the document window (e.g. over the S06 sheet, FR-7). `null` until the
 * first layout pass reports the window.
 */
val LocalDocumentPageWindow = staticCompositionLocalOf<Rect?> { null }

/**
 * Common frame of every document screen (S02–S07, S04b).
 *
 * Portrait (FR-16, reports/DESIGN_FR16.md §4 — binding; frozen masters
 * `S02_fullwidth_{light,dark}.svg`): the merged 56 dp top bar drawn edge-to-edge behind the
 * status band (back + filename 16 sp + "Page N of M" 12 sp subtitle + share + overflow), an
 * 8 dp breathing gap, the FULL-BLEED page window (x 0–412; 628 dp tall on the 916 dp frame =
 * the 582 dp page + the 46 dp next-page peep) that takes every vertical pixel between the bar
 * and the dock slot, and the 176 dp dock slot ([bottomBar] on S02; `surface` on the sheet
 * screens, which cover it). The SAME window in every mode: the page never moves or rescales
 * between Browse and S03–S08 (G3/G4 — the tapped widget stays under the auto-pan and the
 * ghost). The page window's [LocalDocumentPageWindow] is the one rect the S06 ghost slots into.
 *
 * Landscape (DR-11, accepted master set `S02/S03/S04b_landscape_{light,dark}.svg`,
 * 916×412 — unchanged by FR-16, G8): the 64 dp bar with the page indicator centred in it
 * ([landscapePageIndicator]), the page window at (24, 104) sized [landscapePageWidth]×268
 * (S02 620 = 68%; S03/S04b 520 = 57% — both ≥ the rationale's 55% floor), and the
 * [bottomBar] slot as the right-side rail region (x 660–916 — ≤40% controls floor).
 *
 * Transient chrome (UX_FR16 C2/C3/A5): [chromeHidden] fades the top bar and the dock slot to
 * alpha 0 (250 ms; 200 ms after settle on the way back; a snap when the system animator is
 * disabled) WITHOUT changing the layout — the page window keeps its size (no variant B), and a
 * fully hidden bar is inert (no touch, no TalkBack node). [zoomPercent] (S02 only) hosts the
 * transient zoom-% chip over the page window.
 */
@Composable
internal fun DocumentScreenScaffold(
    fileName: String,
    chrome: PdfSignerTopBarChrome,
    page: Int,
    pageCount: Int,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onMenuItem: (OverflowMenuItem) -> Unit,
    modifier: Modifier = Modifier,
    menuItems: List<OverflowMenuItem> = OverflowMenuItem.Default,
    landscapePageIndicator: Boolean = true,
    bottomBar: (@Composable () -> Unit)? = null,
    chromeHidden: Boolean = false,
    zoomPercent: Int? = null,
    /**
     * `true` when [pageContent] is a LIVE document surface: in portrait it then owns the WHOLE
     * page window (628 dp) and renders the page, the FR-16 outline + drop shadow and the
     * next-page peep itself (app tier). `false` (design previews): the master's page card
     * ([de.ii.pdfsigner.ui.placeholder.FullWidthPlaceholderPage]) frames the sample content.
     */
    livePageContent: Boolean = false,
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
                val subtitle = androidx.compose.ui.res.stringResource(de.ii.pdfsigner.ui.R.string.ps_page_of, page, pageCount)
                val chromeAlpha = rememberChromeAlpha(chromeHidden)
                Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                    // y 0–80: the bar's fill runs behind the status band (40 % scrim over it).
                    PdfSignerSlimTopBar(
                        title = fileName,
                        subtitle = subtitle,
                        chrome = chrome,
                        onBack = onBack,
                        onShare = onShare,
                        onMenuItem = onMenuItem,
                        menuItems = menuItems,
                        modifier = Modifier.chromeAlpha(chromeAlpha),
                    )
                    // y 80–88: the breathing gap (`surface` shows through).
                    Spacer(Modifier.height(FullWidthDimensions.PageTopGap))
                    // y 88–716 on the master frame: the full-bleed page window (628 dp). Its size is
                    // the same in every portrait mode (G3/G4), it is clipped (FR-7 slot / DR-10)
                    // and it reports its live bounds for the overlay-tier ghost.
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clipToBounds()
                            .onGloballyPositioned { coords -> pageWindow.value = coords.boundsInRoot() },
                    ) {
                        if (livePageContent) {
                            pageContent()
                        } else {
                            FullWidthPlaceholderPage(content = pageContent)
                        }
                        pageOverlay()
                        if (zoomPercent != null) {
                            ZoomChipHost(zoomPercent, Modifier.align(Alignment.TopCenter))
                        }
                    }
                    // y 716–892: the dock slot — the S02 dock, or plain `surface` under a sheet.
                    Box(Modifier.fillMaxWidth().height(FullWidthDimensions.DockHeight).chromeAlpha(chromeAlpha)) {
                        bottomBar?.invoke()
                    }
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
                        pageIndicator = if (landscapePageIndicator) page to pageCount else null,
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
                        if (zoomPercent != null) {
                            ZoomChipHost(zoomPercent, Modifier.align(Alignment.TopCenter))
                        }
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

/**
 * UX_FR16 C2/C3/A5: 250 ms fade out while a two-pointer gesture hides the chrome; 200 ms after
 * settle a 250 ms fade back (≤ 450 ms after the last pointer lifts). With the system animator
 * disabled (reduced motion) both transitions snap.
 */
@Composable
private fun rememberChromeAlpha(hidden: Boolean): Float {
    val reducedMotion = rememberReducedMotion()
    val alpha = remember { Animatable(1f) }
    LaunchedEffect(hidden, reducedMotion) {
        if (hidden) {
            if (reducedMotion) alpha.snapTo(0f) else alpha.animateTo(0f, tween(FullWidthDimensions.ChromeFadeMs))
        } else {
            delay(FullWidthDimensions.ChromeReturnDelayMs)
            if (reducedMotion) alpha.snapTo(1f) else alpha.animateTo(1f, tween(FullWidthDimensions.ChromeFadeMs))
        }
    }
    return alpha.value
}

/** The system's animator-disabled setting (Settings.Global.ANIMATOR_DURATION_SCALE == 0). */
@Composable
private fun rememberReducedMotion(): Boolean {
    val context = LocalContext.current
    return remember(context) {
        try {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        } catch (_: Exception) {
            false
        }
    }
}

/**
 * The chrome's transient visibility: the graphics alpha, plus — once fully hidden — an inert
 * node (no touch reaches the bar's controls, no TalkBack node stays focusable). No tap is ever
 * consumed to bring the chrome back (C3): the blocker only swallows taps aimed at invisible
 * controls; the page window is a sibling and keeps every event of its own.
 */
private fun Modifier.chromeAlpha(alpha: Float): Modifier {
    val base = graphicsLayer { this.alpha = alpha }
    if (alpha > 0.01f) return base
    return base
        .clearAndSetSemantics { }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
        }
}

/**
 * UX_FR16 Z5: the zoom-% chip shows for 1.5 s after every zoom CHANGE (never on scroll, never
 * for the initial fit — the first value seen is the rest state). Each new value restarts the
 * timer. Display-only.
 */
@Composable
private fun ZoomChipHost(zoomPercent: Int, modifier: Modifier = Modifier) {
    var visible by remember { mutableStateOf(false) }
    var seenFirst by remember { mutableStateOf(false) }
    LaunchedEffect(zoomPercent) {
        if (!seenFirst) {
            seenFirst = true
            return@LaunchedEffect
        }
        visible = true
        delay(FullWidthDimensions.ZoomChipDurationMs)
        visible = false
    }
    if (visible) {
        ZoomChip(percent = zoomPercent, modifier = modifier.padding(top = FullWidthDimensions.ZoomChipTop))
    }
}
