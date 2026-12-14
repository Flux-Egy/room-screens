pluginManagement {
    repositories {
        google()
        maven(url = "https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        maven(url = "https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}

rootProject.name = "room-screens"

include(
    ":app",
    ":core-spatial",
    ":render-gl",
    ":input-camera",
    ":input-hand",
    ":input-gaze",
    ":input-pad",
    ":content-web",
    ":content-media",
    ":content-mirror",
    ":content-remote",
    ":environments",
    ":games",
    ":capability",
    ":test-harness",
)
