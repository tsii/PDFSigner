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

// The T4a stroke math (`ink/`) and the T0b DocState contract (`core/`) are standalone
// Gradle builds; consume both through composite builds (dependency substitution on
// coordinates) without touching their internal layout. The T0b integration note
// (hoist core to `include(":core")`) stays reserved for the integration lane (OW-3).
includeBuild("core")
includeBuild("ink")
