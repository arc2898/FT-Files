// FT-Files portable storage core: provider contract + real-filesystem provider.
// Pure JVM (no Android APIs) so both the Android app and the Windows desktop app
// can share it. Android-specific providers (SAF, MediaStore, Shizuku, USB) live
// in :core:storage.
plugins {
    alias(libs.plugins.kotlin.jvm)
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
    implementation(project(":core:model"))
    implementation(libs.kotlinx.coroutines.core)

    testImplementation(libs.junit)
}
