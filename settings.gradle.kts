// PDF Signer — root settings.
//
// T13a (lane/t13a-chrome) carries ONLY the self-contained UI modules so that it
// can build and render independently of the in-flight T1 scaffold. When T13
// merges this lane into the scaffold, the union is trivial:
//   include(":app")   // T1
//   include(":ui", ":ui-preview")   // this lane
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
include(":ui", ":ui-preview")
