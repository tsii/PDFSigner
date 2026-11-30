// PDF Signer — standalone contract harness (T0b), extended by T2 (engine), T2R (port) and T6 (font).
//
// This lane worktree (lane/t0b-contract) branches before the T1 scaffold, so it has no
// repository-root Gradle build. To honor "touch only core/", the whole standalone build
// lives inside core/: the root project below hosts the contract subproject ":core" and the
// subprojects grown around it — ":font" (T6 stage-1 declared-font resolution, pure JVM,
// depends on :core only; stages 2–3 deferred), ":pdfbox" (engine, T2R) and ":pdfbox-shims"
// (test-only Android API shims, T2R).
//
// INTEGRATION NOTE (merge into the scaffolded tree, updated by T2R, union at engine merge):
// the modules live at core/core, core/font, core/pdfbox and core/pdfbox-shims — hoist all
// four up one level into core/, font/, pdfbox/ and pdfbox-shims/ (pure `git mv`), delete the
// harness files (core/settings.gradle.kts, core/gradlew*, core/gradle/) and add
// `include(":core")`, `include(":font")`, `include(":pdfbox")` and `include(":pdfbox-shims")`
// to the repository-root settings.gradle.kts. The repository-root build already declares the
// google() repository (T1 scaffold) which ":pdfbox" needs as an Android library module;
// ":pdfbox-shims" is a plain Kotlin/JVM module with no dependencies. Module scripts need no
// changes. Hoist-time .gitignore adjustment per docs/OWED_ITEMS.md OW-3 remains owed.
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

// T6 — :font stage-1 declared-font resolution (pure JVM, depends on the :core contract
// only; no PDF engine, no Android). Stages 2–3 are deferred behind T2R/T4b/T3R.
include(":font")

// T2R — ":pdfbox" engine (com.android.library consuming pdfbox-android 2.0.27.0) and
// ":pdfbox-shims" (test-only Android API surface the port touches; never production).
include(":pdfbox")
include(":pdfbox-shims")

// T5 — ":forms" AcroForm field engine (Lane C · forms): enumeration of all field types
// into the frozen FieldValue contract, per-type fill (with stage-1 font evidence from
// :font), unbracketed choice seam, signature-field tap hook onto SurfaceLayer.activatePen
// (D-F2-fields + D-F2-sigfield), and FieldValue write-back for the T9 exporter.
include(":forms")

// T11 — ":session" versioned WIP session persistence (Lane F · session, duty D-F6-session):
// sealed LoadResult (OW-6), n→n+1 migration enforcement (OW-7) and the zero-dependency
// PSSE codec over the frozen :core contract; the on-device wiring (file location, lifecycle,
// suspend/cold-restart) is T13's app-seam task. Merge integration: see the INTEGRATION NOTE
// above — module hoists to session/ at the same time as the other core modules.
include(":session")
