package de.ii.pdfsigner.ui.document

import de.ii.pdfsigner.R
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element

/**
 * C1 OWED-DARK-PAGE token-table witness (plain JVM): the resource tables
 * `res/values/colors.xml` + `bools.xml` and their `values-night` overrides are parsed as XML
 * and pinned against the board verdict (`reports/BOARD_C1_DARK_PAGE_VERDICT.md`):
 *
 * - **AC-7** the light table carries exactly the surface's historical hardcoded literals
 *   (white sheet, `#E8E8E8` tile placeholder, `#CAC4D0` outline, 18 % shadow) and both
 *   behaviour switches off;
 * - **AC-1/2/4/5** the night table carries the masters' values (`#141218` window,
 *   `#2B2930` placeholder, `#FFFFFF` paper and streaming tiles, `#49454F` outline and
 *   skeleton bars, 45 % shadow) with both switches on;
 * - every token [SurfaceColors.resolve] reads exists in BOTH tables (a night table that
 *   lacks one would throw and drop the WHOLE table to the light sandbox fallback — it must
 *   not come to that);
 * - no night token carries a light leak colour (`#E8E8E8` / `#FEF7FF` / `#CAC4D0` /
 *   `#D0CAD1` — AC-3's forbidden pixels);
 * - the two sandbox tables ([SurfaceColors.LIGHT] / [SurfaceColors.DARK]) that the
 *   resource-less Robolectric witnesses inject equal the resource tables, so what those
 *   witnesses pin IS the production night treatment.
 *
 * The app unit-test sandbox has no resource table (`isIncludeAndroidResources = false`), so
 * this witness reads the XML source files instead — the same files AAPT2 links into the APK.
 */
class SurfaceColorsTokenTableTest {

    private val colourTokens = listOf(
        "document_surface_background", "page_placeholder", "page_paper", "page_tile_placeholder",
        "page_placeholder_tile", "page_outline", "page_shadow", "page_skeleton_bar", "capture_surface_background",
    )
    private val boolTokens = listOf("page_outline_inset", "page_placeholder_skeleton_bars")

