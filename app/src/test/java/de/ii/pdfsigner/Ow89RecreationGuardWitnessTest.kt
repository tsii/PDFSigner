package de.ii.pdfsigner

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Looper
import android.os.ParcelFileDescriptor
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppGraphHolder
import de.ii.pdfsigner.ui.app.OpenState
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.fake.FakeTileSource
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import de.ii.pdfsigner.saveshare.PortAssetsShadow
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * OW-89 recreation guard witness (deputy ruling A, orchestrator-implemented).
 *
 * The guard keys MainActivity.onCreate's launch hand-over on the process-scoped graph
 * state: the launch ACTION_VIEW is consumed only when the graph has NO document yet.
 * The unit tier pins the GUARD's four contracts; the full end-to-end (real theme
 * switch with live WIP, real session.pss) is the orchestrator-driven on-device round
 * (reports/ow89/) — the Robolectric tier has no platform PdfRenderer (native), so a
 * real open transitions Empty -> Loading but cannot reach Opened here (documented
 * test seam: [RealDocumentSession]'s tileSourceOverride for the Opened-state tests).
 *
 * A. Fresh open intact — empty graph consumes the launch ACTION_VIEW (Empty -> Loading).
 * B. Theme-switch recreation — a graph with an open document re-delivers the ORIGINAL
 *    intent on recreate(): the guard skips re-handling; WIP, session instance and
 *    session.pss all survive (D-F6).
 * C. Live hand-over via onNewIntent still re-opens (singleTask, X1) — a different
 *    document handed into the running app starts a fresh open (Loading).
 * D. Process death — a fresh graph consumes the re-delivered ACTION_VIEW even with a
 *    savedInstanceState bundle (the deliberate graph-keyed choice, not a bundle flag).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [PortAssetsShadow::class])
class Ow89RecreationGuardWitnessTest {

    companion object {
        private lateinit var formPdfPath: Path
        private lateinit var multipagePdfPath: Path

        @BeforeClass
        @JvmStatic
        fun locateFixtures() {
            var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
            var found: File? = null
            while (dir != null) {
                val candidate = File(dir, "fixtures/out")
                if (File(candidate, "form.pdf").isFile && File(candidate, "multipage.pdf").isFile) {
                    found = candidate
                    break
                }
                dir = dir.parentFile
            }
            assertNotNull("fixtures/out not found above ${File(".").absolutePath}", found)
            formPdfPath = File(found, "form.pdf").toPath()
            multipagePdfPath = File(found, "multipage.pdf").toPath()
        }
    }

    private val appContext get() = RuntimeEnvironment.getApplication()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun idleMain() {
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** The holder is a JVM-wide object; scenarios need a fresh graph (process death). */
    private fun resetHolder() {
        val field = AppGraphHolder::class.java.getDeclaredField("graph")
        field.isAccessible = true
        field.set(null, null)
    }

    /** content:// hand-over Uris over a read-only fd-backed provider (T10 pattern). */
    class Ow89FixtureProvider : ContentProvider() {
        override fun onCreate(): Boolean = true
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            val file = files[uri.path!!.trim('/')] ?: return null
            val input = FileInputStream(file).also { streams.add(it) } // retained: backs the fd
            return ParcelFileDescriptor::class.java
                .getConstructor(FileDescriptor::class.java).newInstance(input.fd)
        }
        override fun getType(uri: Uri): String = "application/pdf"
        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            args: Array<out String>?, sortOrder: String?,
        ): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
        override fun update(
            uri: Uri, values: ContentValues?, selection: String?,
            args: Array<out String>?,
        ): Int = 0

