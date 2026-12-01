package de.ii.pdfsigner

import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.PdfBoxDocument
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test

/**
 * T14R final-series F2 repair witnesses (lane R-F2-DOCLOSE, deputy authorization
 * exec-14bea20a "repair now"): every re-open after a BACK-release failed with
 * Corrupt (twice reproduced on-device; logcat "DocumentEngine: cannot open
 * document ...: Document already closed").
 *
 * Root cause: `RealDocumentSession.close()` closes `document.pdf` directly while
 * `PdfBoxDocumentSource.currentDocument` still references that CLOSED document;
 * the next `openDocument()` then double-closed the stale handle — pdfbox threw
 * "Document already closed" and the open aborted, classified Corrupt.
 *
 * Repair (engine layer, minimal): the replacement cleanup in
 * `PdfBoxDocumentSource.openDocument` is best-effort — tolerant of an
 * already-closed previous document; it may never abort the fresh open (the NEW
 * document is already loaded at that point and unaffected).
 *
 * - W1 (the F2 case): open -> close `document.pdf` DIRECTLY (exactly what
 *   RealDocumentSession.close() does to the source's handle) -> re-open the SAME
 *   uri -> OPENS CLEAN (no exception, pageCount correct, current re-keyed).
 *   This is the regression pin for the tolerant replacement cleanup: the close
 *   of a stale, already-closed previous document may never abort or corrupt
 *   the fresh open (exec-14bea20a repair semantics).
 * - W2 (regression pin, the other way): the NORMAL release path
 *   (`source.close()`, ownership model unchanged) -> re-open the SAME uri ->
 *   still green.
 * - W3 (repeated cycle): a third open over another stale closed handle stays
 *   green; the returned handle is a NEW usable document, not the stale one.
 *
 * **Tier disclosure (honest, lane a2 finding):** the JVM/Robolectric tier CANNOT
 * reproduce the Android-side throw — the pdfbox-android port's `PDDocument.close`
 * appears IDEMPOTENT in this environment, so a double close passes silently here
 * (verified by the aborted predecessor attempt, abort ledger #16). The primary
 * evidence for the throw itself is ON-DEVICE: logcat
 * "DocumentEngine: cannot open document ...: Document already closed",
 * 12-01 10:23:25.086, acc3_a37 (reports/t14r/capture_log.txt). This witness
 * therefore pins the FIX SEMANTICS (re-open over a stale pre-closed handle
 * completes, correct pageCount, current re-keyed); the T14R final-series re-run
 * closes F2 on the device tier, where the throw was proven.
 */
class RF2DocloseWitnessTest {

    companion object {
        private lateinit var formPdfPath: Path

        @BeforeClass
        @JvmStatic
        fun locateFixtures() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var found: File? = null
            while (dir != null) {
                val candidate = File(dir, "fixtures/out")
                if (File(candidate, "form.pdf").isFile) {
                    found = candidate
                    break
                }
                dir = dir.parentFile
            }
            assertNotNull("fixtures/out not found above ${File(".").absolutePath}", found)
            formPdfPath = File(found, "form.pdf").toPath()
        }
    }

    private fun openerFor(pdf: Path) = UriStreamOpener { coreUri ->
        ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
    }

    private fun openForm(source: PdfBoxDocumentSource): PdfBoxDocument =
        source.openDocument(CoreUri("file://" + formPdfPath.toAbsolutePath()))

    // --------------------------------------------------------- W1: the F2 case

    @Test
    fun `W1 re-open after a direct document close opens clean (F2 double-close)`() {
        val source = PdfBoxDocumentSource(openerFor(formPdfPath))
        val first = openForm(source)
        assertEquals("form.pdf fixture is a single page", 1, first.pageCount)

        // Exactly what RealDocumentSession.close() does to the source's handle:
        // the engine document is closed DIRECTLY, while the source's
        // currentDocument still references it (the stale-handle situation after
        // a BACK-release). ON-DEVICE this stale handle made the next openDocument
        // throw "Document already closed" (logcat 10:23:25.086, acc3_a37); on the
        // JVM tier the port's close is idempotent, so here we pin the repair
        // SEMANTICS: the re-open must complete cleanly regardless.
        first.pdf.close()

        // The F2 re-open: must open CLEAN — no exception, correct page count.
        val reopened = openForm(source)
        assertEquals("the re-opened document is usable (correct page count)", 1, reopened.pageCount)

        // The source's current is re-keyed to the fresh handle.
        assertNotSame("current must be the NEW document, not the stale handle", first, source.current)
        assertEquals(reopened, source.current)
    }

    // --------------------------------------- W2: the normal close path unchanged

    @Test
    fun `W2 normal close then re-open stays green (ownership model unchanged)`() {
        val source = PdfBoxDocumentSource(openerFor(formPdfPath))
        val first = openForm(source)
        assertEquals(1, first.pageCount)

        // The ownership model's own release path (DocumentEngine wiring calls
        // this on open failure; sessions release via source.close in D-F6) —
        // must keep working exactly as before the repair.
        source.close()

        val reopened = openForm(source)
        assertEquals("re-open after a normal close opens clean", 1, reopened.pageCount)
        assertEquals(reopened, source.current)
    }

    // ------------------------------ W3: the fresh document is unaffected by the stale one

    @Test
    fun `W3 a third open over a stale closed handle still opens clean (repeated cycle)`() {
        val source = PdfBoxDocumentSource(openerFor(formPdfPath))
        val first = openForm(source)
        first.pdf.close() // F2 trigger (session-style direct close)
        val second = openForm(source)
        second.pdf.close() // a second BACK-release cycle closes it again
        val third = openForm(source)
        assertEquals("a repeated release/re-open cycle stays green", 1, third.pageCount)
        assertEquals(third, source.current)
        assertTrue("the fresh handle is open and usable", third.pageCount > 0)
    }
}
