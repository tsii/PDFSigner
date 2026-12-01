package de.ii.pdfsigner.uipreview

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.PixelCopy
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import de.ii.pdfsigner.ui.screens.PreviewScreen
import android.content.res.Configuration
import androidx.compose.ui.platform.LocalConfiguration
import de.ii.pdfsigner.ui.theme.LandscapeDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerDimensions
import de.ii.pdfsigner.ui.theme.PdfSignerTheme
import java.io.File

/**
 * Renders one screen skeleton of the approved masters in the master viewport
 * (412×916 dp, top-centre on larger displays) for side-by-side comparison.
 *
 * Intent extras:
 *   --es screen  S01|S02|S03|S04|S04b|S05|S06|S07   (default S02)
 *   --es theme   light|dark|system                   (default system)
 */
class PreviewActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val screen = PreviewScreen.fromId(intent?.getStringExtra(EXTRA_SCREEN))
        val darkTheme = when (intent?.getStringExtra(EXTRA_THEME)) {
            "light" -> false
            "dark" -> true
            else -> null
        }
        setContent {
            PdfSignerTheme(darkTheme = darkTheme ?: isSystemInDarkTheme()) {
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                    // ACC R4 (DR-11): the preview box must follow the ACTUAL
                    // orientation — at a landscape wm size the box is the accepted
                    // landscape master viewport (916x412 dp), so the screens'
                    // orientation branches engage on a correctly-shaped canvas.
                    // (Iteration 1 of Group B rendered the landscape layout inside
                    // the fixed 412x916 portrait box: rail painted out of the box,
                    // document stayed column-width — a harness defect, not app.)
                    val landscape =
                        LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
                    Box(
                        Modifier
                            .align(Alignment.TopCenter)
                            .width(if (landscape) LandscapeDimensions.ViewportWidth else PdfSignerDimensions.ViewportWidth)
                            .height(if (landscape) LandscapeDimensions.ViewportHeight else PdfSignerDimensions.ViewportHeight),
                    ) {
                        screen.Content()
                    }
                }
            }
        }
        if (intent?.getStringExtra(EXTRA_CAPTURE) != null) {
            // Fallback capture path for emulator images whose screencap/screenrecord readback
            // is broken (API 37 image: "!rcEnc->featureInfo()->hasReadColorBufferDma"):
            // copy the window (PixelCopy) or draw the decor view into a bitmap, save to filesDir.
            // OW-60: 400 ms (≤500) so the focused S05 field's caret renders as the master
            // shows it — the field grabs focus on composition (requestFieldFocus).
            window.decorView.postDelayed({ captureWindow() }, 400)
        }
    }

    private fun captureWindow() {
        val decor = window.decorView
        ViewCompat.getRootWindowInsets(decor)?.let {
            Log.i(
                TAG,
                "insets decor=${decor.width}x${decor.height} systemBars=${it.getInsets(WindowInsetsCompat.Type.systemBars())} " +
                    "navigationBars=${it.getInsets(WindowInsetsCompat.Type.navigationBars())} ime=${it.getInsets(WindowInsetsCompat.Type.ime())}",
            )
        }
        // PixelCopy on this image takes the guest graphics stack down (system_server
        // restarts, emulator log "bad color buffer handle"), so the default is the
        // software path; --es capture pixelcopy selects the GPU path where it works.
        if (intent?.getStringExtra(EXTRA_CAPTURE) == "pixelcopy") {
            val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(window, bitmap, { result ->
                    if (result == PixelCopy.SUCCESS) save(bitmap) else softwareDraw(decor)
                }, Handler(Looper.getMainLooper()))
            } catch (e: Exception) {
                softwareDraw(decor)
            }
        } else {
            softwareDraw(decor)
        }
    }

    private fun softwareDraw(decor: View) {
        val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
        decor.draw(Canvas(bitmap))
        save(bitmap)
    }

    private fun save(bitmap: Bitmap) {
        File(filesDir, CAPTURE_FILE).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Log.i(TAG, "saved $filesDir/$CAPTURE_FILE ${bitmap.width}x${bitmap.height}")
    }

    companion object {
        const val EXTRA_SCREEN = "screen"
        const val EXTRA_THEME = "theme"

        /** --es capture software|pixelcopy: write the window as PNG to filesDir/preview.png (pull via run-as). */
        const val EXTRA_CAPTURE = "capture"
        const val CAPTURE_FILE = "preview.png"
        private const val TAG = "PreviewActivity"
    }
}
