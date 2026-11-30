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

// T6-s23: the font-resolution chain modules join the root build (:font is consumed by
// :pdfbox's chain tests and the forms engine's stage-1 evidence). Same pattern as :core.
include(":font")
project(":font").projectDir = file("core/font")
// T5: the AcroForm forms engine joins the root build (consumed by the app seam and T13).
include(":forms")
project(":forms").projectDir = file("core/forms")
// T11: the session persistence module joins the root build (wired into the app by T13).
include(":session")
project(":session").projectDir = file("core/session")

// T9 (D-F5-export): the export engine (:export — both §F5 modes on the :pdfbox port)
// joins the root build the same T3R hoist way (consumes :core/:pdfbox/:forms via their
// seams; project dir stays in core/export).
include(":export")
project(":export").projectDir = file("core/export")

// T13a (ACC ACCEPTED, iteration 2/3): the UI chrome modules join the root build —
// the design-standard M3 chrome the app seam consumes (T13 wires it).
include(":ui", ":ui-preview")
