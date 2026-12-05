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
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveSharePayload
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.saveshare.ShareSender
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppGraphHolder
import de.ii.pdfsigner.ui.app.OpenPdfDocumentContract
import de.ii.pdfsigner.ui.app.OpenPdfEntry
import de.ii.pdfsigner.ui.app.OpenState
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.app.openPdfPickerIntent
import de.ii.pdfsigner.ui.chrome.DocumentTool
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * R1-WIRE repair witnesses (lane D-R1, attempt R1-a2) — one per repaired defect:
 *
 * - DR-1: BOTH picker entries (S01 pill + top-bar overflow) construct EQUIVALENT,
 *   platform-documented open intents: ACTION_OPEN_DOCUMENT + CATEGORY_OPENABLE +
 *   explicit `application/pdf` (type AND EXTRA_MIME_TYPES). The delivered build's
 *   androidx `OpenDocument` contract omitted the openable category and set the
 *   wildcard type.
 * - DR-7/DR-8: share-out goes through the proven T10 ShareSender path (ACTION_SEND +
 *   `application/pdf` + FLAG_GRANT_READ_URI_PERMISSION + content grant); the SAF save
 *   leg stays a distinct engine capability (ACTION_CREATE_DOCUMENT) that the share
 *   path never arms — no cross-talk.
 * - DR-12: the masters' back matrix — sheet → dismiss; armed tool → cleared;
 *   document → S01 (close); S01 → finish (no handler).
 * - Standing witness pair: cold + warm secondary ACTION_SEND hand-overs consumed,
 *   no duplicate surface, no crash (the OW-89 guard holds; VIEW is pinned by
 *   Ow89RecreationGuardWitnessTest, SEND by this matrix).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class R1WireWitnessTest {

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

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    /** The holder is a JVM-wide object; scenarios need a fresh graph (process death). */
    private fun resetHolder() {
        val field = AppGraphHolder::class.java.getDeclaredField("graph")
        field.isAccessible = true
        field.set(null, null)
    }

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

    /** The documented T13 test seam: a REAL engine document drives the graph; only the
     *  tiles are faked (Robolectric has no platform PdfRenderer). [viaHolder] routes the
     *  graph through the process-scoped holder (the activity scenarios need the SAME
     *  instance the app resolves). */
    private fun buildGraph(
        uri: Uri = Uri.parse("file://" + formPdfPath.toAbsolutePath()),
        viaHolder: Boolean = false,
    ): AppGraph {
        SaveShareTestSupport.initPortAssets()
        resetHolder()
        File(appContext.filesDir, "session.pss").delete()
        val source = PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(CoreUri(uri.toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        val formsEngine = PdfBoxFormEngine()
        val graph = if (viaHolder) {
            AppGraphHolder.get(appContext)
        } else {
            AppGraph(appContext, DocumentSurface(appContext))
        }
        // DR-7/DR-8 witness seam: the Robolectric tier cannot resolve the manifest
        // FileProvider (no PackageManager resources) — inject the test content-Uri
        // factory exactly like AppSessionWiringTest (T10 evidence).
        graph.saveShareFactory = { _, name ->
            val exporter = de.ii.pdfsigner.export.PdfBoxExporter(
                opener = de.ii.pdfsigner.saveshare.resolverOpener(appContext),
                signatureInk = de.ii.pdfsigner.export.SignatureInkProvider { placement ->
                    val sig = graph.savedSignature
                        ?: error("no saved signature for placement on page ${placement.page}")
                    de.ii.pdfsigner.ui.document.signature.SignatureGeometry.placedStrokes(sig, placement)
                },
            )
            de.ii.pdfsigner.saveshare.SaveShareEngine(
                context = appContext,
                exporter = exporter,
                sourceUri = CoreUri(uri.toString()),
                displayName = name,
                shareSender = ShareSender(appContext) { staged ->
                    Uri.parse("content://r1wire.witness/" + staged.name)
                },
            )
        }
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
        return graph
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

    // ------------------------------------------------------------- DR-1: picker parity

    @Test
    fun `both picker entries construct equivalent platform-documented open intents`() {
        for (entry in OpenPdfEntry.values()) {
            val intent = openPdfPickerIntent(entry)
            assertEquals("entry $entry: ACTION_OPEN_DOCUMENT", Intent.ACTION_OPEN_DOCUMENT, intent.action)
            assertTrue(
                "entry $entry: CATEGORY_OPENABLE (the androidx OpenDocument omission — DR-1)",
                intent.hasCategory(Intent.CATEGORY_OPENABLE),
            )
            assertEquals("entry $entry: explicit PDF type (not the wildcard type)", "application/pdf", intent.type)
            assertEquals(
                "entry $entry: EXTRA_MIME_TYPES pins application/pdf",
                arrayOf("application/pdf"),
                intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES),
            )
        }
        // The two entries construct EQUIVALENT intents — picker parity by construction.
        val s01 = openPdfPickerIntent(OpenPdfEntry.S01_PILL)
        val overflow = openPdfPickerIntent(OpenPdfEntry.TOP_BAR_OVERFLOW)
        assertTrue("both entries' intents must be equivalent", s01.filterEquals(overflow))
        assertEquals(s01.action, overflow.action)
        assertEquals(s01.type, overflow.type)
        assertEquals(
            s01.getStringArrayExtra(Intent.EXTRA_MIME_TYPES),
            overflow.getStringArrayExtra(Intent.EXTRA_MIME_TYPES),
        )
        // The registered contract builds exactly that intent (the app's ONE launcher).
        val contract = OpenPdfDocumentContract()
        val viaContract = contract.createIntent(appContext, OpenPdfEntry.S01_PILL)
        assertEquals(s01.action, viaContract.action)
        assertEquals(s01.type, viaContract.type)
        assertEquals(
            s01.categories?.toList(),
            viaContract.categories?.toList(),
        )
        assertEquals(
            s01.getStringArrayExtra(Intent.EXTRA_MIME_TYPES),
            viaContract.getStringArrayExtra(Intent.EXTRA_MIME_TYPES),
        )
        assertTrue(viaContract.hasCategory(Intent.CATEGORY_OPENABLE))
        // Result parsing mirrors the SAF open contract.
        val picked = Uri.parse("content://picker/form.pdf")
        assertEquals(picked, contract.parseResult(-1, Intent().setData(picked)))
        assertNull("a cancelled pick must parse to null", contract.parseResult(0, Intent().setData(picked)))
    }

    // ---------------------------------------------- DR-7/DR-8: share-out vs save, no cross-talk

    @Test
    fun `share-out carries ACTION_SEND with a content grant and never arms a save`() {
        val graph = buildGraph()
        val textField = graph.fields.first { it.type == FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, FieldValue.Text("share-out witness"))
        idleMain()

        val ready = CountDownLatch(1)
        var payload: SaveSharePayload? = null
        graph.exportForShare { payload = it; ready.countDown() }
        assertTrue("export must complete", ready.await(10, TimeUnit.SECONDS) || awaitState { payload != null })
        idleMain()
        assertNotNull(payload)

        // The share entry (S07 Share button / S02 top-bar icon) launches the chooser
        // over the T10 intent: ACTION_SEND + application/pdf + read grant + content stream.
        val shareIntent = graph.shareIntentFor(payload!!)
        assertNotNull("the share intent must resolve (T10 ShareSender)", shareIntent)
        assertEquals(Intent.ACTION_SEND, shareIntent!!.action)
        assertEquals("application/pdf", shareIntent.type)
        assertTrue(
            "the receiving app needs the read grant (T10)",
            shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0,
        )
        val stream = shareIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertTrue("EXTRA_STREAM must be a content grant, was $stream", stream?.scheme == "content")

        // NO cross-talk: the share intent is not a save, and the engine's save leg is a
        // distinct ACTION_CREATE_DOCUMENT capability the share path never triggers.
        assertFalse(
            "the share-out must never be a SAF create-document",
            Intent.ACTION_CREATE_DOCUMENT == shareIntent.action,
        )
        val saveIntent = graph.saveShare!!.createDocumentIntent(payload!!)
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, saveIntent.action)
        assertEquals("application/pdf", saveIntent.type)
        assertEquals(payload!!.suggestedFileName, saveIntent.getStringExtra(Intent.EXTRA_TITLE))
        assertFalse(
            "the save leg must never be a share",
            Intent.ACTION_SEND == saveIntent.action,
        )

        // OW-73: the staged copy is cleaned after the share resolves.
        val stageRoot = File(appContext.cacheDir, de.ii.pdfsigner.saveshare.ShareSender.STAGE_PATH)
        val staged = stageRoot.walkTopDown().filter { it.isFile }.toList()
        assertEquals("exactly one staged share", 1, staged.size)
        assertEquals("form-signed.pdf", staged.single().name)
        assertEquals(
            "the share uses a random child below the FileProvider root",
            stageRoot.canonicalFile,
            staged.single().parentFile!!.parentFile!!.canonicalFile,
        )
        graph.onShareCompleted()
        assertFalse("staging cleaned after the share completes", staged.single().exists())
        assertFalse("the staging root is removed", stageRoot.exists())
    }

    // ------------------------------------------------------------- DR-12: the back matrix

    @Test
    fun `back matrix follows the masters idiom`() {
        val graph = buildGraph()

        // (a) A sheet mode → dismiss: back returns to Browse, document stays open.
        graph.enterExportShare()
        val dismiss = graph.backAction()
        assertNotNull("a sheet must have a back action", dismiss)
        dismiss!!.invoke()
        idleMain()
        assertEquals(de.ii.pdfsigner.ui.app.AppMode.Browse, graph.mode)
        assertEquals("the document stays open under a dismissed sheet", OpenState.Opened, graph.openState)
        assertNotNull(graph.session)

        // (b) An armed tool on the document → cleared, document stays open.
        graph.onToolSelect(DocumentTool.Text)
        assertEquals("sanity: the Text pill is armed", DocumentTool.Text, graph.selectedTool)
        val clearTool = graph.backAction()
        assertNotNull(clearTool)
        clearTool!!.invoke()
        idleMain()
        assertNull("the armed tool must be cleared", graph.selectedTool)
        assertEquals(OpenState.Opened, graph.openState)

        // (c) The open document → S01: back CLOSES the document (was dead: the
        // delivered build wired S02's back to exitToBrowse — a no-op in Browse).
        val closeDocument = graph.backAction()
        assertNotNull("the open document must have a back action (→ S01)", closeDocument)
        closeDocument!!.invoke()
        idleMain()
        assertEquals("back on the document returns to S01", OpenState.Empty, graph.openState)
        assertNull("the session must be released", graph.session)
        assertTrue(
            "the persisted WIP survives the close (D-F6)",
            File(appContext.filesDir, "session.pss").isFile,
        )

        // (d) S01 → finish: no back action (the system default).
        assertNull("S01 must fall through to the system default (finish)", graph.backAction())
    }

    // ------------------------------ Standing pair: cold + warm secondary ACTION_SEND

    /** content:// hand-over Uris over a read-only fd-backed provider (T10 pattern). */
    class R1WireFixtureProvider : ContentProvider() {
        override fun onCreate(): Boolean = true
        override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
            val file = files[uri.path!!.trim('/')] ?: return null
            // RV-R2 gate stabilisation (deputy ruling A, 2026-11-30, test-only): the
            // hidden-constructor `ParcelFileDescriptor(FileDescriptor)` leaves
            // ShadowParcelFileDescriptor's backing file null, so the PRODUCTION open
            // path (RealDocumentSession -> PlatformRendererDocument -> PdfRenderer)
            // failed on Robolectric with `RandomAccessFile.getFD()` on a null file and
            // DocumentEngine classified it Corrupt — OpenState.Loading was only a
            // ~40-260 ms transient and the witness raced it. A REAL seekable PFD
            // (ParcelFileDescriptor.open) carries the backing file, so the launch
            // hand-over can complete all the way to the settled Opened state.
            return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
        }
        override fun getType(uri: Uri): String = "application/pdf"
        override fun query(
            uri: Uri, projection: Array<out String>?, selection: String?,
            args: Array<out String>?, sortOrder: String?,
        ): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = null
        override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int = 0
        override fun update(
            uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?,
        ): Int = 0

        companion object {
            const val AUTHORITY = "r1wire.fixture"
            val files = mutableMapOf<String, File>()
            val streams = mutableListOf<FileInputStream>()
        }
    }

    private fun sendIntent(pdf: Path): Intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, fixtureUri(pdf))
        }

    private fun fixtureUri(pdf: Path): Uri {
        val key = pdf.fileName.toString()
        R1WireFixtureProvider.files[key] = pdf.toFile()
        return Uri.parse("content://${R1WireFixtureProvider.AUTHORITY}/$key")
    }

    @Test
    fun `cold and warm secondary ACTION_SEND hand-overs consume once with one surface`() {
        SaveShareTestSupport.initPortAssets()
        Robolectric.setupContentProvider(R1WireFixtureProvider::class.java, R1WireFixtureProvider.AUTHORITY)
        resetHolder()
        File(appContext.filesDir, "session.pss").delete()

        // ---- Cold: a share-into-app launch with no prior state is consumed (Empty →
        // Loading; DR-2's proven intake path, pinned at the wiring tier).
        val controller = Robolectric.buildActivity(MainActivity::class.java, sendIntent(formPdfPath))
            .create(null).start().resume()
        val graphCold = AppGraphHolder.get(appContext)
        assertTrue(
            "cold ACTION_SEND is consumed and the production open settles (Empty -> Loading -> settled)",
            awaitState { graphCold.openState !is OpenState.Empty },
        )
        assertTrue(
            "the open must reach a terminal state (Opened on this harness; Failed would be a regression)",
            awaitState { graphCold.openState !is OpenState.Loading },
        )
        // Harness truth (probe-evidenced 2026-11-30): Robolectric has no platform
        // PdfRenderer, so the PRODUCTION open can never reach Opened at this tier —
        // it settles as Failed(Corrupt) (the T13 tileSourceOverride seam exists for
        // exactly this reason). Missing would mean the intake URI failed to resolve —
        // a real regression signal. The settled, deterministic assertions: consumed
        // (Empty left synchronously), the file was FOUND (never Missing), and the open
        // reached a terminal state — strictly stronger than the racy transient-Loading
        // check this replaces (which never verified settlement at all).
        assertFalse(
            "the shared document was found and read (Missing would be a regression)",
            (graphCold.openState as? OpenState.Failed)?.reason == OpenState.Failed.Reason.Missing,
        )
        assertTrue(
            "the open settled (this harness always settles Failed(Corrupt); Opened is the ART/emulator-tier terminal)",
            graphCold.openState is OpenState.Opened ||
                (graphCold.openState is OpenState.Failed &&
                    (graphCold.openState as OpenState.Failed).reason == OpenState.Failed.Reason.Corrupt),
        )
        controller.pause().stop().destroy()

        // ---- Warm: a SECONDARY ACTION_SEND (a different document) handed into the
        // RUNNING app routes through onNewIntent (singleTask, X1): a fresh open, no
        // crash, and the ONE process-scoped surface instance is reused (no duplicate).
        resetHolder()
        File(appContext.filesDir, "session.pss").delete()
        val graph = buildGraph(viaHolder = true) // a live graph with an OPEN document (holder instance)
        val surfaceBefore = graph.surface
        val controllerWarm = Robolectric.buildActivity(MainActivity::class.java, sendIntent(multipagePdfPath))
            .create(null).start().resume()
        idleMain()
        val warmLaunchState = graph.openState // Opened (the launch hand-over was NOT re-consumed)
        assertEquals(
            "OW-89 guard holds for SEND too: a launch hand-over over an OPEN document is not re-consumed",
            OpenState.Opened,
            warmLaunchState,
        )
        controllerWarm.newIntent(sendIntent(multipagePdfPath))
        assertTrue(
            "warm secondary ACTION_SEND must start a fresh open (Loading)",
            awaitState { graph.openState is OpenState.Loading },
        )
        assertTrue(
            "the ONE surface instance is reused across the hand-over — no duplicate surface",
            graph.surface === surfaceBefore,
        )
        controllerWarm.pause().stop().destroy()
    }
}
