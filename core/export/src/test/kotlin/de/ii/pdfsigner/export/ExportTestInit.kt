package de.ii.pdfsigner.export

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import de.ii.pdfsigner.pdfboxshims.PortShims
import java.io.File
import kotlin.io.path.Path

/**
 * T9 — JVM-side test init for the :export battery (same tier setup as :forms's
 * FormsTestInit / :pdfbox's PortTestInit, which live in their modules' test sources).
 *
 * The port loads its font resources exclusively through [PDFBoxResourceLoader] →
 * `AssetManager.open(...)` (no classloader fallback), so every JVM test that touches
 * fonts (appearance generation, text encoding for baking) needs init with the
 * :pdfbox-shims context serving the port's own extracted assets
 * (tools/pdfbox_port_assets.sh, sha256-pinned, git-ignored).
 */
object ExportTestInit {

    /** The worktree root, located by walking up from the test working directory. */
    val worktreeRoot: File by lazy {
        var dir: File? = File(System.getProperty("user.dir") ?: ".").absoluteFile
        while (dir != null) {
            if (Path(dir.path, "fixtures", "out").toFile().isDirectory) return@lazy dir
            dir = dir.parentFile
        }
        error("worktree root (fixtures/out) not found above ${System.getProperty("user.dir")}")
    }

    private val assetsDir: File by lazy {
        Path(worktreeRoot.path, "artifacts", "pdfbox-android-2.0.27.0-assets").toFile()
            .also { check(it.isDirectory) { "run tools/pdfbox_port_assets.sh first (missing ${it.path})" } }
    }

    /** Idempotent per JVM: inits the port with the shim context over the port assets. */
    fun init() {
        if (!PDFBoxResourceLoader.isReady()) {
            PDFBoxResourceLoader.init(PortShims.context(assetsDir))
        }
    }
}
