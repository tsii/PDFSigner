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

    /** Convenience: garbage that is definitely not a PDF (engine must reject it). */
    fun notAPdf(): ByteArray = ByteArrayOutputStream().apply {
        val filler = "This is a text file pretending to be a PDF. ".toByteArray()
        repeat(64) { write(filler) }
    }.toByteArray()
}
