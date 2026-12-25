pluginManagement {
    repositories {
        google()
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

rootProject.name = "SenseScan"

include(":guidance-core")
include(":feedback-android")
include(":scanner-android")
include(":ui-android")
include(":app")
include(":sample-host")
