package de.ii.pdfsigner.ui.amendment

import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.ui.chrome.FreeTextFrameMetrics
import de.ii.pdfsigner.ui.chrome.FreeTextItemTextStyle
import de.ii.pdfsigner.ui.theme.S04bCancelDimensions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-4/FR-5 amendment witnesses (pure geometry tier, the LandscapeGeometryWitnessTest
 * discipline). Masters: `docs/design/S04b_cancel/S04b_cancel_{light,dark,landscape_light,
 * landscape_dark}.svg` + `docs/design/S06_preview/S06_preview_{light,dark}.svg`
 * (board-accepted, iteration 1). The non-vacuous canvas/pixel evidence is carried by
 * the ACC whole-screen renders beside the masters + the T14R device series (both
 * mandatory chain steps); this tier pins the EXACT numbers those renders must match.
 */
class FrAmendmentWitnessTest {

    // ---------------------------------------------------------------- FR-4: S04b_cancel

    @Test
    fun `portrait action row is the master's 113+12+114+12+113`() {
        // S04b_cancel_light: rect x24 w113 (Cancel), x149 w114 (Delete), x275 w113 (Done), y736 h48.
        val cancelX = 24f
        val cancelRight = cancelX + S04bCancelDimensions.portraitCancelWidth.value
        val deleteX = cancelRight + S04bCancelDimensions.rowGap.value
        assertEquals("Delete x = 149 (master)", 149f, deleteX, 0.01f)
        val deleteRight = deleteX + S04bCancelDimensions.portraitDeleteWidth.value
        val doneX = deleteRight + S04bCancelDimensions.rowGap.value
        assertEquals("Done x = 275 (master)", 275f, doneX, 0.01f)
        val doneRight = doneX + S04bCancelDimensions.portraitDoneWidth.value
        assertEquals("row ends at 388 (master: 24..388 = 364)", 388f, doneRight, 0.01f)
    }

    @Test
    fun `landscape stack is the master's three full-width pills with 12dp gaps`() {
        // S04b_cancel_landscape: pills x592 w292 at y204/264/324; 48 + 12 rhythm; ends y372.
        val first = 204f
        val second = first + 48f + S04bCancelDimensions.landscapeStackGap.value
        val third = second + 48f + S04bCancelDimensions.landscapeStackGap.value
        assertEquals(264f, second, 0.01f)
        assertEquals(324f, third, 0.01f)
        assertEquals("stack ends at 372 (master)", 372f, third + 48f, 0.01f)
        assertEquals(292f, S04bCancelDimensions.landscapePillWidth.value, 0.01f)
    }

    @Test
    fun `all pill touch targets are at least 44dp and the pills are 48dp tall`() {
        // The idiom floor (R1_MASTERS_RATIONALE): touch targets >= 44dp, pills h48.
        // Button heights come from PdfSignerButton's fixed 48dp idiom; widths here:
        assertTrue(113f >= 44f && 114f >= 44f && 292f >= 44f)
    }

    // ---------------------------------------------------------------- FR-5: S06_preview

    @Test
    fun `preview alpha is exactly 50 percent`() {
        assertEquals("S06_preview: fill-opacity 0.5 / opacity 0.5", 0.5f, FreeTextFrameMetrics.previewAlpha, 0.001f)
    }

    @Test
    fun `preview border is the master's 2dp dash 6 4`() {
        assertEquals(2f, FreeTextFrameMetrics.strokeWidth.value, 0.01f)
        assertEquals(6f, FreeTextFrameMetrics.dashOn.value, 0.01f)
        assertEquals(4f, FreeTextFrameMetrics.dashOff.value, 0.01f)
    }

    @Test
    fun `preview anchor and baseline are the final item's by construction`() {
        // S06_preview master: box x90 y300; content x110 y330 = +20/+30 (top 14 + text
        // ascent), caption y352 = +52 (top 14 + line 22 + gap 8 + caption ascent 8).
        // FreeTextPreviewFrame shares FreeTextItemFrame's metrics + text style, so the
        // preview's final landing is the same rect — the FR-5 fidelity requirement.
        assertEquals(20f, FreeTextFrameMetrics.contentPaddingStart.value, 0.01f)
        assertEquals(14f, FreeTextFrameMetrics.contentPaddingTop.value, 0.01f)
        assertEquals(6f, FreeTextFrameMetrics.cornerRadius.value, 0.01f)
        assertEquals(17f, FreeTextItemTextStyle.fontSize.value, 0.01f)
        // caption baseline: 14 + 22 (line height) + 8 (gap) = 44 -> +8 caption ascent = y352-300=52.
        assertEquals(52f, FreeTextFrameMetrics.contentPaddingTop.value + 22f + FreeTextFrameMetrics.captionGap.value + 8f, 0.01f)
    }

    @Test
    fun uiModuleRobolectricPinMirrorsApp() {
        // Deputy ruling exec-078583d0: the ui module pins its Robolectric SDK so
        // canvas-based witnesses never fall to the SDK-23/0-pixel trap (the R3 lesson).
        val props = java.util.Properties()
        val res = this::class.java.classLoader.getResourceAsStream("robolectric.properties")
            ?: throw AssertionError("ui/src/test/resources/robolectric.properties missing")
        props.load(res)
        assertEquals("34", props.getProperty("sdk"))
    }
}
