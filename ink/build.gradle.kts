plugins {
    // Kotlin pinned to the project-wide 2.3.21 (T1 version rationale): the app consumes
    // this module through a composite build, and Kotlin compilers only read metadata
    // one minor version back — 2.0.21-produced classes would be rejected by the app's
    // 2.3.21 compiler. Toolchain pin change only (T4b); no ink source change.
    kotlin("jvm") version "2.3.21"
    application
}

group = "de.pdfsigner"
version = "0.1.0"

kotlin { jvmToolchain(17) }

repositories { mavenCentral() }

dependencies {
    testImplementation("junit:junit:4.13.2")
}

application { mainClass.set("ink.Benchmark") }

tasks.withType<JavaExec>().configureEach { jvmArgs("-Dfile.encoding=UTF-8", "-Dsun.stdout.encoding=UTF-8", "-Dsun.stderr.encoding=UTF-8") }

tasks.test {
    useJUnit()
    testLogging { events("passed", "failed", "skipped") }
}

