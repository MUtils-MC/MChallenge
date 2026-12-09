plugins {
    `kotlin-script`
}

dependencies {
    val adventureVersion: String by project
    api(project(":challenge-api"))
    api("de.miraculixx:mc-commons:1.0.1") { isTransitive = false }
    compileOnly("net.kyori:adventure-api:$adventureVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.+")
    // Given by Paper and fabric-language-kotlin, used by Metrics
    compileOnly("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.+")
    compileOnly("org.slf4j:slf4j-api:2.0.17")
}

sourceSets.main {
    resources.srcDirs("$rootDir/data/")
    resources.exclude("assets/sprites/**", "language/mtimer/**")
}
