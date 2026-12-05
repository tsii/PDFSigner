package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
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
import de.ii.pdfsigner.saveshare.TestSafProvider
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.OpenedDocument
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
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * SF-02 (F-02) document-bound save-target witnesses at the AppGraph level.
 *
 * The F-02 defect: the old `save_target.txt` held one bare SAF target URI and restored
 * it for every document, so after saving A and then opening B a picker-less re-save
 * truncated A's file with B's export. The regression witness pins the A -> B
 * overwrite refusal (no output stream for A's target, sentinel bytes unchanged) and
 * the safe path (a NEW picker result for B). Cold/warm restore, legacy migration and
 * the matching-WIP process-death path are pinned as well.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class SaveTargetBindingWitnessTest {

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
            assertTrue("fixtures/out not found above ${File(".").absolutePath}", found != null)
            formPdfPath = File(found, "form.pdf").toPath()
            multipagePdfPath = File(found, "multipage.pdf").toPath()
        }
    }

    private val appContext get() = RuntimeEnvironment.getApplication()
    private val saveTargetFile get() = File(appContext.filesDir, "save_target.txt")
    private val sessionFile get() = File(appContext.filesDir, "session.pss")

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    private class NoTiles(override val pageCount: Int) : de.ii.pdfsigner.core.TileSource {
        override fun requestTile(
            request: de.ii.pdfsigner.core.TileRequest,
            onReady: (de.ii.pdfsigner.core.RenderedTile?) -> Unit,
        ) = onReady(null)
        override fun cancel(request: de.ii.pdfsigner.core.TileRequest) {}
    }

    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(FileDescriptor::class.java)
            .newInstance(FileInputStream(File("/dev/null")).fd)

    private fun uriFor(pdf: Path): Uri = Uri.parse("file://" + pdf.toAbsolutePath())

    private fun freshSession(pdf: Path): RealDocumentSession {
        val document = PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        ).openDocument(CoreUri(uriFor(pdf).toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    private fun freshPrepared(pdf: Path): OpenedDocument {
        val document = PdfBoxDocumentSource(
            UriStreamOpener { coreUri ->
                ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
            },
        ).openDocument(CoreUri(uriFor(pdf).toString()))
        val formsEngine = PdfBoxFormEngine()
        return OpenedDocument(
            fields = formsEngine.enumerateFields(document),
            initialValues = formsEngine.readFieldValues(document),
            freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
        )
    }

    @Before
    fun cleanSlate() {
        SaveShareTestSupport.initPortAssets()
        Robolectric.setupContentProvider(TestSafProvider::class.java, TestSafProvider.AUTHORITY)
        TestSafProvider.reset()
        sessionFile.delete()
        saveTargetFile.delete()
        File(appContext.filesDir, "save_target.txt.tmp").delete()
        File(appContext.filesDir, "signature.sig").delete()
    }

    /** A fresh graph over the same private storage — the process-death seam. */
    private fun buildGraph(pdf: Path): AppGraph {
        val uri = uriFor(pdf)
        val graph = AppGraph(appContext, DocumentSurface(appContext))
        graph.saveShareFactory = { engineUri, name ->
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
                sourceUri = CoreUri(engineUri.toString()),
                displayName = name,
                shareSender = ShareSender(appContext) { staged ->
                    Uri.parse("content://sf02.witness/" + staged.name)
                },
            )
        }
        graph.injectSessionForTesting(freshSession(pdf), uri, freshPrepared(pdf))
        idleMain()
        return graph
    }

    private fun awaitExport(latch: CountDownLatch, holder: Array<SaveSharePayload?>): Boolean {
        val deadline = System.currentTimeMillis() + 10_000
        while (holder[0] == null && System.currentTimeMillis() < deadline) {
            idleMain()
            if (latch.await(50, TimeUnit.MILLISECONDS)) break
        }
        idleMain()
        return holder[0] != null
    }

    private fun exportFor(
        graph: AppGraph,
        arm: (onReady: (SaveSharePayload) -> Unit) -> Unit,
    ): SaveSharePayload {
        val ready = CountDownLatch(1)
        val payload = arrayOf<SaveSharePayload?>(null)
        arm { payload[0] = it; ready.countDown() }
        assertTrue("export must complete", awaitExport(ready, payload))
        return payload[0]!!
    }

    private fun readBack(uri: Uri): ByteArray =
        appContext.contentResolver.openInputStream(uri)!!.use { it.readBytes() }

    private fun savedRecord(): JSONObject = JSONObject(saveTargetFile.readText())

    // ---------------------------------------------------------------- A -> B overwrite regression

    @Test
    fun `A target is never written when B is open and B saves only through its own picker`() {
        val uriA = uriFor(formPdfPath)
        val graphA = buildGraph(formPdfPath)
        val payloadA = exportFor(graphA) { graphA.exportForSave(it) }
        val targetA = TestSafProvider.uriFor("a-target")

        graphA.onSaveTargetPicked(targetA)
        idleMain()
        assertEquals(SaveShareTestSupport.sha256(payloadA.bytes), SaveShareTestSupport.sha256(readBack(targetA)))
        assertEquals(uriA.toString(), savedRecord().getString("documentUri"))
        assertEquals(targetA.toString(), savedRecord().getString("targetUri"))

        // The destination A wrote is now occupied by sentinel bytes (an external
        // writer / a different document's file): B must never touch it.
        val sentinelA = ByteArray(513) { (it * 7 % 251).toByte() }
        TestSafProvider.files["/a-target"]!!.writeBytes(sentinelA)
        assertArrayEquals(sentinelA, readBack(targetA))

        // PROCESS DEATH + explicit open of a DIFFERENT document B.
        val graphB = buildGraph(multipagePdfPath)
        assertFalse("B must not inherit A's save target", graphB.saveShare!!.hasSavedTarget)
        assertEquals(
            "opening B must not clobber A's persisted pair",
            uriA.toString(),
            savedRecord().getString("documentUri"),
        )

        // A picker-less re-save refuses before any output stream is opened.
        TestSafProvider.openedModes.clear()
        val payloadB = exportFor(graphB) { graphB.exportForShare(it) }
        val refusal = runCatching { graphB.saveShare!!.reSave(payloadB) }
        assertTrue("re-save without a bound target must refuse", refusal.isFailure)
        assertTrue(refusal.exceptionOrNull() is IllegalStateException)
        assertFalse(
            "no write stream may be opened for A's target",
            TestSafProvider.openedModes.any { it.first == "/a-target" && it.second.startsWith("w") },
        )
        assertArrayEquals("A's target must be byte-for-byte unchanged", sentinelA, readBack(targetA))

        // B saves only after a NEW explicit SAF picker result.
        val payloadBForSave = exportFor(graphB) { graphB.exportForSave(it) }
        val targetB = TestSafProvider.uriFor("b-target")
        TestSafProvider.files["/b-target"] = File(TestSafProvider.storageDir, "b-preseed")
            .apply { writeBytes(ByteArray(2048) { 0x5A }) }
        graphB.onSaveTargetPicked(targetB)
        idleMain()

        assertEquals(
            SaveShareTestSupport.sha256(payloadBForSave.bytes),
            SaveShareTestSupport.sha256(readBack(targetB)),
        )
        assertArrayEquals("A's target is still untouched after B's save", sentinelA, readBack(targetA))
        assertEquals(uriFor(multipagePdfPath).toString(), savedRecord().getString("documentUri"))
        assertEquals(targetB.toString(), savedRecord().getString("targetUri"))
    }

    // ---------------------------------------------------------------- same-document restore

    @Test
    fun `cold restart restores the matching target and re-save truncates it with wt`() {
        val uriA = uriFor(formPdfPath)
        val graphA = buildGraph(formPdfPath)
        val payloadA = exportFor(graphA) { graphA.exportForSave(it) }
        val targetA = TestSafProvider.uriFor("same-a")
        graphA.onSaveTargetPicked(targetA)
        idleMain()
        assertEquals(uriA.toString(), savedRecord().getString("documentUri"))

        val sentinel = ByteArray(777) { 0x33 }
        TestSafProvider.files["/same-a"]!!.writeBytes(sentinel)

        // Cold restart: same document URI -> target restored, no picker needed.
        val reloaded = buildGraph(formPdfPath)
        assertTrue(reloaded.saveShare!!.hasSavedTarget)
        assertEquals(targetA.toString(), reloaded.saveShare!!.savedTargetString())

        val payload = exportFor(reloaded) { reloaded.exportForShare(it) }
        TestSafProvider.openedModes.clear()
        reloaded.saveShare!!.reSave(payload)
        idleMain()
        assertTrue(
            "same-document re-save must open the target with write+truncate",
            TestSafProvider.openedModes.contains("/same-a" to "wt"),
        )
        assertEquals(
            SaveShareTestSupport.sha256(payload.bytes),
            SaveShareTestSupport.sha256(readBack(targetA)),
        )
        assertFalse(readBack(targetA).contentEquals(sentinel))
        assertEquals("re-save must not change the persisted pair", uriA.toString(), savedRecord().getString("documentUri"))
    }

    @Test
    fun `warm A to B to A restores only A's own persisted pair`() {
        val uriA = uriFor(formPdfPath)
        val uriB = uriFor(multipagePdfPath)
        val graph = buildGraph(formPdfPath)
        val payloadA = exportFor(graph) { graph.exportForSave(it) }
        val targetA = TestSafProvider.uriFor("warm-a")
        graph.onSaveTargetPicked(targetA)
        idleMain()

        // Warm open B in the SAME graph: no target, and A's record survives.
        graph.injectSessionForTesting(freshSession(multipagePdfPath), uriB, freshPrepared(multipagePdfPath))
        idleMain()
        assertFalse(graph.saveShare!!.hasSavedTarget)
        assertEquals(uriA.toString(), savedRecord().getString("documentUri"))

        // Warm open A again: only A's own pair is restored.
        graph.injectSessionForTesting(freshSession(formPdfPath), uriA, freshPrepared(formPdfPath))
        idleMain()
        assertTrue(graph.saveShare!!.hasSavedTarget)
        assertEquals(targetA.toString(), graph.saveShare!!.savedTargetString())
        assertEquals(uriA.toString(), savedRecord().getString("documentUri"))
        assertEquals(targetA.toString(), savedRecord().getString("targetUri"))
    }

    // ---------------------------------------------------------------- migration / process death

    @Test
    fun `legacy bare target is ignored and replaced only by an explicit SAF save`() {
        val legacy = "content://legacy/old-target.pdf"
        saveTargetFile.writeText(legacy)

        val graph = buildGraph(formPdfPath)
        assertFalse("legacy bare target must not be restored", graph.saveShare!!.hasSavedTarget)
        assertEquals("open must not rewrite the legacy value", legacy, saveTargetFile.readText())

        val payload = exportFor(graph) { graph.exportForSave(it) }
        val target = TestSafProvider.uriFor("migrated")
        graph.onSaveTargetPicked(target)
        idleMain()

        val record = savedRecord()
        assertEquals(1, record.getInt("version"))
        assertEquals(uriFor(formPdfPath).toString(), record.getString("documentUri"))
        assertEquals(target.toString(), record.getString("targetUri"))
        assertFalse(saveTargetFile.readText().contains(legacy))
    }

    @Test
    fun `process-death reopen restores WIP and target together but explicit B gets neither`() {
        val uriA = uriFor(formPdfPath)
        val graphA = buildGraph(formPdfPath)
        val textField = graphA.fields.first { it.type == FormFieldType.TEXT }
        graphA.applyFieldFill(textField.qualifiedName, FieldValue.Text("sf02 process-death witness"))
        val payload = exportFor(graphA) { graphA.exportForSave(it) }
        val targetA = TestSafProvider.uriFor("process-a")
        graphA.onSaveTargetPicked(targetA)
        idleMain()

        // Fresh graph over the same private storage (process death): the matching
        // document re-applies both the WIP and the save target.
        val reopenedA = buildGraph(formPdfPath)
        assertEquals(
            "sf02 process-death witness",
            (reopenedA.docState!!.fieldValues[textField.qualifiedName] as FieldValue.Text).text,
        )
        assertTrue(reopenedA.saveShare!!.hasSavedTarget)
        assertEquals(targetA.toString(), reopenedA.saveShare!!.savedTargetString())
        assertEquals(uriA.toString(), savedRecord().getString("documentUri"))

        // An explicit different document can consume neither A's WIP nor A's target.
        val reopenedB = buildGraph(multipagePdfPath)
        assertFalse(reopenedB.saveShare!!.hasSavedTarget)
        assertEquals(
            "A's WIP must not be applied to B",
            null,
            reopenedB.docState?.fieldValues?.get(textField.qualifiedName),
        )
        assertEquals("A's pair must remain for a later A open", uriA.toString(), savedRecord().getString("documentUri"))
    }
}