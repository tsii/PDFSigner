package de.ii.pdfsigner.ui.app

import android.content.Context
import android.content.ContextWrapper
import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.ii.pdfsigner.saveshare.PortAssetsShadow
import de.ii.pdfsigner.ui.chrome.DocumentBottomBar
import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDarkColorScheme
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerLightColorScheme
import de.ii.pdfsigner.ui.theme.PdfSignerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.Config

/**
 * F6 witness — dock pager arrow INK (ACC FR-16 iteration 2, reports/ACC_FR16_ITER2.md; deputy ruling
 * exec-ceb198e9): the prev / next chevrons of the FR-16 zoom row rendered `#000000` in BOTH themes
 * because `DocumentBottomBar` provided no `LocalContentColor` — the `Icon` default is black — on the
 * `#1D1B20` dark dock a contrast of 1.23 : 1 (the pager was not findable in dark mode). The master
 * inks the arrows `onSurface`: `#1D1B20` light / `#E6E0E9` dark (13.2 : 1 on the dark dock).
 *
 * Pixel witness (the FreeTextOverlayRenderWitnessTest discipline: the PRODUCTION composable in a real
 * `ComposeView` on Robolectric native graphics): `DocumentBottomBar` is composed under the production
 * `PdfSignerTheme` at its master position (dock y 716–892 of the 412 × 916 dp frame, density 3.0 ⇒
 * 1236 × 2748 px) and drawn to a bitmap. Inside each 24 dp glyph box of the zoom row (the icon
 * centred in its 48 dp target: prev x 20–44, next x 76–100, y 736–760 — nothing but the glyph and
 * the dock fill live there; the next TARGET shares its last 2 dp with the slider thumb at 100 %,
 * x 110.3–, so the target is not the window) every inked pixel must be the theme's `onSurface` or
 * an anti-alias blend of it over `surfaceContainerLow`:
 *
 * - the full-ink pixels ARE `colors.onSurface` (≥ 300 of them — the glyph is rendered, not absent);
 * - ZERO pure-black pixels (the F6 defect signature: 396 `#000000` px per triangle on main `dc5692b`);
 * - no foreign ink: every non-background pixel lies on the bg→onSurface blend line (residual ≤ 3 / channel);
 * - the measured ink/dock contrast is in the master class (≥ 12 : 1; the defect measured 1.23 : 1);
 * - the ink bounding box is the master triangle (F3 geometry, 27–35 × 742–754 / 85–93 × 742–754 dp)
 *   ± 1 px of anti-alias — the tint fix must not move the glyph.
 *
 * Both themes, pages 1 / 3 / 6 of 6: a disabled arrow (`clickable(enabled = false)`) is inked the
 * same as an enabled one — the master draws both arrows in one colour (ACC F6: "enabled and disabled
 * arrows are identical" stays true, now with the right colour).
 *
 * Harness limits, disclosed: the JVM battery runs with app resources OFF (:app build note), so
 * `stringResource` would throw — the dock is composed under a context whose string table answers
 * every app string id with a placeholder (the labels do not enter the arrow targets). No M3 `Surface`
 * wraps the dock, exactly as in production (`DocumentScreenScaffold`), so nothing else could supply
 * the content colour the witness is proving.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(shadows = [PortAssetsShadow::class], qualifiers = "w412dp-h916dp-xxhdpi")
class DockPagerTintWitnessTest {

    private val d = FullWidthDimensions

    /** (name, dark, scheme) — the production schemes; `onSurface` is the master's arrow ink. */
    private val themes = listOf(
        Triple("light", false, PdfSignerLightColorScheme),
        Triple("dark", true, PdfSignerDarkColorScheme),
    )

    // ---------------------------------------------------------------- geometry (production tokens)

    private val dockTopDp: Float
        get() = PdfSignerDimensions.MasterStatusBar.value + d.TopBarHeight.value + d.PageWindowHeight.value // 716

    private val row1TopDp: Float
        get() = dockTopDp + d.DockDividerHeight.value + (d.DockRowTop.value - d.DockDividerHeight.value) // 724

    private fun px(dp: Float, density: Float): Int = Math.round(dp * density)

    // ---------------------------------------------------------------- composition

    /** Composes the PRODUCTION dock at its master position under the production theme; draws it. */
    private fun render(dark: Boolean, page: Int, pageCount: Int, density: Float): Bitmap {
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val view = ComposeView(activity)
        val w = px(PdfSignerDimensions.ViewportWidth.value, density)
        val h = px(PdfSignerDimensions.ViewportHeight.value, density)
        activity.setContentView(view, ViewGroup.LayoutParams(w, h))
        view.setContent {
            PdfSignerTheme(darkTheme = dark) {
                CompositionLocalProvider(LocalContext provides PlaceholderStrings.context(activity)) {
                    Column(Modifier.fillMaxSize()) {
                        Spacer(Modifier.height(dockTopDp.dp))
                        DocumentBottomBar(
                            page = page,
                            pageCount = pageCount,
                            zoomPercent = 100,
                            onZoomPercentChange = {},
                            selectedTool = null,
                            onToolSelect = {},
                            onPageChange = {},
                            onGoToPage = {},
                        )
                    }
                }
            }
        }
        shadowOf(android.os.Looper.getMainLooper()).idle()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, w, h)
        shadowOf(android.os.Looper.getMainLooper()).idle()
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(0xFF00FF00.toInt()) // nothing outside the dock may look like ink or dock fill
        view.draw(Canvas(bitmap))
        return bitmap
    }

    // ---------------------------------------------------------------- measurement

    private class Ink(val label: String, val target: IntArray, val masterTriangle: IntArray) {
        var background = 0
        var ink = 0
        var black = 0
        var foreign = 0
        var fringe = 0
        var nonBackground = 0
        var minX = Int.MAX_VALUE
        var minY = Int.MAX_VALUE
        var maxX = -1
        var maxY = -1
        var cornersOk = true
        val debug = mutableListOf<String>()
    }

    /** Classifies every pixel of the 24 dp glyph box [x0, x1) × [y0, y1) px. */
    private fun measure(bitmap: Bitmap, label: String, target: IntArray, masterTriangle: IntArray, bgArgb: Int, inkArgb: Int): Ink {
        val ink = Ink(label, target, masterTriangle)
        val (x0, x1, y0, y1) = target
        for (corner in listOf(x0 to y0, x1 - 1 to y0, x0 to y1 - 1, x1 - 1 to y1 - 1)) {
            if (bitmap.getPixel(corner.first, corner.second) != bgArgb) ink.cornersOk = false
        }
        for (y in y0 until y1) {
            for (x in x0 until x1) {
                val p = bitmap.getPixel(x, y)
                if (p == bgArgb) {
                    ink.background++
                    continue
                }
                ink.nonBackground++
                if (x < ink.minX) ink.minX = x
                if (x > ink.maxX) ink.maxX = x
                if (y < ink.minY) ink.minY = y
                if (y > ink.maxY) ink.maxY = y
                if (p == inkArgb) {
                    ink.ink++
                } else if (p == 0xFF000000.toInt()) {
                    ink.black++
                } else {
                    // anti-alias fringe: must be bg + a·(ink − bg) for some a ∈ [0, 1]
                    val best = blendResidual(p, bgArgb, inkArgb)
                    if (best > 3) {
                        ink.foreign++
                        if (ink.debug.size < 8) ink.debug += "${hex(p)}@($x,$y) r=$best"
                    } else {
                        ink.fringe++
                    }
                }
            }
        }
        return ink
    }

    /** Smallest per-channel residual of [p] against the bg→ink blend line (∞-free: capped at 255). */
    private fun blendResidual(p: Int, bg: Int, ink: Int): Int {
        var best = 255
        for (step in 0..100) {
            val a = step / 100f
            var worst = 0
            for (shift in intArrayOf(16, 8, 0)) {
                val c = ((bg shr shift and 0xFF) + a * ((ink shr shift and 0xFF) - (bg shr shift and 0xFF))).toInt()
                worst = maxOf(worst, Math.abs(c - (p shr shift and 0xFF)))
            }
            best = minOf(best, worst)
        }
        return best
    }

    /** WCAG 2.x contrast ratio of two opaque ARGB colours. */
    private fun contrast(a: Int, b: Int): Double {
        fun lum(argb: Int): Double {
            fun lin(c: Int): Double {
                val s = c / 255.0
                return if (s <= 0.03928) s / 12.92 else Math.pow((s + 0.055) / 1.055, 2.4)
            }
            return 0.2126 * lin(argb shr 16 and 0xFF) + 0.7152 * lin(argb shr 8 and 0xFF) + 0.0722 * lin(argb and 0xFF)
        }
        val la = lum(a)
        val lb = lum(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    private fun assertMasterInk(ink: Ink, bgArgb: Int, inkArgb: Int, dark: Boolean, page: Int, pageCount: Int, density: Float) {
        val theme = if (dark) "dark" else "light"
        val state = "page $page/$pageCount"
        val where = "$theme $state — ${ink.label} arrow"
        val masterContrast = contrast(inkArgb, bgArgb)
        assertTrue("$where: the dark scheme's onSurface is the master's #E6E0E9", !dark || inkArgb == 0xFFE6E0E9.toInt())
        assertTrue("$where: the light scheme's onSurface is the master's #1D1B20", dark || inkArgb == 0xFF1D1B20.toInt())
        assertTrue("$where: the dark dock fill is the master's #1D1B20", !dark || bgArgb == 0xFF1D1B20.toInt())
        assertTrue("$where: the arrow target sits on the dock fill (corners)", ink.cornersOk)
        assertTrue(
            "$where: full-ink px of onSurface ${hex(inkArgb)} = ${ink.ink} (≥ 300) — pure-black px = ${ink.black}, " +
                "other non-background px = ${ink.nonBackground - ink.ink - ink.black} (F6 signature: 0 onSurface, ~396 #000000)",
            ink.ink >= 300,
        )
        assertEquals("$where: ZERO pure-black glyph pixels (the 1.23:1 F6 defect)", 0, ink.black)
        assertEquals("$where: no foreign ink — every fringe pixel is an anti-alias blend of onSurface over the dock fill ${ink.debug}", 0, ink.foreign)
        assertTrue("$where: anti-alias fringe is a minority of the glyph (${ink.fringe} blend px vs ${ink.ink} full px)", ink.fringe < ink.ink)
        assertTrue(
            "$where: measured ink/dock contrast ${"%.2f".format(masterContrast)}:1 — master class ≥ 12:1 (dark master 13.2:1, defect 1.23:1)",
            masterContrast >= 12.0,
        )
        val mx0 = ink.masterTriangle[0]
        val my0 = ink.masterTriangle[1]
        val mx1 = ink.masterTriangle[2] // exclusive edge
        val my1 = ink.masterTriangle[3]
        val tol = 1
        assertTrue(
            "$where: ink bbox x ${ink.minX}..${ink.maxX + 1} y ${ink.minY}..${ink.maxY + 1} px == master triangle " +
                "x $mx0..$mx1 y $my0..$my1 ± $tol (F3 geometry untouched by the tint fix)",
            ink.minX >= mx0 - tol && ink.maxX + 1 <= mx1 + tol && ink.minY >= my0 - tol && ink.maxY + 1 <= my1 + tol &&
                ink.minX <= mx0 + tol && ink.maxX + 1 >= mx1 - tol && ink.minY <= my0 + tol && ink.maxY + 1 >= my1 - tol,
        )
        println(
            "F6 $where: ink ${hex(inkArgb)} on dock ${hex(bgArgb)} = ${"%.2f".format(masterContrast)}:1; " +
                "full-ink px ${ink.ink}, AA fringe ${ink.fringe}, foreign ${ink.foreign}, pure-black ${ink.black}; " +
                "bbox x ${ink.minX}..${ink.maxX + 1} y ${ink.minY}..${ink.maxY + 1} px (master triangle x $mx0..$mx1 y $my0..$my1)",
        )
    }

    private fun hex(argb: Int) = "#${Integer.toHexString(argb and 0xFFFFFF).uppercase().padStart(6, '0')}"

    // ---------------------------------------------------------------- witnesses

    @Test
    fun `F6 - the dock pager arrows are inked onSurface in both themes - no pure-black glyph px on the dark dock`() {
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        assertEquals(3.0f, density, 0.001f)
        assertEquals(716f, dockTopDp, 0.001f)
        assertEquals(724f, row1TopDp, 0.001f)
        val target = PdfSignerDimensions.TopBarIconTarget.value
        val arrows = listOf(
            Triple("prev", d.DockEdgeInset.value, floatArrayOf(27f, 742f, 35f, 754f)),
            Triple("next", d.DockEdgeInset.value + target + d.DockActionGap.value, floatArrayOf(85f, 742f, 93f, 754f)),
        )
        for ((theme, dark, scheme) in themes) {
            for (page in listOf(1, 3, 6)) {
                val bitmap = render(dark = dark, page = page, pageCount = 6, density = density)
                val bgArgb = scheme.surfaceContainerLow.toArgb()
                val inkArgb = scheme.onSurface.toArgb()
                for ((label, targetXDp, masterTriangleDp) in arrows) {
                    // the 24 dp glyph centred in the 48 dp target (F3: no offset)
                    val inset = (PdfSignerDimensions.TopBarIconTarget.value - PdfSignerDimensions.IconSize.value) / 2f
                    val glyphX = targetXDp + inset
                    val glyphY = row1TopDp + (d.DockRowHeight.value - PdfSignerDimensions.IconSize.value) / 2f
                    val target = intArrayOf(px(glyphX, density), px(glyphX + PdfSignerDimensions.IconSize.value, density), px(glyphY, density), px(glyphY + PdfSignerDimensions.IconSize.value, density))
                    assertEquals("$label glyph box x", if (label == "prev") 60 to 132 else 228 to 300, target[0] to target[1])
                    assertEquals("$label glyph box y", 2208 to 2280, target[2] to target[3])
                    val masterTriangle = intArrayOf(px(masterTriangleDp[0], density), px(masterTriangleDp[1], density), px(masterTriangleDp[2], density), px(masterTriangleDp[3], density))
                    val ink = measure(bitmap, label, target, masterTriangle, bgArgb, inkArgb)
                    assertMasterInk(ink, bgArgb, inkArgb, dark, page, 6, density)
                }
            }
        }
    }

    @Test
    fun `the dock fill itself is the master's surfaceContainerLow in both themes - the contrast class is measured against the real dock`() {
        val density = RuntimeEnvironment.getApplication().resources.displayMetrics.density
        for ((_, dark, scheme) in themes) {
            val bitmap = render(dark = dark, page = 3, pageCount = 6, density = density)
            // a dock pixel between the rows' content: row 3 left margin x 4 dp, mid row 3 (y 836 + 24)
            val x = px(4f, density)
            val y = px(dockTopDp + d.DockDividerHeight.value + (d.DockRowTop.value - d.DockDividerHeight.value) + 2 * (d.DockRowHeight.value + d.DockRowGap.value) + d.DockRowHeight.value / 2f, density)
            assertEquals("$dark: dock fill", scheme.surfaceContainerLow.toArgb(), bitmap.getPixel(x, y))
            assertEquals("$dark: onSurface is the master arrow ink", if (dark) 0xFFE6E0E9.toInt() else 0xFF1D1B20.toInt(), scheme.onSurface.toArgb())
            // above the dock: the frame is untouched (no ink, no dock fill leaked out of the dock)
            assertEquals("$dark: nothing drawn above the dock", 0xFF00FF00.toInt(), bitmap.getPixel(px(4f, density), px(dockTopDp - 4f, density)))
        }
    }

    // ---------------------------------------------------------------- string placeholder

    /**
     * App resources are OFF in the JVM battery (`Resources$NotFoundException` for every `R.string` of
     * the app), so the dock is composed under a context whose [Resources] answer the app's string ids
     * with a placeholder; framework ids fall through to the real table.
     */
    private object PlaceholderStrings {
        fun context(base: Context): Context = object : ContextWrapper(base) {
            override fun getResources(): Resources = table(base.resources)
        }

        private fun table(base: Resources): Resources = object : Resources(base.assets, base.displayMetrics, base.configuration) {
            override fun getString(id: Int): String = label(id) { super.getString(id) }

            override fun getString(id: Int, vararg formatArgs: Any?): String = label(id) { super.getString(id, *formatArgs) }

            private fun label(id: Int, real: () -> String): String = if (id ushr 24 == 0x7f) "s$id" else real()
        }
    }
}
