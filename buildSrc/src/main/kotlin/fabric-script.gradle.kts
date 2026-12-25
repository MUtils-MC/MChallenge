plugins {
    id("kotlin-script")
    id("net.fabricmc.fabric-loom")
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
}

// Keeps "./gradlew runServer" Paper only
tasks.matching { it.name == "runServer" }.configureEach { enabled = false }

tasks.processResources {
    val coreVersion = project.property("coreVersion") as String
    inputs.property("version", version)
    inputs.property("coreVersion", coreVersion)
    filesMatching("fabric.mod.json") { expand("version" to version, "coreVersion" to coreVersion) }
}
