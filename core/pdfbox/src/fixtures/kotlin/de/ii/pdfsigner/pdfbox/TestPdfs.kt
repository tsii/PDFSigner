package de.ii.pdfsigner.pdfbox

import java.io.ByteArrayOutputStream

/**
 * T2 test fixtures: hand-written raw PDFs (built byte-exactly with correct xref tables),
 * **independent of PDFBox as the author** — they exercise PDFBox-the-parser against the
 * PDF spec, not against PDFBox-the-writer. ASCII-only content so [StringBuilder] length
 * equals the byte offset (xref offsets must be exact).
 */
object TestPdfs {

    private class Builder {
        private val sb = StringBuilder()
        private val offsets = mutableListOf<Int>()

        init {
            sb.append("%PDF-1.7\n")
        }

        /** Appends object `n` with `body` and records its xref offset. Objects must be added 1..n in order. */
        fun obj(n: Int, body: String) {
            check(offsets.size == n - 1) { "objects must be appended in order 1..n" }
            offsets.add(sb.length)
            sb.append(n).append(" 0 obj\n").append(body).append("\nendobj\n")
        }

        /**
         * Appends a stream object `n` with the given dictionary (its /Length must already
         * match the ASCII [content]) and records its xref offset. Order rules as [obj].
         */
        fun objStream(n: Int, dict: String, content: String) {
            check(offsets.size == n - 1) { "objects must be appended in order 1..n" }
            offsets.add(sb.length)
            sb.append(n).append(" 0 obj\n").append(dict).append("\nstream\n")
                .append(content).append("\nendstream\nendobj\n")
        }

        fun build(root: Int = 1): ByteArray {
            val size = offsets.size + 1
            val xrefOffset = sb.length
            sb.append("xref\n0 ").append(size).append("\n")
            sb.append("0000000000 65535 f \n")
            offsets.forEach { off -> sb.append("%010d 00000 n \n".format(off)) }
            sb.append("trailer\n<< /Size ").append(size)
                .append(" /Root ").append(root).append(" 0 R >>\n")
                .append("startxref\n").append(xrefOffset).append("\n%%EOF\n")
            return sb.toString().toByteArray(Charsets.ISO_8859_1)
        }
    }

    /**
     * A minimal blank-page PDF whose pages carry the given MediaBoxes
     * (`[llx, lly, urx, ury]` quadruples). No Contents (blank pages are valid).
     */
    fun blankPages(vararg mediaBoxes: FloatArray): ByteArray {
        require(mediaBoxes.isNotEmpty())
        return Builder().apply {
            obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
            obj(2, "<< /Type /Pages /Count ${mediaBoxes.size} /Kids [${mediaBoxes.indices.joinToString(" ") { "${it + 3} 0 R" }}] >>")
            mediaBoxes.forEachIndexed { i, box ->
                require(box.size == 4) { "mediaBox must be [llx lly urx ury]" }
                obj(i + 3, "<< /Type /Page /Parent 2 0 R /MediaBox [${box.joinToString(" ")}] >>")
            }
        }.build()
    }

