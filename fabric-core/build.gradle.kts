plugins {
    `fabric-script`
}

loom {
    splitEnvironmentSourceSets()
    mods.register("mutils_fabric_core") {
        sourceSet(sourceSets["main"])
        sourceSet(sourceSets["client"])
    }
}

// Other modules only see the main code by default, this also gives them the client code
configurations.consumable("full")
artifacts.add("full", tasks.jar)