    private fun resDir(): File {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val light = File(dir, "src/main/res/values/colors.xml")
            if (light.isFile && File(dir, "src/main/res/values-night/colors.xml").isFile) return dir
            dir = dir.parentFile
        }
        error("app/src/main/res not found from ${System.getProperty("user.dir")}")
    }

    private fun parse(file: File): Map<String, String> {
        assertTrue("resource file missing: $file", file.isFile)
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val nodes = doc.getElementsByTagName("*")
        val out = HashMap<String, String>()
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as Element
            val name = e.getAttribute("name")
            if (name.isNotEmpty()) out[name] = e.textContent.trim()
        }
        return out
    }

    /** "#AARRGGBB" / "#RRGGBB" → packed ARGB int (the value `Resources.getColor` returns). */
    private fun argb(v: String): Int {
        val hex = v.removePrefix("#")
        return when (hex.length) {
            8 -> hex.toLong(16).toInt()
            6 -> ((0xFFL shl 32) or hex.toLong(16)).toInt()
            else -> error("unexpected colour literal $v")
        }
    }

    private fun hex(c: Int) = String.format("#%08X", c)

    private fun table(dir: File, night: Boolean): Map<String, String> {
        val sub = if (night) "values-night" else "values"
        val colours = parse(File(dir, "src/main/res/$sub/colors.xml"))
        val bools = parse(File(dir, "src/main/res/$sub/bools.xml"))
        return colours + bools
    }

    @Test
    fun `light table - the historical literals and both switches off (AC-7)`() {
        val light = table(resDir(), night = false)
        for (t in colourTokens) assertTrue("light table lacks colour token $t", t in light)
        for (t in boolTokens) assertTrue("light table lacks bool token $t", t in light)
        assertEquals("#FFFEF7FF", light["document_surface_background"])
        assertEquals(0xFFFFFFFF.toInt(), argb(light.getValue("page_placeholder"))) // was pagePaint WHITE
        assertEquals(0xFFFFFFFF.toInt(), argb(light.getValue("page_paper")))
        assertEquals(0xFFE8E8E8.toInt(), argb(light.getValue("page_tile_placeholder"))) // was the hardcoded placeholder
        assertEquals(0xFFE8E8E8.toInt(), argb(light.getValue("page_placeholder_tile"))) // same grey before the first tile
        assertEquals(0xFFCAC4D0.toInt(), argb(light.getValue("page_outline")))
        assertEquals(0x2E000000, argb(light.getValue("page_shadow")))
        assertEquals(0xFFFFFFFF.toInt(), argb(light.getValue("capture_surface_background")))
        assertEquals("false", light["page_outline_inset"])
        assertEquals("false", light["page_placeholder_skeleton_bars"])
    }

    @Test
    fun `night table - the masters' page treatment and both switches on (AC-1_2_4_5)`() {
        val night = table(resDir(), night = true)
        for (t in colourTokens) assertTrue("night table lacks colour token $t (whole-table fallback risk)", t in night)
        for (t in boolTokens) assertTrue("night table lacks bool token $t", t in night)
        // AC-1: the window is #141218 — the page colour #2B2930 belongs to page rects only.
        assertEquals(0xFF141218.toInt(), argb(night.getValue("document_surface_background")))
        // AC-2: the placeholder page rect.
        assertEquals(0xFF2B2930.toInt(), argb(night.getValue("page_placeholder")))
        // AC-4: paper stays opaque true white, streaming tiles paint paper (no #E8E8E8 patch).
        assertEquals(0xFFFFFFFF.toInt(), argb(night.getValue("page_paper")))
        assertEquals(0xFFFFFFFF.toInt(), argb(night.getValue("page_tile_placeholder")))
        // AC-2: nothing covers the placeholder sheet + skeleton bars before the first tile.
        assertEquals(0x00000000, argb(night.getValue("page_placeholder_tile")))
        // AC-5: outline + shadow.
        assertEquals(0xFF49454F.toInt(), argb(night.getValue("page_outline")))
        assertEquals(0x73000000, argb(night.getValue("page_shadow")))
        // AC-2: skeleton bars.
        assertEquals(0xFF49454F.toInt(), argb(night.getValue("page_skeleton_bar")))
        // The S04 capture surface follows the same theme (its own token, AC-8 scope).
        assertEquals(0xFF2B2930.toInt(), argb(night.getValue("capture_surface_background")))
        assertEquals("true", night["page_outline_inset"])
        assertEquals("true", night["page_placeholder_skeleton_bars"])
    }

    @Test
    fun `no night token carries a light leak colour (AC-3)`() {
        val night = table(resDir(), night = true)
        val leaks = setOf(0xFFE8E8E8, 0xFFFEF7FF, 0xFFCAC4D0, 0xFFD0CAD1).map { it.toInt() }
        for (t in colourTokens) {
            val v = argb(night.getValue(t))
            assertFalse("night token $t is a forbidden light leak ${hex(v)}", v in leaks)
        }
    }

    @Test
    fun `the sandbox tables the Robolectric witnesses inject equal the resource tables`() {
        val dir = resDir()
        val light = table(dir, night = false)
        val night = table(dir, night = true)
        fun c(m: Map<String, String>, t: String) = argb(m.getValue(t))
        fun b(m: Map<String, String>, t: String) = m.getValue(t).toBoolean()
        // The one deliberate difference: the sandbox WINDOW keeps the surface's historical
        // #EEEEEE fallback (the resource-less Robolectric frame witnesses pin that grey), while
        // the resource table carries the light `surface` #FEF7FF. Every page token matches.
        assertEquals(0xFFEEEEEE.toInt(), SurfaceColors.LIGHT.window)
        assertEquals(c(night, "document_surface_background"), SurfaceColors.DARK.window)
        assertEquals(c(light, "page_placeholder"), SurfaceColors.LIGHT.pagePlaceholder)
        assertEquals(c(light, "page_paper"), SurfaceColors.LIGHT.pagePaper)
        assertEquals(c(light, "page_tile_placeholder"), SurfaceColors.LIGHT.tilePlaceholder)
        assertEquals(c(light, "page_placeholder_tile"), SurfaceColors.LIGHT.placeholderTile)
        assertEquals(c(light, "page_outline"), SurfaceColors.LIGHT.outline)
        assertEquals(c(light, "page_shadow"), SurfaceColors.LIGHT.shadow)
        assertEquals(c(light, "page_skeleton_bar"), SurfaceColors.LIGHT.skeletonBar)
        assertEquals(b(light, "page_outline_inset"), SurfaceColors.LIGHT.outlineInset)
        assertEquals(b(light, "page_placeholder_skeleton_bars"), SurfaceColors.LIGHT.skeletonBars)

        assertEquals(c(night, "document_surface_background"), SurfaceColors.DARK.window)
        assertEquals(c(night, "page_placeholder"), SurfaceColors.DARK.pagePlaceholder)
        assertEquals(c(night, "page_paper"), SurfaceColors.DARK.pagePaper)
        assertEquals(c(night, "page_tile_placeholder"), SurfaceColors.DARK.tilePlaceholder)
        assertEquals(c(night, "page_placeholder_tile"), SurfaceColors.DARK.placeholderTile)
        assertEquals(c(night, "page_outline"), SurfaceColors.DARK.outline)
        assertEquals(c(night, "page_shadow"), SurfaceColors.DARK.shadow)
        assertEquals(c(night, "page_skeleton_bar"), SurfaceColors.DARK.skeletonBar)
        assertEquals(b(night, "page_outline_inset"), SurfaceColors.DARK.outlineInset)
        assertEquals(b(night, "page_placeholder_skeleton_bars"), SurfaceColors.DARK.skeletonBars)
    }

    /** The resource ids the production resolver reads are the ones pinned above (compile-time link). */
    @Test
    fun `resolver resource ids exist`() {
        val ids = listOf(
            R.color.document_surface_background, R.color.page_placeholder, R.color.page_paper,
            R.color.page_tile_placeholder, R.color.page_placeholder_tile, R.color.page_outline, R.color.page_shadow,
            R.color.page_skeleton_bar, R.color.capture_surface_background,
            R.bool.page_outline_inset, R.bool.page_placeholder_skeleton_bars,
        )
        assertEquals(ids.size, ids.distinct().size)
    }
}
