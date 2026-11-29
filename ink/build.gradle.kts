plugins {
    kotlin("jvm") version "2.0.21"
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

