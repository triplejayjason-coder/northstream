pluginManagement {
    repositories {
        // Local Maven repo with the dependency closure, fetched with curl
        // (see ~/workspace/goat-launcher-v2/resolve-goat.py). Java networking
        // cannot do HTTPS through this sandbox's egress proxy. This repo MUST
        // stay first: every dependency must resolve from the offline closure.
        maven { url = uri("$rootDir/../../goat-launcher-v2/local-maven-repo") }
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("$rootDir/../../goat-launcher-v2/local-maven-repo") }
        google()
        mavenCentral()
    }
}
rootProject.name = "NorthStreamDiag"
include(":app")
