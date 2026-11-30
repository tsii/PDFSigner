package de.ii.pdfsigner.forms

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import de.ii.pdfsigner.pdfboxshims.PortShims
import java.io.File
import kotlin.io.path.Path

/**
 * T5 — JVM-side test init for the :forms battery (same tier setup as :pdfbox's
 * PortTestInit, which lives in that module's test sources and is not shared).
 *
 * The port loads its font resources exclusively through [PDFBoxResourceLoader] →
 * `AssetManager.open(...)` (no classloader fallback), so every JVM test that touches
 * fonts (appearance generation, standard-14 metrics) needs init with the
 * :pdfbox-shims context serving the port's own extracted assets
 * (tools/pdfbox_port_assets.sh, sha256-pinned, git-ignored).
 */
object FormsTestInit {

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

    /** The T0a-fix stateful all-types fixture (reports/T0a-fix.md; sha256 64b1b1c2… —
     * `subscribe` checked by default /V /Yes with a real /AP, radio `colour` /V /blue). */
    val formPdf: ByteArray by lazy {
        Path(worktreeRoot.path, "fixtures", "out", "form.pdf").toFile().readBytes()
    }

    /** Idempotent per JVM: inits the port with the shim context over the port assets. */
    fun init() {
        if (!PDFBoxResourceLoader.isReady()) {
            PDFBoxResourceLoader.init(PortShims.context(assetsDir))
        }
    }
}
