rootProject.name = "MChallenge"

pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://papermc.io/repo/repository/maven-public/")
    }
    repositories {
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/")
    }
}

include(":mbridge", ":challenge-api", ":challenge-common", ":challenge-fabric", ":fabric-core")
project(":mbridge").projectDir = file("libs/mbridge")
project(":challenge-api").projectDir = file("libs/challenge-api")
project(":challenge-common").projectDir = file("challenge/common")
project(":challenge-fabric").projectDir = file("challenge/fabric")
