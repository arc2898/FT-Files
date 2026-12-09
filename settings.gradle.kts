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

// Build Shizuku-API (api + provider + aidl + shared) from the cloned source
// instead of consuming prebuilt artifacts, when the tree is present.
if (file("third_party/shizuku/api").exists()) {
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
