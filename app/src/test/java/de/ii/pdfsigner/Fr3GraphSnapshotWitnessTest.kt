package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import de.ii.pdfsigner.core.InkStroke
import de.ii.pdfsigner.core.PdfPoint
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.SignaturePlacement
import de.ii.pdfsigner.core.StrokePoint
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.freetext.FreeTextEngine
import de.ii.pdfsigner.forms.PdfBoxFormEngine
import de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource
import de.ii.pdfsigner.pdfbox.UriStreamOpener
import de.ii.pdfsigner.pdfbox.freeTextDefaults
import de.ii.pdfsigner.saveshare.SaveSharePayload
import de.ii.pdfsigner.saveshare.SaveShareTestSupport
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.OpenedDocument
import de.ii.pdfsigner.ui.chrome.ExportMode
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import de.ii.pdfsigner.ui.document.signature.SavedSignature
import de.ii.pdfsigner.ui.document.signature.asPlacementInk
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileDescriptor
import java.io.FileInputStream
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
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
 * FR-3 witnesses (chain exec-9cd04a49, lane FR-INK-SNAPSHOT) — the END-TO-END set
 * over the production wiring (the DEFAULT [AppGraph.saveShareFactory] binding: the
 * export provider reads the PLACEMENT's OWN ink snapshot, never the live store),
 * with REAL tap-driven insertion (the AppInteractionModesTest attach/layout seam):
 *
 * - W-A (headline): signature A placed twice → RECAPTURE (the store's one signature
 *   replaced by B) → BOTH A-placements' snapshots stay identical and the exported
 *   PDF is BYTE-IDENTICAL before/after the recapture, in BOTH export modes; a NEW
 *   placement inserted after the recapture uses B (the export changes);
 * - W-B (cold restore): session saved with A-placements → store recaptured to B →
 *   cold restart (fresh graph: the store loads B, the session re-arms from
 *   session.pss) → the restored placements carry their OWN A snapshots and the
 *   export still shows A;
 * - W-C (legacy migration): a restored placement WITHOUT a snapshot (the v1/v2
 *   session shape the PssCodec readers decode — geometry only, ink = null) is
 *   snapshotted ONCE from the signature stored at restore time, and the next save
 *   lazily writes the v3 payload carrying it;
 * - W-D (fail-closed): a legacy placement with NO stored signature available is
 *   PRESERVED, warned ([AppGraph.inklessPlacementCount] — the browse warning seam)
 *   and the export REFUSES it (export_failed, the standing S07 idiom — never a
 *   silent substitution, never a silent loss; the OW-38 precedent).
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [de.ii.pdfsigner.saveshare.PortAssetsShadow::class])
class Fr3GraphSnapshotWitnessTest {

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
    private val sessionFile get() = File(appContext.filesDir, "session.pss")
    private val signatureFile get() = File(appContext.filesDir, "signature.sig")

    @Before
    fun cleanSlate() {
        SaveShareTestSupport.initPortAssets()
        sessionFile.delete()
        signatureFile.delete()
        File(appContext.filesDir, "save_target.txt").delete()
    }

    private fun idleMain() = shadowOf(Looper.getMainLooper()).idle()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    // ---- fixtures ---------------------------------------------------------------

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

    private fun uri(): Uri = Uri.parse(formPdfPath.toUri().toString())

    private fun opener() = UriStreamOpener { coreUri ->
        ByteArrayInputStream(Files.readAllBytes(Path.of(coreUri.value.removePrefix("file://"))))
    }

