// JVM benchmark harness for the shared storage layer. Runs real operations on a
// real directory and prints medians. Explorer/robocopy baselines are compared
// manually with identical inputs (see docs/performance/BENCHMARKS.md).
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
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

application {
    mainClass = "com.ftfiles.tools.benchmark.BenchmarkKt"
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":core:storage-core"))
    implementation(libs.kotlinx.coroutines.core)
}
