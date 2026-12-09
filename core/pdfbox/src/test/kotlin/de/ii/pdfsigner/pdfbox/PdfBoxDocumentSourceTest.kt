package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.core.DocumentOpenException
import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.Uri
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * T2 unit tests (JVM), ported by T2R to the pdfbox-android engine: open from a
 * content-stream [Uri] (the same path a SAF `content://` Uri and a share-intent Uri take
 * on Android), page count, per-page MediaBox in contract user space (incl. OW-13:
 * inheritance from the /Pages parent), ownership/replacement, and failure modes. What
 * remains for the emulator UI test (picker + real share intent, booked T14) is
 * documented in reports/T2.md and reports/T2R.md.
 */
class PdfBoxDocumentSourceTest {

    /** In-memory opener, mirroring the ContentResolver adapter: uri -> bytes or IOException. */
    private class MapOpener(private val store: MutableMap<String, ByteArray>) : UriStreamOpener {
        override fun open(uri: Uri) =
            store[uri.value]?.let(::ByteArrayInputStream)
                ?: throw FileNotFoundException("no such document: ${uri.value}")
    }

    private class RecordingLoader(
        private val result: PDDocument,
    ) : PdfDocumentLoader {
        var memoryUsage: MemoryUsageSetting? = null
            private set

        override fun load(input: InputStream, memoryUsage: MemoryUsageSetting): PDDocument {
            this.memoryUsage = memoryUsage
            return result
        }
    }

    private fun sourceWith(
        vararg docs: Pair<String, ByteArray>,
        limits: DocumentOpenLimits = DocumentOpenLimits.DEFAULT,
    ): PdfBoxDocumentSource = PdfBoxDocumentSource(MapOpener(mutableMapOf(*docs)), limits = limits)

    private val uri = Uri("content://test.provider/documents/doc.pdf")

    @Test
    fun `hand-written pdf yields pageCount and raw mediaBox in user space`() {
        val fixture = TestPdfs.blankPages(
            floatArrayOf(0f, 0f, 300f, 200f),      // regular page
            floatArrayOf(20f, 30f, 320f, 430f),     // non-zero origin (MediaBox may start anywhere)
        )
        val source = sourceWith(uri.value to fixture)

        val document = source.openDocument(uri)

        assertEquals(2, document.pageCount)
        // User-space contract: 1/72", origin bottom-left, y-up — MediaBox maps directly.
        assertEquals(PdfRect(left = 0f, bottom = 0f, top = 200f, right = 300f), document.mediaBox(0))
        assertEquals(PdfRect(left = 20f, bottom = 30f, top = 430f, right = 320f), document.mediaBox(1))
    }

    /**
     * OW-13 (RV-C on T2): a page without its own /MediaBox must resolve the box from the
     * /Pages parent (the engine's `PDPageTree.getInheritableAttribute` path) — non-zero
     * origin, so a fallback default cannot masquerade as a pass. A page WITH its own box
     * overrides the parent.
     */
    @Test
    fun `mediaBox is inherited from the pages parent and overridden per page`() {
        val source = sourceWith(uri.value to TestPdfs.inheritedMediaBox())

        val document = source.openDocument(uri)

        assertEquals(2, document.pageCount)
        assertEquals(PdfRect(left = 20f, bottom = 30f, top = 430f, right = 320f), document.mediaBox(0))
        assertEquals(PdfRect(left = 0f, bottom = 0f, top = 50f, right = 100f), document.mediaBox(1))
    }

