pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
}
dependencyResolutionManagement {
    repositories { google(); mavenCentral() }
}
rootProject.name = "Spotlight"
include(":app")
// Fernbedienung fürs Handy: steuert die App auf dem Stick über ihre HTTP-Schnittstelle
include(":handy")
