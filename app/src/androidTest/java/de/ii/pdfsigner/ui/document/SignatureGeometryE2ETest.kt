package de.ii.pdfsigner.ui.document

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSStream
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.ExportMode
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PageGeometry
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.export.PdfBoxExporter
import de.ii.pdfsigner.export.SignatureInkProvider
import de.ii.pdfsigner.pdfbox.PdfBoxDocument
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.ui.document.real.PlatformRendererDocument
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.SignatureGeometry
import de.ii.pdfsigner.ui.document.signature.asPlacementInk
import de.ii.pdfsigner.ui.document.real.PdfRendererTileSource
import java.io.File
import java.io.FileInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Rotated/cropped signature E2E on emulator-5560 (plan oracle):
 * one asymmetric BLUE signature is placed at the same VISUAL point in
 *  - the app's own renderer+overlay path,
 *  - editable export (raw /Ink annotations), and
 *  - flattened export (raw content operators).
 * Each exported file is saved and REOPENED through the production PdfBox/PdfRenderer
 * path before the blue masks are compared (location, bounds, asymmetric orientation).
 * W-4 (fw4.pdf, /Rotate 0, MediaBox==CropBox) is the good control; mixed pages prove
 * per-page routing.
 *
 * **Evidence boundary (review P3-2):** [drawAppSignature] is a geometry
 * re-implementation of the app overlay (the same `userToVisual` mapping + averaged
 * widths), NOT the production overlay/instrumentation path. The oracle proves
 * export-vs-geometry agreement; it is not evidence that the production overlay itself
 * renders correctly.
 */
@RunWith(AndroidJUnit4::class)
class SignatureGeometryE2ETest {

    private val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun initEngine() {
        PDFBoxResourceLoader.init(context.applicationContext)
    }

    private val zoom = 1.5f

