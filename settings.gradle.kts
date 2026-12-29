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
        // The engine of the natural voices is only published on its GitHub page.
        ivy(url = "https://github.com/k2-fsa/sherpa-onnx/releases/download") {
            patternLayout { artifact("v[revision]/[module]-[revision].[ext]") }
            metadataSources { artifact() }
            content { includeGroup("com.github.k2-fsa") }
        }
    }
}
rootProject.name = "NightListen"
include(":app")
