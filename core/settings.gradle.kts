// T0b — DocState contract freeze: standalone Gradle harness.
//
// This lane worktree (lane/t0b-contract) branches before the T1 scaffold, so it has no
// repository-root Gradle build. To honor "touch only core/", the whole standalone build
// lives inside core/: the root project below hosts exactly one subproject, ":core".
//
// INTEGRATION NOTE (merge into the scaffolded tree): the module is core/core — hoist its
// build.gradle.kts and src/ up one level into core/ (pure `git mv`), delete the harness
// files (core/settings.gradle.kts, core/gradlew*, core/gradle/) and add `include(":core")`
// to the repository-root settings.gradle.kts. The module script itself needs no changes.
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
