package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.FreeTextItem
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SignaturePlacement
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * Rotated/cropped export witnesses: both modes keep RAW PDF user-space coordinates
 * (no export-side rotation, no double transform), page geometry metadata survives,
 * and the flattened append path's reset-context isolates appended operators from a
 * malformed original content stream (unbalanced q / residual cm).
 */
class RotatedExportWitnessTest {

    @BeforeTest
    fun initPort() = ExportTestInit.init()

    private val media = PDRectangle(0f, 0f, 611.976f, 791.968f)
    private val crop = PDRectangle(36f, 48f, 539.976f, 671.968f)

    private val rawInk = WitnessSupport.inkStroke(page = 0)
    private val rawText = FreeTextItem(
        page = 0,
        text = "Rotated raw text",
        fontSizePt = 12f,
        position = PdfPoint(100f, 150f),
        family = "Helvetica",
    )
    private val placement = SignaturePlacement(
        page = 0,
        position = PdfPoint(300f, 200f),
        scale = 1f,
        rotationDegrees = 0f,
    )

    private val state = DocState(
        pageCount = 1,
        currentPage = 0,
        fieldValues = emptyMap(),
        inkStrokes = listOf(rawInk),
        freeTexts = listOf(rawText),
        signaturePlacements = listOf(placement),
    )

