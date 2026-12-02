plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("net.fabricmc.fabric-loom") version "1.17.21"
}

group = "de.miraculixx"
version = rootProject.version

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
    val gameVersion: String by project
    val fabricLoaderVersion: String by project
    val fabricApiVersion: String by project
    val fabricKotlinVersion: String by project

    minecraft("com.mojang:minecraft:$gameVersion")
    implementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    implementation("net.fabricmc:fabric-language-kotlin:$fabricKotlinVersion")

    implementation(include(project(":fabric-core"))!!)
    implementation(include(project(":challenge-common"))!!)
    implementation(include(project(":challenge-api"))!!)
    implementation(include(project(":mbridge"))!!)
}

kotlin {
    jvmToolchain(25)
}

// Keeps "./gradlew runServer" Paper only
tasks.matching { it.name == "runServer" }.configureEach { enabled = false }

tasks.processResources {
    inputs.property("version", version)
    filesMatching("fabric.mod.json") { expand("version" to version) }
}
