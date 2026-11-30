package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.cos.COSArray
import com.tom_roush.pdfbox.cos.COSDictionary
import com.tom_roush.pdfbox.cos.COSName
import com.tom_roush.pdfbox.cos.COSString
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.common.PDStream
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDAcroForm
import com.tom_roush.pdfbox.pdmodel.interactive.form.PDTextField
import com.tom_roush.pdfbox.text.PDFTextStripper
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.cos
import kotlin.math.sin

/**
 * T9 — shared witness support for the :export battery (test sources).
 * All fixture access goes through the shared T0aFixtures loader (custody-pinned).
 */
internal object WitnessSupport {

    fun exporter(bytes: ByteArray, signatureInk: SignatureInkProvider = SignatureInkProvider { emptyList() }): PdfBoxExporter =
        PdfBoxExporter(opener = { _ -> ByteArrayInputStream(bytes) }, signatureInk = signatureInk)

    val uri: Uri = Uri("fixture://in-memory")

    fun reload(bytes: ByteArray): PDDocument = PDDocument.load(bytes)

    fun saveAndReload(pdf: PDDocument): PDDocument =
        reload(ByteArrayOutputStream().also { pdf.save(it) }.toByteArray())

    /** Page-scoped text extraction (1-based pages, like PDFTextStripper's own API). */
    fun textOfPage(bytes: ByteArray, page: Int): String =
        PDDocument.load(bytes).use { pdf ->
            val stripper = PDFTextStripper()
            stripper.startPage = page
            stripper.endPage = page
            stripper.getText(pdf)
        }

    /** All annotations of [page] (0-based) as raw COS dictionaries (indirect refs resolved). */
    fun annotsOf(pdf: PDDocument, page: Int): List<COSDictionary> =
        try {
            pdf.getPage(page).annotations.map { it.cosObject }
        } catch (e: java.io.IOException) {
            throw IllegalStateException("cannot read annotations of page $page", e)
        }

    /** The DECODED content streams of a page, in order (append mode appends last). */
    fun contentStreamsOf(pdf: PDDocument, page: Int): List<String> =
        try {
            pdf.getPage(page).contentStreams.asSequence().map { String(it.toByteArray()) }.toList()
        } catch (e: java.io.IOException) {
            throw IllegalStateException("cannot read content of page $page", e)
        }

    /** The /Ink annotations of a page, as (InkList points, AP-present, rect) tuples. */
    data class InkAnnot(val points: List<Pair<Float, Float>>, val hasAp: Boolean, val rect: FloatArray)

    fun inkAnnotsOf(pdf: PDDocument, page: Int): List<InkAnnot> =
        annotsOf(pdf, page)
            .filter { (it.getDictionaryObject(COSName.SUBTYPE) as? COSName)?.name == "Ink" }
            .map { dict ->
                val inkList = dict.getDictionaryObject(COSName.getPDFName("InkList")) as COSArray
                val path = inkList.getObject(0) as COSArray
                val points = (0 until path.size() step 2).map {
                    val x = (path.getObject(it) as com.tom_roush.pdfbox.cos.COSNumber).floatValue()
                    val y = (path.getObject(it + 1) as com.tom_roush.pdfbox.cos.COSNumber).floatValue()
                    x to y
                }
                val rect = (dict.getDictionaryObject(COSName.RECT) as COSArray).map { (it as com.tom_roush.pdfbox.cos.COSNumber).floatValue() }
                InkAnnot(points, dict.getDictionaryObject(COSName.AP) != null, rect.toFloatArray())
            }

    fun freeTextAnnotsOf(pdf: PDDocument, page: Int): List<Pair<String, Boolean>> =
        annotsOf(pdf, page)
            .filter { (it.getDictionaryObject(COSName.SUBTYPE) as? COSName)?.name == "FreeText" }
            .map { (it.getDictionaryObject(COSName.CONTENTS) as COSString).string to (it.getDictionaryObject(COSName.AP) != null) }

    /** Non-empty byte length of the /AP /N state stream of an annotation (0 = absent). */
    fun normalAppearanceLength(dict: COSDictionary): Int {
        val ap = dict.getDictionaryObject(COSName.AP) as? COSDictionary ?: return 0
        val normal = ap.getDictionaryObject(COSName.N) ?: return 0
        return try {
            when (normal) {
                is com.tom_roush.pdfbox.cos.COSStream -> PDStream(normal).toByteArray().size
                else -> 0
            }
        } catch (e: Exception) {
            0
        }
    }

    // ------------------------------------------------------------- an ink stroke

    /** A 3-point diagonal stroke, all widths 2f — deterministic ink geometry. */
    fun inkStroke(page: Int, dx: Float = 0f, dy: Float = 0f, color: Int = 0xFF1B5AC8.toInt()): InkStroke =
        InkStroke(
            page = page,
            points = listOf(
                StrokePoint(72f + dx, 700f + dy, 2f),
                StrokePoint(140f + dx, 660f + dy, 2f),
                StrokePoint(220f + dx, 690f + dy, 2f),
            ),
            colorArgb = color,
            baseWidth = 2f,
        )

