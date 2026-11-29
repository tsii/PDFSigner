package de.ii.pdfsigner.inktest

import android.app.Activity
import android.os.Bundle
import android.view.WindowManager
import de.ii.pdfsigner.ui.document.DocumentSurface

/**
 * Minimal host for the [DocumentSurface] used by the T4b emulator draw test:
 * a plain Android Activity (no Compose) that shows the surface full-bleed, so the
 * test dispatches MotionEvents through the real view/window path and reads
 * rendered pixels back with PixelCopy.
 *
 * Test-only (lives in the androidTest source set); it is not part of the app.
 */
class InkTestActivity : Activity() {

    lateinit var surface: DocumentSurface

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // The theme (Theme.T4bInkTest) opts out of enforced edge-to-edge and draws
        // opaque system bars: the API-37 emulator's SurfaceFlinger
        // RegionSamplingThread crashes repeatedly on visible edge-to-edge windows
        // (T13a finding, same system image), which kills system_server mid-test.
        surface = DocumentSurface(this)
        setContentView(surface)
    }
}
