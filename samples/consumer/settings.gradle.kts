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
        mavenCentral()
        google()
    }
}

rootProject.name = "ergo-consumer-smoke"
include(":app")
includeBuild("../..") {
    dependencySubstitution {
        substitute(module("com.ergonomics:kmp-ergo-core")).using(project(":shared"))
    }
}
