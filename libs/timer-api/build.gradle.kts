plugins {
    `library-script`
}

version = "1.2.0"

publishing.publications.named<MavenPublication>("maven") {
    pom {
        name.set("MUtils-Timer-API")
        description.set("Access the MUtils-Timer through this API")
    }
}
