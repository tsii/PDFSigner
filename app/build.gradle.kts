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
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    debugImplementation(libs.androidx.compose.ui.tooling)

    // Composite-build coordinates (see settings.gradle.kts includeBuild):
    //   `core` build "pdfsigner-contract", subproject `:core` -> DocState contract (T0b)
    //   `ink` build "ink", root project (group de.pdfsigner)    -> stroke math (T4a)
    implementation("pdfsigner-contract:core")
    implementation("de.pdfsigner:ink")

    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.core)
}
