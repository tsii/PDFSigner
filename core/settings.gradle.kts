// T0b — DocState contract freeze: standalone Gradle harness.
//
// This lane worktree (lane/t0b-contract) branches before the T1 scaffold, so it has no
// repository-root Gradle build. To honor "touch only core/", the whole standalone build
// lives inside core/: the root project below hosts the contract subproject ":core" and
// the pure-JVM implementation subprojects grown around it.
//
// INTEGRATION NOTE (merge into the scaffolded tree): the modules are core/<name> — hoist
// each build.gradle.kts and src/ up one level into <name>/ at the repository root (or keep
// the core/<name> layout and `include` it from there), delete the harness files
// (core/settings.gradle.kts, core/gradlew*, core/gradle/) and include the modules in the
// repository-root settings.gradle.kts. The module scripts themselves need no changes.
rootProject.name = "pdfsigner-contract"

pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

include(":core")

// T6 — :font stage-1 declared-font resolution (pure JVM, depends on the :core contract
// only; no PDF engine, no Android). Stages 2–3 are deferred behind T2R/T4b/T3R.
include(":font")
