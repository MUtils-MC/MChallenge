plugins {
    kotlin("jvm")
    kotlin("plugin.serialization")
    id("net.fabricmc.fabric-loom") version "1.17.21"
}

group = "de.miraculixx"
version = rootProject.version

dependencies {
    val gameVersion: String by project
    val fabricLoaderVersion: String by project
    val fabricApiVersion: String by project
    val fabricKotlinVersion: String by project

    minecraft("com.mojang:minecraft:$gameVersion")
    implementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    implementation("net.fabricmc:fabric-language-kotlin:$fabricKotlinVersion")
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
