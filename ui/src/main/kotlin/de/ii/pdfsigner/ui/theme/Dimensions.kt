package de.ii.pdfsigner.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Geometry measured from the approved masters (docs/design, 412×916 dp, baseline
 * 54b6890; per-screen chrome truth: DESIGN_COMPARISON_BRIEF 36e2441). Every
 * constant cites the SVG element it was taken from. Chrome and screen skeletons
 * compose from these values; nothing here is business state.
 */
object PdfSignerDimensions {
    // ---- Viewport and exempt system surfaces (brief §Insets) ------------------------
    /** Master viewport width. */
    val ViewportWidth = 412.dp

    /** Master viewport height. */
    val ViewportHeight = 916.dp

    /** Master status band y 0–24 (system-owned; the app paints `surface` behind it). */
    val MasterStatusBar = 24.dp

    /** Master gesture inset y 892–916 (system-owned; sheets run behind it, the S02 bar ends above it). */
    val MasterGestureInset = 24.dp

    // ---- Top app bar: S02 <rect x='0' y='24' width='412' height='64'> ----------------
    /** App bar height, 64 dp on every screen. */
    val TopBarHeight = 64.dp

    /** Icon touch targets: back x 8–56, share x 304–352, overflow x 356–404 (48 dp squares). */
    val TopBarIconTarget = 48.dp

    /**
     * Icon targets start 4 dp below the bar top (y 28–76 in the bar y 24–88), so the 24 dp glyph is
     * centred at y 52, 4 dp above the bar's centre (S02 `<rect x='8' y='28' width='48' height='48'>`,
     * `<g transform='translate(20,40)'>`; the same y on every document screen). The title stays
     * centred in the bar (baseline 64). ACC T13a F4.
     */
    val TopBarIconTargetTop = 4.dp

    /** First target starts 8 dp from the start edge; last target ends 8 dp before the end edge. */
    val TopBarEdgeInset = 8.dp

    /** 4 dp between the share and overflow targets (352 → 356). */
    val TopBarActionGap = 4.dp

    /** S01 title x 16 (title-only bar). */
    val TopBarTitleInset = 16.dp

    /** S02 title x 64: 8 dp after the 48 dp back target. */
    val TopBarTitleInsetWithBack = 64.dp

    /** Glyphs are 24 dp inside the 48 dp targets (S02 <g transform='translate(20,40)'>). */
    val IconSize = 24.dp

    // ---- Page indicator band: S02 <rect x='0' y='88' width='412' height='36'> --------
    val BandHeight = 36.dp

    // ---- PDF page frame: S02 <rect x='36' y='140' width='340' height='480' rx='4'> --
    val PageHorizontalInset = 36.dp
    val PageWidth = 340.dp
    val PageHeight = 480.dp
    val PageCorner = 4.dp

    /**
     * Page top (140) minus top-bar bottom (88) = 52 dp. Screens with the band (36 dp) use
     * 52 − 36 = 16 dp below it (S02/S04b/S06/S07); screens without it (S03/S04/S05) 52 dp.
     * The frame is never moved between masters.
     */
    val PageTopBelowTopBar = 52.dp

    /** Text-line placeholder bars start at x 60 = 36 + 24 (S02 <rect x='60' y='164'>). */
    val PagePlaceholderInset = 24.dp

    // ---- S02 bottom bar: <rect x='0' y='636' width='412' height='256'> (S02 only) ---
    val BottomBarHeight = 256.dp

    /** Pager row y 652 = 636 + 16. */
    val BottomBarTopInset = 16.dp

    /** Pager targets x 24–72 and x 340–388. */
    val BottomBarHorizontalInset = 24.dp

    /** Slider track x 88–324 (236 dp): 24 + 48 + 16 … 412 − 16 − 48 − 24. */
    val BottomBarPagerGap = 16.dp

    /** "Go to page:" label x 88 (aligned with the track start); field x 196–252, Go x 260–324. */
    val BottomBarPageJumpStart = 88.dp

    /**
     * Page-jump group ends at the slider track end (Go ends 324 = 88 + 236), i.e. the same inset
     * from the end edge as the track has from the start edge: 24 + 48 + 16 (S02 `<rect x='260' y='704'
     * width='64'>`). ACC T13a F3.
     */
    val BottomBarPageJumpEndInset: Dp get() = BottomBarHorizontalInset + TopBarIconTarget + BottomBarPagerGap

