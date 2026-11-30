package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import de.ii.pdfsigner.ui.R
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.appBarTitle

/**
 * Per-screen top-bar action set (DESIGN_COMPARISON_BRIEF §Per-screen chrome):
 * - [TitleOnly]          S01: "PDF Signer" title at x 16, no back/share/overflow.
 * - [BackOverflow]       S03, S04, S05, S07: back + overflow, title at x 64.
 * - [BackShareOverflow]  S02, S04b, S06: back + share + overflow, title at x 64.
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