    @Test
    fun `pageGeometry extracts inherited media crop rotation and user unit`() {
        val source = sourceWith(uri.value to TestPdfs.inheritedPageGeometry())

        val document = source.openDocument(uri)

        // Page 0 inherits everything from /Pages.
        val g0 = document.pageGeometry(0)
        assertEquals(PdfRect(left = 0f, bottom = 0f, top = 800f, right = 600f), g0.mediaBox)
        assertEquals(PdfRect(left = 50f, bottom = 60f, top = 740f, right = 550f), g0.cropBox)
        assertEquals(90, g0.rotation)
        assertEquals(1.5f, g0.userUnit)
        assertEquals(680f, g0.visualWidth, 1e-4f) // crop height after 90°
        assertEquals(500f, g0.visualHeight, 1e-4f) // crop width after 90°
        assertEquals(PdfRect(0f, 0f, 500f, 680f), g0.visualBox)

        // Page 1 overrides every value.
        val g1 = document.pageGeometry(1)
        assertEquals(PdfRect(left = 10f, bottom = 20f, top = 420f, right = 310f), g1.mediaBox)
        assertEquals(PdfRect(left = 20f, bottom = 30f, top = 400f, right = 200f), g1.cropBox)
        assertEquals(270, g1.rotation)
        assertEquals(1f, g1.userUnit)
        assertEquals(370f, g1.visualWidth, 1e-4f)
        assertEquals(180f, g1.visualHeight, 1e-4f)

        // Compatibility API stays RAW (pre-crop, pre-rotation).
        assertEquals(PdfRect(left = 0f, bottom = 0f, top = 800f, right = 600f), document.mediaBox(0))
        assertEquals(PdfRect(left = 10f, bottom = 20f, top = 420f, right = 310f), document.mediaBox(1))
    }

    @Test
    fun `contract facade open returns the frozen handle`() {
        val source = sourceWith(uri.value to TestPdfs.blankPages(floatArrayOf(0f, 0f, 612f, 792f)))
        val opened = source.open(uri)
        assertEquals(uri, opened.uri)
        assertEquals(1, opened.pageCount)
        assertEquals(1, source.current?.pageCount) // engine object reachable out-of-band
        source.close()
    }

    @Test
    fun `initialDocState carries pageCount with no fill content`() {
        val source = sourceWith(uri.value to TestPdfs.blankPages(
            floatArrayOf(0f, 0f, 100f, 100f),
            floatArrayOf(0f, 0f, 100f, 100f),
            floatArrayOf(0f, 0f, 100f, 100f),
        ))
        val state = source.openDocument(uri).initialDocState()
        assertEquals(3, state.pageCount)
        assertEquals(0, state.currentPage)
        assertTrue(state.fieldValues.isEmpty() && state.inkStrokes.isEmpty() &&
            state.freeTexts.isEmpty() && state.signaturePlacements.isEmpty())
        assertEquals(3, source.current!!.initialDocState().pageCount)
    }

    @Test
    fun `opening a second document replaces the first`() {
        val store = mutableMapOf(
            "content://t/a.pdf" to TestPdfs.blankPages(floatArrayOf(0f, 0f, 10f, 10f)),
            "content://t/b.pdf" to TestPdfs.blankPages(
                floatArrayOf(0f, 0f, 10f, 10f), floatArrayOf(0f, 0f, 10f, 10f)),
        )
        val source = PdfBoxDocumentSource { u -> ByteArrayInputStream(store[u.value]!!) }
        source.openDocument(Uri("content://t/a.pdf"))
        val second = source.openDocument(Uri("content://t/b.pdf"))
        assertEquals(2, second.pageCount)
        assertEquals(2, source.current?.pageCount)
        source.close()
    }

    @Test
    fun `unreadable uri fails as DocumentOpenException with cause`() {
        val source = sourceWith(uri.value to TestPdfs.blankPages(floatArrayOf(0f, 0f, 10f, 10f)))
        val ex = assertFailsWith<DocumentOpenException> { source.openDocument(Uri("content://t/missing.pdf")) }
        assertIs<IOException>(ex.cause)
    }

    @Test
    fun `non-pdf bytes fail as DocumentOpenException`() {
        val source = sourceWith(uri.value to TestPdfs.notAPdf())
        assertFailsWith<DocumentOpenException> { source.open(uri) }
        val empty = sourceWith(uri.value to ByteArray(0))
        assertFailsWith<DocumentOpenException> { source.open(uri) }
    }

    @Test
    fun `production open limits have the approved values`() {
        assertEquals(134_217_728L, DocumentOpenLimits.MAX_DOCUMENT_BYTES)
        assertEquals(1_000, DocumentOpenLimits.MAX_PAGES)
        assertEquals(32L * 1024L * 1024L, DocumentOpenLimits.PDFBOX_MAIN_MEMORY_BYTES)
        assertEquals(256L * 1024L * 1024L, DocumentOpenLimits.PDFBOX_SCRATCH_BYTES)
        assertEquals(DocumentOpenLimits(), DocumentOpenLimits.DEFAULT)
    }

