plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvm()
    wasmJs {
        browser()
        binaries.library()
    }
    androidTarget {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }

    sourceSets {
        commonMain.dependencies {
            implementation(project(":core"))
            implementation(libs.kotlinx.coroutines.core)
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
        jvmMain.dependencies {
            implementation(libs.pdfbox)
        }
        androidMain.dependencies {
            // Text layer only; rendering stays on the built-in PdfRenderer (ADR-0004).
            implementation(libs.pdfbox.android)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        jvmTest.dependencies {
            implementation(libs.pdfbox)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
    }
}

android {
    namespace = "com.pagewise.pdf"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = 1
    defaultConfig { minSdk = libs.versions.android.minSdk.get().toInt() }
}

// Failure messages matter in CI logs: without them a red run only says "AssertionError".
tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        // The stress test prints its timings; keep them in the CI log (PW-044).
        showStandardStreams = true
    }
}
