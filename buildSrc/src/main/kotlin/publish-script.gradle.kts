import dex.plugins.outlet.v2.util.ReleaseType

plugins {
    id("com.modrinth.minotaur")
    id("io.github.dexman545.outlet")
}

outlet.allowedReleaseTypes = setOf(ReleaseType.RELEASE)

// MTimer sets own version after this script, so it is read late
modrinth {
    token.set(properties["modrinthToken"] as? String ?: "")
    versionNumber.set(provider { version.toString() })
    versionType.set(properties["publishState"] as String)
    changelog.set(properties["changelog"] as String)
}
