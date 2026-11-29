plugins {
    kotlin("jvm") version "2.1.21"
    application
}

group = "dev.pdfsigner"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.apache.pdfbox:pdfbox:3.0.3")
}

kotlin {
    jvmToolchain(17)
}

application {
    // Run with: ./gradlew run  (working directory = fixtures project root, output in fixtures/out)
    mainClass.set("dev.pdfsigner.fixtures.GenerateFixturesKt")
}
