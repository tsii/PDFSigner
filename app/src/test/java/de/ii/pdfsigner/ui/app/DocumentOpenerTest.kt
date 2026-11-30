package de.ii.pdfsigner.ui.app

import android.content.Context
import android.net.Uri
import android.os.Looper
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.util.concurrent.CountDownLatch

/**
 * OW-46 witness (T13 Phase A): the heavy open runs OFF the main thread on ONE
 * background dispatcher; results land on the main thread; a superseded open is
 * discarded; the outcome classes route to the open state machine correctly.
 */
@RunWith(RobolectricTestRunner::class)
class DocumentOpenerTest {

    private val context: Context = RuntimeEnvironment.getApplication()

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
            prepare = { },
        )
        opener.open(Uri.parse("content://test/doc.pdf"))
        assertTrue(awaitOnMain { deliverThread != null })
        assertNotEquals(Looper.getMainLooper().thread, openThread)
        assertEquals(Looper.getMainLooper().thread, deliverThread)
    }

    @Test
    fun `failure outcome classes route to the failed reasons`() {
        val reasons = ArrayList<OpenState.Failed.Reason>()
        val opener = DocumentOpener<Unit>(
            context = context,
            onOpened = { _, _, _ -> },
            onFailed = { reasons.add(it) },
            open = { _, _ -> DocumentEngine.Outcome.Corrupt },
            prepare = { },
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
            prepare = { },
        )
        opener.open(Uri.parse("content://test/old.pdf"))
        opener.open(Uri.parse("content://test/new.pdf"))
        staleGate.countDown()
        assertTrue(awaitOnMain { delivered.isNotEmpty() })
        assertEquals(listOf(OpenState.Failed.Reason.Missing), delivered)
    }
}
