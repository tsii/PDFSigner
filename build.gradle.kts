// PDF Signer — root build script (T1 scaffold).
// Plugin versions are centralised in gradle/libs.versions.toml.
plugins {
    alias(libs.plugins.android.application) apply false
    // T3: pins com.android.library 8.13.2 on the root classpath with a KNOWN version so
    // the :pdfbox engine module (standalone T2R script, pins the same version) can join
    // this build unchanged (same resolution rule as :core below).
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    // T3R: puts org.jetbrains.kotlin.jvm 2.3.21 on the root build's classpath with a
    // KNOWN version, so the :core contract module (standalone T0b script, pins the same
    // version) can join this build unchanged ("unknown version" resolution error otherwise).
    alias(libs.plugins.kotlin.jvm) apply false
}
