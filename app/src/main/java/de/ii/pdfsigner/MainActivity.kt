package de.ii.pdfsigner

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import de.ii.pdfsigner.ui.app.AppGraphHolder
import de.ii.pdfsigner.ui.app.OpenState
import de.ii.pdfsigner.ui.app.PdfSignerApp

/**
 * Single activity hosting the whole app in Compose (T13 wiring).
 *
 * T3/T2R port startup requirement stays exactly once here:
 * [PDFBoxResourceLoader.init] at app start, before any PDFBox class touches font
 * resources (the port loads its font resources exclusively through the framework
 * AssetManager; see PdfBoxDocumentSource KDoc).
 *
 * Document hand-over (D-F1-import): ACTION_VIEW / ACTION_SEND `application/pdf`
 * intents routed by the manifest are consumed by the app graph (heavy open OFF the
 * main thread — OW-46); the SAF picker is launched from the S01 "Open PDF" pill.
 * New documents handed over while the activity runs arrive through [onNewIntent].
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Port startup requirement (T2R production integration): once at app start,
        // before any PDFBox class touches font resources.
        PDFBoxResourceLoader.init(applicationContext)
        enableEdgeToEdge()

        val graph = AppGraphHolder.get(applicationContext)
        // OW-89 recreation guard (D-F6): a configuration change (e.g. the in-app theme
        // switch) recreates the activity and re-delivers the ORIGINAL hand-over intent
        // to this onCreate; re-handling it would re-open the SAME document and clobber
        // the live WIP (fieldValues reset to file values, session.pss overwritten).
        // The graph is process-scoped (AppGraphHolder) and already owns the open
        // document across the recreation, so the launch hand-over is consumed only
        // when the graph has NO document outcome yet. Guard choice (deliberately NOT
        // a savedInstanceState flag): after a PROCESS DEATH the system re-creates the
        // activity with the saved bundle AND re-delivers the ACTION_VIEW intent —
        // there the fresh (empty) graph MUST still consume it, which the graph-keyed
        // guard does and a bundle flag would block. Hand-overs into a LIVE activity
        // always arrive through [onNewIntent] (singleTask, X1) — unchanged, so a warm
        // re-open of a DIFFERENT document still replaces the session (D-F6 design).
        if (graph.openState == OpenState.Empty) {
            graph.handleIntent(intent)
            // Cold start without a hand-over: reopen the persisted WIP's document (D-F6).
            if (graph.openState == OpenState.Empty) graph.restoreOnLaunch()
        }
        setContent {
            PdfSignerApp(AppGraphHolder.get(applicationContext))
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppGraphHolder.get(applicationContext).handleIntent(intent)
    }

    override fun onDestroy() {
        // Single-document session (contract DocState): release the renderer + engine
        // document with the session when the activity finishes (not on config changes).
        if (isFinishing) {
            AppGraphHolder.get(applicationContext).releaseDocument()
        }
        super.onDestroy()
    }
}
