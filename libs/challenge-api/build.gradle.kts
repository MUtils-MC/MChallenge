plugins {
    `library-script`
}

version = "1.6.0"

dependencies {
    val adventureVersion: String by project
    compileOnly("net.kyori:adventure-api:$adventureVersion")
    compileOnly("net.kyori:adventure-text-serializer-gson:$adventureVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.+")
}

publishing.publications.named<MavenPublication>("maven") {
    pom {
        name.set("MChallenge-API")
        description.set("Access MChallenge through this API")
    }
}
