import dex.plugins.outlet.v2.util.ReleaseType
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import net.minecrell.pluginyml.bukkit.BukkitPluginDescription
import net.minecrell.pluginyml.paper.PaperPluginDescription

plugins {
    `paper-script`
    id("com.modrinth.minotaur")
    id("io.github.dexman545.outlet")
}

version = property("timerVersion") as String
description = "MUtils Timer - Stop your time or use it as a countdown. Personal Timers, Goals, Rules and more!"
base.archivesName = "MTimer"

dependencies {
    library(kotlin("stdlib"))
    library("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.+")
    library("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.+")

    implementation("de.miraculixx:mc-commons:1.0.1")
    implementation("de.miraculixx:kpaper-light:1.2.2")
    implementation("dev.jorel:commandapi-paper-shade:12.1.0")
    implementation("dev.jorel:commandapi-kotlin-paper:12.1.0")
    components.withModule("dev.jorel:commandapi-paper-shade") {
        withVariant("shadowRuntimeElements") { withDependencies { clear() } }
    }

    implementation(project(":timer-api"))
    implementation(project(":timer-common"))
    // Comes from MChallenge itself (joinClasspath), a second copy would be a different class
    compileOnly(project(":challenge-api"))
}

tasks {
    shadowJar {
        relocate("dev.jorel.commandapi", "de.miraculixx.mtimer.commandapi")
    }
    named("generatePaperPluginDescription") {
        val librariesJson = layout.buildDirectory.file("generated/plugin-yml/Paper/paper-libraries.json")
        doLast {
            val file = librariesJson.get().asFile
            if (!file.exists()) return@doLast
            @Suppress("UNCHECKED_CAST")
            val parsed = JsonSlurper().parse(file) as MutableMap<String, Any>
            @Suppress("UNCHECKED_CAST")
            val repositories = parsed["repositories"] as? Map<String, String> ?: emptyMap()
            parsed["repositories"] = repositories.filterValues { it.startsWith("http") }
            file.writeText(JsonOutput.toJson(parsed))
        }
    }
}

paper {
    name = "Timer"
    main = "de.miraculixx.mtimer.MTimer"
    bootstrapper = "de.miraculixx.mtimer.TimerBootstrapper"
    loader = "de.miraculixx.mtimer.TimerLoader"
    generateLibrariesJson = true
    website = "https://mutils.net"
    authors = listOf("Miraculixx")
    apiVersion = "1.21"
    load = BukkitPluginDescription.PluginLoadOrder.STARTUP

    serverDependencies {
        register("MChallenge") {
            required = false
            joinClasspath = true
            load = PaperPluginDescription.RelativeLoadOrder.BEFORE
        }
    }
}

modrinth {
    projectId.set("timer")
    versionNumber.set(version as String)
    versionType.set(properties["publishState"] as String)
    token.set(properties["modrinthToken"] as? String ?: "")
    uploadFile.set(tasks.shadowJar)
    versionName = "MTimer - $version"
    outlet.mcVersionRange = properties["supportedVersions"] as String
    outlet.allowedReleaseTypes = setOf(ReleaseType.RELEASE)
    gameVersions.addAll(outlet.mcVersions())
    loaders.addAll(listOf("paper", "purpur"))
    changelog = "- Moved into the MUtils repository, syncs with MChallenge without a setting"
}
