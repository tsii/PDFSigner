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

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    // T3R: cross-lane contract (DocState, TileSource, Geometry — PDF user space).
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    debugImplementation(libs.androidx.compose.ui.tooling)

    // T3R witnesses: JUnit4 for the pure-JVM surface math tests; Robolectric 4.17
    // (resolved via Maven coordinates — no local jar hunting) for the UI-level
    // fling/page-jump witness on the fake page provider.
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.17")
}
