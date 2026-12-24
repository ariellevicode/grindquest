pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "grindquest"

include(":core", ":ui", ":android-common", ":phone", ":watch", ":desktop")