    // ------------------------------------------------------------- signature fixture

    /**
     * A "saved signature" test double: strokes in their own capture coordinate space,
     * the T8-mirror placement math (mapPoint/inkBounds — SignatureGeometry lives in the
     * app module, so the provider test double re-implements the SAME pinned formulas:
     * rendered = p + scale·R_cw(θ)·(pt − c0), ink bounds = point bbox ± width/2).
     */
    object Signature {

        /** Capture-space strokes (natural geometry: bbox 20..70 × 10..50, widths 2f). */
        val capturedStrokes: List<InkStroke> = listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(20f, 10f, 2f),
                    StrokePoint(45f, 50f, 2f),
                    StrokePoint(70f, 20f, 2f),
                ),
                colorArgb = 0xFF002060.toInt(),
                baseWidth = 2f,
            ),
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(30f, 15f, 2f),
                    StrokePoint(50f, 30f, 2f),
                ),
                colorArgb = 0xFF002060.toInt(),
                baseWidth = 2f,
            ),
        )

        /** OW-1 natural bounds: point bbox expanded by half the point width. */
        fun naturalBounds(strokes: List<InkStroke> = capturedStrokes): PdfRect {
            var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
            var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
            for (stroke in strokes) for (pt in stroke.points) {
                val half = pt.width / 2f
                minX = minOf(minX, pt.x - half); minY = minOf(minY, pt.y - half)
                maxX = maxOf(maxX, pt.x + half); maxY = maxOf(maxY, pt.y + half)
            }
            return PdfRect(left = minX, bottom = minY, top = maxY, right = maxX)
        }

        val center: PdfPoint = naturalBounds().let { PdfPoint((it.left + it.right) / 2f, (it.bottom + it.top) / 2f) }

        /** The production provider wiring: T8's `placedStrokes` math, page re-stamped. */
        fun placedStrokes(placement: SignaturePlacement): List<InkStroke> {
            val c0 = center
            val rad = Math.toRadians(placement.rotationDegrees.toDouble())
            val cosT = cos(rad).toFloat()
            val sinT = sin(rad).toFloat()
            return capturedStrokes.map { stroke ->
                InkStroke(
                    page = placement.page,
                    points = stroke.points.map { pt ->
                        val dx = pt.x - c0.x
                        val dy = pt.y - c0.y
                        StrokePoint(
                            x = placement.position.x + placement.scale * (cosT * dx + sinT * dy),
                            y = placement.position.y + placement.scale * (-sinT * dx + cosT * dy),
                            width = pt.width * placement.scale,
                        )
                    },
                    colorArgb = stroke.colorArgb,
                    baseWidth = stroke.baseWidth * placement.scale,
                )
            }
        }

        /** The OW-2 hand-over binding exactly as T13 will wire it. */
        val provider: SignatureInkProvider = SignatureInkProvider { placement -> placedStrokes(placement) }
    }

    // ------------------------------------------------------------- OW-38 fixture

    /**
     * Two text fields: `Bare` with a colour-only /DA ("0 g" — no Tf operator, the
     * OW-38 case) and `Good` with a proper /DA — the raw-fallback field must not
     * block the bakeable one. Built with the port directly (same pattern as the
     * :forms fixture battery, reports/T5.md OW-38 witness).
     */
    fun rawFallbackPdf(): ByteArray {
        val doc = PDDocument()
        doc.use {
            val page = PDPage(PDRectangle(612f, 792f))
            doc.addPage(page)
            val acroForm = PDAcroForm(doc)
            doc.documentCatalog.acroForm = acroForm

            val bare = PDTextField(acroForm).apply { setPartialName("Bare") }
            bare.cosObject.setItem(COSName.DA, COSString("0 g"))
            bare.widgets.first().rectangle = PDRectangle(72f, 700f, 300f, 20f)

            val good = PDTextField(acroForm).apply { setPartialName("Good") }
            good.defaultAppearance = "/Helv 12 Tf 0 g"
            good.widgets.first().rectangle = PDRectangle(72f, 650f, 300f, 20f)

            // Widgets register on the page via raw COS (the port's getAnnotations() builds a
            // fresh list per call — a .add() on it would be a dead mutation).
            page.cosObject.setItem(
                COSName.getPDFName("Annots"),
                COSArray().apply {
                    add(bare.widgets.first().cosObject)
                    add(good.widgets.first().cosObject)
                },
            )

            // T2R quirk (c): fields built in 2.x must be registered via setFields.
            acroForm.setFields(listOf(bare, good))
            return ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
        }
    }

    /** A DocState for [WitnessSupport.rawFallbackPdf]. */
    fun rawFallbackState(text: String): DocState = DocState(
        pageCount = 1,
        currentPage = 0,
        fieldValues = mapOf(
            "Bare" to de.ii.pdfsigner.core.FieldValue.Text(text),
            "Good" to de.ii.pdfsigner.core.FieldValue.Text("Good value"),
        ),
        inkStrokes = emptyList(),
        freeTexts = emptyList(),
        signaturePlacements = emptyList(),
    )
}
