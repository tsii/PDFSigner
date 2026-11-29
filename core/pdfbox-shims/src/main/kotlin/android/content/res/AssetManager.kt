// T2R test shim — NOT production code. Minimal android.content.res.AssetManager: serves
// the pdfbox-android port's bundled resources (standard-14 AFM metrics, glyph lists,
// fallback TTF, CMaps) from a local directory that tools/pdfbox_port_assets.sh extracts
// from the port AAR itself (sha256-pinned). Only the method the port calls on the engine
// path is implemented: open(String). Missing assets throw IOException like the real one.
//
// NOTE (design): test sources of :pdfbox compile against the framework's android.jar,
// whose android.* types win at compile time — that is why no test source references these
// classes directly; the de.ii.pdfsigner.pdfboxshims.PortShims helper does it from here,
// where these ARE the android.* types (this module carries no android.jar).
package android.content.res

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream

class AssetManager(private val baseDir: File) {

    /**
     * Serves the asset [name] relative to the configured base directory. Mirrors the real
     * contract: missing assets throw [IOException] (AssetManager.open does not return
     * null).
     */
    fun open(name: String): InputStream {
        val file = File(baseDir, name)
        if (!file.isFile) {
            throw IOException("shim asset not found: $name (baseDir=$baseDir)")
        }
        return FileInputStream(file)
    }
}
