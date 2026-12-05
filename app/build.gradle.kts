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
        // SF-06: AppLog gates release log suppression on BuildConfig.DEBUG.
        buildConfig = true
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

// --- FR-0 harness JVM isolation (2026-12-02 reconciliation, reports/FR_REC.md) ---
// The reproduction harness (Fr78910HarnessTest, Fr11JumpHarnessTest,
// FR10HandleResizeWitnessTest) composes REAL Compose overlays in
// ComposeViews. Its pointer dispatch deterministically breaks when specific earlier
// Robolectric+Compose tests ran in the same JVM (repro trio: FR10HandleResizeWitnessTest
// + Fr3GraphSnapshotWitnessTest "recapture..." → the next AndroidComposeView composition
// attaches EMPTY, DOWN handled=false — a JVM-static Robolectric+Compose fragility, not a
// production defect: production FR-10 behaviour stays pinned in the shared-VM battery by
// FrPlaceEditWitnessTest, while the FR-10 handle-drag/pinch witness itself moves into the
// isolated fork with the harness family). The harness therefore runs in its OWN fork
// (one JVM per test class via forkEvery, so family members cannot pollute each other)
// so its fail-before pins remain deterministic evidence. Full-suite gate =
// :app:testDebugUnitTest + :app:frHarnessTest (both must pass).
//
// FR-11 fork decision (lane/fr11-harness): Fr11JumpHarnessTest joins the SAME isolated
// fork, wired identically. Rationale: it is the same harness family — the same
// openDoc/tap/pinch real-dispatch fixtures over the heavy Robolectric sandbox and
// the same source-pin pattern for composition-internal contracts. Even though it
// composes no ComposeView of its own (pure seam + source pins), it shares the
// family's JVM-static fragility profile and must stay order-independent
// fail-before evidence, so it runs in the fork instead of polluting the shared-VM
// battery (the frHarnessTest gate covers both classes).
//
// FR-10 fork decision (F2 test-isolation): Fr10HandleResizeWitnessTest is itself the
// first member of the repro trio above — it both provokes the empty-composition failure
// in later tests AND fails when scheduled after other Robolectric+Compose tests. It is
// therefore order-dependent in the shared battery and joins the SAME isolated fork in
// BOTH variants. It also pollutes Fr78910HarnessTest when both share one JVM, so the
// harness tasks fork per test class. No coverage is dropped: the class is excluded
// from the shared tasks and included in the harness tasks.
//
// Release mirror (F2 test-isolation): testReleaseUnitTest shares the same JVM-static
// fragility (unfiltered release runs were order-sensitive in this family on pristine
// e641cda; reports/SF01_PDF_BOUNDS.md), so the release battery gets the same split:
// testReleaseUnitTest excludes the family and frHarnessReleaseTest runs it in its own
// fork, wired identically to frHarnessTest.
afterEvaluate {
    val appTest = tasks.named<Test>("testDebugUnitTest")
    appTest.configure {
        exclude("de/ii/pdfsigner/Fr78910HarnessTest.class")
        exclude("de/ii/pdfsigner/Fr11JumpHarnessTest.class")
        exclude("de/ii/pdfsigner/Fr10HandleResizeWitnessTest.class")
    }
    tasks.register<Test>("frHarnessTest") {
        group = "verification"
        description = "FR-7..FR-11 reproduction harness (isolated JVM; reports/FR_REC.md, reports/FR11_HARNESS.md)"
        testClassesDirs = appTest.get().testClassesDirs
        classpath = appTest.get().classpath
        include("de/ii/pdfsigner/Fr78910HarnessTest.class")
        include("de/ii/pdfsigner/Fr11JumpHarnessTest.class")
        include("de/ii/pdfsigner/Fr10HandleResizeWitnessTest.class")
        maxHeapSize = "2g"
        forkEvery = 1
        mustRunAfter(appTest)
    }

    val appReleaseTest = tasks.named<Test>("testReleaseUnitTest")
    appReleaseTest.configure {
        exclude("de/ii/pdfsigner/Fr78910HarnessTest.class")
        exclude("de/ii/pdfsigner/Fr11JumpHarnessTest.class")
        exclude("de/ii/pdfsigner/Fr10HandleResizeWitnessTest.class")
    }
    tasks.register<Test>("frHarnessReleaseTest") {
        group = "verification"
        description = "FR-7..FR-11 reproduction harness, release variant (isolated JVM; reports/FR_REC.md, reports/FR11_HARNESS.md)"
        testClassesDirs = appReleaseTest.get().testClassesDirs
        classpath = appReleaseTest.get().classpath
        include("de/ii/pdfsigner/Fr78910HarnessTest.class")
        include("de/ii/pdfsigner/Fr11JumpHarnessTest.class")
        include("de/ii/pdfsigner/Fr10HandleResizeWitnessTest.class")
        maxHeapSize = "2g"
        forkEvery = 1
        mustRunAfter(appReleaseTest)
    }

    // P2-1 (F2 review): keep the isolated harness tasks attached to the normal test
    // lifecycle so a plain :app:testDebugUnitTest / :app:testReleaseUnitTest can never
    // silently skip the harness family.
    appTest.configure { finalizedBy(tasks.named("frHarnessTest")) }
    appReleaseTest.configure { finalizedBy(tasks.named("frHarnessReleaseTest")) }
}
