package de.ii.pdfsigner.pdfbox

import de.ii.pdfsigner.pdfbox.isolated.SmokeRunner
import java.io.File
import java.net.URL
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * T2R evidence — **path-proof smoke: the full engine path on the adopted pdfbox-android
 * port is java.awt-free** (OPEN_QUESTIONS resolution; OW-12 flip, RV-C on T2).
 *
 * Mechanism: [SmokeRunner] runs the full engine path (load → AcroForm read/fill with
 * generated appearances → export round-trip → Type0 subsetting) inside a parent-less
 * [URLClassLoader] whose `loadClass` refuses `java.awt.*`/`javax.imageio`/`javax.swing` —
 * the one hard API difference to Android (which ships no `java.awt` at all). The runner
 * bootstraps the port's android requirements (Log, AssetManager) from the test-only
 * :pdfbox-shims classes, which the same isolated loader loads.
 *
 * Recorded history: with plain Apache PDFBox 3.0.8 this run died with
 * `NoClassDefFoundError: java/awt/Point` raised in `PDDocument.<clinit>` (T2's pinned
 * blocker; the static initializer executes `new java/awt/Point` unconditionally). With
 * the adopted port (bytecode: 0 java.awt references across all 902 classes) the run
 * completes — the assertion below now PROVES the AWT-free path instead of pinning the
 * blocker.
 */
class NoAwtSmokeTest {

    @Test
    fun `full engine path completes with java awt unreachable - port needs no AWT`() {
        val classpath = listOf(
            codeSourceOf("de.ii.pdfsigner.pdfbox.isolated.SmokeRunner"), // test classes dir
            codeSourceOf("de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource"),  // engine module classes
            codeSourceOf("de.ii.pdfsigner.core.Uri"),                     // contract module
            codeSourceOf("com.tom_roush.pdfbox.pdmodel.PDDocument"),      // pdfbox-android port
            codeSourceOf("com.tom_roush.fontbox.ttf.TrueTypeFont"),        // port fontbox
            codeSourceOf("com.tom_roush.pdfbox.android.PDFBoxResourceLoader"), // port android glue
            codeSourceOf("de.ii.pdfsigner.pdfboxshims.PortShims"),         // :pdfbox-shims jar (android.* shims)
            codeSourceOf("kotlin.KotlinVersion"),                         // kotlin-stdlib
        ).map(::toUrl).toTypedArray()

        val loader = object : URLClassLoader(classpath, null) {
            // URLClassLoader still resolves java.* through the platform loader, so the
            // AWT absence has to be enforced explicitly (Android ships no java.awt).
            override fun loadClass(name: String, resolve: Boolean): Class<*> {
                if (name.startsWith("java.awt.") ||
                    name.startsWith("javax.imageio") ||
                    name.startsWith("javax.swing")
                ) throw ClassNotFoundException(name)
                return super.loadClass(name, resolve)
            }
        }

        // Sanity: the runner really is loaded by the isolated loader, not by the test's.
        val runnerClass = loader.loadClass("de.ii.pdfsigner.pdfbox.isolated.SmokeRunner")
        check(runnerClass.classLoader === loader)

        // Sanity: AWT really is unreachable through this loader.
        assertFailsWith<ClassNotFoundException>("java.awt must be unreachable in the isolated loader") {
            loader.loadClass("java.awt.image.BufferedImage")
        }

        // Sanity: the isolated loader resolves the android.* surface from the shims jar
        // (constructible Context with an asset dir — the framework stub is not in play),
        // and it is NOT the mockable android.jar.
        val shimContextClass = loader.loadClass("android.content.Context")
        check(shimContextClass.classLoader === loader)
        shimContextClass.getConstructor(java.io.File::class.java)

        // The path proof: the FULL engine path (load → fill → export → Type0 subset)
        // completes with java.awt unreachable. Any linkage error fails the test.
        System.setProperty("t2r.portAssets", PortTestInit.assetsDir.absolutePath)
        @Suppress("UNCHECKED_CAST")
        val result = runnerClass.getMethod("run").invoke(null) as String
        assertTrue(result.startsWith("OK "),
            "expected 'OK <summary>' from the AWT-free full engine path, got: '$result'")
        println("T2R path-proof: $result")
    }

    private fun codeSourceOf(className: String): URL =
        Class.forName(className).protectionDomain.codeSource?.location
            ?: error("no code source for $className (unexpected under Gradle test workers)")

    private fun toUrl(url: URL): URL = File(url.toURI()).takeIf { it.exists() }?.toURI()?.toURL() ?: url
}
