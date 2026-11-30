// T2R — :pdfbox engine module on the pdfbox-android port (com.android.library).
//
// ENGINE SWAP (T2 confirmed plain Apache PDFBox 3.0.8 fails materially on Android:
// PDDocument.<clinit> executes `new java/awt/Point` unconditionally; see reports/T2.md).
// The adopted engine is the Tom Roush port `com.tom-roush:pdfbox-android:2.0.27.0`
// (PDFBox 2.0.27 lineage, Apache-2.0, Maven Central; full swap surface in reports/T2R.md):
//  - the port is an AAR -> this module is a com.android.library module (T2 had Kotlin/JVM),
//  - AWT is replaced inside the port by its own com.tom_roush.harmony shims
//    (0 java.awt references in the entire bytecode, verified),
//  - the port logs via android.util.Log and loads font resources via
//    PDFBoxResourceLoader (AssetManager; the APP must call
//    com.tom_roush.pdfbox.android.PDFBoxResourceLoader.init(appContext) once at startup —
//    documented on PdfBoxDocumentSource).
//
// Test tiers (T2R): JVM battery in src/test (with :pdfbox-shims providing the minimal
// android.* surface the port touches), including the isolated AWT-block smoke that proves
// the full engine path never loads java.awt; decisive AcroForm battery on ART in
// src/androidTest (real framework classes, real port assets).
//
// Merge integration: see core/settings.gradle.kts INTEGRATION NOTE.
plugins {
    id("com.android.library") version "8.13.2"
    kotlin("android") version "2.3.21"
}

android {
    namespace = "de.ii.pdfsigner.pdfbox"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions {
        unitTests {
            // Include R.txt/manifest for plain JVM tests.
            // returnDefaultValues = true: parse warnings route through android.util.Log
            // stubs; on the JVM tier the stub returning 0 is what we want — the real-Log
            // behavior is covered by the ART battery (src/androidTest).
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    sourceSets {
        // T2R: TestPdfs/PortForms (hand-written + port-authored AcroForm fixtures) are
        // shared between the JVM battery (test) and the ART battery (androidTest).
        getByName("test").kotlin.srcDir("src/fixtures/kotlin")
        getByName("androidTest").kotlin.srcDir("src/fixtures/kotlin")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // Contract types (Uri, DocumentSource, DocState, PdfRect) are part of this module's
    // public API — and this module publishes the port's PDDocument in its own API — so both
    // are `api`.
    api(project(":core"))
    api("com.tom-roush:pdfbox-android:2.0.27.0")

    // T6 stages 2–3: the engine seam produces TextRuns (PdfBoxTextRuns) and the /DR face
    // mapper (PdfBoxFontFaceMapper) for the :font resolution chain — implementation dep
    // (the chain's logic types stay :font-internal; the app composes the chain at assembly).
    implementation(project(":font"))

    // T7: free-text default-size composition over the SAME stage providers — the
    // factory `freeTextDefaults(PDDocument)` returns :freetext types, so the dep is `api`.
    api(project(":freetext"))

    // JVM battery. The shims provide the minimal android.* surface the port touches on
    // the engine path (Log, AssetManager, Context) — test-only, never production.
    // Shared AcroForm fixtures compile into both test variants via src/fixtures.
    testImplementation(project(":pdfbox-shims"))
    testImplementation(kotlin("test"))

    // Decisive battery on ART (emulator): real framework classes + the port's own AAR
    // assets through the production init path (PDFBoxResourceLoader.init(context)).
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation(kotlin("test"))
}
