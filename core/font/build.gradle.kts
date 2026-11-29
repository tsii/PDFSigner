// T6 — :font module: stage-1 declared-font resolution (duty D-F2-font, stage 1 of 3).
//
// Pure JVM Kotlin, no PDF engine and no Android dependency: the only dependency is the
// frozen :core contract (FontResolver, DeclaredFont, FontResolutionContext, ResolvedFont,
// ResolutionStage). The AcroForm /DA string grammar is parsed by a hand-written lenient
// parser; stages 2 (surrounding text runs) and 3 (heuristic fallback) are deferred behind
// T2R/T4b/T3R and exist as clearly-marked stubs.
//
// Kotlin version pinned to the project-wide 2.3.21 (T1 version rationale, reports/T1.md);
// toolchain 17 matches :core. JUnit 4.13.2 matches the proven-green ink-lane setup.
plugins {
    kotlin("jvm") version "2.3.21"
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    api(project(":core"))
    testImplementation("junit:junit:4.13.2")
}

tasks.test {
    useJUnit()
    testLogging {
        events("passed", "failed", "skipped")
    }
}
