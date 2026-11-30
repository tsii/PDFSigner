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

// T3: the engine module (:pdfbox, pdfbox-android port — T2R adoption) and its TEST-ONLY
// JVM-shim module join the root build. Same pattern as :core above: the modules stay
// where their lanes committed them (core/pdfbox, core/pdfbox-shims — see the
// INTEGRATION NOTE in core/settings.gradle.kts); the hoist to the repository root
// remains a merge step. :pdfbox-shims is only wired as testImplementation inside
// :pdfbox's test sources, so it can never reach the production classpath.
include(":pdfbox")
project(":pdfbox").projectDir = file("core/pdfbox")
include(":pdfbox-shims")
project(":pdfbox-shims").projectDir = file("core/pdfbox-shims")
