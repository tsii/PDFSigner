// T0b — :core contract module (JVM-only Kotlin, no Android dependencies).
//
// Cross-lane contract freeze for T2–T11: DocState, fill-content models, versioned session
// schema, and the surface/pdf/form/export interfaces. Declarations only — no
// implementations. Each declaration's KDoc names the duty ID(s) it serves
// (docs/DUTY_LEDGER.md). Kotlin version pinned to the project-wide 2.3.21
// (see T1 version rationale in reports/T1.md).
plugins {
    kotlin("jvm") version "2.3.21"
}

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(kotlin("test"))
}
