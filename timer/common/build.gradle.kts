plugins {
    `kotlin-script`
}

version = property("timerVersion") as String

dependencies {
    val adventureVersion: String by project
    api("de.miraculixx:mc-commons:1.0.1") { isTransitive = false }
    compileOnly("net.kyori:adventure-api:$adventureVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.+")
    testImplementation("net.kyori:adventure-api:$adventureVersion")
    testImplementation("net.kyori:adventure-text-minimessage:$adventureVersion")
    testImplementation("net.kyori:adventure-text-serializer-plain:$adventureVersion")
}

sourceSets.main {
    resources.srcDir("$rootDir/data/")
    resources.include("language/mtimer/**")
}
