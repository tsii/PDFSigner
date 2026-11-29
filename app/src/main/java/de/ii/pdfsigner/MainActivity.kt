package de.ii.pdfsigner

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.ui.Modifier
import de.ii.pdfsigner.ui.document.DocumentRoute
import de.ii.pdfsigner.ui.theme.PDFSignerTheme

/**
 * Single activity hosting the whole app in Compose.
 *
 * T1 scope: an empty Material 3 screen with the [DocumentRoute] placeholder.
 * ACTION_VIEW / ACTION_SEND intents for application/pdf are already routed here
 * by the manifest; handling them (T2) will read `intent` in a later step.
 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PDFSignerTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    DocumentRoute(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding),
                    )
                }
            }
        }
    }
}
