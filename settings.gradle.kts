pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "FT-Files"

// Prefer a local Shizuku source checkout as a composite build when available.
// Without that checkout, the pinned published artifacts in the version catalog
// are used by the Android application.
// -PftSkipShizukuComposite forces the published artifacts (useful when the local
// checkout's AGP differs from this project's pinned AGP).
if (file("third_party/shizuku/api").exists() && !providers.gradleProperty("ftSkipShizukuComposite").isPresent) {
    includeBuild("third_party/shizuku/api")
}

include(":apps:android")
include(":apps:desktop")
include(":tools:benchmark")
include(":core:model")
include(":core:designsystem")
include(":core:storage")
include(":core:storage-core")
include(":engines:archive")
include(":engines:partitions")
include(":engines:office")
