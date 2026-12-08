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
    // XmlPullParser (same implementation Android bundles) for identical
    // JVM/Android parsing behaviour — see OfficeParser KDoc.
    implementation(libs.kxml)
    testImplementation(libs.junit)
}
