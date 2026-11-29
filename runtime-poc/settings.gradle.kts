pluginManagement {
    repositories { google(); mavenCentral(); gradlePluginPortal() }
    // The first CI run could not resolve the marker artifact. Use the
    // documented Maven Central implementation coordinate at the same version.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.chaquo.python") {
                useModule("com.chaquo.python:gradle:${requested.version}")
            }
        }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "EkztractRuntimeProbe"
include(":probe")
