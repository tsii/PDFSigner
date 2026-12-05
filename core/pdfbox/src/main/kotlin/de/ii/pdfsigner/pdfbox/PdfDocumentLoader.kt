package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.InputStream

/** Narrow loader seam (SF-01): production uses PDFBox; tests can observe settings/closure. */
internal fun interface PdfDocumentLoader {
    fun load(input: InputStream, memoryUsage: MemoryUsageSetting): PDDocument
}

/** The production bounded-memory PDFBox load. */
internal object PdfBoxDocumentLoader : PdfDocumentLoader {
    override fun load(input: InputStream, memoryUsage: MemoryUsageSetting): PDDocument =
        PDDocument.load(input, memoryUsage)
}