package de.ii.pdfsigner.pdfbox

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import de.ii.pdfsigner.pdfboxshims.PortShims
import java.io.File
import kotlin.io.path.Path

/**
 * T2R — JVM-side init of the pdfbox-android port for the test battery.
 *
 * The port loads its font resources exclusively through
 * [PDFBoxResourceLoader] → `AssetManager.open(...)` (no classloader fallback), so every
 * JVM test that touches fonts (appearance generation, standard-14 metrics) needs
 * [PDFBoxResourceLoader.init] with the :pdfbox-shims context serving the port's own
 * extracted assets (tools/pdfbox_port_assets.sh, sha256-pinned, git-ignored).
 *
 * On ART (src/androidTest) none of this is used — the real Application context and the
 * port's own AAR assets take the production init path.
 */
object PortTestInit {

    /** Located lazily: worktree-root artifacts dir with the port's extracted assets. */
    val assetsDir: File by lazy {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            val candidate = Path(dir.path, "artifacts", "pdfbox-android-2.0.27.0-assets").toFile()
            if (candidate.isDirectory) return@lazy candidate
            dir = dir.parentFile
        }
        error("artifacts/pdfbox-android-2.0.27.0-assets not found above ${System.getProperty("user.dir")} — run tools/pdfbox_port_assets.sh")
    }

    /** Idempotent per JVM: inits the port with the shim context over the port assets. */
    fun init() {
        if (!PDFBoxResourceLoader.isReady()) {
            PDFBoxResourceLoader.init(PortShims.context(assetsDir))
        }
    }
}
