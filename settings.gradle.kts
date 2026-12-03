rootProject.name = "MChallenge"

pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.fabricmc.net/")
    }
}

include(":mbridge", ":challenge-api", ":challenge-common", ":challenge-paper", ":challenge-fabric", ":challenge-dev", ":fabric-core")
project(":mbridge").projectDir = file("libs/mbridge")
project(":challenge-api").projectDir = file("libs/challenge-api")
project(":challenge-common").projectDir = file("challenge/common")
project(":challenge-paper").projectDir = file("challenge/paper")
project(":challenge-fabric").projectDir = file("challenge/fabric")
project(":challenge-dev").projectDir = file("challenge/dev")
