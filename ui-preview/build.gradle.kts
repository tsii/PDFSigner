// PDF Signer — :ui-preview (T13a debug harness, NOT shipped).
//
// Minimal Compose activity that renders one :ui screen skeleton in the master
// viewport so the ACC pass can capture matching-state renders beside the masters:
//   adb shell am start -n de.ii.pdfsigner.uipreview/.PreviewActivity \
//       --es screen S03 --es theme dark
// T13 either keeps it as the render vehicle or deletes it; it declares no
// permissions (D-N7-permissions) and depends only on :ui + activity-compose.
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "de.ii.pdfsigner.uipreview"

    compileSdk = 37
    compileSdkMinor = 2
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "de.ii.pdfsigner.uipreview"
        minSdk = 37
        targetSdk = 37
        versionCode = 1
        versionName = "0.0.0"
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
    implementation(project(":ui"))
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.core.ktx)
}
