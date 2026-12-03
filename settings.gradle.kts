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
        google()
        mavenCentral()
    }
}

rootProject.name = "OTGMaster"
include(":app", ":libaums", ":mount-core", ":disk-engine", ":saf-provider", ":file-formats", ":app-common", ":container-app")
// OTG Master's module keeps the name :app (task names, the F-Droid recipe's gradle line and every
// script use it) and lives in otg-app/, beside container-app/. The app symlink keeps old paths,
// including F-Droid's subdir for released versions, working.
project(":app").projectDir = file("otg-app")