    /** Page-jump field 56×48, Go button 64×48, 8 dp apart (S02 y 704–752). */
    val PageJumpFieldWidth = 56.dp
    val PageJumpButtonWidth = 64.dp
    val PageJumpGap = 8.dp

    /** Pager row → page-jump row: 700 → 704. */
    val BottomBarJumpRowTop = 4.dp

    /** Pills y 764 = 636 + 128 (gap 12 above), x 36–372: 104 each, 12 dp apart, start inset 36, end inset 40 (not symmetric). */
    val BottomBarPillsTop = 12.dp
    val BottomBarPillsInset = 36.dp
    val BottomBarPillsEndInset = 40.dp
    val BottomBarPillsGap = 12.dp

    // ---- Sheets: S03 path 'M0 916 V508 Q0 480 28 480 H384 Q412 480 412 508 V916 Z' --
    val SheetTopRadius = 28.dp
    val SheetHandleWidth = 32.dp
    val SheetHandleHeight = 4.dp

    /** Handle top = sheet top + 12 on every sheet (S03 492, S04 312, S04b/S06 652, S05 442). */
    val SheetHandleTop = 12.dp

    /** Sheet content inset x 24 (titles, fields, buttons on S03–S06). */
    val ContentInset = 24.dp

    /** Title line top = handle bottom + 16 on every sheet (S03: 496 → 511.5 for a 20 sp line). */
    val SheetTitleGap = 16.dp

    /**
     * S05 editor groups: the master's inter-group gaps are not uniform (ACC4 R3) —
     * 22 dp after the text field (field→"Country" ≈ 24 dp ink gap, measured master
     * S05 light), 14 dp after the dropdown ("Germany"→"Delivery preference" ≈ 16 dp;
     * the old flat 22 dp grew the sheet 7–9 dp past the master's 346 dp content).
     */
    val FieldGroupGap = 22.dp
    val FieldGroupGapAfterDropdown = 14.dp


    val ButtonHeight = 48.dp

    /** Button pairs: 176 + 12 + 176 (S03/S04/S04b), dialog 140 + 12 + 140 (S07). */
    val SheetButtonGap = 12.dp
    val DialogButtonGap = 12.dp

    /**
     * Sheet heights per master (916 − sheet top): the sheet is exactly this tall while its content
     * fits (`PdfSignerSheet`); content is top-aligned, the slack falls to the bottom.
     */
    val PenSheetHeight = 436.dp // S03 top 480
    val SignatureCaptureSheetHeight = 616.dp // S04 top 300
    val PlacedSignatureSheetHeight = 276.dp // S04b top 640
    val FreeTextSheetHeight = 276.dp // S06 top 640

    /*
     * Master bottom slack, verification only (bottom of the last master element → gesture inset 892;
     * the 24 dp inset lies inside the sheet): S03 buttons end 812 → 80; S04 buttons end 634 → 258
     * (the 12 sp note after them, baseline 668, ends ≈ 671 → 221); S04b buttons end 784 → 108;
     * S06 buttons end 844 → 48. Not layout inputs: fixed-height sheets take the slack from their
     * min height (`PdfSignerSheet`).
     */
    val PenSheetBottomSlack = 80.dp
    val SignatureCaptureSheetBottomSlack = 258.dp
    val PlacedSignatureSheetBottomSlack = 108.dp
    val FreeTextSheetBottomSlack = 48.dp

    /** S05 is content-sized (top 430): Done ends 758, IME top 776 → 18 dp under the last control. */
    val FieldEditorsSheetBottomPadding = 18.dp

    /** Master IME area y 776–916 ("System IME — reference only"). */
    val MasterImeHeight = 140.dp

    // ---- Dialog: S07 <rect x='36' y='240' width='340' height='392' rx='28'> --------
    val DialogInset = 36.dp
    val DialogWidth = 340.dp
    val DialogHeight = 392.dp

    /** S07 rx 28. */
    val DialogCorner = 28.dp

