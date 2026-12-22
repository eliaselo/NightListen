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
        // Only the NewPipe project's own libraries may come from JitPack.
        maven(url = "https://jitpack.io") {
            content { includeGroupByRegex("(?i)com\\.github\\.teamnewpipe.*") }
        }
    }
}
rootProject.name = "NightListen"
include(":app")
