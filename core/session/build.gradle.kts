// T11 — :session module: versioned WIP session persistence (duty D-F6-session).
//
// Pure JVM Kotlin, no Android dependency: the only dependency is the frozen :core
// contract (SessionStore, SessionState, StoredSession, SessionMigration,
// SESSION_SCHEMA_VERSION, DocState + the fill-content models). The serialization
// format is a hand-rolled minimal binary envelope ("PSSE", see PssCodec KDoc) with
// zero third-party runtime dependencies (N2 footprint; offline build) — rationale
// in reports/T11.md. The Android wiring — file location, lifecycle, suspend/resume
// and cold process start ON DEVICE — is T13's app-seam task, not this module's.
//
// Kotlin pinned to the project-wide 2.3.21 (reports/T1.md); toolchain 17 matches
// :core; JUnit 4.13.2 matches the proven-green :font setup.
//
// Merge integration: see core/settings.gradle.kts INTEGRATION NOTE — module hoists to
// session/ alongside core/, font/, forms/, pdfbox/, pdfbox-shims/.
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
