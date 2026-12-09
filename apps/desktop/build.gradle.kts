// FT-Files Desktop (Windows) — Compose Multiplatform on the JVM.
//
// Shares pure-Kotlin code with the Android app:
//   :core:model, :core:storage-core, :engines:* (archive, partitions, office)
// and compiles the same Compose design-system sources from :core:designsystem
// (they contain no Android APIs). Android-only modules (:app, :core:storage)
// are not dependencies of this module.
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.jetbrains.compose)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
    sourceSets["main"].kotlin.srcDir("../../core/designsystem/src/main/kotlin")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.foundation)
    implementation(compose.ui)
    implementation(compose.animation)

    implementation(project(":core:model"))
    implementation(project(":core:storage-core"))
    implementation(project(":engines:archive"))
    implementation(project(":engines:partitions"))
    implementation(project(":engines:office"))

    implementation(libs.kotlinx.coroutines.swing)
}

compose.desktop {
    application {
        mainClass = "com.ftfiles.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "FT-Files"
            packageVersion = "0.4.0"
            description = "FT-Files for Windows — storage workstation"
            vendor = "arc2898"
        }
    }
}
