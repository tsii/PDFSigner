// T2R test shim — NOT production code. Minimal android.content.Context: the port's
// PDFBoxResourceLoader.init(Context) calls getApplicationContext().getAssets() and keeps
// the returned AssetManager in a static field. This shim implements exactly that surface
// with the asset base directory passed at construction (no global static state, so the
// isolated classloader smoke and the plain JVM battery can each have their own).
// On Android (androidTest) the real Application context is used instead.
package android.content

import android.content.res.AssetManager
import java.io.File

class Context(private val assetsDir: File) {

    fun getApplicationContext(): Context = this

    fun getAssets(): AssetManager = AssetManager(assetsDir)
}
