package de.ii.pdfsigner

import de.ii.pdfsigner.core.PdfRect
import de.ii.pdfsigner.core.RenderedTile
import de.ii.pdfsigner.core.TileRequest
import de.ii.pdfsigner.core.TileSource
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * T14R final-series F2 repair witnesses (lane R-F2-DOCLOSE, review loop 1 —
 * the pass-1 review FAIL findings accepted verbatim; loop 1 of 2).
 *
 * **Root cause (CORRECTED, review pass 1):** `AppGraph.releaseDocument()`
 * (AppGraph.kt:459-462) closes the session and nulls ITS OWN reference but never
 * clears `DocumentEngine.current` — the engine keeps the stale, already-closed
 * session. The next `DocumentEngine.openWithOutcome` builds a FRESH
 * `PdfBoxDocumentSource` per open (DocumentEngine.kt:67 — so the lane-a2 fix at
 * PdfBoxDocumentSource.kt:73 was a NO-OP in production: `currentDocument` is
 * always null there on entry), loads the NEW document, then runs its own
 * `close()` (DocumentEngine.kt:83 → :101 `current?.close()`) →
 * `RealDocumentSession.close()` → `document.pdf.close()` (DocumentEngine.kt:158)
 * a SECOND time on the STALE session → on-device the port throws
 * "Document already closed" → the fresh open aborts → classified Corrupt
 * (logcat 12-01 10:23:25.086, acc3_a37, reports/t14r/capture_log.txt).
 *
 * **Fix (review loop 1):** `RealDocumentSession.close()` is idempotent — a
 * closed-flag (`AtomicBoolean.compareAndSet`) makes the second and later closes
 * silent no-ops, guarding the WHOLE release (renderer shutdown + descriptor +
 * engine document). Chosen over clearing `DocumentEngine.current` in
 * releaseDocument because it is engine-local (no shared-file AppGraph change)
 * and protects EVERY double-close caller; the stale reference itself is benign
 * (only the engine reads `DocumentEngine.current`). The lane-a2
 * `runCatching` at PdfBoxDocumentSource.kt:73 stays as harmless
 * defense-in-depth for same-source reuse only (W4/W5 pin it).
 *
 * **Production-true witnesses (pass-1 P1):** these exercise the ACTUAL app-tier
 * objects — `RealDocumentSession` over a real fixture (real engine document +
 * real `ParcelFileDescriptor`), the releaseDocument-style close, and the engine's
 * stale-current re-close. Tier disclosure (unchanged finding, lane a1): the JVM/
 * Robolectric tier CANNOT reproduce the Android-side throw — the pdfbox-android
 * port's `PDDocument.close` is idempotent here — and `openWithOutcome` itself
 * cannot reach `Outcome.Opened` under Robolectric (no platform `PdfRenderer`,
 * the documented T13 seam: the tile source is injected, everything else real).
 * The throw is proven ON-DEVICE (logcat above). The witnesses therefore pin the
 * FIX SEMANTICS: the F2 double close must be a silent no-op and the fresh open
 * must proceed clean; the T14R final-series re-run closes F2 on the device tier.
 *
 * Abort-ledger numbers (pass-1 P3, per docs/watchdog_log.md): the LANE's a1 seat
 * abort = orchestrator abort ledger **#16** (watchdog 2026-12-01T10:56:36Z); the
 * F2 review seat's a1 abort = ledger **#17** (watchdog 2026-12-01T11:20:07Z) —
 * distinct events, not to be conflated.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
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

    @After
    fun clearEngineReference() {
        // Never leak a seeded `DocumentEngine.current` into other tests (W2 seeds it).
        DocumentEngine::class.java.getDeclaredField("current").apply {
            isAccessible = true
        }.set(DocumentEngine, null)
    }

    /** No native renderer in Robolectric — the T13 test seam (tile source only). */
    private class NoTiles(override val pageCount: Int) : TileSource {
        override fun requestTile(request: TileRequest, onReady: (RenderedTile?) -> Unit) =
            onReady(null)
        override fun cancel(request: TileRequest) {}
    }

    private fun openerFor(pdf: Path) = UriStreamOpener { coreUri ->
        ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
    }

    /**
     * The production open, minus only the parts Robolectric cannot run: a FRESH
     * PdfBoxDocumentSource per open (exactly DocumentEngine.openWithOutcome:66) →
     * openDocument → real MediaBoxes → a REAL ParcelFileDescriptor over the fixture →
     * RealDocumentSession with the tile-source seam (no platform PdfRenderer here).
     */
    private fun productionStyleOpen(pdf: Path): RealDocumentSession {
        val source = PdfBoxDocumentSource(openerFor(pdf))
        val document = source.openDocument(CoreUri("file://" + pdf.toAbsolutePath()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        val pfd = android.os.ParcelFileDescriptor.open(
            pdf.toFile(),
            android.os.ParcelFileDescriptor.MODE_READ_ONLY,
        )
        return RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = pfd,
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    // ------------------------------------------- W1: the F2 double-close sequence

    @Test
    fun `W1 releaseDocument-style close then the engine stale-current close is a silent no-op`() {
        val session = productionStyleOpen(formPdfPath)
        assertEquals("form.pdf fixture is a single page", 1, session.pageCount)

        // (1) Exactly AppGraph.releaseDocument() (AppGraph.kt:459-462): the session is
        // closed, AppGraph's own reference nulled — DocumentEngine.current stays STALE.
        session.close()

        // (2) Exactly what the next openWithOutcome does to that stale reference
        // (DocumentEngine.kt:83 → :101 `current?.close()`): the session is closed a
        // SECOND time. Pre-fix this re-ran `document.pdf.close()` — the on-device
        // "Document already closed" throw that aborted the fresh open (F2). The
        // closed-flag must make it a silent no-op.
        session.close()

        // (3) Any further close (defensive callers) stays silent too.
        session.close()
    }

    // ------------------------ W2: the engine's own stale-current path (line 92)

    @Test
    fun `W2 DocumentEngine close over a seeded stale current does not throw and clears it`() {
        val session = productionStyleOpen(formPdfPath)
        session.close() // releaseDocument-style release

        // Seed EXACTLY the state releaseDocument leaves behind (AppGraph cannot run
        // headless: it needs an activity + the real renderer, so the stale reference
        // is set reflectively — disclosed; the engine code under test is production).
        val field = DocumentEngine::class.java.getDeclaredField("current").apply { isAccessible = true }
        field.set(DocumentEngine, session)

        // The engine's own close of the stale, already-closed session (the F2 site).
        DocumentEngine.close()

        assertNull("the engine reference is cleared", field.get(DocumentEngine))
    }

    // ------------------- W3: fresh re-open after the F2 sequence opens clean (per-open source)

    @Test
    fun `W3 fresh-source-per-open re-open after a double-closed session opens clean`() {
        val first = productionStyleOpen(formPdfPath)
        val firstMediaBox: PdfRect = first.mediaBoxes[0]
        first.close() // releaseDocument-style
        first.close() // the engine's stale-current close (F2 sequence complete)

        // Production NEVER reuses the source across opens (fresh source per open,
        // DocumentEngine.openWithOutcome:66). The next open must be CLEAN — the F2
        // symptom (every re-open after a BACK-release classified Corrupt) is gone.
        val second = productionStyleOpen(formPdfPath)
        assertEquals("the re-opened document is usable (correct page count)", 1, second.pageCount)
        assertEquals("geometry identical to the first open", firstMediaBox, second.mediaBoxes[0])
        assertNotSame("a NEW session object, not the stale one", first, second)

        // A repeated release/re-open cycle (second BACK-release + re-open) stays green.
        second.close()
        second.close()
        val third = productionStyleOpen(formPdfPath)
        assertEquals("a repeated release/re-open cycle stays green", 1, third.pageCount)
        assertTrue("the fresh handle is open and usable", third.pageCount > 0)
        third.close()
    }

    // -------- W4: the retained PdfBoxDocumentSource runCatching — same-source stale handle

    @Test
    fun `W4 same-source re-open over a stale closed handle stays green (defense-in-depth pin)`() {
        // NOT the production path (production builds a fresh source per open) — this
        // pins the retained runCatching at PdfBoxDocumentSource.kt:73 for same-source
        // reuse (JVM wiring, D-F6-era paths): a stale already-closed previous document
        // may never abort a fresh open.
        val source = PdfBoxDocumentSource(openerFor(formPdfPath))
        val first = source.openDocument(CoreUri("file://" + formPdfPath.toAbsolutePath()))
        assertEquals(1, first.pageCount)
        first.pdf.close() // session-style direct close of the source's handle

        val reopened = source.openDocument(CoreUri("file://" + formPdfPath.toAbsolutePath()))
        assertEquals("re-open over a stale pre-closed handle completes", 1, reopened.pageCount)
        assertNotSame("current must be the NEW document, not the stale handle", first, source.current)
        assertEquals(reopened, source.current)
    }

    // ------------------------------ W5: the normal source close path is unchanged

    @Test
    fun `W5 normal source close then re-open stays green (ownership model unchanged)`() {
        val source = PdfBoxDocumentSource(openerFor(formPdfPath))
        source.openDocument(CoreUri("file://" + formPdfPath.toAbsolutePath())).also {
            assertEquals(1, it.pageCount)
        }
        source.close()

        val reopened = source.openDocument(CoreUri("file://" + formPdfPath.toAbsolutePath()))
        assertEquals("re-open after a normal close opens clean", 1, reopened.pageCount)
        assertEquals(reopened, source.current)
    }
}