    /**
     * A one-page REAL-GLYPH fixture: one standard-14 Helvetica text-showing operation at
     * a known RAW user-space baseline ([textX], [textY]) with [fontSize]. The page can
     * carry a CropBox and `/Rotate`; the glyph coordinates are deliberately independent
     * of both (they live in raw PDF user space), so the extracted run rect must be the
     * same raw rect for every rotation/crop variant.
     *
     * Object layout: 1 catalog, 2 pages, 3 page, 4 Helv font, 5 content stream.
     */
    fun glyphPage(
        mediaBox: FloatArray = floatArrayOf(0f, 0f, 600f, 800f),
        cropBox: FloatArray? = null,
        rotation: Int = 0,
        text: String = "GLYPH",
        textX: Float = 150f,
        textY: Float = 600f,
        fontSize: Float = 20f,
    ): ByteArray {
        require(mediaBox.size == 4 && mediaBox[2] > mediaBox[0] && mediaBox[3] > mediaBox[1]) {
            "mediaBox must be [llx lly urx ury], was ${mediaBox.toList()}"
        }
        require(cropBox == null || (cropBox.size == 4 && cropBox[2] > cropBox[0] && cropBox[3] > cropBox[1])) {
            "cropBox must be [llx lly urx ury], was ${cropBox?.toList()}"
        }
        require(rotation % 90 == 0) { "rotation must be a quadrant, was $rotation" }
        require(text.all { it.code in 0x20..0x7E }) { "fixture text must be ASCII" }
        val escaped = text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
        val pageBoxes = buildString {
            append("/MediaBox [${mediaBox.joinToString(" ")}]")
            if (cropBox != null) append(" /CropBox [${cropBox.joinToString(" ")}]")
            if (rotation != 0) append(" /Rotate $rotation")
        }
        val content = "BT /F1 $fontSize Tf 1 0 0 1 $textX $textY Tm ($escaped) Tj ET"
        return Builder().apply {
            obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
            obj(2, "<< /Type /Pages /Count 1 /Kids [3 0 R] >>")
            obj(
                3,
                "<< /Type /Page /Parent 2 0 R $pageBoxes " +
                    "/Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>",
            )
            obj(4, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
            objStream(5, "<< /Length ${content.length} >>", content)
        }.build()
    }

    /**
     * A one-page PDF with a classic AcroForm: text field `FullName` and checkbox `Agreed`
     * (the structure Acrobat-era generators write; standard-14 fonts, nothing embedded).
     * Object layout: 1 catalog, 2 pages, 3 page, 4 Helv font, 5 AcroForm,
     * 6/7 widgets, 8 ZaDb font, 9 text field, 10 checkbox field.
     */
    fun acroForm(): ByteArray {
        return Builder().apply {
            obj(1, "<< /Type /Catalog /Pages 2 0 R /AcroForm 5 0 R >>")
            obj(2, "<< /Type /Pages /Count 1 /Kids [3 0 R] >>")
            obj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << >> /Annots [6 0 R 7 0 R] >>")
            obj(4, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
            obj(5, "<< /Fields [9 0 R 10 0 R] /DA (/Helv 10 Tf 0 g) /DR << /Font << /Helv 4 0 R /ZaDb 8 0 R >> >> >>")
            obj(6, "<< /Type /Annot /Subtype /Widget /Rect [72 700 400 720] /P 3 0 R /Parent 9 0 R /FT /Tx >>")
            obj(7, "<< /Type /Annot /Subtype /Widget /Rect [72 650 86 664] /P 3 0 R /Parent 10 0 R /FT /Btn /MK << /BC [0 0 0] /BG [1 1 1] /CA (4) >> >>")
            obj(8, "<< /Type /Font /Subtype /Type1 /BaseFont /ZapfDingbats >>")
            obj(9, "<< /T (FullName) /FT /Tx /V () /DA (/Helv 10 Tf 0 g) /Rect [72 700 400 720] /Subtype /Widget /P 3 0 R >>")
            obj(10, "<< /T (Agreed) /FT /Btn /V /Off /DA (/ZaDb 10 Tf 0 g) /Rect [72 650 86 664] /Subtype /Widget /P 3 0 R >>")
        }.build()
    }


    /**
     * Page-geometry extraction fixture: inheritable MediaBox/CropBox/Rotate on the
     * /Pages parent (page 0 inherits them) plus page-level /UserUnit, and a page with
     * its own values (page 1). Raw MediaBox stays available through the compatibility
     * API.
     */
    fun inheritedPageGeometry(): ByteArray {
        return Builder().apply {
            obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
            obj(
                2,
                "<< /Type /Pages /Count 2 " +
                    "/MediaBox [0 0 600 800] /CropBox [50 60 550 740] /Rotate 90 " +
                    "/Kids [3 0 R 4 0 R] >>",
            )
            // UserUnit is page-level (not inheritable), so page 0 sets it explicitly.
            obj(3, "<< /Type /Page /Parent 2 0 R /UserUnit 1.5 >>")
            obj(
                4,
                "<< /Type /Page /Parent 2 0 R " +
                    "/MediaBox [10 20 310 420] /CropBox [20 30 200 400] /Rotate 270 /UserUnit 1 >>",
            )
        }.build()
    }

    /** Convenience: garbage that is definitely not a PDF (engine must reject it). */
    fun notAPdf(): ByteArray = ByteArrayOutputStream().apply {
        val filler = "This is a text file pretending to be a PDF. ".toByteArray()
        repeat(64) { write(filler) }
    }.toByteArray()

    /**
     * OW-13 (RV-C on T2): pages that inherit their MediaBox from the /Pages parent —
     * the first page has NO /MediaBox of its own and must resolve [20 30 320 430] from
     * the parent node (non-zero origin, so a fallback default like U.S. Letter or A4
     * cannot masquerade as a pass). The second page overrides with its own box.
     */
    fun inheritedMediaBox(): ByteArray {
        return Builder().apply {
            obj(1, "<< /Type /Catalog /Pages 2 0 R >>")
            obj(2, "<< /Type /Pages /Count 2 /MediaBox [20 30 320 430] /Kids [3 0 R 4 0 R] >>")
            obj(3, "<< /Type /Page /Parent 2 0 R >>") // inherits [20 30 320 430]
            obj(4, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 100 50] >>") // own box wins
        }.build()
    }

    /**
     * T2R — a one-page AcroForm with ALL field types F2 requires (text, checkbox, radio
     * group with two on-states, dropdown combo, signature field), still hand-written and
     * therefore independent of the engine as the author. Object layout: 1 catalog,
     * 2 pages tree, 3 page, 4 Helv, 5 AcroForm, 6 text field, 7 checkbox field, 8 radio
     * field, 9 dropdown (choice) field, 10 signature field, 11/12 radio on/off appearance
     * XObjects for state `Red` (11: filled dot = on, 12: empty ring = off).
     *
     * Radio: /FT /Btn + /Ff 32768 (radio flag), /V /Red; the widget carries /AP /D with
     * the two appearance states the appearance generator needs to regenerate states.
     * Dropdown: /FT /Ch + /Ff 131072 (combo flag) + /Opt with three export/display values.
     * Signature: /FT /Sig with a bare widget (empty appearance is legal for Sig).
     */
    fun acroFormAllTypes(): ByteArray {
        return Builder().apply {
            obj(1, "<< /Type /Catalog /Pages 2 0 R /AcroForm 5 0 R >>")
            obj(2, "<< /Type /Pages /Count 1 /Kids [3 0 R] >>")
            obj(3, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 612 792] /Resources << >> /Annots [6 0 R 7 0 R 8 0 R 9 0 R 10 0 R] >>")
            obj(4, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>")
            obj(5, "<< /Fields [6 0 R 7 0 R 8 0 R 9 0 R 10 0 R] /DA (/Helv 10 Tf 0 g) /DR << /Font << /Helv 4 0 R /ZaDb 13 0 R >> >> >>")
            obj(6, "<< /T (FullName) /FT /Tx /V () /DA (/Helv 10 Tf 0 g) /Rect [72 700 400 720] /Subtype /Widget /P 3 0 R >>")
            obj(7, "<< /T (Agreed) /FT /Btn /V /Off /DA (/ZaDb 10 Tf 0 g) /MK << /BC [0 0 0] /BG [1 1 1] /CA (4) >> /Rect [72 650 86 664] /Subtype /Widget /P 3 0 R >>")
            obj(8, "<< /T (Color) /FT /Btn /Ff 32768 /V /Red /AS /Red /DA (/Helv 10 Tf 0 g) /Rect [72 600 84 612] /AP << /N << /Red 11 0 R /Off 12 0 R >> >> /Subtype /Widget /P 3 0 R >>")
            obj(9, "<< /T (Salutation) /FT /Ch /Ff 131072 /V (Mrs) /DA (/Helv 10 Tf 0 g) /Opt [(Mr) (Mrs) (Other)] /Rect [72 550 200 570] /Subtype /Widget /P 3 0 R >>")
            obj(10, "<< /T (SigField) /FT /Sig /Rect [72 450 300 520] /Subtype /Widget /P 3 0 R >>")
            objStream(11, "<< /Type /XObject /Subtype /Form /BBox [0 0 5 5] /Resources << >> /Length ${ON_DOT.length} >>", ON_DOT)
            objStream(12, "<< /Type /XObject /Subtype /Form /BBox [0 0 5 5] /Resources << >> /Length ${OFF_DOT.length} >>", OFF_DOT)
            obj(13, "<< /Type /Font /Subtype /Type1 /BaseFont /ZapfDingbats >>")
        }.build()
    }

    private const val ON_DOT = "0 0 0 rg 0.5 0 4.5 4.5 re f"
    private const val OFF_DOT = "0 0 0 rg 0.1 w 0.3 0.3 4.4 4.4 re S"
}
