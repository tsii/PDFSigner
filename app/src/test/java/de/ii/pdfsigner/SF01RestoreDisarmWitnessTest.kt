package de.ii.pdfsigner

import android.net.Uri
import android.os.Looper
import de.ii.pdfsigner.core.DocState
import de.ii.pdfsigner.core.SESSION_SCHEMA_VERSION
import de.ii.pdfsigner.core.SessionState
import de.ii.pdfsigner.core.Uri as CoreUri
import de.ii.pdfsigner.session.SessionStoreImpl
import de.ii.pdfsigner.ui.app.AppGraph
import de.ii.pdfsigner.ui.app.AppSessionStorage
import de.ii.pdfsigner.ui.app.OpenState
import de.ii.pdfsigner.ui.document.DocumentSurface
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

/**
 * SF-01 / F-01 crash-loop disarm witness: once the automatic restore has started, the
 * persisted one-shot session must already be gone. A failed reopen may not leave the
 * same hostile URI armed for the next process.
 */
@RunWith(RobolectricTestRunner::class)
class SF01RestoreDisarmWitnessTest {

    private val context get() = RuntimeEnvironment.getApplication()
    private val sessionFile get() = File(context.filesDir, "session.pss")
    private val missingUri =
        CoreUri("file:///no/such/sf01-restore-${System.nanoTime()}.pdf")

    @Before
    fun cleanSlate() {
        sessionFile.delete()
        File(context.filesDir, "save_target.txt").delete()
    }

    private fun persistPendingRestore() {
        SessionStoreImpl(AppSessionStorage(sessionFile)).save(
            SessionState(
                schemaVersion = SESSION_SCHEMA_VERSION,
                documentUri = missingUri,
                doc = DocState(
                    pageCount = 1,
                    currentPage = 0,
                    fieldValues = emptyMap(),
                    inkStrokes = emptyList(),
                    freeTexts = emptyList(),
                    signaturePlacements = emptyList(),
                ),
            ),
        )
        assertTrue(sessionFile.isFile)
    }

    private fun awaitFailure(graph: AppGraph): Boolean {
        val deadline = System.currentTimeMillis() + 5_000
        while (graph.openState !is OpenState.Failed && System.currentTimeMillis() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        shadowOf(Looper.getMainLooper()).idle()
        return graph.openState is OpenState.Failed
    }

    @Test
    fun `failed automatic restore consumes the one-shot and a fresh graph cannot retry it`() {
        persistPendingRestore()
        val graph = AppGraph(context, DocumentSurface(context))
        assertTrue("the persisted WIP must arm a restore", graph.restoreOnLaunch())
        assertTrue("the injected missing document must fail", awaitFailure(graph))

        assertFalse("a failed restore must leave no automatic retry armed", sessionFile.exists())
        assertNull("failure clears the in-memory candidate too", graph.restoreInFlightForTesting)
        val freshProcess = AppGraph(context, DocumentSurface(context))
        assertFalse("a fresh process must not reopen the failed URI", freshProcess.restoreOnLaunch())
    }

    @Test
    fun `simulated process death after disarm sees empty storage`() {
        persistPendingRestore()
        val openStarted = CountDownLatch(1)
        val finishOpen = CountDownLatch(1)
        val graph = AppGraph(
            context,
            DocumentSurface(context),
            openOutcome = { _, _ ->
                openStarted.countDown()
                finishOpen.await()
                DocumentEngine.Outcome.Corrupt
            },
        )

        assertTrue(graph.restoreOnLaunch())
        assertTrue("the automatic open must start", openStarted.await(5, TimeUnit.SECONDS))

        // The process can die while the heavy open is in flight: storage is already
        // disarmed, and the in-memory candidate cannot recreate a persistent retry.
        assertFalse("the one-shot must be cleared before parser work", sessionFile.exists())
        assertEquals(
            missingUri.value,
            graph.restoreInFlightForTesting?.documentUri?.value,
        )

        finishOpen.countDown()
        assertTrue(awaitFailure(graph))
        assertNull(graph.restoreInFlightForTesting)
        val freshProcess = AppGraph(context, DocumentSurface(context))
        assertFalse(freshProcess.restoreOnLaunch())
    }

    @Test
    fun `an explicit document open supersedes the restore candidate`() {
        persistPendingRestore()
        val restoreStarted = CountDownLatch(1)
        val finishRestore = CountDownLatch(1)
        val graph = AppGraph(
            context,
            DocumentSurface(context),
            openOutcome = { _, uri ->
                if (uri.toString() == missingUri.value) {
                    restoreStarted.countDown()
                    finishRestore.await()
                    DocumentEngine.Outcome.Corrupt
                } else {
                    DocumentEngine.Outcome.Missing
                }
            },
        )
        assertTrue(graph.restoreOnLaunch())
        assertTrue(restoreStarted.await(5, TimeUnit.SECONDS))

        graph.openDocument(Uri.parse("content://explicit/other.pdf"))

        assertNull(
            "the explicit open must discard the automatic candidate immediately",
            graph.restoreInFlightForTesting,
        )
        finishRestore.countDown()
        assertTrue(awaitFailure(graph))
        assertFalse(sessionFile.exists())
    }
}