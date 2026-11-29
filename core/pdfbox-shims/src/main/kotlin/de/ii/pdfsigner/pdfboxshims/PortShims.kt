// T2R — helper surface of :pdfbox-shims for the :pdfbox test sources.
//
// WHY this exists: the :pdfbox test sources compile against the framework android.jar,
// whose android.* types shadow the shims at COMPILE time (instantiating the abstract
// framework android.content.Context is a compile error). This module compiles WITHOUT
// android.jar, so from here android.content.Context IS the shim — callers in test code
// only see the type, never its members, and at runtime the shim instance is an instance
// of the shim class (parentless loader: same FQN, same class).
package de.ii.pdfsigner.pdfboxshims

import android.content.Context
import java.io.File

object PortShims {

    /**
     * A shim android Context whose AssetManager serves the port's extracted AAR assets
     * from [assetsDir] (tools/pdfbox_port_assets.sh, sha256-pinned).
     */
    @JvmStatic
    fun context(assetsDir: File): Context = Context(assetsDir)
}
