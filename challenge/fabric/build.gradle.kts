plugins {
    `fabric-script`
    `publish-script`
}

base.archivesName = "MChallenge-Fabric"

repositories {
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
}

loom {
    splitEnvironmentSourceSets()
    mods.register("mchallenge") {
        sourceSet(sourceSets["main"])
        sourceSet(sourceSets["client"])
    }
    runs.register("fabricServer") { server() }
    runs.register("fabricClient") {
        client()
        programArgs("--username", "Player")
    }
    runs.register("fabricClient2") {
        client()
        programArgs("--username", "Player2")
    }
}

// "runGameTest" without a window, "runClientGameTest" opens the game
fabricApi.configureTests {
    createSourceSet = true
    modId = "mchallenge_test"
    eula = true
}

// "-Pchallenge=LOW_VISION,HP_DRAIN" only runs the test groups of these challenges, see ChallengeTestGroup
providers.gradleProperty("challenge").orNull?.let { only ->
    tasks.withType<JavaExec>().configureEach { systemProperty("mchallenge.test", only) }
}
// "-Pcore" only runs the core tests (login, menu, packets) and skips all challenge groups, for changes of the UI
if (providers.gradleProperty("core").isPresent) tasks.withType<JavaExec>().configureEach { systemProperty("mchallenge.test.core", true) }

// Shared sprites are packed by fabric-core under "mutils", the ones of MTimer by MTimer
val sharedSprites = listOf("menu/**", "plate/**", "bar/**", "tooltip/**", "timer/**")
tasks.named<ProcessResources>("processClientResources") {
    from("$rootDir/data/assets/sprites") {
        exclude(sharedSprites)
        into("assets/mchallenge/textures/gui/sprites")
    }
}

// Kotlin itself is provided by fabric-language-kotlin
val bundled: Configuration by configurations.creating {
    isCanBeConsumed = false
    exclude("org.jetbrains.kotlin")
    exclude("org.jetbrains.kotlinx")
    exclude("org.slf4j")
    exclude("org.jetbrains", "annotations")
}

dependencies {
    val adventurePlatformVersion: String by project
    val ktorVersion: String by project
    bundled("io.ktor:ktor-client-core-jvm:$ktorVersion")
    bundled("io.ktor:ktor-client-cio-jvm:$ktorVersion")
    bundled.incoming.resolutionResult.allComponents.forEach { component ->
        (component.id as? ModuleComponentIdentifier)?.takeIf { it.module.endsWith("-jvm") }?.let { include("${it.group}:${it.module}:${it.version}") }
    }

    implementation(include("net.kyori:adventure-platform-fabric:$adventurePlatformVersion")!!)
    include("de.miraculixx:mc-commons:1.0.1")
    implementation(include("org.yaml:snakeyaml:2.2")!!)

    implementation(include(project(":fabric-core"))!!)
    "clientCompileOnly"(project(":fabric-core", "full"))
    "gametestCompileOnly"(project(":fabric-core", "full"))
    implementation(include(project(":challenge-common"))!!)
    implementation(include(project(":challenge-api"))!!)
    implementation(include(project(":mbridge"))!!)
    localRuntime(project(":challenge-dev"))
    // "-Psodium" runs the game and the tests with Sodium
    if (providers.gradleProperty("sodium").isPresent) localRuntime("maven.modrinth:sodium:${property("sodiumVersion")}")
}

// "runFabricClient" and "runFabricClient2" also load MTimer, to try both mods together. Game tests stay without it
val timerRuntime: Configuration by configurations.creating {
    isCanBeConsumed = false
    isTransitive = false
}
dependencies { timerRuntime(project(":timer-fabric")) }
tasks.matching { it.name == "runFabricClient" || it.name == "runFabricClient2" }.configureEach { (this as JavaExec).classpath(timerRuntime) }

modrinth {
    projectId.set(properties["modrinthProjectId"] as String)
    uploadFile.set(tasks.jar)
    versionName = "MChallenge Fabric - $version"
    versionNumber.set(provider { "$version-fabric" })
    versionType.set(properties["fabricPublishState"] as String)
    environment.set("server_only_client_optional")
    outlet.mcVersionRange = properties["fabricSupportedVersions"] as String
    gameVersions.addAll(outlet.mcVersions())
    loaders.addAll("fabric", "quilt")
    dependencies {
        required.project("fabric-api")
        required.project("fabric-language-kotlin")
    }
}
