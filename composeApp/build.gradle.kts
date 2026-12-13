import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    }

    jvm("desktop")

    wasmJs {
        browser()
        binaries.executable()
    }

    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(project(":core"))
            implementation(project(":sync"))
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.datetime)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        val desktopTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.kotlinx.coroutines.core)
                implementation(libs.koin.core)
            }
        }
        val androidInstrumentedTest by getting {
            dependencies {
                implementation(libs.kotlin.test)
                implementation(libs.androidx.test.ext.junit)
                implementation(libs.androidx.test.runner)
                implementation(libs.androidx.test.uiautomator)
                implementation(project(":database"))
                implementation(libs.pdfbox.android)
            }
        }
        val desktopMain by getting {
            dependencies {
                implementation(project(":data"))
                implementation(project(":database"))
                implementation(project(":pdf"))
                implementation(compose.desktop.currentOs)
            }
        }
        androidMain.dependencies {
            implementation(compose.preview)
            implementation(libs.androidx.activity.compose)
            implementation(project(":data"))
            implementation(project(":database"))
            implementation(project(":pdf"))
        }
        wasmJsMain.dependencies {
            implementation(project(":pdf"))
        }
    }
}

android {
    namespace = "com.pagewise.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "com.pagewise.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = 1
        versionName = "0.1.0"
        // The Android emulator job drives the reader with real touch events (PW-063).
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildTypes {
        getByName("release") { isMinifyEnabled = false }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

compose.desktop {
    application {
        mainClass = "com.pagewise.app.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Dmg) // macOS first; Msi/Deb later
            packageName = "Pagewise"
            // Ktor's Java engine needs java.net.http, which jlink omits by default.
            modules("java.net.http", "java.sql", "jdk.unsupported")
            // jpackage rejects a leading-zero major version on macOS; the
            // marketing version stays v0.1.0 (Settings > About), the DMG
            // metadata carries 1.0.0 until v1 ships.
            packageVersion = "1.0.0"
        }
    }
}
