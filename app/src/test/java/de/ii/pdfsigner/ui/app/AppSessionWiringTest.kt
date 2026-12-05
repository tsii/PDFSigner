package de.ii.pdfsigner.ui.app

import android.net.Uri
import android.os.Looper
import android.view.View
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveShareEngine
import de.ii.pdfsigner.saveshare.SaveSharePayload
import de.ii.pdfsigner.saveshare.ShareSender
import de.ii.pdfsigner.ui.document.DocumentSurface
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * T13 Phase C/D witness battery: session persistence wiring (D-F6) — WIP saved on
 * every change, cold-restart rehydration of every input — the OW-77 save-target
 * persistence (re-save survives a cold start), OW-73 (staging cleanup wired after
 * share completes) and the real export flow behind S07 (both modes), all over the
 * REAL engine document (fixtures/out/form.pdf) at the graph level.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class AppSessionWiringTest {

    private val appContext get() = RuntimeEnvironment.getApplication()
    private lateinit var formPdfPath: Path

    @Before
    fun setUp() {
        de.ii.pdfsigner.saveshare.SaveShareTestSupport.initPortAssets()
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = Path.of(dir.path, "fixtures", "out")
            if (Files.isDirectory(candidate)) {
                formPdfPath = candidate.resolve("form.pdf")
                break
            }
            dir = dir.parentFile
        }
        assertNotNull("fixtures/out/form.pdf not found", ::formPdfPath.isInitialized)
        // Clean slate per test: no persisted session, no staged shares, no signature.
        File(appContext.filesDir, "session.pss").delete()
        File(appContext.filesDir, "save_target.txt").delete()
        File(appContext.filesDir, "signature.sig").delete()
        File(appContext.cacheDir, "share").deleteRecursively()
    }

    private fun buildGraph(): Pair<AppGraph, Uri> {
        val uri = Uri.parse("file://" + formPdfPath.toAbsolutePath())
        val source = PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(CoreUri(uri.toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        val formsEngine = PdfBoxFormEngine()
        val graph = AppGraph(appContext, DocumentSurface(appContext))
        graph.injectSessionForTesting(
            de.ii.pdfsigner.ui.document.real.RealDocumentSession(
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
        shadowOf(Looper.getMainLooper()).idle()
        return graph to uri
    }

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

    private fun waitUntil(deadlineMs: Long = 5000, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + deadlineMs
        while (!condition() && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(20)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return condition()
    }

    // ---------------------------------------------------------------- D-F6 session save + cold restart

    @Test
    fun `every committed change saves the WIP session (D-F6)`() {
        val (graph, _) = buildGraph()
        val textField = graph.fields.first { it.type == de.ii.pdfsigner.forms.FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, FieldValue.Text("cold restart witness"))
        assertTrue("session file must exist after a change", File(appContext.filesDir, "session.pss").isFile)
    }

    @Test
    fun `cold process restart restores every input (D-F6)`() {
        val (graph, uri) = buildGraph()

        // 1. Fill a text field, add ink, add a free-text item.
        val textField = graph.fields.first { it.type == de.ii.pdfsigner.forms.FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, FieldValue.Text("survives cold start"))
        val ink = InkStroke(
            page = 0,
            points = listOf(StrokePoint(50f, 700f, 3f), StrokePoint(120f, 650f, 4f)),
            colorArgb = 0xFF000000.toInt(),
            baseWidth = 3f,
        )
        graph.inkStrokes.add(ink)
        graph.rebuildDocStateForTesting()

        // 2. KILL: a fresh graph over the same private storage (cold process restart).
        val reloaded = AppGraph(appContext, DocumentSurface(appContext))
        val restored = reloaded.sessionStore.loadResult()
        assertTrue("persisted WIP must load", restored is de.ii.pdfsigner.session.LoadResult.Loaded)
        reloaded.stageRestoreForTesting((restored as de.ii.pdfsigner.session.LoadResult.Loaded).state)

        // 3. REOPEN: the same document with the staged WIP.
        reloaded.injectSessionForTesting(
            buildFreshSession(),
            uri,
            buildFreshPrepared(),
        )
        shadowOf(Looper.getMainLooper()).idle()

        val doc = reloaded.docState
        assertNotNull(doc)
        assertEquals("survives cold start", (doc!!.fieldValues[textField.qualifiedName] as FieldValue.Text).text)
        assertEquals(1, doc.inkStrokes.size)
        assertEquals(ink, doc.inkStrokes.first())
        assertEquals(0, doc.freeTexts.size) // none placed in this witness
    }

    private fun buildFreshSession(): de.ii.pdfsigner.ui.document.real.RealDocumentSession {
        val source = PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        )
        val document = source.openDocument(CoreUri("file://" + formPdfPath.toAbsolutePath()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return de.ii.pdfsigner.ui.document.real.RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    private fun buildFreshPrepared(): OpenedDocument {
        val formsEngine = PdfBoxFormEngine()
        val document = de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        ).openDocument(CoreUri("file://" + formPdfPath.toAbsolutePath()))
        return OpenedDocument(
            fields = formsEngine.enumerateFields(document),
            initialValues = formsEngine.readFieldValues(document),
            freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
        )
    }

    // ---------------------------------------------------------------- OW-77 save target persistence

    @Test
    fun `the save target persists with the session and is restored on cold start (OW-77)`() {
        val (graph, uri) = buildGraph()
        val saveTargetFile = File(appContext.filesDir, "save_target.txt")
        assertFalse(saveTargetFile.isFile)

        // A save happened to a destination (the engine remembers the target).
        graph.saveShare!!.restoreSavedTarget("content://t13/dest/signed.pdf")
        graph.rebuildDocStateForTesting()

        // SF-02: the persisted value is a versioned DOCUMENT-BOUND record, not a bare
        // target URI: the old single-URI format must never be written again.
        val record = org.json.JSONObject(saveTargetFile.readText())
        assertEquals(1, record.getInt("version"))
        assertEquals(uri.toString(), record.getString("documentUri"))
        assertEquals("content://t13/dest/signed.pdf", record.getString("targetUri"))

        // Cold restart: the fresh graph reopens and the target is restored into the
        // engine — re-save needs no picker again.
        val reloaded = AppGraph(appContext, DocumentSurface(appContext))
        reloaded.injectSessionForTesting(buildFreshSession(), uri, buildFreshPrepared())
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue("restored engine must have the saved target", reloaded.saveShare!!.hasSavedTarget)
    }

    // ---------------------------------------------------------------- OW-73 staging cleanup

    @Test
    fun `staging cleanup is wired after the share completes or is cancelled (OW-73)`() {
        val (graph, _) = buildGraph()
        val stageDir = File(appContext.cacheDir, "share")
        val active = File(stageDir, "active-share").apply { mkdirs() }
        val stale = File(stageDir, "stale-after-process-death").apply { mkdirs() }
        File(active, "active.pdf").writeBytes(byteArrayOf(1, 2, 3))
        File(stale, "leftover.pdf").writeBytes(byteArrayOf(4, 5, 6))

        // The activity-result callback ignores its result code: chooser completion and
        // cancellation both reach this same cleanup entry point.
        graph.onShareCompleted()
        assertFalse("active staged shares must be cleaned", File(active, "active.pdf").exists())
        assertFalse("stale staged shares must be cleaned", File(stale, "leftover.pdf").exists())
        assertFalse("the staging root must be empty after cleanup", stageDir.exists())
    }

    @Test
    fun `fresh process graph clears stale nested shares before launch restore (SF-07)`() {
        val stageDir = File(appContext.cacheDir, "share")
        val stale = File(stageDir, "previous-process-share").apply { mkdirs() }
        val staleFile = File(stale, "private.pdf").apply { writeBytes(byteArrayOf(7, 8, 9)) }
        assertTrue("the process-death fixture must exist before restart", staleFile.isFile)

        // Process death is represented by a fresh process-scoped graph over the same
        // private cache. AppGraph construction is the app-start seam and runs before
        // MainActivity hands over an intent or invokes restoreOnLaunch().
        val freshProcessGraph = AppGraph(appContext, DocumentSurface(appContext))

        assertFalse("app start must remove stale nested shares", staleFile.exists())
        assertFalse("app start must remove the stale staging root", stageDir.exists())
        freshProcessGraph.shutdown()
    }

    // ---------------------------------------------------------------- S07 export flow (both modes)

    @Test
    fun `exportForShare runs the real export and delivers the payload for the share sheet`() {
        val (graph, _) = buildGraph()
        val textField = graph.fields.first { it.type == de.ii.pdfsigner.forms.FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, FieldValue.Text("export witness"))

        val ready = CountDownLatch(1)
        var delivered: SaveSharePayload? = null
        graph.exportForShare { payload ->
            delivered = payload
            ready.countDown()
        }
        assertTrue("export must complete", ready.await(10, TimeUnit.SECONDS) || waitUntil { delivered != null })
        shadowOf(Looper.getMainLooper()).idle()
        val payload = delivered
        assertNotNull(payload)
        assertTrue("exported bytes must be a PDF", payload!!.bytes.size > 1000)
        // DR-8 untangling: the share-out path owns NO save state — the delivered
        // payload goes straight to the system share sheet (ACTION_SEND), never
        // through a SAF CreateDocument detour (the R1WireWitnessTest pins the intent).
    }

    @Test
    fun `UnreadableVersion surfaces the notice and never wipes the WIP (refuse + inform)`() {
        // Write a session with a NEWER schema version envelope BEFORE the graph loads it
        // (the graph loads the WIP at construction).
        val sessionFile = File(appContext.filesDir, "session.pss")
        sessionFile.writeBytes(fakeNewerSessionBytes())
        val graph = AppGraph(appContext, DocumentSurface(appContext))
        val result = graph.sessionStore.loadResult()
        assertTrue(result is de.ii.pdfsigner.session.LoadResult.UnreadableVersion)
        assertNotNull("notice must be surfaced", graph.sessionNotice)
        // T13-R1 (review P2-2): the cold start shows S01 (Empty) WITH the notice —
        // the app-root SessionNoticeDialog renders it over the empty state at launch
        // (render witness: the on-device dump, see the report evidence paths).
        assertTrue("a cold start with an unreadable WIP stays on S01", graph.openState == OpenState.Empty)
        // Refuse + inform, never wipe:
        assertTrue("WIP must stay on storage", sessionFile.isFile)
    }

    private fun fakeNewerSessionBytes(): ByteArray {
        // SessionStoreImpl envelope: ["PSSE" magic][schemaVersion int][payload] —
        // a NEWER version is refused before any payload parse.
        val version = 9999
        val payload = byteArrayOf(0)
        val bytes = ByteArray(8 + payload.size)
        byteArrayOf(0x50, 0x53, 0x53, 0x45).copyInto(bytes, 0)
        bytes[4] = ((version ushr 24) and 0xFF).toByte()
        bytes[5] = ((version ushr 16) and 0xFF).toByte()
        bytes[6] = ((version ushr 8) and 0xFF).toByte()
        bytes[7] = (version and 0xFF).toByte()
        System.arraycopy(payload, 0, bytes, 8, payload.size)
        return bytes
    }
}
