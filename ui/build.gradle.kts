// PDF Signer — :ui module (T13a: Material 3 theme + app chrome per the approved screen masters).
//
// Pure Compose library: colour/type/shape tokens measured from docs/design/*.svg
// (412×916 dp, light + dark), the chrome composables (top bar variants, page band,
// S02 bottom bar, sheet container, export/share dialog, pen sheet scaffolding,
// overflow menu) and screen skeletons S01–S07 + S04b. No PDF, ink or form logic
// lives here — T13 wires this module into the app.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "de.ii.pdfsigner.ui"

    // Same platform as the T1 app module so that merging this lane is a no-op.
    compileSdk = 37
    compileSdkMinor = 2
    buildToolsVersion = "37.0.0"

    defaultConfig {
        minSdk = 37
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))

    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
}
