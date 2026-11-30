package de.ii.pdfsigner.saveshare

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * T10 test seam — the app-tier Robolectric replacement of the :export battery's
 * `ExportTestInit` (the JVM battery inits the port with the :pdfbox-shims AssetManager
 * context; that route is impossible under Robolectric: same-FQN framework classes
 * shadow the shims, so `PortShims.context()` would instantiate the ABSTRACT
 * android-all `Context`).
 *
 * Instead this shadow replaces the port's single asset funnel `PDFBoxResourceLoader`
 * itself (T2R evidence: the port loads font resources EXCLUSIVELY through it — that
 * is why the :pdfbox JVM battery passes with a context whose ONLY implemented surface
 * is getApplicationContext/getAssets). The shadow serves the same sha256-pinned
 * extracted AAR assets (`artifacts/pdfbox-android-2.0.27.0-assets`,
 * tools/pdfbox_port_assets.sh) directly from [baseDir] — the same font metrics the
 * ART tier uses through the real AssetManager.
 *
 * The shadowed methods are STATIC in the port, so the shadow declares them static
 * (`companion` + `@JvmStatic`) — Robolectric's rule for static `@Implementation`s.
 */
@Implements(PDFBoxResourceLoader::class)
class PortAssetsShadow {

    companion object {

        /** The extracted port-asset root (artifacts/pdfbox-android-2.0.27.0-assets). */
        @JvmStatic
        var baseDir: File? = null

        @JvmStatic
        @Implementation
        fun init(context: Context?) {
            // No-op: the shadow IS the asset backend; baseDir must be set by the test.
        }

        @JvmStatic
        @Implementation
        fun isReady(): Boolean = true

        @JvmStatic
        @Implementation
        @Throws(IOException::class)
        fun getStream(assetPath: String?): InputStream {
            val dir = baseDir ?: error("PortAssetsShadow.baseDir not set (run the test init first)")
            val file = File(dir, assetPath ?: error("assetPath null"))
            if (!file.isFile) throw IOException("port asset not found: $assetPath (baseDir=$dir)")
            return file.inputStream()
        }
    }
}
