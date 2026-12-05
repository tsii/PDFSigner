package de.ii.pdfsigner.ui.app

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import de.ii.pdfsigner.ui.document.real.RealDocumentSession
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * OW-46 (T13 Phase A): the heavy document open — `readBytes` of the SAF stream plus
 * the platform `PdfRenderer` construction — runs OFF the main thread on ONE
 * background dispatcher (single-thread executor; opens are serialized so two rapid
 * picks cannot interleave parser state). The per-document preparation (forms
 * enumeration, field values, engine wiring) also runs there ([prepare] — inside the
 * executor block, T13-R1 review P2-1); results land on the main thread through a
 * handler; a stale open (superseded by a newer pick) is discarded via a generation
 * token, so only the newest requested document can ever reach [onOpened]. The
 * surface attach (cheap view wiring) happens on the main thread in the callback —
 * all renderer/parse/preparation work is already done by then.
 */
class DocumentOpener<P>(
    private val context: Context,
    private val onOpened: (session: RealDocumentSession, uri: Uri, prepared: P) -> Unit,
    private val onFailed: (reason: OpenState.Failed.Reason) -> Unit,
    /** The heavy open itself — injectable test seam (default: the production engine). */
    private val open: (context: Context, uri: Uri) -> DocumentEngine.Outcome =
        DocumentEngine::openWithOutcome,
    /** Per-document preparation, run on the SAME background thread as the open. */
    private val prepare: (session: RealDocumentSession) -> P,
) {

    private val executor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "doc-open").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())
    private val generation = AtomicInteger(0)

    /**
 * Opens [uri] on the background dispatcher. Safe to call repeatedly; only the
 * newest call's outcome is delivered.
 *
 * T13-R1 (review P2-1): [prepare] runs HERE — inside the executor block, on the SAME
 * background dispatcher as [open] — never inside the main-handler delivery. The
 * generation token is re-checked AFTER prepare returns (a newer pick may have
 * superseded this open while preparation ran), so a stale prepared document can
 * never reach [onOpened]; a prepare failure surfaces as Corrupt (also token-checked).
 */
    fun open(uri: Uri) {
        val token = generation.incrementAndGet()
        executor.execute {
            val outcome = try {
                open(context, uri)
            } catch (e: OutOfMemoryError) {
                android.util.Log.w(TAG, "document open exhausted memory")
                postFailure(token, OpenState.Failed.Reason.Corrupt)
                return@execute
            } catch (e: StackOverflowError) {
                android.util.Log.w(TAG, "document open exhausted stack")
                postFailure(token, OpenState.Failed.Reason.Corrupt)
                return@execute
            }
            when (outcome) {
                is DocumentEngine.Outcome.Opened -> {
                    // P2-1 (T13-R1): forms enumeration + field reads + freeTextDefaults
                    // stage-2 font resolution run on THIS background thread, not on main.
                    val prepared = try {
                        prepare(outcome.session)
                    } catch (e: Exception) {
                        android.util.Log.w(TAG, "document preparation failed: ${e.message}")
                        postFailure(token, OpenState.Failed.Reason.Corrupt)
                        return@execute
                    } catch (e: OutOfMemoryError) {
                        android.util.Log.w(TAG, "document preparation exhausted memory")
                        postFailure(token, OpenState.Failed.Reason.Corrupt)
                        return@execute
                    } catch (e: StackOverflowError) {
                        android.util.Log.w(TAG, "document preparation exhausted stack")
                        postFailure(token, OpenState.Failed.Reason.Corrupt)
                        return@execute
                    }
                    // Re-check the token before the main-handler delivery.
                    if (token != generation.get()) return@execute
                    main.post {
                        if (token != generation.get()) return@post // superseded by a newer open
                        onOpened(outcome.session, uri, prepared)
                    }
                }
                DocumentEngine.Outcome.Missing ->
                    postFailure(token, OpenState.Failed.Reason.Missing)
                DocumentEngine.Outcome.Corrupt ->
                    postFailure(token, OpenState.Failed.Reason.Corrupt)
            }
        }
    }

    /** Token-checked failure delivery: a superseded open can never surface stale state. */
    private fun postFailure(token: Int, reason: OpenState.Failed.Reason) {
        if (token != generation.get()) return
        main.post {
            if (token == generation.get()) onFailed(reason)
        }
    }

    /** Stops the dispatcher (app teardown). */
    fun shutdown() {
        executor.shutdownNow()
    }

    private companion object {
        const val TAG = "DocumentOpener"
    }
}
