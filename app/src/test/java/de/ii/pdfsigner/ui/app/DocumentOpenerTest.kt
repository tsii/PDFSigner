package de.ii.pdfsigner.ui.app

import android.content.Context
import android.net.Uri
import android.os.Looper
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * OW-46 witness (T13 Phase A + T13-R1 review P2-1): the heavy open AND the per-document
 * preparation run OFF the main thread on ONE background dispatcher; results land on the
 * main thread; a superseded open is discarded — including one superseded WHILE prepare
 * runs; the outcome classes route to the open state machine correctly.
 *
 * T13-R1: the real-prepare witness composes the PRODUCTION prepare shape (forms
 * enumeration + field reads + FreeTextEngine stage-2 font resolution over the real
 * form.pdf fixture) — the `prepare = {}` stub of the first round could not observe the
 * prepare-thread regression this round fixes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class DocumentOpenerTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        de.ii.pdfsigner.saveshare.SaveShareTestSupport.initPortAssets()
    }

    /** Pumps the main looper until [done] (the opener delivers through a main handler). */
    private fun awaitOnMain(done: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + 5000
        while (!done() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return done()
    }

    // ---------------------------------------------------------------- fixture session

    private fun fixturePath(name: String): Path {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = Path.of(dir.path, "fixtures", "out", name)
            if (Files.isRegularFile(candidate)) return candidate
            dir = dir.parentFile
        }
        error("fixture fixtures/out/$name not found")
    }

    /** A minimal tile source satisfying the surface (no tiles drawn in these tests). */
    private class NoTiles(override val pageCount: Int) : de.ii.pdfsigner.core.TileSource {
        override fun requestTile(
            request: de.ii.pdfsigner.core.TileRequest,
            onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit,
        ) = onReady(null)
        override fun cancel(request: de.ii.pdfsigner.core.TileRequest) {}
    }

    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(java.io.FileDescriptor::class.java)
            .newInstance(java.io.FileInputStream(File("/dev/null")).fd)

    /** The real engine document (form.pdf) + geometry; fake tile source (Robolectric tier). */
    private fun buildFixtureSession(): RealDocumentSession {
        val pdf = fixturePath("form.pdf")
        val source = PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(de.ii.pdfsigner.core.Uri(pdf.toUri().toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    // ---------------------------------------------------------------- P2-1 witnesses (T13-R1)

    @Test
    fun `P2-1 witness - the REAL production prepare runs on the background dispatcher, never on main`() {
        val session = buildFixtureSession()
        var openThread: Thread? = null
        var prepareThread: Thread? = null
        var deliverThread: Thread? = null
        var preparedDoc: OpenedDocument? = null
        val formsEngine = PdfBoxFormEngine()
        val opener = DocumentOpener<OpenedDocument>(
            context = context,
            onOpened = { _, _, prepared ->
                deliverThread = Thread.currentThread()
                preparedDoc = prepared
            },
            onFailed = { },
            open = { _, _ ->
                openThread = Thread.currentThread()
                DocumentEngine.Outcome.Opened(session)
            },
            // The PRODUCTION prepare shape (AppGraph's lambda verbatim): forms
            // enumeration + field reads + FreeTextEngine stage-2 font resolution.
            prepare = { s ->
                prepareThread = Thread.currentThread()
                OpenedDocument(
                    fields = formsEngine.enumerateFields(s.document),
                    initialValues = formsEngine.readFieldValues(s.document),
                    freeTextEngine = FreeTextEngine(freeTextDefaults(s.document.pdf)),
                )
            },
        )
        opener.open(Uri.parse("content://test/doc.pdf"))
        assertTrue("open must deliver", awaitOnMain { preparedDoc != null })
        // The regression witness: prepare ran GENUINELY (real enumeration produced real
        // fields), off the main thread, on the SAME background dispatcher as the open.
        assertNotNull("prepare must run", prepareThread)
        assertNotEquals("prepare must run OFF the main thread (review P2-1)", Looper.getMainLooper().thread, prepareThread)
        assertEquals("prepare runs on the SAME background thread as the open", openThread, prepareThread)
        assertEquals("delivery lands on the main thread", Looper.getMainLooper().thread, deliverThread)
        assertTrue("the real prepare must have enumerated form.pdf's fields", preparedDoc!!.fields.isNotEmpty())
        assertNotNull("the real prepare must have built the free-text engine", preparedDoc!!.freeTextEngine)
    }

    @Test
    fun `an open superseded while prepare runs is discarded - no stale delivery`() {
        val session = buildFixtureSession()
        val prepareStarted = CountDownLatch(1)
        val releasePrepare = CountDownLatch(1)
        var prepareThread: Thread? = null
        var staleOpened = false
        val delivered = ArrayList<OpenState.Failed.Reason>()
        val opener = DocumentOpener<Unit>(
            context = context,
            onOpened = { _, _, _ -> staleOpened = true },
            onFailed = { delivered.add(it) },
            open = { _, uri ->
                if (uri.toString().endsWith("old.pdf")) DocumentEngine.Outcome.Opened(session)
                else DocumentEngine.Outcome.Missing
            },
            prepare = {
                prepareThread = Thread.currentThread()
                prepareStarted.countDown()
                releasePrepare.await()
            },
        )
        opener.open(Uri.parse("content://test/old.pdf"))
        assertTrue("prepare must start on the dispatcher", prepareStarted.await(5, TimeUnit.SECONDS))
        // Supersede the open WHILE prepare is still running (the token re-check before
        // the main-handler delivery must discard the stale prepared result).
        opener.open(Uri.parse("content://test/new.pdf"))
        releasePrepare.countDown()
        assertTrue(awaitOnMain { delivered.isNotEmpty() })
        assertEquals(listOf(OpenState.Failed.Reason.Missing), delivered)
        assertFalse("a stale prepared open must never deliver", staleOpened)
        // P2-1 witness again: prepare ran on the background dispatcher, not on main.
        assertNotEquals(Looper.getMainLooper().thread, prepareThread)
    }

    // ---------------------------------------------------------------- open/outcome routing

    @Test
    fun `open runs off the main thread and delivers on the main thread`() {
        var openThread: Thread? = null
        var deliverThread: Thread? = null
        val opener = DocumentOpener<Unit>(
            context = context,
            onOpened = { _, _, _ -> },
            onFailed = {
                deliverThread = Thread.currentThread()
            },
            open = { _, _ ->
                openThread = Thread.currentThread()
                DocumentEngine.Outcome.Missing
            },
            prepare = { error("prepare must not run for a failed open") },
        )
        opener.open(Uri.parse("content://test/doc.pdf"))
        assertTrue(awaitOnMain { deliverThread != null })
        assertNotEquals(Looper.getMainLooper().thread, openThread)
        assertEquals(Looper.getMainLooper().thread, deliverThread)
    }

    @Test
    fun `openers that throw resource Errors map to Corrupt`() {
        for (error in listOf(OutOfMemoryError("injected"), StackOverflowError("injected"))) {
            val reasons = ArrayList<OpenState.Failed.Reason>()
            val opener = DocumentOpener<Unit>(
                context = context,
                onOpened = { _, _, _ -> },
                onFailed = { reasons.add(it) },
                open = { _, _ -> throw error },
                prepare = { error("prepare must not run when open throws") },
            )
            opener.open(Uri.parse("content://test/${error.javaClass.simpleName}.pdf"))
            assertTrue(awaitOnMain { reasons.isNotEmpty() })
            assertEquals(listOf(OpenState.Failed.Reason.Corrupt), reasons)
        }
    }

    @Test
    fun `prepare resource Errors map to Corrupt`() {
        for (error in listOf(OutOfMemoryError("injected"), StackOverflowError("injected"))) {
            val session = buildFixtureSession()
            val reasons = ArrayList<OpenState.Failed.Reason>()
            var delivered = false
            val opener = DocumentOpener<Unit>(
                context = context,
                onOpened = { _, _, _ -> delivered = true },
                onFailed = { reasons.add(it) },
                open = { _, _ -> DocumentEngine.Outcome.Opened(session) },
                prepare = { throw error },
            )
            opener.open(Uri.parse("content://test/prepare-${error.javaClass.simpleName}.pdf"))
            assertTrue(awaitOnMain { reasons.isNotEmpty() })
            assertEquals(listOf(OpenState.Failed.Reason.Corrupt), reasons)
            assertFalse("a failed prepare must never deliver a session", delivered)
        }
    }

    @Test
    fun `resource Error from a superseded prepare cannot overwrite the newest outcome`() {
        val oldSession = buildFixtureSession()
        val prepareStarted = CountDownLatch(1)
        val releasePrepare = CountDownLatch(1)
        val delivered = ArrayList<OpenState.Failed.Reason>()
        var staleOpened = false
        val opener = DocumentOpener<Unit>(
            context = context,
            onOpened = { _, _, _ -> staleOpened = true },
            onFailed = { delivered.add(it) },
            open = { _, uri ->
                if (uri.toString().endsWith("old.pdf")) DocumentEngine.Outcome.Opened(oldSession)
                else DocumentEngine.Outcome.Missing
            },
            prepare = {
                prepareStarted.countDown()
                releasePrepare.await()
                throw OutOfMemoryError("injected stale prepare")
            },
        )
        opener.open(Uri.parse("content://test/old.pdf"))
        assertTrue(prepareStarted.await(5, TimeUnit.SECONDS))
        opener.open(Uri.parse("content://test/new.pdf"))
        releasePrepare.countDown()
        assertTrue(awaitOnMain { delivered.isNotEmpty() })
        assertEquals(listOf(OpenState.Failed.Reason.Missing), delivered)
        assertFalse("the stale session must not be delivered", staleOpened)
    }

    @Test
    fun `failure outcome classes route to the failed reasons`() {
        val reasons = ArrayList<OpenState.Failed.Reason>()
        val opener = DocumentOpener<Unit>(
            context = context,
            onOpened = { _, _, _ -> },
            onFailed = { reasons.add(it) },
            open = { _, _ -> DocumentEngine.Outcome.Corrupt },
            prepare = { error("prepare must not run for a failed open") },
        )
        opener.open(Uri.parse("content://test/broken.pdf"))
        assertTrue(awaitOnMain { reasons.isNotEmpty() })
        assertEquals(listOf(OpenState.Failed.Reason.Corrupt), reasons)
    }

    @Test
    fun `a superseded open is discarded - only the newest outcome is delivered`() {
        val delivered = ArrayList<OpenState.Failed.Reason>()
        val staleGate = CountDownLatch(1)
        val opener = DocumentOpener<Unit>(
            context = context,
            onOpened = { _, _, _ -> },
            onFailed = { delivered.add(it) },
            open = { _, uri ->
                // The FIRST (stale) open waits until the second one was issued.
                if (uri.toString().endsWith("old.pdf")) staleGate.await()
                DocumentEngine.Outcome.Missing
            },
            prepare = { error("prepare must not run for a failed open") },
        )
        opener.open(Uri.parse("content://test/old.pdf"))
        opener.open(Uri.parse("content://test/new.pdf"))
        staleGate.countDown()
        assertTrue(awaitOnMain { delivered.isNotEmpty() })
        assertEquals(listOf(OpenState.Failed.Reason.Missing), delivered)
    }
}