    /** Dialog top y 240 from the viewport top, i.e. 216 below the 24 dp status band. */
    val DialogTopBelowStatusBar = 216.dp
    val DialogTopPadding = 31.dp
    val DialogContentInset = 24.dp
    val DialogButtonWidth = 140.dp

    // ---- Component forms (brief §Component forms) ----------------------------------
    /** Touch targets ≥ 44 dp (icon buttons 48; swatches 44 circles; buttons 48 tall). */
    val MinimumTouchTarget = 44.dp

    /** Swatch: 44 dp circle (r 22), 56 dp pitch (S03 cx 52, 108, 164, 220, 276), first slot x 24–80. */
    val SwatchDiameter = 44.dp
    val SwatchSlot = 56.dp

    /** Swatch rings are SVG strokes centred on the r 22 edge: selected 3 dp primary (`stroke-width='3'`, reaches r 23.5), unselected 1 dp outlineVariant. */
    val SwatchSelectedRing = 3.dp
    val SwatchRing = 1.dp

    /** Swatch canvas: 2 × 23.5 dp so the selected ring is not clipped (the fill stays 44 dp; the slot has room). */
    val SwatchRingCanvas = 47.dp

    /** Sliders: 8 dp track (rx 4), thumb r 10. Thickness track x 24–260 (236 dp); label 16 dp after it (x 276). */
    val SliderTrackHeight = 8.dp
    val SliderThumbRadius = 10.dp
    val ThicknessSliderWidth = 236.dp
    val ThicknessLabelGap = 16.dp

    /** Text fields: 48 dp (S02 page jump, S07 filename) / 52 dp (S05, S06 editors), rx 4. */
    val TextFieldHeight = 48.dp
    val FieldEditorHeight = 52.dp

    /** Radio: r 10 disc (20 dp), r 4.5 inner dot, 2 dp unselected ring; 40 dp slot then the label. */
    val RadioDiameter = 20.dp
    val RadioSlot = 40.dp

    /** Checkbox 18 dp, r 2. */
    val CheckboxSize = 18.dp

    /** Placement frame handles: r 10 primary disc with r 4 onPrimary dot. */
    val HandleRadius = 10.dp
    val HandleDotRadius = 4.dp
}

/**
 * FR-16 full-width geometry (reports/DESIGN_FR16.md §4 — the binding pixel tables — and the
 * frozen masters `docs/design/S02_fullwidth_{light,dark}.svg`, 412×916 frame). Every constant
 * cites the SVG element it was taken from. The portrait DOCUMENT screens all share this
 * geometry through [de.ii.pdfsigner.ui.screens.DocumentScreenScaffold]: the page must not move
 * or rescale between Browse and the sheet modes (G3/G4 — the tapped widget stays under the
 * S05/S06/S08 auto-pan and ghost). The S03–S08 sheets and dialogs keep their own masters'
 * geometry ([PdfSignerDimensions]) and simply sit over the taller window (G5).
 *
 * Ledger (DESIGN_FR16 §4.4): 24 status + 56 bar + 8 gap + 582 page + 46 peep + 176 dock +
 * 24 gesture inset = 916; page 0 + 412 + 0 = 412.
 */
object FullWidthDimensions {
    // ---- Status band + merged top bar: <rect x='0' y='0' width='412' height='80'> (fill behind the status bar) ----
    /** The bar proper y 24–80 (h 56); its `surfaceContainerLow` fill runs edge-to-edge from y 0. */
    val TopBarHeight = 56.dp

    /** Status scrim: black 40 % → 0 over the status band (master `<linearGradient id='scrim'>`). */
    val StatusScrimAlpha = 0.4f

    /** Icon targets y 28–76 (<rect x='8' y='28' width='48' height='48'>): 4 dp below the bar top. */
    val TopBarIconTargetTop = 4.dp

    /** Title block x 64 (<text x='64'>): 8 dp after the 48 dp back target. */
    val TitleInset = 64.dp

    /** Title max width 232 (64 → 296): 8 dp clear of the share target at x 304. */
    val TitleMaxWidth = 232.dp

    /**
     * Title block top inside the 56 dp bar: the 16 sp line (24 dp box) gets its baseline at
     * 10.5 + 17.5 ≈ 28 (master y 52), the 12 sp line (16 dp box) at 10.5 + 36 ≈ 46.5 (master y 70).
     */
    val TitleBlockTop = 10.dp

