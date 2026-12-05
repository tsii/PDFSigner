package de.ii.pdfsigner.ui.app

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import de.ii.pdfsigner.pdfbox.DocumentOpenLimits
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * T13 Phase A: the open-outcome classification the masters' error states consume —
 * a readable-but-broken file is Corrupt, an unreadable/absent one Missing. The real
 * pdfbox parse path is exercised (the failure happens before any platform
 * PdfRenderer is constructed, so the Robolectric tier can witness it end to end).
 *
 * SF-01 adds the metadata preflight boundary: a provider that reports an over-cap
 * size must be rejected before the stream or the render PFD is opened.
 */
@RunWith(RobolectricTestRunner::class)
class DocumentEngineOutcomeTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    /** Deterministic content-provider seam: configurable SIZE row + observable opens. */
    private class IntakeProvider : ContentProvider() {
        override fun onCreate(): Boolean = true

        override fun query(
            uri: Uri,
            projection: Array<out String>?,
            selection: String?,
            selectionArgs: Array<out String>?,
            sortOrder: String?,
        ): Cursor? {
            queryCount++
            queryError?.let { throw it }
            val size = declaredSize ?: return null
            return MatrixCursor(arrayOf(OpenableColumns.SIZE)).apply {
                addRow(arrayOf(size))
            }
        }

        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
            openCount++
            if (openCount == openErrorOnCall) openError?.let { throw it }
            val file = File.createTempFile("sf01-intake", ".pdf", context?.cacheDir)
            file.writeBytes(payload)
            val input = FileInputStream(file).also { streams += it }
            return ParcelFileDescriptor::class.java
                .getConstructor(FileDescriptor::class.java)
                .newInstance(input.fd)
        }

        override fun getType(uri: Uri): String = "application/pdf"
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(
            uri: Uri,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        override fun update(
            uri: Uri,
            values: ContentValues?,
            selection: String?,
            selectionArgs: Array<out String>?,
        ): Int = 0

        companion object {
            const val AUTHORITY = "sf01.intake"
            var declaredSize: Long? = null
            var payload: ByteArray = ByteArray(0)
            var openCount: Int = 0
            var queryCount: Int = 0
            var queryError: Throwable? = null
            var openError: Throwable? = null
            var openErrorOnCall: Int = -1
            private val streams = mutableListOf<FileInputStream>()

            fun reset() {
                declaredSize = null
                payload = ByteArray(0)
                openCount = 0
                queryCount = 0
                queryError = null
                openError = null
                openErrorOnCall = -1
                streams.forEach { runCatching { it.close() } }
                streams.clear()
            }
        }
    }

    @Before
    fun setUp() {
        de.ii.pdfsigner.saveshare.SaveShareTestSupport.initPortAssets()
        IntakeProvider.reset()
        Robolectric.setupContentProvider(IntakeProvider::class.java, IntakeProvider.AUTHORITY)
    }

    private fun fixtureBytes(name: String): ByteArray {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "fixtures/out/$name")
            if (candidate.isFile) return candidate.readBytes()
            dir = dir.parentFile
        }
        error("fixture fixtures/out/$name not found")
    }

    private fun intakeUri(name: String = "document.pdf"): Uri =
        Uri.parse("content://${IntakeProvider.AUTHORITY}/$name")

    @Test
    fun `garbage bytes are classified as Corrupt`() {
        val file = File.createTempFile("t13corrupt", ".pdf")
        file.writeBytes(byteArrayOf(0x00, 0x01, 0x02, 0x03) + "not a pdf".toByteArray())
        val outcome = DocumentEngine.openWithOutcome(context, Uri.fromFile(file))
        assertEquals(DocumentEngine.Outcome.Corrupt, outcome)
    }

    @Test
    fun `an absent file is classified as Missing`() {
        val uri = Uri.fromFile(File("/no/such/dir/${System.nanoTime()}.pdf"))
        val outcome = DocumentEngine.openWithOutcome(context, uri)
        assertEquals(DocumentEngine.Outcome.Missing, outcome)
    }

    @Test
    fun `known oversized metadata is refused before stream or PFD open`() {
        IntakeProvider.declaredSize = 128L * 1024L * 1024L + 1L
        IntakeProvider.payload = byteArrayOf(0x00)
        val uri = intakeUri("oversized.pdf")

        val outcome = DocumentEngine.openWithOutcome(context, uri)

        assertEquals(DocumentEngine.Outcome.Corrupt, outcome)
        assertEquals("the SIZE preflight must run", 1, IntakeProvider.queryCount)
        assertEquals("neither openInputStream nor openFileDescriptor may run", 0, IntakeProvider.openCount)
    }

    @Test
    fun `unknown zero negative and exact-cap metadata are not trusted as refusals`() {
        for (metadata in listOf(null, -7L, 0L, DocumentOpenLimits.MAX_DOCUMENT_BYTES)) {
            IntakeProvider.reset()
            IntakeProvider.declaredSize = metadata
            IntakeProvider.payload = byteArrayOf(0x01, 0x02, 0x03)

            val outcome = DocumentEngine.openWithOutcome(context, intakeUri())

            assertEquals("metadata=$metadata must reach the parser path", DocumentEngine.Outcome.Corrupt, outcome)
            assertEquals("metadata=$metadata must not bypass the source open", 1, IntakeProvider.openCount)
        }
    }

    @Test
    fun `lying small metadata cannot bypass the streaming byte cap`() {
        val pdf = fixtureBytes("form.pdf")
        IntakeProvider.declaredSize = 1L // lies: the actual stream is much larger
        IntakeProvider.payload = pdf
        val limits = DocumentOpenLimits(maxDocumentBytes = pdf.size.toLong() - 1L)

        val outcome = DocumentEngine.openWithOutcome(context, intakeUri("lying.pdf"), limits)

        assertEquals(DocumentEngine.Outcome.Corrupt, outcome)
        assertEquals("the stream open happened, but the render PFD open did not", 1, IntakeProvider.openCount)
    }

    @Test
    fun `page cap is checked before the render PFD is opened`() {
        IntakeProvider.payload = fixtureBytes("form.pdf") // one real page
        val limits = DocumentOpenLimits(maxPages = 0)

        val outcome = DocumentEngine.openWithOutcome(context, intakeUri("pages.pdf"), limits)

        assertEquals(DocumentEngine.Outcome.Corrupt, outcome)
        assertEquals("only the parser stream may open; PFD/mediaBoxes stay untouched", 1, IntakeProvider.openCount)
    }

    @Test
    fun `resource Errors at the parser stream map to Corrupt`() {
        for (error in listOf(OutOfMemoryError("injected"), StackOverflowError("injected"))) {
            IntakeProvider.reset()
            IntakeProvider.payload = fixtureBytes("form.pdf")
            IntakeProvider.openError = error
            IntakeProvider.openErrorOnCall = 1

            val outcome = DocumentEngine.openWithOutcome(context, intakeUri("stream-error.pdf"))

            assertEquals(error.javaClass.simpleName, DocumentEngine.Outcome.Corrupt, outcome)
            assertEquals(1, IntakeProvider.openCount)
        }
    }

    @Test
    fun `resource Errors escaping the render PFD open map to Corrupt`() {
        for (error in listOf(OutOfMemoryError("injected"), StackOverflowError("injected"))) {
            IntakeProvider.reset()
            IntakeProvider.payload = fixtureBytes("form.pdf")
            IntakeProvider.openError = error
            IntakeProvider.openErrorOnCall = 2 // parser stream succeeded; PFD open fails

            val outcome = DocumentEngine.openWithOutcome(context, intakeUri("pfd-error.pdf"))

            assertEquals(error.javaClass.simpleName, DocumentEngine.Outcome.Corrupt, outcome)
            assertEquals(2, IntakeProvider.openCount)
        }
    }
}