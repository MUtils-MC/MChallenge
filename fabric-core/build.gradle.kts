plugins {
    `fabric-script`
}

version = property("coreVersion") as String

repositories {
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
}

loom {
    splitEnvironmentSourceSets()
    mods.register("mutils_fabric_core") {
        sourceSet(sourceSets["main"])
        sourceSet(sourceSets["client"])
    }
}

// Sprites every MUtils mod uses: menus, plates and bars. The rest of data/assets/sprites belongs to the mods
tasks.named<ProcessResources>("processClientResources") {
    from("$rootDir/data/assets/sprites") {
        include("menu/**", "plate/**", "bar/**", "tooltip/**")
        into("assets/mutils/textures/gui/sprites")
    }
}

// Only for the optional Sodium mixins, players do not need it
dependencies {
    val sodiumVersion: String by project
    "clientCompileOnly"("maven.modrinth:sodium:$sodiumVersion")
}

// Other modules only see the main code by default, this also gives them the client code
configurations.consumable("full")
artifacts.add("full", tasks.jar)
