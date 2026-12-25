plugins {
    `fabric-script`
    `publish-script`
}

version = property("timerVersion") as String
base.archivesName = "MTimer-Fabric"

repositories {
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
}

loom {
    splitEnvironmentSourceSets()
    mods.register("mtimer") {
        sourceSet(sourceSets["main"])
        sourceSet(sourceSets["client"])
    }
    runs.register("fabricServer") { server() }
    runs.register("fabricClient") { client() }
}

tasks.named<ProcessResources>("processClientResources") {
    from("$rootDir/data/assets/sprites/timer") { into("assets/mtimer/textures/gui/sprites") }
}

fabricApi.configureTests {
    createSourceSet = true
    modId = "mtimer_test"
    eula = true
}

dependencies {
    val adventurePlatformVersion: String by project
    implementation(include("net.kyori:adventure-platform-fabric:$adventurePlatformVersion")!!)
    implementation(include("de.miraculixx:mc-commons:1.0.1")!!)
    implementation(include("org.yaml:snakeyaml:2.2")!!)

    implementation(include(project(":fabric-core"))!!)
    "clientCompileOnly"(project(":fabric-core", "full"))
    "gametestCompileOnly"(project(":fabric-core", "full"))
    implementation(include(project(":timer-common"))!!)
    implementation(include(project(":timer-api"))!!)

    // Dev runs and tests also load MChallenge, to see both mods synced
    localRuntime(project(":challenge-fabric"))
    localRuntime(project(":challenge-dev"))
    "gametestCompileOnly"(project(":challenge-fabric"))
    "gametestCompileOnly"(project(":challenge-common"))
    "gametestCompileOnly"(project(":challenge-api"))
    if (providers.gradleProperty("sodium").isPresent) localRuntime("maven.modrinth:sodium:${property("sodiumVersion")}")
}

modrinth {
    projectId.set(properties["timerModrinthProjectId"] as String)
    uploadFile.set(tasks.jar)
    versionName = "MTimer Fabric - $version"
    versionNumber.set(provider { "$version-fabric" })
    versionType.set(properties["fabricPublishState"] as String)
    environment.set("server_only_client_optional")
    changelog = properties["timerChangelog"] as String
    outlet.mcVersionRange = properties["fabricSupportedVersions"] as String
    gameVersions.addAll(outlet.mcVersions())
    loaders.addAll("fabric", "quilt")
    dependencies {
        required.project("fabric-api")
        required.project("fabric-language-kotlin")
    }
}
