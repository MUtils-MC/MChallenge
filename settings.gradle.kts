rootProject.name = "MChallenge"

pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.fabricmc.net/")
    }
}

include(":mbridge", ":challenge-api", ":timer-api", ":challenge-common", ":challenge-paper", ":challenge-fabric", ":challenge-dev", ":fabric-core")
include(":timer-common", ":timer-paper", ":timer-fabric")
project(":mbridge").projectDir = file("libs/mbridge")
project(":challenge-api").projectDir = file("libs/challenge-api")
project(":timer-api").projectDir = file("libs/timer-api")
project(":challenge-common").projectDir = file("challenge/common")
project(":challenge-paper").projectDir = file("challenge/paper")
project(":challenge-fabric").projectDir = file("challenge/fabric")
project(":challenge-dev").projectDir = file("challenge/dev")
project(":timer-common").projectDir = file("timer/common")
project(":timer-paper").projectDir = file("timer/paper")
project(":timer-fabric").projectDir = file("timer/fabric")
