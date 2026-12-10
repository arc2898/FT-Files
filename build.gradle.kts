// FT-Files — root build file.
// AGP 9 provides built-in Kotlin support: the `org.jetbrains.kotlin.android`
// plugin must NOT be applied. The Compose Compiler plugin below aligns the
// Kotlin Gradle Plugin version (see docs/decisions/ADR-0001).
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.android.kmp.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.jetbrains.compose) apply false
}