    @Test
    fun `scratch directory and mixed memory budget reach the PDFBox loader`() {
        val scratch = File.createTempFile("sf01-scratch", "").apply {
            delete()
            mkdirs()
            deleteOnExit()
        }
        val loader = RecordingLoader(PDDocument())
        val source = PdfBoxDocumentSource(
            MapOpener(mutableMapOf(uri.value to TestPdfs.blankPages(floatArrayOf(0f, 0f, 10f, 10f)))),
            scratch,
            DocumentOpenLimits.DEFAULT,
            loader,
        )

        source.openDocument(uri)

        val settings = assertNotNull(loader.memoryUsage)
        assertTrue(settings.useMainMemory())
        assertTrue(settings.useTempFile())
        assertTrue(settings.isMainMemoryRestricted)
        assertTrue(settings.isStorageRestricted)
        assertEquals(DocumentOpenLimits.PDFBOX_MAIN_MEMORY_BYTES, settings.maxMainMemoryBytes)
        assertEquals(DocumentOpenLimits.PDFBOX_SCRATCH_BYTES, settings.maxStorageBytes)
        assertEquals(scratch, settings.tempDir)
        source.close()
        scratch.delete()
    }

    @Test
    fun `bounded stream accepts the exact limit and refuses the next byte`() {
        val exact = ByteArray(16) { it.toByte() }
        assertEquals(
            16,
            BoundedInputStream(ByteArrayInputStream(exact), 16).use { it.readBytes().size },
        )

        val oneTooMany = ByteArray(17) { it.toByte() }
        assertFailsWith<IOException> {
            BoundedInputStream(ByteArrayInputStream(oneTooMany), 16).use { it.readBytes() }
        }
    }

    @Test
    fun `real PDF parse accepts the exact byte cap and rejects a smaller cap`() {
        val fixture = TestPdfs.blankPages(floatArrayOf(0f, 0f, 100f, 100f))
        val exact = sourceWith(
            uri.value to fixture,
            limits = DocumentOpenLimits(maxDocumentBytes = fixture.size.toLong()),
        )
        assertEquals(1, exact.openDocument(uri).pageCount)
        exact.close()

        val tooSmall = sourceWith(
            uri.value to fixture,
            limits = DocumentOpenLimits(maxDocumentBytes = fixture.size.toLong() - 1),
        )
        val ex = assertFailsWith<DocumentOpenException> { tooSmall.openDocument(uri) }
        assertIs<IOException>(ex.cause)
    }

    @Test
    fun `parser resource errors map to DocumentOpenException`() {
        for (error in listOf(OutOfMemoryError("injected"), StackOverflowError("injected"))) {
            val openerSource = PdfBoxDocumentSource { throw error }
            val openerFailure = assertFailsWith<DocumentOpenException> {
                openerSource.openDocument(uri)
            }
            assertEquals(error, openerFailure.cause)
            assertTrue(!openerFailure.message.orEmpty().contains(uri.value))

            val loader = PdfDocumentLoader { _, _ -> throw error }
            val loaderSource = PdfBoxDocumentSource(
                MapOpener(mutableMapOf(uri.value to ByteArray(1))),
                null,
                DocumentOpenLimits.DEFAULT,
                loader,
            )
            val loaderFailure = assertFailsWith<DocumentOpenException> {
                loaderSource.openDocument(uri)
            }
            assertEquals(error, loaderFailure.cause)
        }
    }

