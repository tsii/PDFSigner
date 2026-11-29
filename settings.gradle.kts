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

// T3R: the T0b contract module joins the root build. The module's own files stay
// exactly where the T0b lane committed them (core/core/ — standalone harness note
// in core/settings.gradle.kts describes the final hoist at merge time); mapping the
// include to that directory avoids touching core/ contents and keeps the conflict
// surface small for the parallel engine lane (T2R).
include(":core")
project(":core").projectDir = file("core/core")