    /** Two-line block height 24 + 16 (titleLarge / labelMedium line boxes, untrimmed). */
    val TitleBlockHeight = 40.dp

    // ---- Page viewport + page: viewport y 80–716, page <rect x='0' y='88' width='412' height='582'> ----
    /** Breathing gap under the bar (viewport y 80, page top y 88): `surface` background. */
    val PageTopGap = 8.dp

    /** Page viewport y 80–716 (h 636) = 8 + 582 + 46. */
    val PageWindowHeight = 636.dp

    /** The page card: full bleed x 0–412, h 582 (A4 at 412 dp width = 412 / 0.7083 rounded). */
    val PageHeight = 582.dp

    /** 46 dp next-page peep (670–716). */
    val PagePeekHeight = 46.dp

    /** 1 dp `outlineVariant` page outline (<rect x='0' y='88' … stroke='#CAC4D0'>); corner radius 0. */
    val PageOutline = 1.dp

    /** 2 dp drop shadow (<rect x='0' y='90' … fill='#000000' opacity='0.18'>; dark 0.45). */
    val PageShadowOffset = 2.dp
    const val PageShadowAlphaLight = 0.18f
    const val PageShadowAlphaDark = 0.45f

    /** Master peep art: 38 dp page at y 678 (page-relative 590), 40 % opacity, one text bar at y 688. */
    val PeekTop = 590.dp
    val PeekHeight = 38.dp
    const val PeekAlpha = 0.4f

    /** Text-line bars start at x 24 (<rect x='24' y='117' …>): the 8 dp annotation keep-out plus page padding. */
    val PagePlaceholderInset = 24.dp

    // ---- Bottom dock: <rect x='0' y='716' width='412' height='176'> + 1 dp divider at y 716 ----
    val DockHeight = 176.dp
    val DockDividerHeight = 1.dp

    /** Rows y 724 / 780 / 836: 8 dp below the divider, 8 dp between rows, each 48 dp tall. */
    val DockRowTop = 8.dp
    val DockRowGap = 8.dp
    val DockRowHeight = 48.dp

    /** Row 1 — zoom: prev x 8, next x 64, track x 120–316 (196), label x 324–388, end inset 24. */
    val DockEdgeInset = 8.dp
    val DockActionGap = 8.dp
    val ZoomTrackStart = 120.dp
    val ZoomTrackWidth = 196.dp
    val ZoomLabelStart = 324.dp
    val ZoomLabelWidth = 64.dp
    val DockEndInset = 24.dp

    /** Row 2 — go-to: "Go to page:" x 24, field x 132 w 56 (hidden by default), "Go" x 196 w 64 (hidden), "of N" x 268. */
    val GoToLabelInset = 24.dp
    val JumpFieldStart = 132.dp
    val JumpFieldWidth = 56.dp
    val JumpFieldGap = 8.dp
    val JumpButtonStart = 196.dp
    val JumpButtonWidth = 64.dp
    val JumpButtonGap = 8.dp
    val JumpSuffixStart = 268.dp

    /** Row 3 — pills y 836–884: x 16–137 / 145–266 / 274–396, 8 dp gaps, 16 dp outer margins. */
    val PillsInset = 16.dp
    val PillsGap = 8.dp

    /** Every default-surface control is ≥ 48 dp in each dimension (UX_FR16 A1; no 44 dp exception). */
    val MinTouchTarget = 48.dp

    /**
     * Transient zoom-% chip (UX_FR16 Z5/A3): display-only, centred-top over the viewport, 40 dp
     * pill (the master's transient-pill idiom: w 120, h 40, rx 20, 13 sp, elevation 3), shown 1.5 s.
     */
    val ZoomChipWidth = 120.dp
    val ZoomChipHeight = 40.dp
    val ZoomChipTop = 16.dp
    const val ZoomChipDurationMs = 1_500L

    /** Transient chrome hide (UX_FR16 C2/C3/A5): > 100 ms two-pointer gesture hides; 200 ms + 250 ms fade back. */
    const val ChromeHideGestureMs = 100L
    const val ChromeReturnDelayMs = 200L
    const val ChromeFadeMs = 250
}

