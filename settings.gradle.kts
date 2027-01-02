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

rootProject.name = "WanbanApps"
include(":sdk")
include(":apps:maze")
include(":apps:plane")
include(":apps:rhythmcatch")
include(":apps:ironoutpost")
include(":apps:petrush")
include(":apps:hexwar")
include(":apps:kitchenclash")
include(":apps:hextris")
include(":apps:embertrain")
include(":apps:dianbing")
include(":apps:etching")
include(":apps:hextd")
include(":apps:memorywarehouse")
include(":apps:frozenwinter")
include(":apps:zizhenmozhan")
include(":apps:cavetreasure")
include(":apps:doudizhu")
include(":apps:bombyard")