        companion object {
            const val AUTHORITY = "ow89.fixture"
            val files = mutableMapOf<String, File>()
            val streams = mutableListOf<FileInputStream>()
        }
    }

    private fun fixtureUri(pdf: Path): Uri {
        val key = pdf.fileName.toString()
        Ow89FixtureProvider.files[key] = pdf.toFile()
        return Uri.parse("content://${Ow89FixtureProvider.AUTHORITY}/$key")
    }

    private fun viewIntent(pdf: Path): Intent =
        Intent(Intent.ACTION_VIEW).setDataAndType(fixtureUri(pdf), "application/pdf")

    /** The documented T13 test seam: a REAL engine document, geometry and fields drive
     *  the graph; only the tiles are faked (Robolectric has no platform PdfRenderer). */
    private class NoTiles(override val pageCount: Int) : de.ii.pdfsigner.core.TileSource {
        override fun requestTile(
            request: de.ii.pdfsigner.core.TileRequest,
            onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit,
        ) = onReady(null)
        override fun cancel(request: de.ii.pdfsigner.core.TileRequest) {}
    }

    private fun dummyPfd(): ParcelFileDescriptor =
        ParcelFileDescriptor::class.java
            .getConstructor(FileDescriptor::class.java)
            .newInstance(FileInputStream(File("/dev/null")).fd)

    /** Opens the REAL document at the graph level and brings the holder to Opened
     *  (injectSessionForTesting = the documented T13 seam; the launch path's real
     *  open is exercised through MainActivity in scenarios A/C/D). */
    private fun graphWithOpenDocument(): Pair<AppGraph, Uri> {
        val uri = Uri.parse("file://" + formPdfPath.toAbsolutePath())
        val source = PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(CoreUri(uri.toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        val formsEngine = PdfBoxFormEngine()
        val graph = AppGraphHolder.get(appContext)
        graph.injectSessionForTesting(
            RealDocumentSession(
                document = document,
                mediaBoxes = mediaBoxes,
                pfd = dummyPfd(),
                tileSourceOverride = NoTiles(document.pageCount),
            ),
            uri,
            OpenedDocument(
                fields = formsEngine.enumerateFields(document),
                initialValues = formsEngine.readFieldValues(document),
                freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
            ),
        )
        idleMain()
        return graph to uri
    }

    private fun awaitState(deadlineMs: Long = 5000, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + deadlineMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return condition()
    }

    @Test
    fun recreationGuardMatrix() {
        SaveShareTestSupport.initPortAssets() // the port's font metrics backend for this tier
        Robolectric.setupContentProvider(Ow89FixtureProvider::class.java, Ow89FixtureProvider.AUTHORITY)
        File(appContext.filesDir, "session.pss").delete()

        // --------------------------------------------- A. fresh open (guard consumes)
        resetHolder()
        val launchIntent = viewIntent(formPdfPath)
        val controller = Robolectric.buildActivity(MainActivity::class.java, launchIntent)
            .create(null).start().resume()
        val graphA = AppGraphHolder.get(appContext)
        assertTrue(
            // Consumption = the hand-over left Empty (Loading, or the tier's fast
            // Failed(Corrupt) when the async open already resolved — no pdfbox-open
            // reaches Opened at the Robolectric tier). Polling ONLY the transient
            // Loading state flakes on a pdfbox-warmed JVM (the async open can fail
            // before the first poll — FR-INK-SNAPSHOT evidence, AaPdfWarmupProbe).
            "A: empty graph consumes the launch ACTION_VIEW (Empty -> consumed)",
            awaitState { graphA.openState !is OpenState.Empty },
        )
        controller.pause().stop().destroy()

        // --------------------------- B. recreation over an OPEN document (the OW-89 bug)
        resetHolder()
        File(appContext.filesDir, "session.pss").delete()
        val (graph, _) = graphWithOpenDocument()
        val textQn = graph.fields.first { it.type == FormFieldType.TEXT }.qualifiedName
        val sessionBefore = graph.session!!

        graph.applyFieldFill(textQn, FieldValue.Text("recreation guard witness"))
        idleMain()
        val sessionFile = File(appContext.filesDir, "session.pss")
        assertTrue("session.pss written after a committed change", sessionFile.isFile)
        val sessionShaBefore = sha256(sessionFile.readBytes())

        // The theme-switch flow: recreate() re-delivers the ORIGINAL launch intent to a
        // recreated activity over the LIVE graph. The guard must NOT re-handle it.
        val controllerB = Robolectric.buildActivity(MainActivity::class.java, launchIntent)
            .create().start().resume()
        idleMain()

        assertEquals(
            "B: committed WIP (field value) survives the recreation",
            "recreation guard witness",
            (graph.fieldValues[textQn] as FieldValue.Text).text,
        )
        assertTrue(
            "B: the engine session instance was NOT replaced (no re-open ran)",
            graph.session === sessionBefore,
        )
        assertEquals(
            "B: openState stays Opened (the launch hand-over was NOT re-consumed)",
            OpenState.Opened::class.simpleName,
            graph.openState::class.simpleName,
        )
        assertEquals(
            "B: session.pss NOT clobbered by the recreation",
            sessionShaBefore,
            sha256(sessionFile.readBytes()),
        )
        controllerB.pause().stop().destroy()

        // ------------------- C. live hand-over through onNewIntent still re-opens (X1)
        val (graphC, _) = graphWithOpenDocument()
        val controllerC = Robolectric.buildActivity(MainActivity::class.java, viewIntent(formPdfPath))
            .create().start().resume()
        controllerC.newIntent(viewIntent(multipagePdfPath))
        assertTrue(
            // Consumption, not the transient Loading value (see scenario A).
            "C: onNewIntent starts a fresh open for a different document (consumed)",
            awaitState { graphC.openState !is OpenState.Opened && graphC.openState !is OpenState.Empty },
        )
        controllerC.pause().stop().destroy()

        // ---------------- D. process death: fresh graph consumes the re-delivered intent
        resetHolder()
        File(appContext.filesDir, "session.pss").delete()
        // P2-1 (REVIEW_OW89_guard.md): a REAL saved-instance bundle must not block the
        // fresh graph from consuming the re-delivered intent — pin the bundle case,
        // not just the null case (which merely repeats scenario A).
        val controllerD = Robolectric.buildActivity(MainActivity::class.java, launchIntent)
            .create(android.os.Bundle()).start().resume()
        val graphD = AppGraphHolder.get(appContext)
        // Consumption = the state left Empty (Loading, or the tier's fast
        // Failed(Corrupt) — the open itself is off-thread and can resolve before
        // the first poll on a pdfbox-warmed JVM; see scenario A).
        var dConsumed = graphD.openState !is OpenState.Empty
        val dDeadline = System.currentTimeMillis() + 5000
        while (!dConsumed && System.currentTimeMillis() < dDeadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(50)
            dConsumed = graphD.openState !is OpenState.Empty
        }
        assertTrue(
            "D: fresh graph consumes the re-delivered ACTION_VIEW (no savedInstanceState flag; state=${graphD.openState})",
            dConsumed,
        )
        // And the guard is genuinely graph-keyed, not intent-ignorant: the SAME launch
        // intent re-delivered over an OPEN document (B) did NOT consume it, while this
        // fresh graph (D) DID — the discriminating pair the deputy's matrix requires.
        assertFalse("D: sanity — the state actually moved", graphD.openState is OpenState.Empty)
        controllerD.pause().stop().destroy()
    }
}
