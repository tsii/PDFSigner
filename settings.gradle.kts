// PDF Signer — root settings (T1 scaffold).
// Single-module project: one Android application module ("app").
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    // All repositories are declared here; modules must not add their own.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "PDFSigner"
include(":app")

// T3R (OW-3 hoist, landed on main): the T0b DocState contract module joins the root
// build as `:core`; its files stay where the T0b lane committed them (core/core/ —
// standalone harness note in core/settings.gradle.kts describes the hoist).
include(":core")
project(":core").projectDir = file("core/core")

// T7 (D-F4-freetext): the free-text engine (:freetext) and its dependency :font join
// the root build the same T3R hoist way — project dirs stay in core/, so the core/
// standalone harness layout is untouched. Both are pure Kotlin/JVM modules; the app's
// T7 tap-type witness (Robolectric) needs the engine on its test classpath. Full hoist
// (all six core/ modules at root) stays booked to the integration lane — see the
// INTEGRATION NOTE in core/settings.gradle.kts.
include(":font")
project(":font").projectDir = file("core/font")
include(":freetext")
project(":freetext").projectDir = file("core/freetext")

// T4b: the T4a stroke math (`ink/`) stays a standalone Gradle build; the app consumes
// it through a composite build (dependency substitution on the `de.pdfsigner:ink`
// coordinate) without touching its internal layout. `core/` is NOT an includeBuild —
// T3R hoisted it as `:core` above (T4b's includeBuild("core") is superseded by that).
includeBuild("ink")
