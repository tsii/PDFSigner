package de.ii.pdfsigner.ui.document.freetext

/**
 * ACC3 F8 + OW-84: **THE one geometry source of the S06 free-text item frame.**
 *
 * The S06 master (docs/design/S06_free_text_light.svg, `<rect x='90' y='300'
 * width='220' height='64'>` around "Received, thanks!" + "18 pt — drag to move")
 * derives the box from the CONTENT it wraps (all values in dp at the on-screen
 * scale):
 *
 * - width  = 20 dp leading + max(text width, caption width) + 20 dp trailing
 *   (the master's text starts at box x +20)
 * - height = 14 dp top + text line + 8 dp gap + 16 dp caption line + 4 dp bottom
 *   (`FreeTextItemTextStyle` is 17 sp text in a 22 dp line; the caption is 11 sp
 *   `labelSmall` in a 16 dp line — 14+22+8+16+4 = 64 dp, the master's box height)
 * - box top = text baseline − (14 dp + (textLine − textEm)/2 + ASCENT·textEm):
 *   the Compose-rendered first line inside the box keeps the item's baseline, so
 *   the text does not jump between the Browse overlay and the S06 frame.
 *
 * The wired frame overlay renders from [boxWidthDp]/[boxHeightDp]/[boxTopOffsetPx]
 * and the drag hit rect derives from the SAME values (OW-84 closed against this
 * source: hit area and drawn frame cannot diverge).
 */
object FreeTextFrameGeometry {

    /** Roboto's ascent fraction (hhea) — the baseline position inside a Compose text line. */
    const val ROBOTO_ASCENT = 0.927f

    /** Master: text starts 20 dp inside the box (SVG x 110 − box x 90). */
    const val PAD_LEADING_DP = 20f

    /** Master: symmetric trailing pad (the box wraps its content). */
    const val PAD_TRAILING_DP = 20f

    /** Master: text line top 14 dp below the box top (SVG text baseline 330 − box top 300 − ascent). */
    const val PAD_TOP_DP = 14f

    /** Master: caption line bottom → box bottom (364 − ≈354.7 line bottom). */
    const val PAD_BOTTOM_DP = 4f

    /** Master: 8 dp between the text line and the caption line. */
    const val LINE_GAP_DP = 8f

    /** The caption's line height (`labelSmall`: 11 sp in a 16 dp line). */
    const val CAPTION_LINE_DP = 16f

    /** `FreeTextItemTextStyle`: 22 dp line height for a 17 sp text — kept proportional. */
    const val MASTER_TEXT_LINE_RATIO = 22f / 17f

    /** The text line height (dp) for an on-screen em size (dp). */
    fun textLineDp(textEmDp: Float): Float = textEmDp * MASTER_TEXT_LINE_RATIO

    /** The box width (dp) for measured content widths (dp). */
    fun boxWidthDp(textWidthDp: Float, captionWidthDp: Float): Float =
        PAD_LEADING_DP + maxOf(textWidthDp, captionWidthDp) + PAD_TRAILING_DP

    /** The box height (dp) for an on-screen text em size (dp). */
    fun boxHeightDp(textEmDp: Float): Float =
        PAD_TOP_DP + textLineDp(textEmDp) + LINE_GAP_DP + CAPTION_LINE_DP + PAD_BOTTOM_DP

    /**
     * The box top's distance ABOVE the text baseline (dp): the Compose text inside
     * the box (Column `top = 14 dp`, centered in its line) puts its baseline here,
     * so the frame text and the Browse-overlay text share the same baseline.
     */
    fun boxTopAboveBaselineDp(textEmDp: Float): Float =
        PAD_TOP_DP + (textLineDp(textEmDp) - textEmDp) / 2f + ROBOTO_ASCENT * textEmDp
}
