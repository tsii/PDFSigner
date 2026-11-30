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
        graph.handleIntent(intent)
        // Cold start without a hand-over: reopen the persisted WIP's document (D-F6).
        if (graph.openState == OpenState.Empty) graph.restoreOnLaunch()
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
