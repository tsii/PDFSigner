package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.appBarTitle
import de.ii.pdfsigner.ui.theme.topBarSubtitle
import de.ii.pdfsigner.ui.theme.topBarTitle

/**
 * Per-screen top-bar action set (DESIGN_COMPARISON_BRIEF §Per-screen chrome):
 * - [TitleOnly]          S01: "PDF Signer" title at x 16, no back/share/overflow.
 * - [BackOverflow]       S03, S04, S05, S07: back + overflow, title at x 64.
 * - [BackShareOverflow]  S02, S04b, S06: back + share + overflow, title at x 64.
 * - FR-16: every portrait document screen renders the merged bar ([PdfSignerSlimTopBar]) with
 *   the "Page N of M" subtitle; this enum still selects the action set.
 */
enum class PdfSignerTopBarChrome(val back: Boolean, val share: Boolean, val overflow: Boolean) {
    TitleOnly(back = false, share = false, overflow = false),
    BackOverflow(back = true, share = false, overflow = true),
    BackShareOverflow(back = true, share = true, overflow = true),
}

/**
 * Top app bar of the masters (y 24–88, 64 dp, `surfaceContainerLow`), title
 * 22 sp `onSurface` with its baseline at y 64 (centred in the bar), 48 dp icon
 * targets at x 8 / 304 / 356, 4 dp between share and overflow and 4 dp below the
 * bar top (y 28–76: the 24 dp glyphs are centred at y 52, not at the bar centre
 * 56 — master `<g transform='translate(20,40)'>`, ACC T13a F4). The overflow
 * target opens [PdfSignerOverflowMenu]; the menu state lives here.
 *
 * Status-bar inset is the caller's (screens pad the status bar; the masters'
 * y 0–24 band is system-owned).
 */
