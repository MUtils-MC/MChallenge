plugins {
    `fabric-script`
}

loom {
    splitEnvironmentSourceSets()
    mods.register("mchallenge") {
        sourceSet(sourceSets["main"])
        sourceSet(sourceSets["client"])
    }
    runs.register("fabricServer") { server() }
    runs.register("fabricClient") { client() }
}

dependencies {
    val adventurePlatformVersion: String by project
    implementation(include("net.kyori:adventure-platform-fabric:$adventurePlatformVersion")!!)
    include("de.miraculixx:mc-commons:1.0.1")
    implementation(include("org.yaml:snakeyaml:2.2")!!)

    implementation(include(project(":fabric-core"))!!)
    implementation(include(project(":challenge-common"))!!)
    implementation(include(project(":challenge-api"))!!)
    implementation(include(project(":mbridge"))!!)
}
