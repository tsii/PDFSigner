package de.ii.pdfsigner.ui.chrome

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import de.ii.pdfsigner.ui.theme.LandscapeDimensions
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerScrimColor
import de.ii.pdfsigner.ui.theme.PdfSignerShape

/**
 * Full-viewport scrim `rgba(0,0,0,0.32)` drawn on S03–S07 only (over the status
 * band and top bar too, as in the masters). Absent on S01, S02 and S04b.
 * With [onDismissRequest] the scrim swallows touches and reports taps.
 */
@Composable
fun Scrim(modifier: Modifier = Modifier, onDismissRequest: (() -> Unit)? = null) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(PdfSignerScrimColor)
            .then(
                if (onDismissRequest != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = null,
                        onClick = onDismissRequest,
                    )
                } else {
                    Modifier
                },
            ),
    )
}

/**
 * Standard bottom-sheet container of the masters: `surfaceContainerLow`, 28 dp
 * top corners with square bottom corners (the sheet runs edge-to-edge behind the
 * gesture inset), 32×4 dp drag handle 12 dp below the top edge in
 * `outlineVariant`. Content is top-aligned and never weighted: a weighted child
 * would grow the Column to the viewport's full height and cover the page
 * (ACC T13a F1).
 *
 * Height rule:
 * - With a master [minHeight] (S03 436, S04 616, S04b/S06 276) the sheet is exactly
 *   that tall while its content fits. The master's bottom slack is part of that
 *   height, so the sheet's top edge stays at the master's y whatever the text
 *   metrics round to and whatever the gesture inset measures (the inset is taken
 *   out of the slack). The sheet grows with the content only when the content needs
 *   more than [minHeight] (large font scale); the last control then ends at the
 *   gesture inset.
 * - Content-sized ([minHeight] = 0, S05): as tall as its content plus
 *   [bottomPadding] under the last control (the master's 18 dp above the IME).
 * - Content-sized ([minHeight] = 0, S05): as tall as its content plus
 *   [bottomPadding] under the last control (the master's 18 dp above the IME).
 * [navigationBarInset] adds the gesture inset inside the sheet (the sheet paints
 * behind it as in the masters) unless an IME covers it — ACC3 F7: the nav-bar inset
 * is EXCLUDED under a visible IME so the lifted sheet never double-pads (the S05
 * master keeps 18 dp between Done and the IME, not 18 + 24).
 *
 * In-tree (not a window): the scrim is a sibling drawn by [SheetOverlay], so
 * everything stays in one Compose hierarchy above the document surface.
 */
@Composable
fun PdfSignerSheet(
    modifier: Modifier = Modifier,
    minHeight: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    navigationBarInset: Boolean = true,
    paneTitle: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = minHeight)
            .background(colors.surfaceContainerLow, PdfSignerShape.sheet)
            .then(if (paneTitle != null) Modifier.semantics { this.paneTitle = paneTitle } else Modifier)
            .then(if (navigationBarInset) Modifier.windowInsetsPadding(WindowInsets.navigationBars.exclude(WindowInsets.ime)) else Modifier),
    ) {
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(top = PdfSignerDimensions.SheetHandleTop)
                .size(PdfSignerDimensions.SheetHandleWidth, PdfSignerDimensions.SheetHandleHeight)
                .background(colors.outlineVariant, PdfSignerShape.pill),
        )
        content()
        if (minHeight == 0.dp) {
            Spacer(Modifier.height(bottomPadding))
        }
    }
}

/**
 * Scrim + bottom-anchored sheet (S03–S06), full viewport. [belowSheet] hosts
 * what bounds the sheet from below in a matching state (S05: the system IME
 * area); it is empty in production where `imePadding` resizes the window.
 * S04b uses [scrim] = false: the placed signature stays directly draggable.
 *
 * ACC3 F7 (binding): the sheet column carries `imePadding` — with the real IME
 * open the sheet (and Done) lifts ABOVE it; the scrim stays full-viewport as in
 * the masters (the IME draws over it). Preview/matching renders have no IME inset
 * → geometry unchanged.
 */
