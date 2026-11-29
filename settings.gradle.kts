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

// T4b: the T4a stroke math (`ink/`) stays a standalone Gradle build; the app consumes
// it through a composite build (dependency substitution on the `de.pdfsigner:ink`
// coordinate) without touching its internal layout. `core/` is NOT an includeBuild —
// T3R hoisted it as `:core` above (T4b's includeBuild("core") is superseded by that).
includeBuild("ink")
