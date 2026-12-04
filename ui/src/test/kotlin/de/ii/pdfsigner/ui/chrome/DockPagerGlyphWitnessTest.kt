package de.ii.pdfsigner.ui.chrome

import de.ii.pdfsigner.ui.theme.FullWidthDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FR-16 dock pager glyph witness (ACC FR-16 F3, reports/ACC_FR16.md; deputy ruling exec-4c8e7e,
 * option A): the zoom row's prev / next chevrons sit on the frozen master's coordinates.
 *
 * Standard `docs/design/S02_fullwidth_light.svg` §4.3 row 1: 48 dp targets `<rect x='8'
 * y='724' width='48' height='48'>` / `x='64'`, the 24 dp glyph CENTRED in each target —
 * `<g transform='translate(20,736)'><path d='M15 6 l-8 6 8 6 z'/>` / `translate(76,736)` — so the
 * triangles span x 27–35 / 85–93 and y 742–754, centres (31, 748) / (89, 748) on the slider axis
 * (track `y='744' height='8'`). The legacy −6 / −6 dp glyph offset reproduced the PRE-FR-16 S02
 * master's quirk (`translate(30,658)`, reports/T13a.md) and put the app's arrows at 21–29 ×
 * 736–748 / 79–87 × 736–748 — 6 dp left and 6 dp above the FR-16 master.
 *
 * The ui tier has no Compose runtime (FullWidthGeometryWitnessTest's discipline): the geometry
 * is computed from the production tokens and the PRODUCTION icon paths (parsed from
 * `chrome/Icons.kt`), and compared with the master file itself.
 */
class DockPagerGlyphWitnessTest {

    private val d = FullWidthDimensions

    private fun repoFile(rel: String): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (File(dir, "settings.gradle.kts").isFile && File(dir, "ui").isDirectory) return File(dir, rel)
            dir = dir.parentFile
        }
        error("repo root not found")
    }

    private fun source(rel: String): String = repoFile(rel).readText()

    /** Absolute vertices (24 × 24 glyph viewport) of a chevron path `Mx y l dx dy dx dy z`. */
    private fun chevronPoints(path: String): List<Pair<Float, Float>> {
        val head = Regex("""^M\s*(-?\d+(?:\.\d+)?)\s*,?\s*(-?\d+(?:\.\d+)?)\s*l\s*(.*)$""").matchEntire(path.trim())
            ?: error("unsupported chevron path: $path")
        val nums = Regex("""-?\d+(?:\.\d+)?""").findAll(head.groupValues[3]).map { it.value.toFloat() }.toList()
        assertTrue("$path: relative line pairs", nums.size % 2 == 0 && nums.isNotEmpty())
        val points = mutableListOf(head.groupValues[1].toFloat() to head.groupValues[2].toFloat())
        var cur = points.first()
        for (i in nums.indices step 2) {
            cur = (cur.first + nums[i]) to (cur.second + nums[i + 1])
            points += cur
        }
        return points
    }

    private fun chevronBox(path: String): FloatArray {
        val xs = chevronPoints(path).map { it.first }
        val ys = chevronPoints(path).map { it.second }
        return floatArrayOf(xs.min(), ys.min(), xs.max(), ys.max())
    }

    private fun assertBox(label: String, expected: FloatArray, actual: FloatArray) {
        for (i in 0 until 4) assertEquals("$label — ${"xyxy"[i]}", expected[i], actual[i], 0.001f)
    }

    private fun productionPath(const: String): String =
        Regex("""$const: ImageVector by lazy \{ masterVector\("\w+", "([^"]+)"""")
            .find(source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/Icons.kt"))
            ?.groupValues?.get(1) ?: error("$const not found in Icons.kt")

    /** The master line drawing one chevron: its glyph-box origin and its path data. */
    private fun masterChevron(firstMove: String): Pair<Pair<Float, Float>, String> {
        val line = source("docs/design/S02_fullwidth_light.svg").lineSequence()
            .firstOrNull { "<path" in it && firstMove in it } ?: error("master chevron '$firstMove' not found")
        val t = Regex("""translate\(([-\d.]+)\s*,\s*([-\d.]+)\)""").find(line) ?: error("no translate in: $line")
        val p = Regex(""" d=['"]([^'"]+)['"]""").find(line) ?: error("no path data in: $line")
        return (t.groupValues[1].toFloat() to t.groupValues[2].toFloat()) to p.groupValues[1]
    }

    @Test
    fun `F3 - the dock pager glyphs carry no offset - they are centred in their 48 dp targets like the master`() {
        val bar = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/BottomBar.kt")
        assertFalse("the legacy PagerGlyphOffset is gone (ACC FR-16 F3)", bar.contains("PagerGlyphOffset"))
        assertFalse("no glyph offset in the FR-16 dock", bar.contains("glyphOffset"))
        assertFalse("no DpOffset import left behind", bar.contains("DpOffset"))
        val zoomRow = bar.substringAfter("fun ZoomRow(").substringBefore("private fun Float.roundToIntCoerced")
        assertTrue(zoomRow.contains("icon = PdfSignerIcons.PagerPrevious"))
        assertTrue(zoomRow.contains("icon = PdfSignerIcons.PagerNext"))
    }

    @Test
    fun `the pager triangles sit on the master coordinates - prev 27-35 x 742-754, next 85-93 x 742-754, centres on the slider axis y 748`() {
        // Row 1 (y 724) as in FullWidthGeometryWitnessTest's ledger: dock 716 + divider + 8.
        val dockTop = PdfSignerDimensions.MasterStatusBar.value + d.TopBarHeight.value + d.PageWindowHeight.value
        val row1Top = dockTop + d.DockDividerHeight.value + (d.DockRowTop.value - d.DockDividerHeight.value)
        assertEquals(724f, row1Top, 0.01f)
        val target = PdfSignerDimensions.TopBarIconTarget.value
        val inset = (target - PdfSignerDimensions.IconSize.value) / 2f // the 24 dp glyph centred in 48 dp
        assertEquals(12f, inset, 0.01f)
        val prevTargetX = d.DockEdgeInset.value
        val nextTargetX = prevTargetX + target + d.DockActionGap.value
        assertEquals(8f, prevTargetX, 0.01f)
        assertEquals(64f, nextTargetX, 0.01f)
        val sliderAxis = row1Top + d.DockRowHeight.value / 2f
        assertEquals(748f, sliderAxis, 0.001f)

        val cases = listOf(
            Triple("PagerPrevious", "M15 6", prevTargetX),
            Triple("PagerNext", "M9 6", nextTargetX),
        )
        val masterBoxes = listOf(floatArrayOf(27f, 742f, 35f, 754f), floatArrayOf(85f, 742f, 93f, 754f))
        val legacyBoxes = listOf(floatArrayOf(21f, 736f, 29f, 748f), floatArrayOf(79f, 736f, 87f, 748f)) // ACC F3
        for ((i, case) in cases.withIndex()) {
            val (const, firstMove, targetX) = case
            val path = productionPath(const)
            val (masterOrigin, masterPath) = masterChevron(firstMove)
            assertEquals("$const: the glyph box origin (24 dp glyph centred in the target)", targetX + inset to row1Top + inset, masterOrigin)
            assertEquals("$const: the master's triangle", chevronPoints(masterPath), chevronPoints(path))
            val box = chevronBox(path)
            val onMaster = FloatArray(4) { box[it] + if (it % 2 == 0) masterOrigin.first else masterOrigin.second }
            assertBox("$const triangle on the master frame", masterBoxes[i], onMaster)
            val atLegacy = FloatArray(4) { box[it] + if (it % 2 == 0) masterOrigin.first - 6f else masterOrigin.second - 6f }
            assertBox("$const at the legacy −6/−6 offset (for contrast)", legacyBoxes[i], atLegacy)
            assertEquals("$const centre x", (masterBoxes[i][0] + masterBoxes[i][2]) / 2f, (onMaster[0] + onMaster[2]) / 2f, 0.001f)
            assertEquals("$const centre y on the slider axis", sliderAxis, (onMaster[1] + onMaster[3]) / 2f, 0.001f)
            assertEquals("$const centre", if (i == 0) 31f to 748f else 89f to 748f, (onMaster[0] + onMaster[2]) / 2f to (onMaster[1] + onMaster[3]) / 2f)
        }
    }

    /** Index of the `}` closing the `{` at [openIndex], or -1. */
    private fun matchingBrace(text: String, openIndex: Int): Int {
        var depth = 0
        for (i in openIndex until text.length) {
            when (text[i]) {
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    /**
     * F6 (ACC FR-16 iteration 2, reports/ACC_FR16_ITER2.md; deputy ruling exec-ceb198e9): the arrows
     * rendered `#000000` in BOTH themes — `DocumentBottomBar` provided no `LocalContentColor` and the
     * `Icon` default is black (1.23:1 on the #1D1B20 dark dock; master #E6E0E9 / #1D1B20). The bar
     * must wrap ALL its rows — the zoom row with the arrows first — in the provider the top bar
     * (TopBar.kt) and the rail (SideRail.kt) use: `CompositionLocalProvider(LocalContentColor provides
     * colors.onSurface)`. The pixel proof of the rendered ink lives in the :app battery
     * (`DockPagerTintWitnessTest`); this pins the structure.
     */
    @Test
    fun `F6 - DocumentBottomBar wraps all three rows in the onSurface LocalContentColor provider - the top bar and rail pattern`() {
        val bar = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/BottomBar.kt")
        assertTrue("the material3 LocalContentColor import", bar.contains("import androidx.compose.material3.LocalContentColor\n"))
        assertTrue("the CompositionLocalProvider import", bar.contains("import androidx.compose.runtime.CompositionLocalProvider\n"))
        val block = bar.substringAfter("fun DocumentBottomBar(").substringBefore("/**\n * Row 1")
        val provider = "CompositionLocalProvider(LocalContentColor provides colors.onSurface)"
        val open = block.indexOf(provider)
        assertTrue("DocumentBottomBar provides colors.onSurface (the TopBar / SideRail line verbatim)", open >= 0)
        assertTrue("the colour comes from the theme", block.contains("val colors = MaterialTheme.colorScheme"))
        val close = matchingBrace(block, block.indexOf('{', open))
        assertTrue("the provider's brace closes", close > open)
        val rows = listOf("ZoomRow(", "PageLabelRow(", "ToolPills(").map { block.indexOf(it) }
        assertTrue("every row is composed INSIDE the provider (zoom row first)", rows.all { it in (open + 1) until close })
        assertTrue("the provider is the last statement of the bar", block.substring(close + 1).trim() == "}")
        assertFalse("no per-icon tint workaround — the provider is the fix", bar.contains("tint ="))
    }

    @Test
    fun `the slider axis the arrows sit on is the master track - x 120 y 744 h 8, axis y 748`() {
        val track = Regex("""<rect x='120' y='(\d+)' width='196' height='(\d+)'""").find(source("docs/design/S02_fullwidth_light.svg"))
            ?: error("master zoom track not found")
        assertEquals(744f, track.groupValues[1].toFloat(), 0.001f)
        assertEquals(PdfSignerDimensions.SliderTrackHeight.value, track.groupValues[2].toFloat(), 0.001f)
        assertEquals(748f, track.groupValues[1].toFloat() + track.groupValues[2].toFloat() / 2f, 0.001f)
    }

    @Test
    fun `G8 - the landscape rail is outside FR-16 and keeps its two legacy offsets - the fix touched the dock only`() {
        val rail = source("ui/src/main/kotlin/de/ii/pdfsigner/ui/chrome/SideRail.kt")
        val offsets = Regex("""glyphOffset = DpOffset\(\(-6\)\.dp, \(-6\)\.dp\)""").findAll(rail).count()
        assertEquals("the pre-FR-16 landscape master's quirk stays unless the board rules on it (reports/T13a.md)", 2, offsets)
    }
}
