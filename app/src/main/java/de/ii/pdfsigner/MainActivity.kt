package de.ii.pdfsigner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import de.ii.pdfsigner.ui.document.DocumentRoute
import de.ii.pdfsigner.ui.document.real.DocumentEngine
import de.ii.pdfsigner.ui.theme.PDFSignerTheme

/**
 * Single activity hosting the whole app in Compose.
 *
 * T3: the pdfbox-android port's Android startup requirement runs here —
 * [PDFBoxResourceLoader.init] once at app start (the port loads its font resources
 * exclusively through the framework AssetManager; see PdfBoxDocumentSource KDoc).
 *
 * Document handover (D-F1-import): ACTION_VIEW / ACTION_SEND `application/pdf` intents
 * are already routed here by the manifest (T1); T3 consumes `intent.data` of a VIEW
 * intent through the [DocumentEngine] seam (open → page count + MediaBoxes → surface).
 * The full picker/share-in UI (SAF picker button, SEND EXTRA_STREAM) is T13's scope.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Port startup requirement (T2R production integration): once at app start,
        // before any PDFBox class touches font resources.
        PDFBoxResourceLoader.init(applicationContext)
        enableEdgeToEdge()

        val session = intent?.data?.let { uri ->
            DocumentEngine.open(this, uri)
        }
        setContent {
            PDFSignerTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    DocumentRoute(
                        document = session,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        // Single-document session (contract DocState): release the renderer + engine
        // document with the session when the activity finishes (not on config changes).
        if (isFinishing) DocumentEngine.close()
        super.onDestroy()
    }
}
