// PDF Signer — standalone contract harness (T0b), extended by T2 (engine) and T2R (port).
//
// This lane worktree branches before the T1 scaffold, so it has no repository-root Gradle
// build. To honor "touch only core/", the whole standalone build lives inside core/: the
// root project below hosts exactly three subprojects: ":core" (contract), ":pdfbox"
// (engine) and ":pdfbox-shims" (test-only Android API shims, T2R).
//
// INTEGRATION NOTE (merge into the scaffolded tree, updated by T2R): the modules live at
// core/core, core/pdfbox and core/pdfbox-shims — hoist all three up one level into core/,
// pdfbox/ and pdfbox-shims/ (pure `git mv`), delete the harness files (core/settings.gradle.kts,
// core/gradlew*, core/gradle/) and add `include(":core")`, `include(":pdfbox")` and
// `include(":pdfbox-shims")` to the repository-root settings.gradle.kts. The repository-root
// build already declares the google() repository (T1 scaffold) which ":pdfbox" needs as an
// Android library module; ":pdfbox-shims" is a plain Kotlin/JVM module with no dependencies.
// Module scripts need no changes.
rootProject.name = "pdfsigner-contract"

pluginManagement {
    repositories {
        // google() added by T2R: the ":pdfbox" engine module is a com.android.library
        // module now (it consumes the pdfbox-android AAR), so the AGP plugin resolves
        // from the Google Maven repository.
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

include(":core")
include(":pdfbox")
include(":pdfbox-shims")