/**
 * Landscape geometry (DR-11, accepted master set `docs/design/S02/S03/S04b_landscape_{light,dark}.svg`,
 * 916×412 viewport; rationale floors in `docs/design/R1_MASTERS_RATIONALE.md`:
 * document ≥55% width, controls ≤40%, touch targets ≥44 dp, pills 48 dp).
 * Every number cites its SVG element. y-values are relative to the sheet content
 * origin (the status bar 0–24 is taken by `statusBarsPadding` in the scaffold).
 */
object LandscapeDimensions {

    /** S02_landscape `<svg width='916' height='412'>`. */
    val ViewportWidth = 916.dp
    val ViewportHeight = 412.dp

    // ---- page window (S02: 620 wide; S03/S04b: 520) --------------------------------
    /** `<rect x='24' y='104' width='620' height='268'>` (S02) / `width='520'` (S03, S04b). */
    val PageWindowX = 24.dp
    val PageWindowY = 104.dp
    val PageWindowHeight = 268.dp

    /** S02 document share: 620/916 = 68% (≥55% floor). */
    val S02PageWidth = 620.dp

    /** S03/S04b document share: 520/916 = 57% (≥55% floor). */
    val SheetPageWidth = 520.dp

    // ---- S02 right rail `<rect x='660' y='88' width='256' height='300'>` -----------
    val RailX = 660.dp
    val RailY = 88.dp
    val RailWidth = 256.dp
    val RailHeight = 300.dp

    /** Rail share: 256/916 = 28% (≤40% floor). */
    val RailInset = 16.dp

    /** Prev target x 676 (48×44); next x 844. */
    val RailRowTop = 10.dp // y 98 = rail 88 + 10
    val RailIconTargetWidth = 48.dp
    val RailIconTargetHeight = 44.dp

    /** Progress track `<rect x='736' y='116' width='104' height='8'>` + thumb r 10. */
    val RailTrackWidth = 104.dp

    /** Go-to row y 150–198: label x 676, field 56×48 x 766, "Go" 64×48 x 828. */
    val GoRowTop = 62.dp // y 150 = rail 88 + 62

    /** Pills `<rect x='676' y='206|262|318' width='216' height='48' rx='24'>`, 8 dp gaps. */
    val PillsTop = 118.dp // y 206 = rail 88 + 118
    val PillsWidth = 216.dp
    val PillsGap = 8.dp

    // ---- S03/S04b side sheet (path `M916 412 V88 H596 Q568 88 …` = x 568–916, y 88–388) ----
    val SideSheetX = 568.dp
    val SideSheetY = 88.dp
    val SideSheetWidth = 348.dp
    val SideSheetHeight = 300.dp

    /** Left corners rounded 28 dp (path Q control 568,88 → 568,116); right edge square. */
    val SideSheetCornerRadius = 28.dp

    /** Sheet share: 348/916 = 38% (≤40% floor); content x 592 = 568 + 24. */
    val SideSheetInset = 24.dp

    /** Handle `<rect x='728' y='100' width='32' height='4'>` = top 12 inside the sheet. */
    val SideSheetHandleTop = 12.dp

    /** Landscape button pair 142×48, 8 dp apart (S03 y 316; S04b y 244; content x 592). */
    val LandscapeButtonWidth = 142.dp
    val LandscapeButtonGap = 8.dp
}

/** FR-4 (S04b_cancel amendment, board-accepted): the Cancel pill row geometry. */
object S04bCancelDimensions {
    /** Portrait action row: 24..388 = 113 + 12 + 114 + 12 + 113 (master S04b_cancel_light). */
    val portraitCancelWidth = 113.dp
    val portraitDeleteWidth = 114.dp
    val portraitDoneWidth = 113.dp
    val rowGap = 12.dp
    /** Landscape: three full-width stacked pills x592 w292, y204/264/324 (12 gaps), ends y372. */
    val landscapePillWidth = 292.dp
    val landscapeStackGap = 12.dp
    /** 204 = the accepted Delete row's y244 minus 40 (the stack starts where the row ended minus the third pill's budget). */
    val landscapeSpacer = 43.dp
}