@Composable
fun SheetOverlay(
    modifier: Modifier = Modifier,
    onDismissRequest: (() -> Unit)? = null,
    scrim: Boolean = true,
    /**
     * FR-7 (S06 ghost defect round): drawn ABOVE the scrim but BEFORE the sheet
     * column — the free-text placement ghost slots here. It stays above the
     * document scrim (the accepted S06_preview appearance, FR-5: the ghost is NOT
     * moved below the scrim and NOT hidden), while the sheet — an OPAQUE container
     * drawn after this slot — always paints over the ghost: the ghost can never
     * render inside the sheet's bounds, INCLUDING the IME-lifted bounds (imePadding
     * lifts the whole sheet column; it still draws after this slot).
     */
    overScrim: @Composable () -> Unit = {},
    belowSheet: @Composable () -> Unit = {},
    sheet: @Composable () -> Unit,
) {
    Box(modifier.fillMaxSize()) {
        if (scrim) Scrim(onDismissRequest = onDismissRequest)
        overScrim()
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .imePadding()
                .fillMaxWidth()
                // ACC4 R4: consume taps that hit no control on the sheet body. Without
                // pointer handling the sheet is not hit-testable, so a dead-area tap
                // (e.g. 12 dp below the dropdown) fell through to the sibling scrim's
                // full-viewport clickable and dismissed the sheet. Children still win
                // hit-testing (they sit above this node); only the scrim OUTSIDE the
                // sheet keeps dismissing.
                .pointerInput(onDismissRequest) { detectTapGestures { } },
        ) {
            sheet()
            belowSheet()
        }
    }
}

/**
 * Landscape side-sheet overlay (DR-11, accepted masters `S03/S04b_landscape_{light,dark}.svg`):
 * the full-viewport [Scrim] (S03) or none (S04b — the placement stays draggable), and
 * the sheet docked to the viewport's right edge — x 568–916 (348 wide, 38% ≤ the
 * rationale's 40% controls floor; the document keeps 520/916 = 57%), y 88–388
 * (300 tall), with the master path's 28 dp rounded LEFT corners
 * (`M916 412 V88 H596 Q568 88 568 116 V360 Q568 388 596 388 H916 Z`), the
 * 32×4 dp handle 12 dp below the sheet top, and content inset 24 dp (x 592).
 *
 * y-convention: the overlay slot is a direct child of the scaffold's full-screen
 * edge-to-edge root Box, so the sheet's top offset is the master's y 88 from the
 * SCREEN top (the status band 0–24 stays visible above the top bar 24–88).
 */
@Composable
fun SideSheetOverlay(
    modifier: Modifier = Modifier,
    onDismissRequest: (() -> Unit)? = null,
    scrim: Boolean = true,
    sheet: @Composable () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier.fillMaxSize()) {
        if (scrim) Scrim(onDismissRequest = onDismissRequest)
        Column(
            Modifier
                .align(Alignment.TopEnd)
                // The overlay slot is a DIRECT child of the scaffold's full-screen
                // (edge-to-edge) root Box — y here is from the screen top: the master's
                // sheet top 88 (RV R3 pass-1 P1: the -24 status subtraction wrongly
                // lifted the sheet over the top bar).
                .offset(y = LandscapeDimensions.SideSheetY)
                .width(LandscapeDimensions.SideSheetWidth)
                .height(LandscapeDimensions.SideSheetHeight)
                .background(
                    colors.surfaceContainerLow,
                    RoundedCornerShape(
                        topStart = LandscapeDimensions.SideSheetCornerRadius,
                        bottomStart = LandscapeDimensions.SideSheetCornerRadius,
                    ),
                )
                // Same dead-area consumption as the portrait overlay (ACC4 R4).
                .pointerInput(onDismissRequest) { detectTapGestures { } },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                Modifier
                    .padding(top = LandscapeDimensions.SideSheetHandleTop)
                    .size(PdfSignerDimensions.SheetHandleWidth, PdfSignerDimensions.SheetHandleHeight)
                    .background(colors.outlineVariant, PdfSignerShape.pill),
            )
            Column(
                // ACC R4 Group B iter-2: the CONTENT owns its insets (the portrait
                // content composables carry ContentInset 24; a second built-in pad
                // doubled it to 48 and shrank the button pair to 120 dp).
                Modifier
                    .fillMaxWidth()
                    .imePadding(),
            ) {
                sheet()
            }
        }
    }
}
