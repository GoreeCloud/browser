pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // The official engine builds. Nothing else may come from here.
        maven("https://maven.mozilla.org/maven2/") { content { includeGroup("org.mozilla.geckoview") } }
    }
}
rootProject.name = "Browser"
include(":app")
// GoreeCloud UI, pinned as a git submodule. Never edited here.
include(":gc-ui-compose")
project(":gc-ui-compose").projectDir = file("../third_party/gc-ui/android/material3-expressive/gc-ui-compose")
