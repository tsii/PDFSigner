package de.ii.pdfsigner

import android.content.Intent
import android.net.Uri
import android.os.Looper
import androidx.activity.result.contract.ActivityResultContracts
import de.ii.pdfsigner.core.FieldValue
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.FormFieldType
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.ExportNaming
import de.ii.pdfsigner.saveshare.SaveSharePayload
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.saveshare.ShareSender
import de.ii.pdfsigner.saveshare.TestSafProvider
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppGraphHolder
import de.ii.pdfsigner.ui.app.OpenState
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.chrome.ExportMode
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
 * R-EXPORT repair witnesses (lane OW-92/OW-93) — one per booked defect:
 *
 * - OW-92: the S07 **Save** entry's end-to-end save path — export (background, OW-46)
 *   → the SAF CreateDocument picker intent (`application/pdf`, the EDITED name as the
 *   requested display title) → [AppGraph.onSaveTargetPicked] writes through the
 *   engine's replace-truncation `"wt"` SAF write → the SAF destination holds exactly
 *   the export bytes (the T10 fake-provider pattern), the target persists for the
 *   session (OW-77) and NO share is armed (DR-8: the save path never stages share
 *   bytes).
 * - OW-93: the edited S07 file name reaches BOTH destinations — the SAF requested
 *   display name (CreateDocument EXTRA_TITLE) and the share-out's suggested name
 *   (staged FileProvider file) — in BOTH export modes (reduced/flattened and
 *   editable per T9); the S02 top-bar share keeps the engine's ExportNaming
 *   suggestion (no name editor on that entry).
 * - Decoupling matrix: the share path NEVER arms [AppGraph.pendingSave], the save
 *   path NEVER stages share bytes; ACTION_SEND and ACTION_CREATE_DOCUMENT stay
 *   distinct intents on their own entries.
 *
 * Review follow-up (exec-0e1b0dfb, PASS_WITH_CHANGES):
 * - P2: an unbounded S07 edit (300+ chars) is byte-capped by
 *   [ExportNaming.editedFileName] — staging and SAF naming never hit the 255-byte
 *   file-name limit (the pre-fix crash seat was `File.writeBytes`/ENAMETOOLONG);
 * - P2: a FAILED save is surfaced (exportWarnings, the export_failed dialog idiom)
 *   and leaves no half-armed [AppGraph.pendingSave].
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class RExportWitnessTest {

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

    private fun dummyPfd(): android.os.ParcelFileDescriptor =
        android.os.ParcelFileDescriptor::class.java
            .getConstructor(FileDescriptor::class.java)
            .newInstance(FileInputStream(File("/dev/null")).fd)

    /** The graph over the authoritative form.pdf — the R1-WIRE witness seam pattern. */
    private fun buildGraph(): AppGraph {
        SaveShareTestSupport.initPortAssets()
        TestSafProvider.reset()
        Robolectric.setupContentProvider(TestSafProvider::class.java, TestSafProvider.AUTHORITY)
        resetHolder()
        File(appContext.filesDir, "session.pss").delete()
        File(appContext.filesDir, "save_target.txt").delete()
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
                    Uri.parse("content://rexport.witness/" + staged.name)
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

    private fun awaitExport(latch: CountDownLatch, holder: Array<SaveSharePayload?>): Boolean {
        val deadline = System.currentTimeMillis() + 10_000
        while (holder[0] == null && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (latch.await(50, TimeUnit.MILLISECONDS)) break
        }
        shadowOf(Looper.getMainLooper()).idle()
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

    private fun stagedShareDir(): File = File(appContext.cacheDir, ShareSender.STAGE_PATH)

    private fun stagedShareFiles(): List<File> =
        if (stagedShareDir().isDirectory) {
            stagedShareDir().walkTopDown().filter { it.isFile }.toList()
        } else {
            emptyList()
        }

    private fun sha(bytes: ByteArray): String = SaveShareTestSupport.sha256(bytes)

    // -------------------------------------------------- OW-92: the Save entry end-to-end

    /**
     * OW-92: the Save path — export with the EDITED name → CreateDocument picker
     * intent (`application/pdf` + the edited name as the requested display title) →
     * onSaveTargetPicked writes the bytes to the SAF destination with
     * replace-truncation semantics (a LONGER pre-existing destination content is
     * fully replaced), the target persists (OW-77), and NO share staging happens
     * (DR-8: save never arms a share).
     */
    @Test
    fun `save entry writes the edited export via saf create-document and never arms a share`() {
        val graph = buildGraph()
        val textField = graph.fields.first { it.type == FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, FieldValue.Text("save witness"))
        graph.enterExportShare()
        val editedName = "My Deal v2" // user edit WITHOUT the .pdf extension
        graph.exportFileName = editedName
        idleMain()

        // The Save entry's export arms pendingSave (and ONLY the Save path does).
        val payload = exportFor(graph) { onReady -> graph.exportForSave(onReady) }
        assertEquals(graph.pendingSave, payload)

        // The picker intent the host launches: CreateDocument("application/pdf") —
        // the registered contract pins ACTION_CREATE_DOCUMENT + the MIME + the title.
        val createIntent = graph.saveShare!!.createDocumentIntent(payload)
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, createIntent.action)
        assertEquals("application/pdf", createIntent.type)
        assertEquals("My Deal v2.pdf", createIntent.getStringExtra(Intent.EXTRA_TITLE))
        val contract = ActivityResultContracts.CreateDocument(ExportNaming.PDF_MIME)
        val viaContract = contract.createIntent(appContext, payload.suggestedFileName)
        assertEquals(Intent.ACTION_CREATE_DOCUMENT, viaContract.action)
        assertEquals("application/pdf", viaContract.type)
        assertEquals("My Deal v2.pdf", viaContract.getStringExtra(Intent.EXTRA_TITLE))
        assertFalse("the save intent is never a share", Intent.ACTION_SEND == createIntent.action)

        // The edited name reached the payload (OW-93, save side).
        assertEquals("My Deal v2.pdf", payload.suggestedFileName)

        // Replace-truncation (T14 OW-75 semantics): pre-seed the destination with a
        // LONGER content — the save must leave exactly the export bytes behind.
        val target = TestSafProvider.uriFor("save-target")
        val preSeed = payload.bytes + ByteArray(4096)
        TestSafProvider.files["/save-target"] =
            File(TestSafProvider.storageDir, "save-preseed").apply { writeBytes(preSeed) }
        assertEquals(preSeed.size, readBack(target).size)

        // The SAF CreateDocument result writes through the wiring path.
        graph.onSaveTargetPicked(target)
        idleMain()

        val saved = readBack(target)
        assertEquals(sha(payload.bytes), sha(saved))
        assertTrue(
            "the saved content must be SHORTER than the pre-seeded destination (truncate)",
            saved.size < preSeed.size,
        )
        assertTrue(
            "save must request write+truncate (\"wt\")",
            TestSafProvider.openedModes.contains("/save-target" to "wt"),
        )
        assertNull("pendingSave consumed after the write", graph.pendingSave)
        assertTrue("the engine remembers the target (re-save capability)", graph.saveShare!!.hasSavedTarget)

        // OW-77 / SF-02: the target persists with the session as a document-bound record
        // (cold-restart re-save chain) — the exact open URI + the exact target URI.
        val savedRecord = org.json.JSONObject(File(appContext.filesDir, "save_target.txt").readText())
        assertEquals(1, savedRecord.getInt("version"))
        assertEquals("file://" + formPdfPath.toAbsolutePath(), savedRecord.getString("documentUri"))
        assertEquals(target.toString(), savedRecord.getString("targetUri"))

        // DR-8: the save path staged NO share bytes.
        assertFalse("save must never stage share files", stagedShareDir().list()?.isNotEmpty() == true)
    }

    // -------------------------------------------------- OW-92: the decoupling matrix

    /**
     * DR-8 matrix: the Share path never arms a save — exportForShare delivers the
     * share intent (ACTION_SEND + grant + content stream) and leaves pendingSave
     * untouched, with no CreateDocument anywhere on the share leg.
     */
    @Test
    fun `share entry never arms a save and stays action-send`() {
        val graph = buildGraph()
        val textField = graph.fields.first { it.type == FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, FieldValue.Text("share matrix"))
        graph.enterExportShare()
        graph.exportFileName = "Shared Name"
        idleMain()

        val payload = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
        assertNull("the share path never arms a save", graph.pendingSave)

        val shareIntent = graph.shareIntentFor(payload)
        assertNotNull("the share intent must resolve (T10 ShareSender)", shareIntent)
        assertEquals(Intent.ACTION_SEND, shareIntent!!.action)
        assertEquals("application/pdf", shareIntent.type)
        assertTrue(
            "the receiving app needs the read grant (T10)",
            shareIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0,
        )
        val stream = shareIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertTrue("EXTRA_STREAM must be a content grant, was $stream", stream?.scheme == "content")
        assertFalse("the share-out is never a SAF create-document", Intent.ACTION_CREATE_DOCUMENT == shareIntent.action)

        // OW-73: the staged copy is cleaned after the share resolves.
        val staged = stagedShareFiles().single()
        assertEquals("Shared Name.pdf", staged.name)
        graph.onShareCompleted()
        assertFalse("staging cleaned after the share completes", staged.exists())
        assertFalse("the staging root is removed", stagedShareDir().exists())
    }

    // -------------------------------------------------- OW-93: edited name, both modes × both destinations

    /**
     * OW-93: the edited S07 file name reaches BOTH destinations in BOTH export modes
     * — the SAF requested display name (CreateDocument EXTRA_TITLE) and the share-out's
     * suggested name (the staged FileProvider file the share sheet offers).
     */
    @Test
    fun `edited file name reaches saf title and share suggestion in both export modes`() {
        val graph = buildGraph()
        for (uiMode in ExportMode.values()) {
            stagedShareDir().deleteRecursively()
            graph.onExportModeChange(uiMode)
            graph.enterExportShare()
            val edited = "renamed-${uiMode.name.lowercase()}.pdf"
            graph.exportFileName = edited
            idleMain()

            // Share side: the payload's suggested name AND the staged share file.
            val sharePayload = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
            assertEquals("share suggested name ($uiMode)", edited, sharePayload.suggestedFileName)
            val shareIntent = graph.shareIntentFor(sharePayload)!!
            val stagedFiles = stagedShareFiles()
            assertEquals("exactly one staged share", 1, stagedFiles.size)
            val staged = stagedFiles.single()
            assertEquals(edited, staged.name)
            assertEquals(
                "the staged file must be in a random child below cache/share",
                stagedShareDir().canonicalFile,
                staged.parentFile!!.parentFile!!.canonicalFile,
            )
            assertFalse(
                "the edited-name leaf must not use the old flat staging path",
                staged.parentFile!!.canonicalFile == stagedShareDir().canonicalFile,
            )
            assertEquals(sha(sharePayload.bytes), sha(staged.readBytes()))
            assertEquals(
                "the share grant carries the edited name",
                "content://rexport.witness/$edited",
                shareIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM).toString(),
            )
            graph.onShareCompleted()

            // Save side: the CreateDocument requested display name.
            val savePayload = exportFor(graph) { onReady -> graph.exportForSave(onReady) }
            assertEquals("save requested name ($uiMode)", edited, savePayload.suggestedFileName)
            val createIntent = graph.saveShare!!.createDocumentIntent(savePayload)
            assertEquals(Intent.ACTION_CREATE_DOCUMENT, createIntent.action)
            assertEquals("application/pdf", createIntent.type)
            assertEquals("SAF requested display name ($uiMode)", edited, createIntent.getStringExtra(Intent.EXTRA_TITLE))

            // Clean the armed save for the next loop iteration.
            graph.onSaveTargetPicked(null)
        }
    }

    /**
     * OW-93 boundary: the S02 top-bar share entry (no name editor) keeps the engine's
     * ExportNaming suggestion — a NEVER-opened S07 sheet (empty exportFileName) cannot
     * degrade the suggested name to the DEFAULT_STEM fallback, and a sheet edit is
     * cleared when the sheet closes (exitToBrowse) so it never leaks into S02 shares.
     */
    @Test
    fun `s02 share keeps the engine suggestion without the s07 editor`() {
        val graph = buildGraph()
        // S02 flow: the export sheet was NEVER opened (exportFileName empty).
        val payload = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
        assertEquals(
            "the engine's ExportNaming suggestion stays the share name",
            "form-signed.pdf",
            payload.suggestedFileName,
        )

        // A stale S07 edit cannot leak: closing the sheet clears the name edit.
        graph.enterExportShare()
        graph.exportFileName = "Stale Edit.pdf"
        graph.exitToBrowse()
        idleMain()
        val second = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
        assertEquals("form-signed.pdf", second.suggestedFileName)
    }

    // ------------------------------------------ P2 (exec-0e1b0dfb): hostile edited names

    /**
     * P2: the hostile-filename matrix through [ExportNaming.editedFileName] — blank,
     * whitespace, path smuggles, traversal dots, 255+/300+ char stems, multi-byte
     * UTF-8 (an emoji edit is 4 bytes/char), missing and doubled extensions — never
     * throws and always yields a valid CAPPED `.pdf` name: no separators, no path,
     * ≤ 255 UTF-8 bytes (Android NAME_MAX — the bound the FileProvider staging write
     * and the SAF destination sit on).
     */
    @Test
    fun `edited file name survives hostile edits as a capped valid pdf name`() {
        val hostile = listOf(
            "",                                  // blank — caller contract, guard fallback
            "   \t  ",
            "a/b\\c:d*e?f\"g<h>i|.pdf",     // separators + illegal characters
            "../../etc/passwd.pdf",              // traversal smuggle
            "..",
            "no-extension",
            "double.pdf.PDF",                    // case-insensitive, never doubled
            "a".repeat(255),
            "a".repeat(300),                     // the crash seat pre-fix
            "\uD83D\uDE00".repeat(150),          // 600 UTF-8 bytes — byte cap, not char cap
        )
        for (edit in hostile) {
            val name = ExportNaming.editedFileName(edit)
            assertTrue("blank must fall back, input=${edit.length}: '$name'", name.isNotEmpty())
            assertTrue("must end in .pdf: '$name'", name.lowercase().endsWith(ExportNaming.PDF_EXTENSION))
            assertFalse("must carry no separators: '$name'", name.contains('/') || name.contains('\\'))
            val bytes = name.toByteArray(Charsets.UTF_8).size
            assertTrue("name must fit NAME_MAX 255 bytes, was $bytes: '$name'", bytes <= 255)
            assertTrue("cap must bite on 300-char stems", edit.length < 300 || bytes < edit.length)
        }
        // The byte-bound contract (documented at ExportNaming.MAX_STEM_BYTES):
        // 240-byte stem + ".pdf" = 244 bytes, headroom under 255.
        val capped = ExportNaming.editedFileName("a".repeat(300))
        assertEquals("a".repeat(ExportNaming.MAX_STEM_BYTES) + ExportNaming.PDF_EXTENSION, capped)
        assertEquals(244, capped.toByteArray(Charsets.UTF_8).size)
        // Multi-byte truncation never splits a code point (no U+FFFD).
        val emojiCapped = ExportNaming.editedFileName("\uD83D\uDE00".repeat(150))
        assertFalse("no replacement chars from a split code point", emojiCapped.contains('\uFFFD'))
    }

    /**
     * P2: the share path no longer crashes for a 300-char edit — the capped name is
     * what travels: payload suggestion, staged FileProvider file AND the ACTION_SEND
     * intent all resolve (pre-fix `File.writeBytes` threw ENAMETOOLONG uncaught on the
     * main thread).
     */
    @Test
    fun `share staging survives a 300-char edit through the byte cap`() {
        val graph = buildGraph()
        val textField = graph.fields.first { it.type == FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, FieldValue.Text("long name witness"))
        graph.enterExportShare()
        graph.exportFileName = "L".repeat(300)
        idleMain()

        val payload = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
        val expected = "L".repeat(ExportNaming.MAX_STEM_BYTES) + ExportNaming.PDF_EXTENSION
        assertEquals("the capped name is the export name", expected, payload.suggestedFileName)

        // The crash seat itself: staging writes the file under the name on the
        // CALLING thread (launchShare runs on main) — must resolve, not throw.
        val shareIntent = graph.shareIntentFor(payload)!!
        assertEquals(Intent.ACTION_SEND, shareIntent.action)
        assertEquals("application/pdf", shareIntent.type)
        val staged = stagedShareFiles()
        assertEquals("exactly the one staged share file", 1, staged.size)
        assertEquals(expected, staged.single().name)
        assertEquals(
            "the long-name share must also use a random staging child",
            stagedShareDir().canonicalFile,
            staged.single().parentFile!!.parentFile!!.canonicalFile,
        )
        assertTrue(
            "staged name must fit NAME_MAX 255 bytes",
            staged.single().name.toByteArray(Charsets.UTF_8).size <= 255,
        )
        assertEquals(sha(payload.bytes), sha(staged.single().readBytes()))
        graph.onShareCompleted()
    }

    // ------------------------------------------ P2 (exec-0e1b0dfb): save failure surfaces

    /**
     * P2: a FAILED save is never silent — an unwritable SAF target (unknown provider
     * authority: `openOutputStream` cannot resolve) sets the user-visible warning
     * state ([AppGraph.exportWarnings], the export_failed dialog idiom) and leaves
     * the sheet state CLEAN: pendingSave consumed, no persisted target (OW-77 only
     * writes on success), the warning dismissable per the standing idiom.
     */
    @Test
    fun `save failure surfaces a warning and leaves no half-armed pending save`() {
        val graph = buildGraph()
        graph.enterExportShare()
        graph.exportFileName = "Failure Witness"
        idleMain()

        val payload = exportFor(graph) { onReady -> graph.exportForSave(onReady) }
        assertEquals(payload, graph.pendingSave)

        // The unwritable SAF target: no provider backs this authority.
        val hostileTarget = Uri.parse("content://unwritable.documents.witness/nowhere")
        graph.onSaveTargetPicked(hostileTarget)
        idleMain()

        assertNull("no half-armed pendingSave after the refusal", graph.pendingSave)
        assertTrue(
            "the refusal must be surfaced (was: ${graph.exportWarnings})",
            graph.exportWarnings.any { it.startsWith("save_failed:") },
        )
        // OW-77 discipline: a FAILED write never persists a target.
        assertFalse("failed save must not persist a target", graph.saveShare!!.hasSavedTarget)
        assertFalse("failed save must not write save_target.txt", File(appContext.filesDir, "save_target.txt").isFile)

        // The warning is dismissable through the standing S07 idiom (clean sheet state).
        graph.dismissExportWarnings()
        assertTrue("warning dismissed", graph.exportWarnings.isEmpty())
    }
}
