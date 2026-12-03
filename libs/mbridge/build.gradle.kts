plugins {
    `library-script`
}

version = "1.1.0"

dependencies {
    val ktorVersion: String by project
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.10.+")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.+")
    implementation("io.ktor:ktor-client-core:$ktorVersion")
    implementation("io.ktor:ktor-client-cio:$ktorVersion")
}

publishing.publications.named<MavenPublication>("maven") {
    pom {
        name.set("MBridge")
        description.set("Access MUtils API through this API")
    }
}