    /** Asymmetric blue capture: centre (25,35); no rotational symmetry. */
    private val signature: SavedSignature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(0f, 0f, 6f),
                    StrokePoint(50f, 30f, 6f),
                    StrokePoint(10f, 70f, 6f),
                ),
                colorArgb = 0xFF0000FF.toInt(),
                baseWidth = 6f,
            ),
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(5f, 10f, 3f),
                    StrokePoint(35f, 10f, 3f),
                ),
                colorArgb = 0xFF0000FF.toInt(),
                baseWidth = 3f,
            ),
        ),
    )

    private data class Mask(
        val count: Int,
        val cx: Float,
        val cy: Float,
        val left: Int,
        val top: Int,
        val right: Int,
        val bottom: Int,
        val bits: BooleanArray,
        val width: Int,
        val height: Int,
    )

    private fun blueMask(base: IntArray, drawn: IntArray, w: Int, h: Int): Mask {
        val bits = BooleanArray(w * h)
        var count = 0
        var sx = 0L
        var sy = 0L
        var left = w
        var top = h
        var right = -1
        var bottom = -1
        for (y in 0 until h) {
            for (x in 0 until w) {
                val i = y * w + x
                val b0 = base[i]
                val b1 = drawn[i]
                val r0 = (b0 shr 16) and 0xFF
                val g0 = (b0 shr 8) and 0xFF
                val b00 = b0 and 0xFF
                val r1 = (b1 shr 16) and 0xFF
                val g1 = (b1 shr 8) and 0xFF
                val b11 = b1 and 0xFF
                val delta = abs(r1 - r0) + abs(g1 - g0) + abs(b11 - b00)
                if (b11 > 110 && b11 > r1 + 55 && b11 > g1 + 55 && delta > 60) {
                    bits[i] = true
                    count++
                    sx += x
                    sy += y
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (count <= 20) {
            var blueDominant = 0
            var changed = 0
            var maxB = 0
            for (i in drawn.indices) {
                val d = drawn[i]
                val r = (d shr 16) and 0xFF
                val g = (d shr 8) and 0xFF
                val b = d and 0xFF
                if (b > r + 40 && b > g + 40) blueDominant++
                if (d != base[i]) changed++
                if (b > maxB) maxB = b
            }
            error(
                "blue mask too small ($count px); blueDominant=$blueDominant changed=$changed " +
                    "maxB=$maxB w=$w h=$h",
            )
        }
        return Mask(count, sx.toFloat() / count, sy.toFloat() / count, left, top, right, bottom, bits, w, h)
    }

    private fun iou(a: Mask, b: Mask): Float {
        var inter = 0
        var union = 0
        for (i in a.bits.indices) {
            val x = a.bits[i]
            val y = b.bits[i]
            if (x && y) inter++
            if (x || y) union++
        }
        return if (union == 0) 1f else inter.toFloat() / union
    }

    /** Coarse 4x4 occupancy signature: a 180-degree flip changes it decisively. */
    private fun orientation(m: Mask): FloatArray {
        val cells = FloatArray(16)
        val w = m.right - m.left + 1
        val h = m.bottom - m.top + 1
        for (y in m.top..m.bottom) {
            for (x in m.left..m.right) {
                if (!m.bits[y * m.width + x]) continue
                val cx = ((x - m.left) * 4 / w).coerceIn(0, 3)
                val cy = ((y - m.top) * 4 / h).coerceIn(0, 3)
                cells[cy * 4 + cx] += 1f
            }
        }
        for (i in cells.indices) cells[i] /= m.count
        return cells
    }

    private fun assertMasksAgree(label: String, app: Mask, exported: Mask) {
        assertTrue(
            "$label: centroid dx=${abs(app.cx - exported.cx)} dy=${abs(app.cy - exported.cy)}",
            abs(app.cx - exported.cx) <= 2.5f && abs(app.cy - exported.cy) <= 2.5f,
        )
        assertTrue(
            "$label: bounds app=[${app.left},${app.top},${app.right},${app.bottom}] " +
                "exported=[${exported.left},${exported.top},${exported.right},${exported.bottom}]",
            abs(app.left - exported.left) <= 3 && abs(app.right - exported.right) <= 3 &&
                abs(app.top - exported.top) <= 3 && abs(app.bottom - exported.bottom) <= 3,
        )
        val overlap = iou(app, exported)
        assertTrue("$label: blue-mask IoU $overlap", overlap >= 0.72f)
        val a = orientation(app)
        val b = orientation(exported)
        val maxDelta = a.indices.maxOf { abs(a[it] - b[it]) }
        assertTrue("$label: asymmetric orientation cell delta $maxDelta", maxDelta <= 0.06f)
    }

    private fun copyAsset(name: String): File {
        val file = File(context.cacheDir, name)
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use { input ->
            file.outputStream().use { input.copyTo(it) }
        }
        return file
    }

    private fun openDocument(file: File): PdfBoxDocument {
        val source = PdfBoxDocumentSource { FileInputStream(file) }
        return source.openDocument(CoreUri(Uri.fromFile(file).toString()))
    }

    /** Renders the page through the production renderer-space matrix. */
    private fun renderPage(file: File, document: PdfBoxDocument, page: Int): Bitmap {
        val geometry = document.pageGeometry(page)
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            PlatformRendererDocument(pfd).use { renderer ->
                renderer.openPage(page).use { rendererPage ->
                    // Guard the probe-measured contract in the E2E too.
                    assertTrue(
                        "renderer dims ${rendererPage.widthPt}x${rendererPage.heightPt} vs " +
                            "raw crop ${geometry.visualWidth}x${geometry.visualHeight}",
                        abs(rendererPage.widthPt - geometry.visualWidth) <= 1f &&
                            abs(rendererPage.heightPt - geometry.visualHeight) <= 1f,
                    )
                    val w = (geometry.visualWidth * zoom).roundToInt()
                    val h = (geometry.visualHeight * zoom).roundToInt()
                    val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    val matrix = Matrix().apply {
                        setValues(
                            PdfRendererTileSource.tileMatrixValues(
                                geometry.visualBox,
                                geometry.visualBox,
                                zoom,
                            ),
                        )
                    }
                    rendererPage.render(bitmap, matrix)
                    return bitmap
                }
            }
        }
    }

    /** The app's overlay: raw placed ink -> visual top-left/y-down via PageGeometry. */
    private fun drawAppSignature(base: Bitmap, geometry: PageGeometry, strokes: List<InkStroke>): Bitmap {
        val out = base.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)
        val paint = Paint().apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            isAntiAlias = true
        }
        for (stroke in strokes) {
            paint.color = stroke.colorArgb
            for (i in 0 until stroke.points.size - 1) {
                val a = stroke.points[i]
                val b = stroke.points[i + 1]
                val va = geometry.userToVisual(PdfPoint(a.x, a.y))
                val vb = geometry.userToVisual(PdfPoint(b.x, b.y))
                paint.strokeWidth = ((a.width + b.width) / 2f) * zoom
                canvas.drawLine(va.x * zoom, va.y * zoom, vb.x * zoom, vb.y * zoom, paint)
            }
        }
        return out
    }

    private fun argb(bitmap: Bitmap): IntArray {
        val out = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(out, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        return out
    }

    /**
     * Editable-mode visual oracle: Android PdfRenderer does not rasterize annotation
     * appearances, so the exported /Ink annotations' REAL /AP streams are placed into
     * page content with the PDF appearance matrix (BBox -> /Rect translation) and the
     * page is then rendered by PdfRenderer. This exercises the actual editable-export
     * appearance, not a re-implementation of it.
     */
    private fun flattenEditableAppearances(bytes: ByteArray, pageIndex: Int): ByteArray {
        val doc = com.tom_roush.pdfbox.pdmodel.PDDocument.load(bytes)
        doc.use {
            val page = doc.getPage(pageIndex)
            val resources = page.resources ?: com.tom_roush.pdfbox.pdmodel.PDResources().also {
                page.resources = it
            }
            var index = 0
            for (annot in page.annotations) {
                val dict = annot.cosObject
                if ((dict.getDictionaryObject(COSName.SUBTYPE) as? COSName)?.name != "Ink") continue
                val ap = dict.getDictionaryObject(COSName.AP) as COSDictionary
                val stream = ap.getDictionaryObject(COSName.N) as COSStream
                val form = com.tom_roush.pdfbox.pdmodel.graphics.form.PDFormXObject(stream)
                resources.put(COSName.getPDFName("GeomAp${index++}"), form)
                val rect = dict.getDictionaryObject(COSName.RECT) as COSArray
                val minX = (rect.getObject(0) as com.tom_roush.pdfbox.cos.COSNumber).floatValue()
                val minY = (rect.getObject(1) as com.tom_roush.pdfbox.cos.COSNumber).floatValue()
                com.tom_roush.pdfbox.pdmodel.PDPageContentStream(
                    doc,
                    page,
                    com.tom_roush.pdfbox.pdmodel.PDPageContentStream.AppendMode.APPEND,
                    false,
                    true,
                ).use { cs ->
                    cs.saveGraphicsState()
                    cs.transform(com.tom_roush.pdfbox.util.Matrix.getTranslateInstance(minX, minY))
                    cs.drawForm(form)
                    cs.restoreGraphicsState()
                }
            }
            check(index > 0) { "no /Ink annotations found on page $pageIndex" }
            page.cosObject.removeItem(COSName.getPDFName("Annots"))
            return java.io.ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }

    private fun verifyFixture(name: String, pages: List<Int>, visualTarget: PdfPoint) {
        val file = copyAsset(name)
        val document = openDocument(file)
        try {
            for (page in pages) {
                val geometry = document.pageGeometry(page)
                val rawTarget = geometry.visualToUser(visualTarget)
                val placement = SignaturePlacement(
                    page = page,
                    position = rawTarget,
                    scale = 1f,
                    rotationDegrees = 0f,
                    ink = signature.asPlacementInk(),
                )
                val placed = SignatureGeometry.placedStrokes(signature.asPlacementInk(), placement)
                val base = renderPage(file, document, page)
                val appDrawn = drawAppSignature(base, geometry, placed)
                val basePixels = argb(base)
                val appMask = blueMask(basePixels, argb(appDrawn), base.width, base.height)

                val state = DocState(
                    pageCount = document.pageCount,
                    currentPage = page,
                    fieldValues = emptyMap(),
                    inkStrokes = emptyList(),
                    freeTexts = emptyList(),
                    signaturePlacements = listOf(placement),
                )
                val exporter = PdfBoxExporter(
                    opener = { FileInputStream(file) },
                    signatureInk = SignatureInkProvider { p ->
                        SignatureGeometry.placedStrokes(p.ink ?: error("placement ink missing"), p)
                    },
                )
                val uri = CoreUri(Uri.fromFile(file).toString())
                for (mode in listOf(ExportMode.PREFILLED_EDITABLE_FORM, ExportMode.FLATTENED_FINAL)) {
                    val bytes = exporter.export(uri, state, mode)
                    // Save/reopen through the real file + engine path (not just memory).
                    val outFile = File(context.cacheDir, "reopened-$name-${mode.name}-$page.pdf")
                    outFile.writeBytes(bytes)
                    val reopened = openDocument(outFile)
                    try {
                        val rendered = if (mode == ExportMode.PREFILLED_EDITABLE_FORM) {
                            // Android PdfRenderer ignores /Annots; rasterize the real
                            // exported /AP streams through a test-only content wrapper.
                            val apBytes = flattenEditableAppearances(bytes, page)
                            val apFile = File(context.cacheDir, "ap-$name-$page.pdf")
                            apFile.writeBytes(apBytes)
                            val apDoc = openDocument(apFile)
                            try {
                                renderPage(apFile, apDoc, page)
                            } finally {
                                apDoc.pdf.close()
                            }
                        } else {
                            renderPage(outFile, reopened, page)
                        }
                        val mask = try {
                            blueMask(basePixels, argb(rendered), base.width, base.height)
                        } catch (e: Throwable) {
                            throw AssertionError("$name page=$page mode=$mode: ${e.message}", e)
                        }
                        assertMasksAgree("$name page=$page mode=$mode", appMask, mask)
                    } finally {
                        reopened.pdf.close()
                    }
                }
            }
        } finally {
            document.pdf.close()
        }
    }

    @Test
    fun `w4 control app editable and flattened agree at the same visual location`() {
        verifyFixture("fw4.pdf", listOf(0), PdfPoint(200f, 300f))
    }

    @Test
    fun `rotated and cropped variants agree in app editable and flattened`() {
        for (name in listOf(
            "fw4-r90.pdf",
            "fw4-r180.pdf",
            "fw4-r270.pdf",
            "fw4-crop.pdf",
            "fw4-offset-r180.pdf",
            "fw4-userunit.pdf",
        )) {
            verifyFixture(name, listOf(0), PdfPoint(200f, 300f))
        }
    }

    @Test
    fun `mixed geometry pages route each placement through its own page geometry`() {
        verifyFixture("fw4-mixed-geometry.pdf", listOf(0, 1, 2, 3, 4), PdfPoint(150f, 200f))
    }
}
