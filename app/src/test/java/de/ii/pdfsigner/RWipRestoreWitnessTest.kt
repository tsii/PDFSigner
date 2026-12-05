package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.OpenState
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.DocumentEngine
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * T14R F1 repair witnesses (lane R-WIP-RESTORE, deputy ruling exec-d6b7dab2):
 * BACK-in-Browse releases the document (DR-12) and the persisted WIP survives
 * (D-F6), but `pendingRestore` was consumed by the previous open — a WARM re-open
 * of the SAME uri therefore opened fresh and the next persist rewrote session.pss
 * WITHOUT the WIP (on-device F1: free text lost). The repair re-arms
 * `pendingRestore` in releaseDocument from the persisted store: cold-launch parity
 * for warm same-URI opens.
 *
 * - W1 (the F1 case): WIP (free text + ink) -> BACK (release path) -> warm re-open
 *   of the SAME uri -> BOTH restored; the store still carries the WIP afterwards.
 * - W2 (isolation): WIP for uri A -> release -> warm open of a DIFFERENT uri B ->
 *   nothing of A applied; the store re-keys to B.
 * - W3 (cold parity unchanged): release -> fresh AppGraph construction (the init
 *   re-arm path) -> re-open same uri -> WIP restored.
 * - W4 (forgetWip wins): free text -> forgetWip (export-forget) -> release -> warm
 *   re-open SAME uri -> NOTHING restored (the re-arm loads the cleared store).
 *
 * Tier note (documented): the production `openDocument` cannot reach Opened at the
 * Robolectric tier (no platform PdfRenderer, R1Wire evidence); `injectSessionForTesting`
 * drives the SAME `onOpened` (T13 seam) — exactly where the F1 consume/apply logic
 * lives, so the defect and the repair are pinned at their real site.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class RWipRestoreWitnessTest {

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
    private val sessionFile get() = File(appContext.filesDir, "session.pss")

    @Before
    fun cleanSlate() {
        SaveShareTestSupport.initPortAssets()
        sessionFile.delete()
        File(appContext.filesDir, "save_target.txt").delete()
    }

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    private fun awaitOpened(graph: AppGraph): Boolean {
        val deadline = System.currentTimeMillis() + 5_000
        while (graph.openState !is OpenState.Opened && System.currentTimeMillis() < deadline) {
            idleMain()
            Thread.sleep(10)
        }
        idleMain()
        return graph.openState is OpenState.Opened
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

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

    private fun openerFor(pdf: Path) = UriStreamOpener { coreUri ->
        ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
    }

    /** A REAL engine document session (fake tiles only — the T13 seam's shape). */
    private fun freshSession(pdf: Path): RealDocumentSession {
        val document = PdfBoxDocumentSource(openerFor(pdf)).openDocument(CoreUri(uriFor(pdf).toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    private fun freshPrepared(pdf: Path): OpenedDocument {
        val document = PdfBoxDocumentSource(openerFor(pdf)).openDocument(CoreUri(uriFor(pdf).toString()))
        val formsEngine = PdfBoxFormEngine()
        return OpenedDocument(
            fields = formsEngine.enumerateFields(document),
            initialValues = formsEngine.readFieldValues(document),
            freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
        )
    }

    /** Opens the REAL document at the graph level (injectSessionForTesting = onOpened). */
    private fun openDoc(pdf: Path): Pair<AppGraph, Uri> {
        val uri = uriFor(pdf)
        val graph = AppGraph(appContext, DocumentSurface(appContext))
        graph.injectSessionForTesting(freshSession(pdf), uri, freshPrepared(pdf))
        idleMain()
        return graph to uri
    }

    /** Stages the F1 WIP shape: one committed free text + one ink stroke. */
    private fun stageWip(graph: AppGraph, text: String): InkStroke {
        graph.placeFreeText(0, PdfPoint(50f, 700f))
        graph.editSelectedFreeText(text)
        graph.commitFreeText() // back to Browse (the S06 Done idiom)
        val ink = InkStroke(
            page = 0,
            points = listOf(StrokePoint(50f, 700f, 3f), StrokePoint(120f, 650f, 4f)),
            colorArgb = 0xFF000000.toInt(),
            baseWidth = 3f,
        )
        graph.inkStrokes.add(ink)
        graph.rebuildDocStateForTesting()
        assertTrue("session.pss written after the staged WIP", sessionFile.isFile)
        return ink
    }

    /** BACK-in-Browse on an open document = the release path (DR-12). */
    private fun backToS01(graph: AppGraph) {
        val back = graph.backAction()
        assertNotNull("an open document must have a back action (→ S01)", back)
        back!!.invoke()
        idleMain()
        assertEquals("back on the document returns to S01", OpenState.Empty, graph.openState)
        assertNull("the session must be released", graph.session)
    }

    private fun decodedWip(): de.ii.pdfsigner.core.SessionState {
        val result = AppGraph(appContext, DocumentSurface(appContext)).sessionStore.loadResult()
        assertTrue("persisted WIP must load, was $result", result is de.ii.pdfsigner.session.LoadResult.Loaded)
        return (result as de.ii.pdfsigner.session.LoadResult.Loaded).state
    }

    // ----------------------------------------------------------- W1: the F1 case

    @Test
    fun `W1 warm same-URI re-open restores the WIP (F1)`() {
        val (graph, uri) = openDoc(formPdfPath)
        val ink = stageWip(graph, "F1 warm re-open witness")
        val storeShaBeforeBack = sha256(sessionFile.readBytes())

        // BACK-in-Browse → releaseDocument (the F1 trigger; D-F6 keeps the store).
        backToS01(graph)
        assertTrue("the persisted WIP survives the release (D-F6)", sessionFile.isFile)
        assertEquals(
            "release must not touch the persisted WIP",
            storeShaBeforeBack,
            sha256(sessionFile.readBytes()),
        )

        // WARM re-open of the SAME uri — the re-armed pendingRestore must be consumed
        // by onOpened (pre-repair this opened FRESH and the WIP was lost).
        graph.injectSessionForTesting(freshSession(formPdfPath), uri, freshPrepared(formPdfPath))
        idleMain()

        assertEquals("free text restored on the warm same-URI re-open", 1, graph.freeTexts.size)
        assertEquals(
            "the restored free text carries its committed content",
            "F1 warm re-open witness",
            graph.freeTexts.first().item.text,
        )
        assertEquals("ink stroke restored on the warm same-URI re-open", 1, graph.inkStrokes.size)
        assertEquals(ink, graph.inkStrokes.first())

        // And the persist AFTER the re-open still carries the WIP (the F1 rewrite kept it).
        val persisted = decodedWip()
        assertEquals(uri.toString(), persisted.documentUri.value)
        assertEquals(1, persisted.doc.freeTexts.size)
        assertEquals("F1 warm re-open witness", persisted.doc.freeTexts.first().text)
        assertEquals(listOf(ink), persisted.doc.inkStrokes)
    }

    // ------------------------------------------------- W2: different-uri isolation

    @Test
    fun `W2 warm re-open of a DIFFERENT uri applies nothing (isolation)`() {
        val (graph, _) = openDoc(formPdfPath) // uri A
        stageWip(graph, "uri A WIP")

        backToS01(graph)

        // WARM re-open of a DIFFERENT document (uri B) — onOpened's uri match must
        // leave A's staged WIP unconsumed.
        val uriB = uriFor(multipagePdfPath)
        graph.injectSessionForTesting(freshSession(multipagePdfPath), uriB, freshPrepared(multipagePdfPath))
        idleMain()

        assertTrue("nothing of A's free texts may appear on B", graph.freeTexts.isEmpty())
        assertTrue("nothing of A's ink may appear on B", graph.inkStrokes.isEmpty())

        // The store is re-keyed to B with an EMPTY WIP — A's document identity did
        // not leak into B's session.
        val persisted = decodedWip()
        assertEquals(uriB.toString(), persisted.documentUri.value)
        assertTrue(persisted.doc.freeTexts.isEmpty())
        assertTrue(persisted.doc.inkStrokes.isEmpty())
    }

    // ------------------------------------------------ W3: cold parity path unchanged

    @Test
    fun `W3 cold-launch parity path unchanged`() {
        val (graph, uri) = openDoc(formPdfPath)
        val ink = stageWip(graph, "cold parity witness")
        backToS01(graph)

        // Simulated cold start: a FRESH graph over the same private storage — the
        // init re-arm (sessionStore.loadResult) must stage the WIP exactly as before
        // the repair.
        val cold = AppGraph(appContext, DocumentSurface(appContext))
        assertEquals(uri.toString(), decodedWip().documentUri.value)
        cold.injectSessionForTesting(freshSession(formPdfPath), uri, freshPrepared(formPdfPath))
        idleMain()

        assertEquals("free text restored via the cold path", 1, cold.freeTexts.size)
        assertEquals("cold parity witness", cold.freeTexts.first().item.text)
        assertEquals(listOf(ink), cold.inkStrokes)
    }

    // ----------------------------------------------- W4: forgetWip wins over re-arm

    @Test
    fun `W4 forgetWip wins over the re-arm (export-forget)`() {
        val (graph, uri) = openDoc(formPdfPath)
        stageWip(graph, "export-forget witness")

        // The export-forget flow: explicit forget WHILE open, then BACK (release —
        // its re-arm loads the CLEARED store and stages nothing).
        graph.forgetWip()
        assertFalse("forgetWip clears the persisted store", sessionFile.isFile)
        backToS01(graph)

        graph.injectSessionForTesting(freshSession(formPdfPath), uri, freshPrepared(formPdfPath))
        idleMain()

        assertTrue("forgetWip must win: no free text restored", graph.freeTexts.isEmpty())
        assertTrue("forgetWip must win: no ink restored", graph.inkStrokes.isEmpty())

        // The store after the re-open carries only the FRESH (empty) WIP for the uri.
        val persisted = decodedWip()
        assertEquals(uri.toString(), persisted.documentUri.value)
        assertTrue(persisted.doc.freeTexts.isEmpty())
        assertTrue(persisted.doc.inkStrokes.isEmpty())
    }

    // ------------------------------------- W5: automatic restoreOnLaunch path

    @Test
    fun `W5 restoreOnLaunch applies the one-shot WIP after disarming storage`() {
        val (graph, uri) = openDoc(formPdfPath)
        val ink = stageWip(graph, "automatic restore witness")
        val textField = graph.fields.first { it.type == de.ii.pdfsigner.forms.FormFieldType.TEXT }
        graph.applyFieldFill(textField.qualifiedName, de.ii.pdfsigner.core.FieldValue.Text("auto field"))

        // Cold process: restoreOnLaunch consumes/clears the persisted one-shot, then
        // the injected production-shaped open completes; onOpened applies restoreInFlight.
        val cold = AppGraph(
            appContext,
            DocumentSurface(appContext),
            openOutcome = { _, _ ->
                DocumentEngine.Outcome.Opened(freshSession(formPdfPath))
            },
        )
        assertTrue("the persisted WIP arms the automatic restore", cold.restoreOnLaunch())
        assertTrue("the automatic open must complete", awaitOpened(cold))

        assertEquals(uri.toString(), decodedWip().documentUri.value)
        assertEquals("auto field", (cold.docState!!.fieldValues[textField.qualifiedName]
            as de.ii.pdfsigner.core.FieldValue.Text).text)
        assertEquals(1, cold.freeTexts.size)
        assertEquals("automatic restore witness", cold.freeTexts.first().item.text)
        assertEquals(listOf(ink), cold.inkStrokes)
        // Successful restore immediately persists a fresh live WIP (normal commits do
        // the same); a future launch may restore this successful state, not the failed one.
        assertTrue(sessionFile.isFile)
    }
}