@Composable
fun PdfSignerTopBar(
    title: String,
    chrome: PdfSignerTopBarChrome,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onShare: () -> Unit = {},
    onMenuItem: (OverflowMenuItem) -> Unit = {},
    /**
     * Landscape (DR-11, S02/S04b masters): the page indicator ("Page 3 of 12")
     * centers in the bar (text x 458 = 916/2, baseline 66) when the portrait band is
     * replaced by the landscape layout. Portrait keeps the band — pass null there.
     */
    pageIndicator: Pair<Int, Int>? = null,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    // Master placement of the icon targets: top-aligned 4 dp below the bar top.
    val targetTop = Modifier.padding(top = PdfSignerDimensions.TopBarIconTargetTop)
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
        Box(modifier.fillMaxWidth().height(PdfSignerDimensions.TopBarHeight)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(PdfSignerDimensions.TopBarHeight)
                    .background(colors.surfaceContainerLow),
                verticalAlignment = Alignment.Top,
            ) {
            if (chrome.back) {
                Spacer(Modifier.width(PdfSignerDimensions.TopBarEdgeInset))
                PdfSignerIconButton(
                    icon = PdfSignerIcons.Back,
                    contentDescription = stringResource(R.string.ps_action_back),
                    onClick = onBack,
                    modifier = targetTop,
                )
                // Title at x 64: 8 dp after the 48 dp back target (56 → 64).
                Spacer(Modifier.width(PdfSignerDimensions.TopBarTitleInsetWithBack - PdfSignerDimensions.TopBarEdgeInset - PdfSignerDimensions.TopBarIconTarget))
            } else {
                Spacer(Modifier.width(PdfSignerDimensions.TopBarTitleInset))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.appBarTitle,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .align(Alignment.CenterVertically),
            )
            if (chrome.share) {
                PdfSignerIconButton(
                    icon = PdfSignerIcons.Share,
                    contentDescription = stringResource(R.string.ps_action_share),
                    onClick = onShare,
                    modifier = targetTop,
                )
            }
            if (chrome.overflow) {
                if (chrome.share) Spacer(Modifier.width(PdfSignerDimensions.TopBarActionGap))
                Box(Modifier.padding(top = PdfSignerDimensions.TopBarIconTargetTop)) {
                    PdfSignerIconButton(
                        icon = PdfSignerIcons.MoreVert,
                        contentDescription = stringResource(R.string.ps_action_more),
                        onClick = { menuExpanded = true },
                    )
                    PdfSignerOverflowMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                        onItemClick = { menuExpanded = false; onMenuItem(it) },
                    )
                }
                Spacer(Modifier.width(PdfSignerDimensions.TopBarEdgeInset))
            }
            }
            pageIndicator?.let { (page, pageCount) ->
                Text(
                    text = stringResource(R.string.ps_page_of, page, pageCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
    }
}

/**
 * FR-16 merged top bar (DESIGN_FR16 §4.1; frozen masters `S02_fullwidth_{light,dark}.svg`):
 * y 24–80 (56 dp) whose `surfaceContainerLow` fill runs edge-to-edge BEHIND the status band,
 * with a 40 % → 0 black scrim over the status inset (status glyphs keep ≥ 4.5:1, Q4 — no
 * interactive element in 0–24). Two-line title block at x 64 (filename 16 sp `onSurface`,
 * baseline y 52; "Page 3 of 12" 12 sp `onSurfaceVariant`, baseline y 70; max w 232, 8 dp clear
 * of the share target), 48 dp icon targets at x 8 / 304 / 356, 4 dp below the bar top (the 24 dp
 * glyphs centre at y 52 — the S02 quirk, ACC T13a F4). The 22 sp headline is demoted to 16 sp:
 * the page, not the filename, is the hero. TalkBack: title + page position merge into ONE node
 * (UX_FR16 A2). [modifier] carries the scaffold's transient-hide alpha (C2/C3).
 *
 * The pre-FR-16 64 dp [PdfSignerTopBar] stays for S01 and the landscape layout (G8).
 */
@Composable
fun PdfSignerSlimTopBar(
    title: String,
    subtitle: String,
    chrome: PdfSignerTopBarChrome,
    modifier: Modifier = Modifier,
    menuItems: List<OverflowMenuItem> = OverflowMenuItem.Default,
    onBack: () -> Unit = {},
    onShare: () -> Unit = {},
    onMenuItem: (OverflowMenuItem) -> Unit = {},
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val colors = MaterialTheme.colorScheme
    // Live status-bar inset (24 dp on the master frame): the bar draws behind it.
    val statusInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val targetTop = Modifier.padding(top = FullWidthDimensions.TopBarIconTargetTop)
    CompositionLocalProvider(LocalContentColor provides colors.onSurface) {
        Box(
            modifier
                .fillMaxWidth()
                .height(statusInset + FullWidthDimensions.TopBarHeight),
        ) {
            Box(Modifier.fillMaxSize().background(colors.surfaceContainerLow))
            // Status scrim: black 40 % at the top edge fading to transparent at the bar top
            // (master <linearGradient id='scrim'> over y 0–24).
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(statusInset)
                    .drawBehind {
                        drawRect(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = FullWidthDimensions.StatusScrimAlpha),
                                    Color.Transparent,
                                ),
                            ),
                        )
                    },
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = statusInset)
                    .height(FullWidthDimensions.TopBarHeight),
                verticalAlignment = Alignment.Top,
            ) {
                if (chrome.back) {
                    Spacer(Modifier.width(PdfSignerDimensions.TopBarEdgeInset))
                    PdfSignerIconButton(
                        icon = PdfSignerIcons.Back,
                        contentDescription = stringResource(R.string.ps_action_back),
                        onClick = onBack,
                        modifier = targetTop,
                    )
                    Spacer(Modifier.width(FullWidthDimensions.TitleInset - PdfSignerDimensions.TopBarEdgeInset - PdfSignerDimensions.TopBarIconTarget))
                } else {
                    Spacer(Modifier.width(PdfSignerDimensions.TopBarTitleInset))
                }
                Column(
                    Modifier
                        .weight(1f)
                        .padding(top = FullWidthDimensions.TitleBlockTop, end = PdfSignerDimensions.TopBarActionGap * 2)
                        // A2: title (+ page position) is ONE TalkBack node.
                        .semantics(mergeDescendants = true) {},
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.topBarTitle,
                        color = colors.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.topBarSubtitle,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (chrome.share) {
                    PdfSignerIconButton(
                        icon = PdfSignerIcons.Share,
                        contentDescription = stringResource(R.string.ps_action_share),
                        onClick = onShare,
                        modifier = targetTop,
                    )
                }
                if (chrome.overflow) {
                    if (chrome.share) Spacer(Modifier.width(PdfSignerDimensions.TopBarActionGap))
                    Box(Modifier.padding(top = FullWidthDimensions.TopBarIconTargetTop)) {
                        PdfSignerIconButton(
                            icon = PdfSignerIcons.MoreVert,
                            contentDescription = stringResource(R.string.ps_action_more),
                            onClick = { menuExpanded = true },
                        )
                        PdfSignerOverflowMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false },
                            onItemClick = { menuExpanded = false; onMenuItem(it) },
                            items = menuItems,
                        )
                    }
                    Spacer(Modifier.width(PdfSignerDimensions.TopBarEdgeInset))
                }
            }
        }
    }
}
