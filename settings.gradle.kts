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

rootProject.name = "FemexFut"

include(":backend")
// include(":shared")     // Requires Android SDK — enable when needed
// include(":androidApp") // Requires Android SDK — enable when needed
