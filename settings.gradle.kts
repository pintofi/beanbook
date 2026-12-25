pluginManagement {
    // Android Gradle plugin 9.2 bundles an R8 that cannot read Kotlin 2.5 metadata, and Chaquopy holds the plugin
    // at 9.2. Drop this pin when the plugin's own R8 reads the Kotlin version in gradle/libs.versions.toml.
    buildscript {
        repositories { google() }
        dependencies { classpath("com.android.tools:r8:9.4.38") }
    }
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

rootProject.name = "beancount-android"

// Only modules with real content exist: an empty module is a placeholder, and placeholders
// are not wanted.
include(":core-domain")     // pure Kotlin, holds the data invariants
include(":core-data")      // workspace layout and project files
include(":core-engine")     // EngineClient boundary + flavor policy types
include(":engine-local")    // Chaquopy + Beancount/Fava, loopback server
include(":engine-remote")   // hardened HTTPS client for a self-hosted Fava
include(":scanner")         // OpenCV document detection, page pipeline
include(":app")             // Compose shell, play/expert flavors
include(":benchmark")      // on-device timings of the release-like build; ships in no APK