    @Test
    fun `test-only page cap accepts the boundary and closes an over-cap document`() {
        val twoPages = TestPdfs.blankPages(
            floatArrayOf(0f, 0f, 10f, 10f),
            floatArrayOf(0f, 0f, 10f, 10f),
        )
        val boundary = sourceWith(uri.value to twoPages, limits = DocumentOpenLimits(maxPages = 2))
        assertEquals(2, boundary.openDocument(uri).pageCount)
        boundary.close()

        val threePages = TestPdfs.blankPages(
            floatArrayOf(0f, 0f, 10f, 10f),
            floatArrayOf(0f, 0f, 10f, 10f),
            floatArrayOf(0f, 0f, 10f, 10f),
        )
        val overReal = sourceWith(uri.value to threePages, limits = DocumentOpenLimits(maxPages = 2))
        assertFailsWith<DocumentOpenException> { overReal.openDocument(uri) }

        var closeCalled = false
        val overCapDocument = object : PDDocument() {
            override fun getNumberOfPages(): Int = 3
            override fun close() {
                closeCalled = true
                super.close()
            }
        }
        val loader = RecordingLoader(overCapDocument)
        val over = PdfBoxDocumentSource(
            MapOpener(mutableMapOf(uri.value to twoPages)),
            null,
            DocumentOpenLimits(maxPages = 2),
            loader,
        )
        assertFailsWith<DocumentOpenException> { over.openDocument(uri) }
        assertTrue(closeCalled, "the over-cap PDDocument must be closed")
    }

    @Test
    fun `the production page cap is enforced without a large fixture`() {
        val pages = Array(1_001) { floatArrayOf(0f, 0f, 10f, 10f) }
        val source = sourceWith(uri.value to TestPdfs.blankPages(*pages))
        assertFailsWith<DocumentOpenException> { source.openDocument(uri) }
    }

    @Test
    fun `production open path has no whole-source byte-array load`() {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        var sourceFile: File? = null
        while (dir != null && sourceFile == null) {
            listOf(
                File(dir, "core/pdfbox/src/main/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxDocumentSource.kt"),
                File(dir, "src/main/kotlin/de/ii/pdfsigner/pdfbox/PdfBoxDocumentSource.kt"),
            ).firstOrNull { it.isFile }?.let { sourceFile = it }
            dir = dir.parentFile
        }
        val text = assertNotNull(sourceFile).readText()
        assertFalse(text.contains(".readBytes()"))
        assertFalse(text.contains("PDDocument.load("))
        assertContains(text, "MemoryUsageSetting.setupMixed")
        assertContains(text, "BoundedInputStream")
    }

    @Test
    fun `out-of-range page index is rejected`() {
        val source = sourceWith(uri.value to TestPdfs.blankPages(floatArrayOf(0f, 0f, 10f, 10f)))
        val document = source.openDocument(uri)
        assertFailsWith<IllegalArgumentException> { document.mediaBox(1) }
        assertFailsWith<IllegalArgumentException> { document.mediaBox(-1) }
    }

    /**
     * Cross-authoring evidence: a PDF **written by the engine** (as export lanes T9 will
     * do) round-trips through the file-backed opener variant — page count and MediaBox
     * survive.
     */
    @Test
    fun `engine-authored pdf round-trips via file-backed opener`() {
        val temp = File.createTempFile("t2r-fixture", ".pdf").apply { deleteOnExit() }
        PDDocument().use { doc ->
            listOf(
                PDRectangle(200f, 100f),
                PDRectangle(595f, 842f), // A4
                PDRectangle(20f, 40f, 280f, 160f), // non-zero origin (x, y, w, h)
            ).forEach { box ->
                val page = PDPage()
                page.mediaBox = box
                doc.addPage(page)
            }
            doc.save(temp)
        }
        // Sanity: the file really is what we wrote.
        assertEquals(3, PDDocument.load(temp).numberOfPages)

        val fileUri = Uri(temp.toURI().toString()) // file:// — legal Uri form per contract KDoc
        val source = PdfBoxDocumentSource { u -> FileInputStream(File(u.value.removePrefix("file:"))) }
        val document = source.openDocument(fileUri)

        assertEquals(3, document.pageCount)
        assertEquals(PdfRect(0f, 0f, 100f, 200f), document.mediaBox(0))
        assertEquals(PdfRect(0f, 0f, 842f, 595f), document.mediaBox(1))
        assertEquals(PdfRect(20f, 40f, 200f, 300f), document.mediaBox(2))
        assertContains(document.uri.value, "file:")
    }
}
