// T2R — :pdfbox-shims (TEST-ONLY, plain Kotlin/JVM, zero dependencies).
//
// The pdfbox-android port logs through android.util.Log and loads its font resources
// (standard-14 AFM metrics, glyph lists, fallback TTF) exclusively through
// com.tom_roush.pdfbox.android.PDFBoxResourceLoader, which requires
// android.content.Context.getAssets() — there is no classloader fallback. The port's
// bytecode is 100% java.awt-free (verified: 0 java.awt references in all 902 classes),
// but the JVM-side test battery still cannot load a single font without an AssetManager.
//
// These shims provide the minimal android.* surface the port touches on the engine path:
//  - android.util.Log                — write to stderr, return 0 (never throws)
//  - android.content.Context         — getApplicationContext()/getAssets()
//  - android.content.res.AssetManager— open(name) reads from a configurable directory,
//                                      populated from the port AAR's own assets/ by
//                                      tools/pdfbox_port_assets.sh (sha256-pinned)
//
// On a real Android runtime (androidTest/emulator, T2R decisive battery) NONE of these
// shims is used: the framework's own classes are present and take precedence.
//
// This module is wired ONLY as testImplementation — it can never leak into production.
plugins {
    kotlin("jvm") version "2.3.21"
}

kotlin {
    jvmToolchain(17)
}
