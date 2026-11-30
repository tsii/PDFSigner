package de.ii.pdfsigner.ui.app

import android.content.Context
import android.net.Uri
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * T13 Phase A: the open-outcome classification the masters' error states consume —
 * a readable-but-broken file is Corrupt, an unreadable/absent one Missing. The real
 * pdfbox parse path is exercised (the failure happens before any platform
 * PdfRenderer is constructed, so the Robolectric tier can witness it end to end).
 */
@RunWith(RobolectricTestRunner::class)
class DocumentEngineOutcomeTest {

    private val context: Context = RuntimeEnvironment.getApplication()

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
}
