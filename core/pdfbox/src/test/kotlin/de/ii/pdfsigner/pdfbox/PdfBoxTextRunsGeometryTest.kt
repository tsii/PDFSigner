package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.pdmodel.PDDocument
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.font.TextRun
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Review P2-2 — REAL-GLYPH witness for [PdfBoxTextRuns] on rotated and cropped pages.
 *
 * The fixture is a hand-written PDF with one standard-14 Helvetica `Tj` at a known RAW
 * user-space baseline (150, 600), 20 pt. Page `/Rotate` and `/CropBox` change only the
 * view; the run's raw rect must stay identical. In particular this catches the port's
 * PDFTextStripper convention: `xDirAdj`/`yDirAdj` are CropBox-relative top-left/y-down
 * in the UNROTATED frame, so mapping them through the rotated visual frame would move
 * the run on 90/180/270 pages.
 */
class PdfBoxTextRunsGeometryTest {

    @BeforeTest
    fun initPort() = PortTestInit.init()

    private val media = floatArrayOf(0f, 0f, 600f, 800f)
    private val crop = floatArrayOf(100f, 100f, 500f, 700f)

    /** 20 pt Helvetica "GLYPH": width from the standard-14 AFM; height = port maxHeight. */
    private val glyphWidth = 67.8f
    private val glyphHeight = 11.56f

    private fun runs(rotation: Int, cropped: Boolean): List<TextRun> {
        val bytes = TestPdfs.glyphPage(
            mediaBox = media,
            cropBox = if (cropped) crop else null,
            rotation = rotation,
        )
        return PDDocument.load(bytes).use { doc -> PdfBoxTextRuns(doc).runsOn(0) }
    }

    private fun assertKnownRawGlyphRect(runs: List<TextRun>) {
        // PDFTextStripper may split one Tj into several writeString callbacks (observed
        // on 90/270); the concatenation and the union of their raw rects are the glyph
        // run's contract.
        assertEquals("GLYPH", runs.joinToString("") { it.text })
        for (run in runs) {
            assertEquals(20f, run.sizePt, 0.001f)
            assertEquals("Helvetica", run.family)
        }
        val rect = runs.map { it.rect }.reduce { a, b ->
            PdfRect(
                left = minOf(a.left, b.left),
                bottom = minOf(a.bottom, b.bottom),
                right = maxOf(a.right, b.right),
                top = maxOf(a.top, b.top),
            )
        }
        // Raw baseline (150,600); the run box extends right by the glyph advance and up
        // by the port's glyph-box height. Crop and rotation do NOT change this rect.
        assertEquals(150f, rect.left, 0.02f)
        assertEquals(600f, rect.bottom, 0.02f)
        assertEquals(150f + glyphWidth, rect.right, 0.02f)
        assertEquals(600f + glyphHeight, rect.top, 0.02f)
    }

    @Test
    fun `real glyph at known raw baseline on an unrotated page`() {
        val runs = runs(rotation = 0, cropped = false)
        assertEquals(1, runs.size)
        assertKnownRawGlyphRect(runs)
    }

    @Test
    fun `cropped page uses crop top-left as stripper origin`() {
        // Crop [100,100,500,700]: raw (150,600) is (50,100) from the crop top-left.
        // The extracted rect must still be the RAW (150,600) rect, not crop-relative.
        val runs = runs(rotation = 0, cropped = true)
        assertEquals(1, runs.size)
        assertKnownRawGlyphRect(runs)
    }

    @Test
    fun `rotated cropped pages keep the same raw glyph rect`() {
        for (rotation in listOf(0, 90, 180, 270)) {
            assertKnownRawGlyphRect(runs(rotation = rotation, cropped = true))
        }
    }

    @Test
    fun `run rect is raw user space and not crop-relative`() {
        val runs = runs(rotation = 90, cropped = true)
        for (run in runs) {
            assertTrue(run.rect.left >= 100f && run.rect.right <= 500f)
            assertTrue(run.rect.bottom >= 100f && run.rect.top <= 700f)
        }
        // Crop-relative would be (50,100)-(117.8,111.56); raw is (150,600)-(217.8,611.56).
        assertTrue(runs.all { it.rect.left >= 150f && it.rect.bottom >= 600f })
    }
}
