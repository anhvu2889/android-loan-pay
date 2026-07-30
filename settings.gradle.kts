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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Loan Pay"
// ARCH: module graph is enforced here and in each module's dependency block —
// :domain is pure Kotlin (zero Android imports), :data implements its interfaces,
// :feature-kit holds the design system + cross-feature contracts, feature modules
// never depend on each other, and :app is the composition root that sees everything.
include(":app")
include(":domain")
include(":data")
include(":feature-kit")
include(":feature-loans")
include(":feature-payment")
include(":feature-support")
include(":feature-auth")
 