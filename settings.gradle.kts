rootProject.name = "Peace"

pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

include(":peace-analytics")
include(":sample:app:androidApp")
include(":sample:app:desktopApp")
include(":sample:app:shared")
include(":sample:app:webApp")
include(":sample:core")
include(":sample:server")
include(":peace")
include(":peace-components")
include(":peace-core")
include(":peace-components-core")
include(":peace-creator")
include(":peace-components-creator")
