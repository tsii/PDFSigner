plugins {
    id("com.android.library") version "8.13.2"
    kotlin("android") version "2.3.21"
}

// T9 — :export module: the §F5 export engine (duties D-F5-export-flat + D-F5-export-form).
//
// Consumes the engines through their seams only (T9R feed-forward, reports/T9R.md):
//  - :pdfbox — PdfBoxDocumentSource (the single D-F1-import ingestion path) hands the
//    engine document out-of-band; the port itself is the AAR behind :pdfbox's api dep;
//  - :forms — PdfBoxFormEngine.applyFieldValues re-applies DocState.fieldValues with all
//    empirically proven fill traps mitigated (NeedAppearances discipline, checkbox /AP
//    synthesis, radio /AS refresh, /D→/N mirror, OW-38 raw-/V fallback receipts);
//  - :core — the frozen contract (Exporter/DocState/FieldValue/InkStroke/FreeTextItem/
//    SignaturePlacement) — untouched, additive result types live in this module.
//
// Like :forms/:pdfbox this is a com.android.library module (the port is an AAR); the JVM
// battery runs with :pdfbox-shims providing the minimal android.* surface (T2R tier
// pattern; T9R established JVM/ART parity for this engine path — the ART rerun of this
// battery stays booked, reports/T9R.md feed-forward #6).
//
// Merge integration: see core/settings.gradle.kts INTEGRATION NOTE — module hoists to
// export/ alongside core/, forms/, pdfbox/, … (root settings.gradle.kts already carries
// this lane's include in the T3R hoist pattern).
android {
    namespace = "de.ii.pdfsigner.export"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions {
        unitTests {
            // Same tier setup as :pdfbox/:forms (T2R): shims + default-value android.*
            // stubs on the JVM tier; the real framework path is the ART battery.
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    sourceSets {
        // Shared fixture sources of :pdfbox (T0aFixtures/PortForms/TestPdfs/SpikeForms —
        // T0a authoritative set, sha256-pinned in tests) join this module's JVM battery.
        getByName("test").kotlin.srcDir("../pdfbox/src/fixtures/kotlin")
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
    // The frozen contract types (Exporter, DocState, FieldValue, InkStroke, FreeTextItem,
    // SignaturePlacement, Uri, ExportException) are this module's public API surface.
    api(project(":core"))
    // PdfBoxDocumentSource / PdfBoxDocument (engine handle, out-of-band per contract).
    api(project(":pdfbox"))
    // FillReceipt / FontResolutionEvidence appear in ExportResult's public shape, and
    // PdfBoxFormEngine is the consumed fill engine.
    api(project(":forms"))

    // JVM battery: shims provide the minimal android.* surface the port touches.
    testImplementation(project(":pdfbox-shims"))
    testImplementation(kotlin("test"))
}