    private fun freshSession(): RealDocumentSession {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri().toString()))
        val mediaBoxes = (0 until document.pageCount).map { document.mediaBox(it) }
        return RealDocumentSession(
            document = document,
            mediaBoxes = mediaBoxes,
            pfd = dummyPfd(),
            tileSourceOverride = NoTiles(document.pageCount),
        )
    }

    private fun freshPrepared(): OpenedDocument {
        val document = PdfBoxDocumentSource(opener()).openDocument(CoreUri(uri().toString()))
        val formsEngine = PdfBoxFormEngine()
        return OpenedDocument(
            fields = formsEngine.enumerateFields(document),
            initialValues = formsEngine.readFieldValues(document),
            freeTextEngine = FreeTextEngine(freeTextDefaults(document.pdf)),
        )
    }

    /**
     * Opens the REAL document at the graph level with the PRODUCTION saveShareFactory
     * and an ATTACHED, laid-out surface (real tap dispatch — AppInteractionModesTest).
     */
    private fun openDoc(): AppGraph {
        val session = freshSession()
        val graph = AppGraph(
            appContext,
            DocumentSurface(appContext).also { surface ->
                surface.attach(NoTiles(session.pageCount), session.mediaBoxes)
                surface.measure(
                    View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                    View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
                )
                surface.layout(0, 0, 1080, 1920)
            },
        )
        graph.injectSessionForTesting(session, uri(), freshPrepared())
        idleMain()
        return graph
    }

    /** Dispatches a single tap at the screen position of a user-space point on page 0. */
    private fun tapAt(graph: AppGraph, user: PdfPoint) {
        val transform = graph.surface.surfaceTransform!!
        val (sx, sy) = transform.userToScreen(0, user)
        val t = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t, t, MotionEvent.ACTION_DOWN, sx, sy, 0))
        SystemClock.sleep(40)
        val t2 = SystemClock.uptimeMillis()
        graph.surface.dispatchTouchEvent(MotionEvent.obtain(t2, t2, MotionEvent.ACTION_UP, sx, sy, 0))
        idleMain()
    }

    /**
     * The tap-to-insert S04b flow: "Place on page" (the STORED signature) → tap insert
     * → Done. The placement is stamped with the stored signature's ink at insertAt.
     * FR-17: the production "Place on page" AUTO-places (no page tap —
     * Fr17AutoPlaceWitnessTest); this witness keeps the TAP-to-insert entry through
     * its test seam, so the tapped positions its gestures start from stay exact.
     */
    private fun placeStoredSignature(graph: AppGraph, at: PdfPoint) {
        graph.beginPlacementForTesting(graph.savedSignature!!)
        tapAt(graph, at)
        assertNotNull("the tap must insert a placement", graph.activePlacement)
        graph.finalizePlacement()
        idleMain()
    }

    private fun signature(color: Int, x: Float, y: Float): SavedSignature = SavedSignature.capture(
        listOf(
            InkStroke(
                page = 0,
                points = listOf(
                    StrokePoint(x, y, 3f),
                    StrokePoint(x + 40f, y + 6f, 4f),
                    StrokePoint(x + 80f, y - 2f, 3f),
                ),
                colorArgb = color,
                baseWidth = 3f,
            ),
        ),
    )

    private val sigA = signature(0xFF1D4ED8.toInt(), 0f, 0f)
    private val sigB = signature(0xFFAA0000.toInt(), 500f, 500f)

    // ---- export helper (the OW-46 background path, the R-EXPORT await pattern) ---

    private fun exportFor(
        graph: AppGraph,
        stop: (() -> Boolean)? = null,
        arm: (onReady: (SaveSharePayload) -> Unit) -> Unit,
    ): SaveSharePayload? {
        val ready = CountDownLatch(1)
        val payload = arrayOf<SaveSharePayload?>(null)
        arm { payload[0] = it; ready.countDown() }
        val deadline = System.currentTimeMillis() + 10_000
        while (payload[0] == null && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            if (stop?.invoke() == true) break
            if (ready.await(50, TimeUnit.MILLISECONDS)) break
        }
        idleMain()
        return payload[0]
    }

    // ---------------------------------------------------- W-A: the FR-3 headline

    /**
     * W-A: A placed twice (real taps) → the store recaptured to B → BOTH A-placements'
     * snapshots stay identical and the exported PDF is byte-identical, in BOTH export
     * modes; a placement inserted AFTER the recapture uses B (the export changes).
     */
    @Test
    fun `recapture leaves both placed A signatures byte-identical in both export modes`() {
        val graph = openDoc()
        graph.setSavedSignatureForTesting(sigA)
        placeStoredSignature(graph, PdfPoint(150f, 650f))
        placeStoredSignature(graph, PdfPoint(400f, 500f))
        assertEquals(2, graph.signaturePlacements.size)
        assertTrue("session.pss written (v3 placements)", sessionFile.isFile)

        for (uiMode in ExportMode.values()) {
            graph.onExportModeChange(uiMode)
            idleMain()

            val before = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
            assertNotNull("export must complete before the recapture ($uiMode)", before)
            val shaBefore = sha256(before!!.bytes)

            // RECAPTURE: the store's ONE signature is replaced (production store).
            graph.signatureStore.save(sigB)
            graph.setSavedSignatureForTesting(sigB)
            idleMain()

            // The placement snapshots are untouched (model level):
            assertEquals("first A-placement keeps its snapshot", sigA.asPlacementInk(), graph.signaturePlacements[0].ink)
            assertEquals("second A-placement keeps its snapshot", sigA.asPlacementInk(), graph.signaturePlacements[1].ink)

            // …and the exported bytes are IDENTICAL (byte level, $uiMode):
            val after = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
            assertNotNull("export must complete after the recapture ($uiMode)", after)
            assertEquals(
                "the recapture must not alter the exported PDF ($uiMode)",
                shaBefore,
                sha256(after!!.bytes),
            )

            // A NEW placement after the recapture uses B — the export changes:
            placeStoredSignature(graph, PdfPoint(300f, 300f))
            assertEquals("the new placement snapshots the recaptured B", sigB.asPlacementInk(), graph.signaturePlacements[2].ink)
            val withB = exportFor(graph) { onReady -> graph.exportForShare(onReady) }
            assertNotNull(withB)
            assertTrue(
                "the new B placement must change the export ($uiMode)",
                sha256(withB!!.bytes) != shaBefore,
            )
            // restore the two-A-only state for the next mode iteration:
            val p3 = graph.signaturePlacements[2]
            graph.signaturePlacements.remove(p3)
            graph.rebuildDocStateForTesting()
        }
    }

    // ---------------------------------------------------- W-B: cold restore

    /**
     * W-B: the session is saved with the A-placements, then the store is RECAPTURED
     * to B; a cold restart (fresh graph: the store loads B, the session re-arms from
     * session.pss) restores the placements WITH THEIR OWN A snapshots and the export
     * still shows A. FR-3's acceptance across process death.
     */
    @Test
    fun `cold restore replays the A snapshots despite a recaptured store`() {
        val graph1 = openDoc()
        graph1.setSavedSignatureForTesting(sigA)
        placeStoredSignature(graph1, PdfPoint(150f, 650f))
        placeStoredSignature(graph1, PdfPoint(400f, 500f))
        assertEquals(2, graph1.signaturePlacements.size)

        // Recapture BETWEEN save and restore: the persisted store now holds B.
        graph1.signatureStore.save(sigB)

        // Cold restart: a FRESH graph (init loads the store's B and re-arms the WIP).
        val graph2 = AppGraph(appContext, DocumentSurface(appContext))
        assertEquals("the store was recaptured to B", sigB, graph2.savedSignature)
        graph2.injectSessionForTesting(freshSession(), uri(), freshPrepared())
        idleMain()

        assertEquals("both placements restored", 2, graph2.signaturePlacements.size)
        assertEquals(
            "the first placement keeps its OWN A snapshot — not the recaptured B",
            sigA.asPlacementInk(),
            graph2.signaturePlacements[0].ink,
        )
        assertEquals(
            "the second placement keeps its OWN A snapshot",
            sigA.asPlacementInk(),
            graph2.signaturePlacements[1].ink,
        )
        assertEquals("no legacy ink-less placements", 0, graph2.inklessPlacementCount)

        // The restored export equals the pre-recapture export (byte level):
        val restoredExport = exportFor(graph2) { onReady -> graph2.exportForShare(onReady) }
        assertNotNull("the restored export must complete", restoredExport)
        val originalExport = exportFor(graph1) { onReady -> graph1.exportForShare(onReady) }
        assertNotNull(originalExport)
        assertEquals(
            "the restored document exports the SAME ink as before the recapture",
            sha256(originalExport!!.bytes),
            sha256(restoredExport!!.bytes),
        )
    }

    // ---------------------------------------------------- W-C: legacy migration

    /**
     * W-C: a restored placement WITHOUT a snapshot (the v1/v2 session shape the PssCodec
     * readers decode — geometry only, ink = null) is snapshotted ONCE from the
     * signature stored at restore time, and the next save lazily writes the v3
     * payload carrying it.
     */
    @Test
    fun `legacy geometry-only placements are snapshotted once from the stored signature`() {
        val graph = openDoc()
        // The store holds B at restore time (a recapture happened before the restart).
        graph.signatureStore.save(sigB)
        graph.setSavedSignatureForTesting(sigB)
        // The LEGACY session state (what the v1/v2 readers decode — ink = null):
        graph.stageRestoreForTesting(
            SessionState(
                schemaVersion = de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION,
                documentUri = CoreUri(uri().toString()),
                doc = de.ii.pdfsigner.core.DocState(
                    pageCount = graph.pageCount,
                    currentPage = 0,
                    fieldValues = emptyMap(),
                    inkStrokes = emptyList(),
                    freeTexts = emptyList(),
                    signaturePlacements = listOf(
                        SignaturePlacement(0, PdfPoint(120f, 660f), 1f, 0f),
                        SignaturePlacement(0, PdfPoint(420f, 520f), 1.5f, 0f),
                    ),
                ),
            ),
        )
        graph.injectSessionForTesting(freshSession(), uri(), freshPrepared())
        idleMain()

        assertEquals("both legacy placements restored (preserved)", 2, graph.signaturePlacements.size)
        assertEquals(
            "the first legacy placement is snapshotted ONCE from the stored B",
            sigB.asPlacementInk(),
            graph.signaturePlacements[0].ink,
        )
        assertEquals(
            "the second legacy placement is snapshotted ONCE from the stored B",
            sigB.asPlacementInk(),
            graph.signaturePlacements[1].ink,
        )
        assertEquals(0, graph.inklessPlacementCount)

        // Lazy upgrade: the next save (applyWip → rebuildDocState → saveSession)
        // wrote the v3 payload WITH the snapshots.
        val store = de.ii.pdfsigner.session.SessionStoreImpl(
            de.ii.pdfsigner.ui.app.AppSessionStorage(sessionFile),
        )
        val reloaded = (store.loadResult() as de.ii.pdfsigner.session.LoadResult.Loaded).state
        assertEquals(
            "the re-saved session carries the snapshot (v3)",
            sigB.asPlacementInk(),
            reloaded.doc.signaturePlacements[0].ink,
        )
        assertEquals(sigB.asPlacementInk(), reloaded.doc.signaturePlacements[1].ink)
    }

    // ---------------------------------------------------- W-D: fail-closed

    /**
     * W-D: a legacy placement with NO stored signature available at restore is
     * PRESERVED (never dropped), surfaced ([AppGraph.inklessPlacementCount] — the
     * browse warning seam) and the export REFUSES it: the production provider errors
     * loudly (export_failed warning, the standing S07 idiom), never silently
     * substituting the live signature nor silently losing the placement.
     */
    @Test
    fun `legacy placement without stored ink is preserved warned and export-refused`() {
        val graph = openDoc()
        assertNull("no stored signature in this scenario", graph.savedSignature)
        graph.stageRestoreForTesting(
            SessionState(
                schemaVersion = de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION,
                documentUri = CoreUri(uri().toString()),
                doc = de.ii.pdfsigner.core.DocState(
                    pageCount = graph.pageCount,
                    currentPage = 0,
                    fieldValues = emptyMap(),
                    inkStrokes = emptyList(),
                    freeTexts = emptyList(),
                    signaturePlacements = listOf(
                        SignaturePlacement(0, PdfPoint(120f, 660f), 1f, 0f),
                    ),
                ),
            ),
        )
        graph.injectSessionForTesting(freshSession(), uri(), freshPrepared())
        idleMain()

        // Preserved + warned:
        assertEquals("the placement is PRESERVED (never dropped)", 1, graph.signaturePlacements.size)
        assertNull("no snapshot exists — none invented", graph.signaturePlacements[0].ink)
        assertEquals("the warning seam counts it", 1, graph.inklessPlacementCount)

        // Export refuses (fail-closed) and surfaces the warning:
        val payload = exportFor(
            graph,
            stop = { graph.exportWarnings.isNotEmpty() },
        ) { onReady -> graph.exportForShare(onReady) }
        assertNull("an ink-less export must NOT deliver a payload", payload)
        assertTrue(
            "the refusal must be surfaced, was ${graph.exportWarnings}",
            graph.exportWarnings.any { it.startsWith("export_failed:") && it.contains("ink snapshot") },
        )
    }
}
