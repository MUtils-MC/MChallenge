plugins {
    idea
}

allprojects {
    group = properties["group"] as String
    version = properties["version"] as String
}

// Uploads Paper and Fabric jars to Modrinth, needs -PmodrinthToken
tasks.register("publishChallenge") {
    group = "publishing"
    dependsOn(":challenge-paper:modrinth", ":challenge-fabric:modrinth")
}
tasks.register("publishTimer") {
    group = "publishing"
    dependsOn(":timer-paper:modrinth", ":timer-fabric:modrinth")
}
