pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        // Google's mirror of Maven Central first: Central rate-limits shared CI and sandbox IPs (HTTP 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Google's mirror of Maven Central first: Central rate-limits shared CI and sandbox IPs (HTTP 429).
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}
rootProject.name = "lvl"

include(":app")
include(":core:model", ":core:stats", ":core:data", ":core:designsystem", ":core:health", ":core:speech")
include(":feature:today", ":feature:train", ":feature:session", ":feature:hunter", ":feature:onboarding", ":feature:settings")
include(":game", ":game:core")
