// FT-Files Desktop (Windows) — Compose Multiplatform on the JVM.
//
// Shares Kotlin Multiplatform domain models and Compose UI with Android.
// Platform-specific storage, media, drive and window integration remains here.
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
    implementation(project(":core:designsystem"))
    implementation(project(":core:storage-core"))
    implementation(project(":engines:archive"))
    implementation(project(":engines:partitions"))
    implementation(project(":engines:office"))

    implementation(libs.kotlinx.coroutines.swing)
    testImplementation(libs.junit)
}

compose.desktop {
    application {
        mainClass = "com.ftfiles.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Deb, TargetFormat.Rpm)
            packageName = "FT-Files"
            packageVersion = "0.5.0"
            description = "FT-Files for Windows — storage workstation"
            vendor = "arc2898"
        }
    }
}

// Resolve project-relative assets (app icon) when running from Gradle.
tasks.withType<org.gradle.api.tasks.JavaExec>().configureEach {
    workingDir = rootDir
}
