// T5 — :forms module: AcroForm field engine (duties D-F2-fields + D-F2-sigfield).
//
// The engine sits on the adopted pdfbox-android port via the :pdfbox seam
// (PdfBoxDocument hands over the PDDocument out-of-band, reports/T2R.md) and maps
// AcroForm fields onto the frozen :core contract (FieldValue keyed by fully qualified
// name, PdfRect geometry in user space, SurfaceLayer.activatePen for signature fields).
// Stage-1 font evidence comes from the merged :font resolver (ThreeStageFontResolver /
// DeclaredFontStage / AcroFormDaParser, reports/T6.md); stages 2–3 stay stubbed there —
// the engine records their deferral instead of pretending a resolved font.
//
// Like :pdfbox this is a com.android.library module (the port is an AAR; JVM unit tests
// run with :pdfbox-shims providing the minimal android.* surface; the decisive ART
// battery lands with the T13 surface wiring).
//
// Merge integration: see core/settings.gradle.kts INTEGRATION NOTE — module hoists to
// forms/ alongside core/, font/, pdfbox/, pdfbox-shims/.
plugins {
    id("com.android.library") version "8.13.2"
    kotlin("android") version "2.3.21"
}

android {
    namespace = "de.ii.pdfsigner.forms"
    compileSdk = 37
    compileSdkMinor = 2

    defaultConfig {
        minSdk = 37
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    testOptions {
        unitTests {
            // Same tier setup as :pdfbox (T2R): shims + default-value android.* stubs on
            // the JVM tier; the real framework path is the ART battery (T13 wiring).
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
        }
    }

    sourceSets {
        // T2R's cross-author AcroForm fixture (TestPdfs, hand-written, engine-independent)
        // and the port-authored PortForms generator are shared test resources of :pdfbox;
        // T5 reuses them for the checkbox/radio witnesses (fixtures/out/form.pdf is still
        // the OW-22 state-less set until the T0a-fix lane lands — see reports/T5.md).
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
    // Contract types (FieldValue, PdfRect, SurfaceLayer, FontResolver evidence) and the
    // engine handle (PdfBoxDocument) appear in this module's public API.
    api(project(":core"))
    api(project(":pdfbox"))

    // Stage-1 font resolution (DeclaredFontStage, AcroFormDaParser, ThreeStageFontResolver)
    // and its Unresolved-handoff evidence types are part of the fill receipts' public shape.
    api(project(":font"))

    // JVM battery: shims provide the minimal android.* surface the port touches.
    testImplementation(project(":pdfbox-shims"))
    testImplementation(kotlin("test"))
}
