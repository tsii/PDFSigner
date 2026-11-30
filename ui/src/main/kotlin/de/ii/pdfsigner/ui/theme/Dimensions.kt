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
