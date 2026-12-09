plugins {
    `kotlin-dsl`
}

repositories {
    mavenCentral()
    gradlePluginPortal()
    maven("https://maven.fabricmc.net/")
    maven("https://repo.papermc.io/repository/maven-public/")
}

dependencies {
    fun pluginDep(id: String, version: String) = "$id:$id.gradle.plugin:$version"
    val kotlinVersion = "2.3.21"

    implementation(kotlin("gradle-plugin", kotlinVersion))
    implementation(pluginDep("org.jetbrains.kotlin.plugin.serialization", kotlinVersion))

    // Fabric
    implementation("net.fabricmc:fabric-loom:1.17.21")

    // Paper
    implementation(pluginDep("io.papermc.paperweight.userdev", "2.0.0-beta.21"))
    implementation(pluginDep("xyz.jpenilla.run-paper", "2.3.0"))
    implementation(pluginDep("net.minecrell.plugin-yml.paper", "0.6.0"))
    implementation(pluginDep("com.gradleup.shadow", "9.2.2"))

    // Publishing
    implementation(pluginDep("com.modrinth.minotaur", "2.+"))
    implementation(pluginDep("io.github.dexman545.outlet", "1.8.0"))
}
