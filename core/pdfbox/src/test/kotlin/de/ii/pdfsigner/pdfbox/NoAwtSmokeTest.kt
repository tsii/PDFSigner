package de.ii.pdfsigner.pdfbox

import java.io.File
import java.net.URL
import java.net.URLClassLoader
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/**
 * T2 evidence — **pins the Android blocker of plain Apache PDFBox 3.0.8** (OPEN_QUESTIONS:
 * plain PDFBox vs. Android port).
 *
 * Mechanism: [SmokeRunner] runs the full engine path (load → AcroForm read/fill → export
 * → Type0 subsetting) inside a parent-less [URLClassLoader] whose `loadClass` refuses
 * `java.awt.*`/`javax.imageio`/`javax.swing` — the one hard API difference to Android
 * (which ships no `java.awt` at all).
 *
 * Recorded outcome (PDFBox 3.0.8, 2026-11-29): the run fails with
 * `NoClassDefFoundError: java/awt/Point` raised in `PDDocument.<clinit>` — an OS X
 * JDK-8 workaround (`Raster.createBandedRaster` probe) whose catch table covers only
 * `IOException` and `UnsatisfiedLinkError`. On Android/ART the missing-class error is a
 * `LinkageError` and escapes the static initializer: **plain PDFBox 3.0.8 cannot load a
 * PDF on Android**. Full evidence: reports/T2.md; engine swap decision: orchestrator.
 *
 * If a patched or ported engine is adopted, flip this test back: run [SmokeRunner] to
 * completion and assert its `OK ...` summary — then it proves AWT independence instead.
 */
class NoAwtSmokeTest {

    @Test
    fun `pins the android blocker - plain pdfbox needs java_awt at PDDocument clinit`() {
        val classpath = listOf(
            codeSourceOf("de.ii.pdfsigner.pdfbox.isolated.SmokeRunner"), // test classes dir
            codeSourceOf("de.ii.pdfsigner.pdfbox.PdfBoxDocumentSource"),  // engine module classes
            codeSourceOf("de.ii.pdfsigner.core.Uri"),                     // contract module
            codeSourceOf("org.apache.pdfbox.Loader"),                      // pdfbox
            codeSourceOf("org.apache.pdfbox.io.IOUtils"),                  // pdfbox-io
            codeSourceOf("org.apache.fontbox.ttf.TrueTypeFont"),           // fontbox
            codeSourceOf("org.apache.commons.logging.LogFactory"),        // commons-logging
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

        // The pinned blocker: the engine path dies at PDDocument.<clinit> on missing
        // java/awt/Point. Reflective call wraps it in InvocationTargetException.
        val invocation = assertFailsWith<java.lang.reflect.InvocationTargetException> {
            runnerClass.getMethod("run").invoke(null)
        }
        val cause = generateSequence<Throwable>(invocation) { it.cause }
            .firstOrNull { it is NoClassDefFoundError || it is ExceptionInInitializerError }
        assertTrue(
            cause is NoClassDefFoundError && (cause.message ?: "").contains("java/awt/Point"),
            "expected NoClassDefFoundError java/awt/Point from PDDocument.<clinit>, got: " +
                (cause?.let { "${it::class.java.name}: ${it.message}" } ?: "no linkage error: $invocation"),
        )
        // And it really is the PDDocument static initializer that raised it.
        val frame = invocation.stackTrace.firstOrNull { it.className.endsWith("PDDocument") && it.methodName == "<clinit>" }
            ?: cause?.stackTrace?.firstOrNull { it.className.endsWith("PDDocument") && it.methodName == "<clinit>" }
        assertTrue(frame != null, "expected PDDocument.<clinit> in the failure stack, got: $invocation")
    }

    private fun codeSourceOf(className: String): URL =
        Class.forName(className).protectionDomain.codeSource?.location
            ?: error("no code source for $className (unexpected under Gradle test workers)")

    private fun toUrl(url: URL): URL = File(url.toURI()).takeIf { it.exists() }?.toURI()?.toURL() ?: url
}
