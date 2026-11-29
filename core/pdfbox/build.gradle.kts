// T2 — :pdfbox engine module (Kotlin JVM, Apache PDFBox 3.x).
//
// Engine decision (OPEN_QUESTIONS, docs/PLAN_CONSOLIDATED.md): plain Apache PDFBox 3.0.8
// from Maven Central, Apache-2.0. Evidence for/against: reports/T2.md. Scope here: load
// (D-F1-import), minimal page geometry API for the surface lanes; forms (T5), fonts (T6)
// and export (T9) build on this module.
//
// Merge integration: see core/settings.gradle.kts INTEGRATION NOTE.
plugins {
    kotlin("jvm") version "2.3.21"
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    // Contract types (Uri, DocumentSource, DocState, PdfRect) are part of this module's
    // public API — and this module publishes PDDocument in its own API — so both are `api`.
    api(project(":core"))
    api("org.apache.pdfbox:pdfbox:3.0.8")

    testImplementation(kotlin("test"))
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

/**
 * T2 evidence task: runs the engine smoke test with `-verbose:class` so the loaded-class
 * log can be mined for exactly which PDFBox/FontBox classes the load → AcroForm → export →
 * Type0-subset path touches (reports/T2.md AWT inventory; run:
 * `./gradlew :pdfbox:verboseClassSmoke` and inspect the test stdout).
 */
tasks.register<Test>("verboseClassSmoke") {
    group = "verification"
    description = "Engine smoke with -verbose:class (AWT-reference inventory evidence)."
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform()
    filter.includeTestsMatching("*EngineCapabilitySmokeTest*")
    jvmArgs("-verbose:class")
    testLogging { showStandardStreams = true }
}
