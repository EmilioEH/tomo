pluginManagement {
    val coreOnly = providers.gradleProperty("tomo.coreOnly").orNull?.toBoolean() == true
    repositories {
        if (!coreOnly) {
            google {
                content {
                    includeGroupByRegex("com\\.android.*")
                    includeGroupByRegex("com\\.google.*")
                    includeGroupByRegex("androidx.*")
                }
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

val coreOnly = providers.gradleProperty("tomo.coreOnly").orNull?.toBoolean() == true

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (!coreOnly) {
            google()
        }
        mavenCentral()
    }
}

rootProject.name = "tomo"

include(
    ":core:contracts",
    ":core:fakes",
    ":core:profiles",
    ":core:midi",
    ":core:audio",
)

if (!coreOnly) {
    include(
        ":data:midi",
        ":data:storage",
        ":data:audio",
        ":app",
    )
}