    /** One-page rotated/cropped PDF; [malformed] adds unbalanced q + residual cm content. */
    private fun fixture(
        rotation: Int = 180,
        withCrop: Boolean = true,
        userUnit: Float? = null,
        malformed: Boolean = false,
    ): ByteArray {
        val doc = PDDocument()
        doc.use {
            val page = PDPage(media)
            if (withCrop) page.cropBox = crop
            page.rotation = rotation
            userUnit?.let { page.userUnit = it }
            if (malformed) {
                val raw = "q\n1 0 0 1 100 100 cm\n0 0 1 rg\n10 10 20 20 re f\n"
                page.setContents(
                    PDStream(doc, ByteArrayInputStream(raw.toByteArray(Charsets.ISO_8859_1))),
                )
            }
            doc.addPage(page)
            return ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }

    private fun export(bytes: ByteArray, mode: ExportMode): ByteArray =
        WitnessSupport.exporter(bytes, WitnessSupport.Signature.provider)
            .exportDetailed(WitnessSupport.uri, state, mode)
            .output

    private fun assertGeometrySurvives(
        pdf: PDDocument,
        rotation: Int,
        userUnit: Float?,
        cropped: Boolean = true,
    ) {
        val page = pdf.getPage(0)
        assertEquals(rotation, ((page.rotation % 360) + 360) % 360)
        if (cropped) {
            assertEquals(36f, page.cropBox.lowerLeftX, 1e-3f)
            assertEquals(48f, page.cropBox.lowerLeftY, 1e-3f)
            assertEquals(575.976f, page.cropBox.upperRightX, 1e-3f)
            assertEquals(719.968f, page.cropBox.upperRightY, 1e-3f)
        } else {
            assertEquals(0f, page.cropBox.lowerLeftX, 1e-3f)
            assertEquals(0f, page.cropBox.lowerLeftY, 1e-3f)
            assertEquals(611.976f, page.cropBox.upperRightX, 1e-3f)
            assertEquals(791.968f, page.cropBox.upperRightY, 1e-3f)
        }
        if (userUnit != null) assertEquals(userUnit, page.userUnit, 1e-4f)
    }

    private fun freeTextRect(pdf: PDDocument): FloatArray {
        val dict = WitnessSupport.annotsOf(pdf, 0).first { annot ->
            (annot.getDictionaryObject(COSName.SUBTYPE) as? COSName)?.name == "FreeText"
        }
        val rect = dict.getDictionaryObject(COSName.RECT) as COSArray
        return FloatArray(rect.size()) { i ->
            (rect.getObject(i) as com.tom_roush.pdfbox.cos.COSNumber).floatValue()
        }
    }

    // ------------------------------------------------------------------ editable

    @Test
    fun `editable export on rotated cropped page keeps raw ink text and signature coords`() {
        WitnessSupport.reload(export(fixture(), ExportMode.PREFILLED_EDITABLE_FORM)).use { re ->
            assertGeometrySurvives(re, rotation = 180, userUnit = null)
            val inks = WitnessSupport.inkAnnotsOf(re, 0)
            // Pen stroke keeps its raw points.
            val pen = inks.first { it.points.first().first < 100f }
            assertEquals(
                listOf(72f to 700f, 140f to 660f, 220f to 690f),
                pen.points,
            )
            // Signature ink keeps the provider's raw placed points (275,180 / 300,220 / 325,190).
            val signature = inks.first { it.points.first().first == 275f }
            assertEquals(275f, signature.points[0].first, 1e-3f)
            assertEquals(180f, signature.points[0].second, 1e-3f)
            assertEquals(300f, signature.points[1].first, 1e-3f)
            assertEquals(220f, signature.points[1].second, 1e-3f)
            // Free-text /Rect is anchored at the raw baseline position.
            val rect = freeTextRect(re)
            assertEquals(100f, rect[0], 1e-3f)
            assertTrue(rect[1] < 150f && rect[3] > 150f, "free-text rect must contain raw y=150: ${rect.toList()}")
        }
    }

    @Test
    fun `editable appearance BBox is rect-sized at origin and maps onto the raw Rect`() {
        WitnessSupport.reload(export(fixture(), ExportMode.PREFILLED_EDITABLE_FORM)).use { re ->
            val inkDicts = WitnessSupport.annotsOf(re, 0).filter { annot ->
                (annot.getDictionaryObject(COSName.SUBTYPE) as? COSName)?.name == "Ink"
            }
            assertTrue(inkDicts.isNotEmpty())
            for (dict in inkDicts) {
                val rect = (dict.getDictionaryObject(COSName.RECT) as COSArray)
                    .map { (it as com.tom_roush.pdfbox.cos.COSNumber).floatValue() }
                val ap = dict.getDictionaryObject(COSName.AP) as com.tom_roush.pdfbox.cos.COSDictionary
                val normal = ap.getDictionaryObject(COSName.N) as com.tom_roush.pdfbox.cos.COSStream
                val bbox = (normal.getDictionaryObject(COSName.BBOX) as COSArray)
                    .map { (it as com.tom_roush.pdfbox.cos.COSNumber).floatValue() }
                // /Rect stays in RAW page user space; the AP BBox starts at (0,0) with
                // the /Rect size, so the viewer maps it exactly onto the raw rect.
                assertEquals(0f, bbox[0], 1e-3f)
                assertEquals(0f, bbox[1], 1e-3f)
                assertEquals(rect[2] - rect[0], bbox[2], 1e-3f)
                assertEquals(rect[3] - rect[1], bbox[3], 1e-3f)
                assertTrue(rect[0] > 100f || rect[1] > 100f, "raw /Rect must not be normalized: $rect")
            }
        }
    }

    @Test
    fun `editable export preserves UserUnit metadata without scaling raw coordinates`() {
        WitnessSupport.reload(
            export(fixture(withCrop = false, userUnit = 1.5f), ExportMode.PREFILLED_EDITABLE_FORM),
        ).use { re ->
            assertGeometrySurvives(re, rotation = 180, userUnit = 1.5f, cropped = false)
            val pen = WitnessSupport.inkAnnotsOf(re, 0).first { it.points.first().first < 100f }
            assertEquals(72f, pen.points[0].first, 1e-3f)
            assertEquals(700f, pen.points[0].second, 1e-3f)
        }
    }

    // ------------------------------------------------------------------ flattened

    @Test
    fun `flattened export on rotated cropped page appends raw operators without rotation`() {
        WitnessSupport.reload(export(fixture(), ExportMode.FLATTENED_FINAL)).use { re ->
            assertGeometrySurvives(re, rotation = 180, userUnit = null)
            val streams = WitnessSupport.contentStreamsOf(re, 0)
            val appended = streams.last()
            // Pen raw operator coordinates (exact raw values, not visually remapped).
            assertTrue(Regex("72(\\.0+)? 700(\\.0+)? m").containsMatchIn(appended), appended)
            assertTrue(Regex("140(\\.0+)? 660(\\.0+)? l").containsMatchIn(appended), appended)
            // Free text raw baseline anchor.
            assertTrue(Regex("100(\\.0+)? 150(\\.0+)? (Tm|Td)").containsMatchIn(appended), appended)
            // Signature raw placed coordinates.
            assertTrue(Regex("275(\\.0+)? 180(\\.0+)? m").containsMatchIn(appended), appended)
            assertTrue(Regex("300(\\.0+)? 220(\\.0+)? l").containsMatchIn(appended), appended)
            // No export-side rotation/flip matrix was injected.
            assertTrue("cm" !in appended, "export must not add a page-rotation cm: $appended")
        }
    }

    @Test
    fun `flattened export on UserUnit page keeps raw coordinates and UserUnit`() {
        WitnessSupport.reload(
            export(fixture(withCrop = false, userUnit = 1.5f), ExportMode.FLATTENED_FINAL),
        ).use { re ->
            assertGeometrySurvives(re, rotation = 180, userUnit = 1.5f, cropped = false)
            val appended = WitnessSupport.contentStreamsOf(re, 0).last()
            assertTrue(Regex("72(\\.0+)? 700(\\.0+)? m").containsMatchIn(appended), appended)
        }
    }

    // ------------------------------------------------------------------ reset-context witness

    @Test
    fun `malformed original q and residual cm cannot leak into appended flattened content`() {
        val out = export(fixture(malformed = true), ExportMode.FLATTENED_FINAL)
        WitnessSupport.reload(out).use { re ->
            val streams = WitnessSupport.contentStreamsOf(re, 0)
            assertTrue(
                streams.size >= 3,
                "q-save stream + original + appended stream expected: ${streams.size}: " +
                    streams.joinToString("||"),
            )
            // PDFBox append+resetContext prepends a graphics-state save stream...
            assertEquals("q", streams.first().trim())
            // ...and starts the appended stream with the matching restore, so the
            // original residual cm / unbalanced q cannot affect our operators.
            val appended = streams.last()
            assertTrue(appended.trimStart().startsWith("Q"), appended)
            assertTrue(Regex("72(\\.0+)? 700(\\.0+)? m").containsMatchIn(appended), appended)
        }
    }

    @Test
    fun `mixed rotation pages route raw content to their own page`() {
        val doc = PDDocument()
        val bytes = doc.use {
            val p0 = PDPage(media).apply { rotation = 0 }
            val p1 = PDPage(media).apply { rotation = 90 }
            val p2 = PDPage(media).apply { rotation = 270 }
            doc.addPage(p0)
            doc.addPage(p1)
            doc.addPage(p2)
            ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
        val multiState = state.copy(
            pageCount = 3,
            inkStrokes = listOf(
                WitnessSupport.inkStroke(page = 0, dx = 0f),
                WitnessSupport.inkStroke(page = 1, dx = 10f),
                WitnessSupport.inkStroke(page = 2, dx = 20f),
            ),
            freeTexts = emptyList(),
            signaturePlacements = emptyList(),
        )
        val out = WitnessSupport.exporter(bytes).exportDetailed(
            WitnessSupport.uri,
            multiState,
            ExportMode.FLATTENED_FINAL,
        ).output
        WitnessSupport.reload(out).use { re ->
            assertEquals(0, re.getPage(0).rotation)
            assertEquals(90, re.getPage(1).rotation)
            assertEquals(270, re.getPage(2).rotation)
            for ((page, dx) in listOf(0 to 0f, 1 to 10f, 2 to 20f)) {
                val appended = WitnessSupport.contentStreamsOf(re, page).last()
                val expectedX = 72f + dx
                assertTrue(
                    Regex("${expectedX.toInt()}(\\.0+)? 700(\\.0+)? m").containsMatchIn(appended),
                    "page $page must carry its raw stroke: $appended",
                )
            }
            assertNotNull(re)
        }
    }
}
