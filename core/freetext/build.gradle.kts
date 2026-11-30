// T7 — :freetext module: free text anywhere on the page (duty D-F4-freetext).
//
// Pure JVM Kotlin, no PDF engine and no Android dependency: the only dependencies are
// the frozen :core contract (FreeTextItem, PdfPoint/PdfRect, DocState, ResolutionStage)
// and the merged :font resolution stages (SurroundingTextRuns, FieldFitHeuristicFallback,
// FontFaceMapper — reports/T6-stage23.md). Like :font this keeps the module pure so it
// joins BOTH Gradle trees (the core/ harness and the repository-root build, the T3R
// hoist pattern); the port-backed run provider is injected by the engine lane
// (`freeTextDefaults(PDDocument)` in :pdfbox).
//
// Scope (docs/PROJECT_DESCRIPTION.md §F4): tap-to-place, then type; the default font
// size is inferred from the surrounding text via the same three-stage resolution as
// form fields; the user can adjust the size per item. The engine consumes the
// document surface's single transform seam — it receives (page, PdfPoint) hits and
// never converts coordinates itself (OW-9 discipline).
plugins {
    kotlin("jvm") version "2.3.21"
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core"))
    api(project(":font"))

    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
