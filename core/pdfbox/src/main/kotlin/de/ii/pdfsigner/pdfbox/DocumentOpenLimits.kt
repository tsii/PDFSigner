package de.ii.pdfsigner.pdfbox

/**
 * Immutable resource policy for opening one untrusted PDF (SF-01 / F-01).
 *
 * The limits are policy ceilings, not measurements: the byte cap is enforced while
 * streaming, PDFBox receives a finite mixed memory/scratch budget, and the page cap is
 * applied before the app enumerates page geometry. Production defaults are deliberately
 * shared by the app and the engine; tests may inject smaller values so boundary
 * witnesses stay tiny.
 */
data class DocumentOpenLimits(
    val maxDocumentBytes: Long = MAX_DOCUMENT_BYTES,
    val maxPages: Int = MAX_PAGES,
    val pdfBoxMainMemoryBytes: Long = PDFBOX_MAIN_MEMORY_BYTES,
    val pdfBoxScratchBytes: Long = PDFBOX_SCRATCH_BYTES,
) {
    init {
        require(maxDocumentBytes >= 0) { "maxDocumentBytes must be non-negative" }
        require(maxPages >= 0) { "maxPages must be non-negative" }
        require(pdfBoxMainMemoryBytes > 0) { "pdfBoxMainMemoryBytes must be positive" }
        require(pdfBoxScratchBytes >= 0) { "pdfBoxScratchBytes must be non-negative" }
    }

    companion object {
        /** 128 MiB; exactly the cap is accepted, the next source byte is refused. */
        const val MAX_DOCUMENT_BYTES: Long = 128L * 1024L * 1024L

        /** Hard ceiling for eager MediaBox enumeration and downstream page work. */
        const val MAX_PAGES: Int = 1_000

        /** 32 MiB of PDFBox main-memory cache before parser data spills to scratch. */
        const val PDFBOX_MAIN_MEMORY_BYTES: Long = 32L * 1024L * 1024L

        /** 256 MiB scratch ceiling (2x the source-byte cap); not pre-allocated. */
        const val PDFBOX_SCRATCH_BYTES: Long = 256L * 1024L * 1024L

        /** The production policy used by the app and by default source construction. */
        val DEFAULT: DocumentOpenLimits = DocumentOpenLimits()
    }
}