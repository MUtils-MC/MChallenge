plugins {
    `fabric-script`
}

// Never shipped. A client without our mods, and a helper that lets it join LAN worlds
loom {
    runs.register("vanillaClient") {
        client()
        programArgs("--username", "Vanilla")
    }
}

dependencies {
    compileOnly(project(":challenge-fabric"))
}
