// PDF Signer — app module (T1 scaffold).
//
// Scope of this module at T1: Compose activity hosting an AndroidView-embedded
// empty custom View (the future document surface). No PDF library yet.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "de.ii.pdfsigner"
    compileSdk = 37
    // The current stable Android platform package is "platforms;android-37.2"
    // (Android 17.2 line, AndroidVersion.ApiLevel=37.2 in its source.properties;
    // channel=stable, rev 2 in Google's repository2-3.xml on 2026-11-29).
    compileSdkMinor = 2
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "de.ii.pdfsigner"
        // minSdk == targetSdk == compileSdk major: the app targets current
        // stable Android only (client directive; GrapheneOS on Pixel hardware).
        minSdk = 37
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        // T3 ART witnesses (real PdfRenderer + real multipage.pdf on the emulator).
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // No shrinking at scaffold stage; revisit when the feature set is final.
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    androidResources {
        // Derive the per-app language list (locale_config) from res/values-* folders.
        generateLocaleConfig = true
    }

    testOptions {
        unitTests {
            // T3R Robolectric note: app resources stay OFF for the JVM tests — the merged
            // unit-test manifest carries minSdk 37, which Robolectric's sandbox (max 36,
            // Java-21-gated; 34 otherwise) refuses to parse with resources included.
            // The UI-level tests construct DocumentSurface directly and need no app
            // resources; resource-dependent checks run on the emulator/instrumentation.
            isIncludeAndroidResources = false
        }
    }
}

// Unit tests run Robolectric (heavy sandbox state) AND byte-accurate LRU fixtures with
// 2×16 MiB tiles (TileCacheTest) on one shared worker JVM — the Gradle default heap
// makes that flaky (T8 saw a spurious OOM in an untouched, previously green test).
tasks.withType<Test>().configureEach {
    maxHeapSize = "2g"
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // T3R: cross-lane contract (DocState, TileSource, Geometry — PDF user space).
    implementation(project(":core"))
    // T3: the adopted PDFBox Android engine (T2R) — document open + page geometry.
    implementation(project(":pdfbox"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    debugImplementation(libs.androidx.compose.ui.tooling)

    // T4b: the T4a stroke math (`ink/`) via the composite build (see settings.gradle.kts
    // includeBuild("ink")); substituted on the `de.pdfsigner:ink` coordinate. The
    // T0b DocState contract is NOT a composite coordinate here — T3R hoisted it into
    // the root build as `project(":core")` (see the implementation dep above).
    implementation("de.pdfsigner:ink")

    // T4b connected tests: androidx.test runner/ext-junit/core.
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)

    // T3R witnesses: JUnit4 for the pure-JVM surface math tests; Robolectric 4.17
    // (resolved via Maven coordinates — no local jar hunting) for the UI-level
    // fling/page-jump witness on the fake page provider.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")

    // T3 ART witnesses on the emulator: the REAL platform PdfRenderer + real multipage.pdf
    // (Robolectric has no PdfRenderer implementation — native methods only). Mirrors the
    // :pdfbox module's androidTest setup.
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation(kotlin("test"))
    // T7 (D-F4-freetext): the free-text engine for the test-only tap hook + Robolectric
    // tap-type witness; T13 wires the production UI affordances and the surface routing.
    testImplementation(project(":freetext"))

    // T10 (D-F5-share): the export engine behind the save/share facade (PdfBoxExporter
    // via :export's api seam :core/:pdfbox/:forms — no new external dependency).
    implementation(project(":export"))

    // T13 (wiring): the ACCEPTED M3 chrome (:ui, T13a) the app consumes with real state.
    implementation(project(":ui"))
    // T13 Phase B: the AcroForm forms engine (D-F2) — field enumeration + tap routing.
    implementation(project(":forms"))
    // T13 Phase B: the free-text engine (D-F4) — tap-to-place + edit through the seam.
    implementation(project(":freetext"))
    // T13 Phase C: the session persistence engine (D-F6) — WIP survives cold restarts.
    implementation(project(":session"))
}
